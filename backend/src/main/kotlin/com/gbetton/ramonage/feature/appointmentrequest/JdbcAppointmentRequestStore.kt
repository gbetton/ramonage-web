package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.services.getServices
import com.gbetton.ramonage.feature.services.stored
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcAppointmentRequestStore(
    private val jdbcClient: JdbcClient,
) : AppointmentRequestStore {
    @Transactional
    override fun insert(
        customerId: UUID,
        request: AppointmentRequest,
    ): Boolean {
        val id = UUID.randomUUID()
        val added =
            jdbcClient
                .sql(
                    """
                    INSERT INTO appointment_request (id, customer_id, services, message)
                    VALUES (:id, :customerId, :services, :message)
                    ON CONFLICT (customer_id) WHERE state = 'waiting' DO NOTHING
                    """.trimIndent(),
                ).param("id", id)
                .param("customerId", customerId)
                .param("services", request.services.stored())
                .param("message", request.message)
                .update() > 0
        if (added) {
            request.slots.forEachIndexed { index, startsAt -> insertSlot(id, position = index + 1, startsAt) }
        }
        return added
    }

    private fun insertSlot(
        requestId: UUID,
        position: Int,
        startsAt: Instant,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO appointment_request_slot (request_id, position, starts_at)
                VALUES (:requestId, :position, :startsAt)
                """.trimIndent(),
            ).param("requestId", requestId)
            .param("position", position)
            .param("startsAt", startsAt.atOffset(ZoneOffset.UTC))
            .update()
    }

    // A single statement: an answer given at the same time comes either before, and nothing waits any more, or after.
    override fun cancel(customerId: UUID): Boolean =
        jdbcClient
            .sql(
                """
                UPDATE appointment_request SET state = 'cancelled'
                WHERE customer_id = :customerId AND state = 'waiting'
                """.trimIndent(),
            ).param("customerId", customerId)
            .update() > 0

    override fun findLatest(customerId: UUID): StoredAppointmentRequest? =
        jdbcClient
            .sql(
                """
                SELECT id, services, message, state FROM appointment_request
                WHERE customer_id = :customerId ORDER BY sent_at DESC, id LIMIT 1
                """.trimIndent(),
            ).param("customerId", customerId)
            .query { rs, _ ->
                val state = rs.getString("state")
                StoredAppointmentRequest(
                    AppointmentRequest(
                        services = rs.getServices("services"),
                        slots = slotsOf(rs.getObject("id", UUID::class.java)),
                        message = rs.getString("message"),
                    ),
                    RequestState.entries.single { it.value == state },
                )
            }.optional()
            .orElse(null)

    // The slots come with their request, so that the number of queries does not grow with the number of requests.
    override fun findWaiting(): List<WaitingAppointmentRequest> =
        jdbcClient
            .sql(
                """
                SELECT r.id, r.customer_id, r.services, r.message, r.sent_at,
                    c.first_name, c.last_name, c.phone, c.address,
                    ARRAY(
                        SELECT s.starts_at FROM appointment_request_slot s
                        WHERE s.request_id = r.id ORDER BY s.position
                    ) AS slots
                FROM appointment_request r JOIN customer c ON c.id = r.customer_id
                WHERE r.state = 'waiting' ORDER BY r.sent_at, r.id
                """.trimIndent(),
            ).query { rs, _ ->
                WaitingAppointmentRequest(
                    id = rs.getObject("id", UUID::class.java),
                    customer =
                        AppointmentCustomer(
                            id = rs.getObject("customer_id", UUID::class.java),
                            firstName = rs.getString("first_name"),
                            lastName = rs.getString("last_name"),
                            phone = rs.getString("phone"),
                            address = rs.getString("address"),
                        ),
                    request =
                        AppointmentRequest(
                            services = rs.getServices("services"),
                            slots = rs.getInstants("slots"),
                            message = rs.getString("message"),
                        ),
                    sentAt = rs.getObject("sent_at", OffsetDateTime::class.java).toInstant(),
                )
            }.list()

    override fun countWaiting(): Int =
        jdbcClient
            .sql("SELECT count(*) FROM appointment_request WHERE state = 'waiting'")
            .query(Int::class.java)
            .single()

    private fun slotsOf(requestId: UUID): List<Instant> =
        jdbcClient
            .sql("SELECT starts_at FROM appointment_request_slot WHERE request_id = :requestId ORDER BY position")
            .param("requestId", requestId)
            .query { rs, _ -> rs.getObject("starts_at", OffsetDateTime::class.java).toInstant() }
            .list()
}

private fun ResultSet.getInstants(column: String): List<Instant> =
    (getArray(column).array as Array<*>).map { (it as Timestamp).toInstant() }
