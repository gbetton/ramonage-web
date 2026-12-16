package com.gbetton.ramonage.feature.sample

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/** What an administrator asks to generate on the test instance. */
data class SampleRequest(
    /** How many customers to add; with 0, appointments are added to the existing customers. */
    val customerCount: Int,
    /** The farthest a customer lives from the departure, as the crow flies. */
    val maxKilometers: Int,
    val withAppointments: Boolean,
    /** The number of days between today and the latest appointment. */
    val days: Int,
) {
    /** Whether there is something to do: customers to add, or appointments. */
    val hasWork get() = customerCount > 0 || withAppointments

    /** Whether every value is within its limits. */
    val isValid
        get() = customerCount in 0..MAX_CUSTOMERS && maxKilometers in 1..MAX_KILOMETERS && days in 1..MAX_DAYS

    companion object {
        // Small enough that a generation stays within the free quotas of the services it uses.
        const val MAX_CUSTOMERS = 200
        const val MAX_KILOMETERS = 100
        const val MAX_DAYS = 180
    }
}

enum class SampleRunState(
    val value: String,
) {
    PENDING("pending"),
    RUNNING("running"),
    DONE("done"),
    FAILED("failed"),
    ;

    companion object {
        fun of(value: String) = entries.first { it.value == value }
    }
}

/** Why a generation stopped. */
enum class SampleRunFailure(
    val value: String,
) {
    NO_DEPARTURE("no-departure"),
    ADDRESSES_NOT_FOUND("addresses-not-found"),
    ADDRESS_SERVICE("address-service"),

    /** Any other error, such as the back end stopping during the run. */
    INTERRUPTED("interrupted"),
    ;

    companion object {
        fun of(value: String) = entries.first { it.value == value }
    }
}

/** A generation asked for, and what became of it. */
data class SampleRun(
    val id: UUID,
    val request: SampleRequest,
    val requestedAt: Instant,
    val requestedBy: String,
    val state: SampleRunState,
    val customersAdded: Int,
    val appointmentsAdded: Int,
    val failure: SampleRunFailure?,
)

/** Where the generations are kept. */
interface SampleRunStore {
    /** Adds a generation, waiting to run. */
    fun add(
        request: SampleRequest,
        by: String,
    ): SampleRun

    /** The latest generations, the most recent first. */
    fun latest(limit: Int): List<SampleRun>

    /** The oldest generation waiting to run, now running, or null when none waits. */
    fun start(): SampleRun?

    /** Counts a customer or an appointment added by a running generation. */
    fun added(
        id: UUID,
        customers: Int,
        appointments: Int,
    )

    /** How many customers all the generations added, including those deleted since. */
    fun customersAdded(): Int

    /** Ends a generation: done when [failure] is null. */
    fun finish(
        id: UUID,
        failure: SampleRunFailure?,
    )

    /** Ends as interrupted the generations still running, whose run stopped with the back end; returns how many. */
    fun interruptRunning(): Int
}

@Repository
class JdbcSampleRunStore(
    private val jdbcClient: JdbcClient,
) : SampleRunStore {
    override fun add(
        request: SampleRequest,
        by: String,
    ): SampleRun =
        jdbcClient
            .sql(
                """
                INSERT INTO sample_data_run (id, requested_by, customer_count, max_kilometers, with_appointments, days)
                VALUES (:id, :by, :customerCount, :maxKilometers, :withAppointments, :days)
                RETURNING *
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .param("by", by)
            .param("customerCount", request.customerCount)
            .param("maxKilometers", request.maxKilometers)
            .param("withAppointments", request.withAppointments)
            .param("days", request.days)
            .query { rs, _ -> rs.toRun() }
            .single()

    override fun latest(limit: Int): List<SampleRun> =
        jdbcClient
            .sql("SELECT * FROM sample_data_run ORDER BY requested_at DESC, id LIMIT :limit")
            .param("limit", limit)
            .query { rs, _ -> rs.toRun() }
            .list()

    override fun start(): SampleRun? =
        jdbcClient
            .sql(
                """
                UPDATE sample_data_run SET state = 'running'
                WHERE id = (SELECT id FROM sample_data_run WHERE state = 'pending' ORDER BY requested_at, id LIMIT 1)
                RETURNING *
                """.trimIndent(),
            ).query { rs, _ -> rs.toRun() }
            .optional()
            .orElse(null)

    override fun added(
        id: UUID,
        customers: Int,
        appointments: Int,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE sample_data_run
                SET customers_added = customers_added + :customers, appointments_added = appointments_added + :appointments
                WHERE id = :id
                """.trimIndent(),
            ).param("id", id)
            .param("customers", customers)
            .param("appointments", appointments)
            .update()
    }

    override fun customersAdded(): Int =
        jdbcClient.sql("SELECT coalesce(sum(customers_added), 0) FROM sample_data_run").query(Int::class.java).single()

    override fun finish(
        id: UUID,
        failure: SampleRunFailure?,
    ) {
        jdbcClient
            .sql("UPDATE sample_data_run SET state = :state, failure = :failure, finished_at = now() WHERE id = :id")
            .param("id", id)
            .param("state", if (failure == null) SampleRunState.DONE.value else SampleRunState.FAILED.value)
            .param("failure", failure?.value)
            .update()
    }

    override fun interruptRunning(): Int =
        jdbcClient
            .sql(
                """
                UPDATE sample_data_run SET state = 'failed', failure = 'interrupted', finished_at = now()
                WHERE state = 'running'
                """.trimIndent(),
            ).update()

    private fun ResultSet.toRun() =
        SampleRun(
            id = getObject("id", UUID::class.java),
            request =
                SampleRequest(
                    customerCount = getInt("customer_count"),
                    maxKilometers = getInt("max_kilometers"),
                    withAppointments = getBoolean("with_appointments"),
                    days = getInt("days"),
                ),
            requestedAt = getObject("requested_at", OffsetDateTime::class.java).toInstant(),
            requestedBy = getString("requested_by"),
            state = SampleRunState.of(getString("state")),
            customersAdded = getInt("customers_added"),
            appointmentsAdded = getInt("appointments_added"),
            failure = getString("failure")?.let { SampleRunFailure.of(it) },
        )
}
