package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.customer.fullName
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.FORGOTTEN_NAME
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** What became of the appointments sent to Google Calendar, shown in the history. */
interface CalendarSyncHistory {
    /**
     * Keeps that the event of the appointment is up to date: its failures before are made up for too, since it is
     * always sent as it is now.
     */
    fun succeeded(sent: QueuedAppointment)

    /**
     * Keeps why [sent] did not reach the calendar. [appointment] is as it was when sent, or null once deleted; its
     * customer is not named if deleted meanwhile.
     */
    fun failed(
        sent: QueuedAppointment,
        appointment: StoredAppointment?,
        failure: SyncFailureReason,
    )

    /** Forgets what is older than [ChangeLog.RETENTION], like the changes it is shown with. */
    fun forgetOld()

    /** Whether a sending of the appointment failed, and was not made up for. */
    fun hasFailed(appointmentId: UUID): Boolean
}

@Repository
class JdbcCalendarSyncHistory(
    private val jdbcClient: JdbcClient,
    private val customers: CustomerStore,
) : CalendarSyncHistory {
    @Transactional
    override fun succeeded(sent: QueuedAppointment) {
        jdbcClient
            .sql("UPDATE calendar_sync SET failure = NULL WHERE appointment_id = :id AND failure IS NOT NULL")
            .param("id", sent.appointmentId)
            .update()
        if (sent.changeId != null) saveChange(sent, sent.changeId, failure = null)
    }

    @Transactional
    override fun failed(
        sent: QueuedAppointment,
        appointment: StoredAppointment?,
        failure: SyncFailureReason,
    ) {
        if (sent.changeId != null) {
            saveChange(sent, sent.changeId, failure)
        } else if (!failedAgain(sent.appointmentId, failure) && appointment != null) {
            insertWithoutChange(sent, appointment, failure)
        }
    }

    override fun hasFailed(appointmentId: UUID): Boolean =
        jdbcClient
            .sql(
                "SELECT EXISTS (SELECT 1 FROM calendar_sync WHERE appointment_id = :id AND failure IS NOT NULL)",
            ).param("id", appointmentId)
            .query(Boolean::class.java)
            .single()

    private fun saveChange(
        sent: QueuedAppointment,
        changeId: Long,
        failure: SyncFailureReason?,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync (appointment_id, customer_id, change_id, failure, done_by)
                VALUES (
                    :appointmentId, (SELECT customer_id FROM change_log WHERE id = :changeId), :changeId, :failure, :by
                )
                ON CONFLICT (change_id) DO UPDATE SET failure = :failure, done_at = now()
                """.trimIndent(),
            ).param("appointmentId", sent.appointmentId)
            .param("changeId", changeId)
            .param("failure", failure?.value)
            .param("by", sent.by)
            .update()
    }

    /** Keeps the new failure on the lines that already tell one, so that each attempt does not add a line. */
    private fun failedAgain(
        appointmentId: UUID,
        failure: SyncFailureReason,
    ): Boolean =
        jdbcClient
            .sql("UPDATE calendar_sync SET failure = :failure WHERE appointment_id = :id AND failure IS NOT NULL")
            .param("failure", failure.value)
            .param("id", appointmentId)
            .update() > 0

    private fun insertWithoutChange(
        sent: QueuedAppointment,
        appointment: StoredAppointment,
        failure: SyncFailureReason,
    ) {
        val customer = appointment.customer
        val name =
            if (customers.findToChange(customer.id) == null) {
                FORGOTTEN_NAME
            } else {
                fullName(customer.firstName, customer.lastName)
            }
        jdbcClient
            .sql(
                """
                INSERT INTO calendar_sync
                    (appointment_id, customer_id, failure, customer_name, starts_at, duration_minutes, done_by)
                VALUES (:appointmentId, :customerId, :failure, :customerName, :startsAt, :durationMinutes, :by)
                """.trimIndent(),
            ).param("appointmentId", sent.appointmentId)
            .param("customerId", customer.id)
            .param("failure", failure.value)
            .param("customerName", name)
            .param("startsAt", OffsetDateTime.ofInstant(appointment.fields.startsAt, ZoneOffset.UTC))
            .param("durationMinutes", appointment.fields.durationMinutes)
            .param("by", sent.by)
            .update()
    }

    override fun forgetOld() {
        jdbcClient
            .sql("DELETE FROM calendar_sync WHERE done_at < now() - :retention * interval '1 day'")
            .param("retention", ChangeLog.RETENTION.toDays())
            .update()
    }
}
