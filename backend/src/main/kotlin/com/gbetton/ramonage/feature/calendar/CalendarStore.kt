package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** The calendar of the app in the connected account, and the appointments that have an event in it. */
interface CalendarStore {
    /** The calendar created in [account], or null if there is none. */
    fun calendarOf(account: String): String?

    /** Keeps the calendar just created in [account], still empty, in place of the one before. */
    fun save(
        account: String,
        calendarId: String,
    )

    /** Forgets the calendar and its events, once it is deleted in Google Calendar. */
    fun forget()

    /** Whether the appointment has an event, or may have one. */
    fun hasEvent(appointmentId: UUID): Boolean

    fun addEvent(appointmentId: UUID)

    fun removeEvent(appointmentId: UUID)
}

@Repository
class JdbcCalendarStore(
    private val jdbcClient: JdbcClient,
) : CalendarStore {
    override fun calendarOf(account: String): String? =
        jdbcClient
            .sql("SELECT calendar_id FROM google_calendar WHERE account = :account")
            .param("account", account)
            .query(String::class.java)
            .optional()
            .orElse(null)

    @Transactional
    override fun save(
        account: String,
        calendarId: String,
    ) {
        forget()
        jdbcClient
            .sql("INSERT INTO google_calendar (account, calendar_id) VALUES (:account, :calendarId)")
            .param("account", account)
            .param("calendarId", calendarId)
            .update()
    }

    @Transactional
    override fun forget() {
        jdbcClient.sql("DELETE FROM google_calendar_event").update()
        jdbcClient.sql("DELETE FROM google_calendar").update()
    }

    override fun hasEvent(appointmentId: UUID): Boolean =
        jdbcClient
            .sql("SELECT EXISTS (SELECT 1 FROM google_calendar_event WHERE appointment_id = :id)")
            .param("id", appointmentId)
            .query(Boolean::class.java)
            .single()

    override fun addEvent(appointmentId: UUID) {
        jdbcClient
            .sql("INSERT INTO google_calendar_event (appointment_id) VALUES (:id) ON CONFLICT DO NOTHING")
            .param("id", appointmentId)
            .update()
    }

    override fun removeEvent(appointmentId: UUID) {
        jdbcClient
            .sql("DELETE FROM google_calendar_event WHERE appointment_id = :id")
            .param("id", appointmentId)
            .update()
    }
}
