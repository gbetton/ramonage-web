package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.INSERT_CUSTOMER
import com.gbetton.ramonage.feature.customer.customer
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Where the sample data of a local test instance is written. */
interface SampleDataStore {
    /** How many sample customers there are. */
    fun count(): Int

    /** The times taken by the appointments from [from] to [to], other than those of the sample customers. */
    fun takenBetween(
        from: Instant,
        to: Instant,
    ): List<TakenTime>

    /**
     * Replaces the sample customers and their appointments with the [customers], located, and their [appointments],
     * all or none, on behalf of [by].
     */
    fun replace(
        customers: List<SampleCustomer>,
        appointments: List<SampleAppointment>,
        by: String,
    )
}

@Repository
class JdbcSampleDataStore(
    private val jdbcClient: JdbcClient,
) : SampleDataStore {
    // The sample customers deleted stay in sample_customer: only those still there count.
    override fun count(): Int =
        jdbcClient
            .sql("SELECT count(*) FROM sample_customer JOIN customer ON customer.id = customer_id")
            .query(Int::class.java)
            .single()

    override fun takenBetween(
        from: Instant,
        to: Instant,
    ): List<TakenTime> =
        jdbcClient
            .sql(
                """
                SELECT starts_at, starts_at + duration_minutes * INTERVAL '1 minute' AS ends_at FROM appointment
                WHERE starts_at < :to AND starts_at + duration_minutes * INTERVAL '1 minute' > :from
                    AND customer_id NOT IN (SELECT customer_id FROM sample_customer)
                """.trimIndent(),
            ).param("from", from.atUtc())
            .param("to", to.atUtc())
            .query { rs, _ ->
                TakenTime(
                    rs.getObject("starts_at", OffsetDateTime::class.java).toInstant(),
                    rs.getObject("ends_at", OffsetDateTime::class.java).toInstant(),
                )
            }.list()

    @Transactional
    override fun replace(
        customers: List<SampleCustomer>,
        appointments: List<SampleAppointment>,
        by: String,
    ) {
        // Their appointments and locations go with them.
        jdbcClient.sql("DELETE FROM customer WHERE id IN (SELECT customer_id FROM sample_customer)").update()
        customers.forEach { add(it, by) }
        appointments.forEach { appointment ->
            jdbcClient
                .sql(
                    """
                    INSERT INTO appointment (id, customer_id, starts_at, duration_minutes, created_by, updated_by)
                    VALUES (:id, :customerId, :startsAt, :durationMinutes, :by, :by)
                    ON CONFLICT (id) DO NOTHING
                    """.trimIndent(),
                ).param("id", appointment.id)
                .param("customerId", appointment.customerId)
                .param("startsAt", appointment.startsAt.atUtc())
                .param("durationMinutes", appointment.durationMinutes)
                .param("by", by)
                .update()
        }
    }

    private fun add(
        customer: SampleCustomer,
        by: String,
    ) {
        jdbcClient
            .sql("$INSERT_CUSTOMER ON CONFLICT (id) DO NOTHING")
            .customer(customer.id, customer.fields(), by)
            .update()
        jdbcClient
            .sql("INSERT INTO sample_customer (customer_id) VALUES (:id) ON CONFLICT DO NOTHING")
            .param("id", customer.id)
            .update()
        // Located already: the address comes from where it is, and the geocoding service is not asked again.
        jdbcClient
            .sql(
                """
                INSERT INTO customer_location (customer_id, address, latitude, longitude)
                VALUES (:id, :address, :latitude, :longitude)
                ON CONFLICT (customer_id) DO NOTHING
                """.trimIndent(),
            ).param("id", customer.id)
            .param("address", customer.address.label)
            .param("latitude", customer.address.coordinates.latitude)
            .param("longitude", customer.address.coordinates.longitude)
            .update()
    }
}

private fun SampleCustomer.fields() =
    CustomerFields(
        firstName = firstName,
        lastName = lastName,
        phone = phone,
        email = email,
        address = address.label,
        notes = notes,
        inserts = inserts,
        fluePipe = fluePipe,
        heatingSystems = heatingSystems,
    )

private fun Instant.atUtc() = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)
