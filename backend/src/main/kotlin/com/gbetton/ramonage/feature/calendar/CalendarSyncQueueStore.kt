package com.gbetton.ramonage.feature.calendar

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** An appointment whose event is to bring up to date. */
data class QueuedAppointment(
    val id: Long,
    val appointmentId: UUID,
    /** The change of the history that is sent, or null when there is none. */
    val changeId: Long?,
    /** The administrator who made the change, or asked to send the appointment. */
    val by: String,
)

/** The appointments that wait to reach Google Calendar, in the order they came. */
interface CalendarSyncQueueStore {
    fun add(
        appointmentId: UUID,
        changeId: Long?,
        by: String,
    )

    /**
     * Adds the appointments of the customer that start from [from] on, in place of those that already wait without a
     * change: in place, not left as they are, since one may be on its way already, as it was before.
     */
    fun addUpcomingOf(
        customerId: UUID,
        from: Instant,
        by: String,
    )

    /**
     * Adds what is not up to date in the calendar and does not wait yet: the appointments that start from [from] on
     * and have no event; those deleted that still have one; and those whose last sending failed.
     */
    fun addMissing(
        from: Instant,
        by: String,
    )

    /** The first that waits, or null when nothing does. */
    fun next(): QueuedAppointment?

    /** Counts one more failed attempt to send [id], and returns how many it had; 0 once another took its place. */
    fun failed(id: Long): Int

    fun remove(id: Long)
}

@Repository
class JdbcCalendarSyncQueueStore(
    private val jdbcClient: JdbcClient,
) : CalendarSyncQueueStore {
    override fun add(
        appointmentId: UUID,
        changeId: Long?,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync_queue (appointment_id, change_id, done_by)
                VALUES (:appointmentId, CAST(:changeId AS BIGINT), :by)
                """.trimIndent(),
            ).param("appointmentId", appointmentId)
            .param("changeId", changeId)
            .param("by", by)
            .update()
    }

    @Transactional
    override fun addUpcomingOf(
        customerId: UUID,
        from: Instant,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                DELETE FROM calendar_sync_queue WHERE change_id IS NULL AND appointment_id IN
                    (SELECT id FROM appointment WHERE customer_id = :customerId AND starts_at >= :from)
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
            .update()
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync_queue (appointment_id, done_by)
                SELECT id, :by FROM appointment WHERE customer_id = :customerId AND starts_at >= :from
                ORDER BY starts_at
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
            .param("by", by)
            .update()
    }

    override fun addMissing(
        from: Instant,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync_queue (appointment_id, done_by)
                SELECT missing.id, :by FROM (
                    SELECT id FROM appointment
                    WHERE starts_at >= :from
                        AND id NOT IN (SELECT appointment_id FROM google_calendar_event)
                    UNION
                    SELECT appointment_id FROM google_calendar_event
                    WHERE appointment_id NOT IN (SELECT id FROM appointment)
                    UNION
                    SELECT appointment_id FROM calendar_sync WHERE failure IS NOT NULL
                ) missing
                LEFT JOIN appointment a ON a.id = missing.id
                WHERE missing.id NOT IN (SELECT appointment_id FROM calendar_sync_queue)
                ORDER BY a.starts_at
                """.trimIndent(),
            ).param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
            .param("by", by)
            .update()
    }

    override fun next(): QueuedAppointment? =
        jdbcClient
            .sql("SELECT id, appointment_id, change_id, done_by FROM calendar_sync_queue ORDER BY id LIMIT 1")
            .query { rs, _ ->
                QueuedAppointment(
                    id = rs.getLong("id"),
                    appointmentId = rs.getObject("appointment_id", UUID::class.java),
                    changeId = rs.getLong("change_id").takeUnless { rs.wasNull() },
                    by = rs.getString("done_by"),
                )
            }.optional()
            .orElse(null)

    override fun failed(id: Long): Int =
        jdbcClient
            .sql("UPDATE calendar_sync_queue SET attempts = attempts + 1 WHERE id = :id RETURNING attempts")
            .param("id", id)
            .query(Int::class.java)
            .optional()
            .orElse(0)

    override fun remove(id: Long) {
        jdbcClient.sql("DELETE FROM calendar_sync_queue WHERE id = :id").param("id", id).update()
    }
}
