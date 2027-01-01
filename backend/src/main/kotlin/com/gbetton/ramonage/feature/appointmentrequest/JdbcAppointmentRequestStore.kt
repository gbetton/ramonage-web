package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.services.getServices
import com.gbetton.ramonage.feature.services.stored
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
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
                SELECT r.services, r.message, r.state, $SLOTS FROM appointment_request r
                WHERE r.customer_id = :customerId ORDER BY r.sent_at DESC, r.id LIMIT 1
                """.trimIndent(),
            ).param("customerId", customerId)
            .query { rs, _ -> rs.toStoredRequest() }
            .optional()
            .orElse(null)

    override fun findByCustomer(customerId: UUID): List<SentAppointmentRequest> =
        jdbcClient
            .sql(
                """
                SELECT r.services, r.message, r.state, r.sent_at, $SLOTS FROM appointment_request r
                WHERE r.customer_id = :customerId ORDER BY r.sent_at DESC, r.id
                """.trimIndent(),
            ).param("customerId", customerId)
            .query { rs, _ -> SentAppointmentRequest(rs.toStoredRequest(), rs.getSentAt()) }
            .list()

    override fun lock(id: UUID): OwnedAppointmentRequest? =
        jdbcClient
            .sql(
                """
                SELECT r.customer_id, r.services, r.message, r.state, $SLOTS FROM appointment_request r
                WHERE r.id = :id FOR UPDATE
                """.trimIndent(),
            ).param("id", id)
            .query { rs, _ ->
                OwnedAppointmentRequest(rs.getObject("customer_id", UUID::class.java), rs.toStoredRequest())
            }.optional()
            .orElse(null)

    override fun answer(
        id: UUID,
        answer: RequestAnswer,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE appointment_request
                SET state = :state, answered_by = :by, answered_at = now(), appointment_id = :appointmentId
                WHERE id = :id
                """.trimIndent(),
            ).param("id", id)
            .param("state", answer.state.value)
            .param("by", answer.by)
            .param("appointmentId", answer.appointmentId, Types.OTHER)
            .update()
    }

    override fun findAcceptedAppointment(customerId: UUID): UUID? =
        jdbcClient
            .sql(
                """
                SELECT appointment_id FROM appointment_request
                WHERE customer_id = :customerId AND state = 'accepted' ORDER BY answered_at DESC, id LIMIT 1
                """.trimIndent(),
            ).param("customerId", customerId)
            // In a list, as the appointment may be null.
            .query { rs, _ -> listOfNotNull(rs.getObject("appointment_id", UUID::class.java)) }
            .list()
            .flatten()
            .firstOrNull()

    // The slots come with their request, so that the number of queries does not grow with the number of requests.
    override fun findWaiting(): List<WaitingAppointmentRequest> =
        jdbcClient
            .sql(
                """
                SELECT r.id, r.customer_id, r.services, r.message, r.sent_at,
                    c.first_name, c.last_name, c.phone, c.address, c.email IS NOT NULL AS has_email,
                    $SLOTS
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
                            hasEmail = rs.getBoolean("has_email"),
                        ),
                    request = rs.toRequest(),
                    sentAt = rs.getSentAt(),
                )
            }.list()

    override fun countWaiting(): Int =
        jdbcClient
            .sql("SELECT count(*) FROM appointment_request WHERE state = 'waiting'")
            .query(Int::class.java)
            .single()

    private companion object {
        /** The slots of the request `r`, in order of preference. */
        const val SLOTS =
            "ARRAY(SELECT s.starts_at FROM appointment_request_slot s WHERE s.request_id = r.id ORDER BY s.position)" +
                " AS slots"
    }
}

private fun ResultSet.toStoredRequest(): StoredAppointmentRequest {
    val state = getString("state")
    return StoredAppointmentRequest(toRequest(), RequestState.entries.single { it.value == state })
}

private fun ResultSet.getSentAt(): Instant = getObject("sent_at", OffsetDateTime::class.java).toInstant()

private fun ResultSet.toRequest() =
    AppointmentRequest(
        services = getServices("services"),
        slots = getInstants("slots"),
        message = getString("message"),
    )

private fun ResultSet.getInstants(column: String): List<Instant> =
    (getArray(column).array as Array<*>).map { (it as Timestamp).toInstant() }
