package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.FRANCE
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.contacts.GoogleAccessTokens
import com.gbetton.ramonage.feature.contacts.GoogleContactsProperties
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.fullName
import org.slf4j.LoggerFactory
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.Locale
import java.util.UUID

/** Brings the event of an appointment up to date in Google Calendar, and keeps what became of it. */
@Component
class CalendarSync(
    private val appointments: AppointmentStore,
    private val calendar: AppCalendar,
    private val history: CalendarSyncHistory,
    private val queue: CalendarSyncQueueStore,
    private val texts: MessageSource,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    /**
     * Sends the appointment as it is now, whatever the change, or deletes its event once the appointment is gone: sent
     * twice, or late, it always ends up right. Returns why it failed, or null.
     */
    fun send(queued: QueuedAppointment): SyncFailureReason? {
        val appointment = appointments.find(queued.appointmentId)
        return try {
            if (appointment != null) {
                // A new calendar is empty: the other upcoming appointments go too.
                if (calendar.save(appointment.toEvent())) queue.addMissing(clock.instant(), queued.by)
            } else {
                calendar.delete(queued.appointmentId)
            }
            history.succeeded(queued)
            null
        } catch (error: SyncFailure) {
            // Only the kind of the cause: its message may hold the request, and so the customer's details.
            log.warn(
                "Appointment {} not sent to Google Calendar: {} ({})",
                queued.appointmentId,
                error.reason.value,
                error.cause?.javaClass?.simpleName,
            )
            history.failed(queued, appointment, error.reason)
            error.reason
        }
    }

    private fun StoredAppointment.toEvent() =
        CalendarEvent(
            appointmentId = id,
            title = fullName(customer.firstName, customer.lastName),
            location = customer.address,
            description =
                listOfNotNull(
                    text("calendar.event.phone", customer.phone),
                    fields.notes?.let { text("calendar.event.notes", it) },
                ).joinToString("\n"),
            start = fields.startsAt,
            end = fields.startsAt.plus(Duration.ofMinutes(fields.durationMinutes.toLong())),
        )

    private fun text(
        key: String,
        value: String,
    ): String = texts.getMessage(key, arrayOf(value), Locale.FRENCH)

    private companion object {
        val log = LoggerFactory.getLogger(CalendarSync::class.java)
    }
}

/** The calendar that the app keeps in the connected account: created when first needed, and again once deleted. */
@Component
class AppCalendar(
    private val tokens: GoogleAccessTokens,
    private val google: CalendarApi,
    private val store: CalendarStore,
    private val texts: MessageSource,
    properties: GoogleContactsProperties,
) {
    private val account = properties.account.lowercase()

    /** Creates the event of an appointment, or writes over it; returns whether the calendar was created for it. */
    fun save(event: CalendarEvent): Boolean =
        withToken { token ->
            try {
                save(token, event)
            } catch (_: CalendarMissingException) {
                log.warn("The calendar was deleted in Google Calendar: creating it again")
                store.forget()
                try {
                    save(token, event)
                } catch (error: CalendarMissingException) {
                    throw SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE, error)
                }
            }
        }

    /** Deletes the event of an appointment, if it has one. */
    fun delete(appointmentId: UUID) {
        val calendarId = store.calendarOf(account)
        if (calendarId != null && store.hasEvent(appointmentId)) {
            withToken { token -> google.delete(token, calendarId, appointmentId) }
        }
        store.removeEvent(appointmentId)
    }

    private fun save(
        token: String,
        event: CalendarEvent,
    ): Boolean {
        val known = store.calendarOf(account)
        val calendarId = known ?: create(token)
        // Kept before asking Google: when its answer is lost, the event may be there, to delete with its appointment.
        store.addEvent(event.appointmentId)
        google.save(token, calendarId, event, FRANCE)
        return known == null
    }

    private fun create(token: String): String =
        google
            .createCalendar(token, texts.getMessage("calendar.name", null, Locale.FRENCH), FRANCE)
            .also { store.save(account, it) }

    private fun <T> withToken(work: (token: String) -> T): T =
        try {
            work(tokens.currentForCalendar())
        } catch (error: SyncFailure) {
            // A refused token may be one the account withdrew: the next sending asks for a new one.
            if (error.reason == SyncFailureReason.ACCESS_REVOKED) tokens.forget()
            throw error
        }

    private companion object {
        val log = LoggerFactory.getLogger(AppCalendar::class.java)
    }
}
