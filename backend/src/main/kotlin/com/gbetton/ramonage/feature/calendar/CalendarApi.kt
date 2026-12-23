package com.gbetton.ramonage.feature.calendar

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonInclude
import com.gbetton.ramonage.common.timedRestClient
import com.gbetton.ramonage.feature.contacts.GoogleContactsProperties
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.contacts.callGoogle
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.body
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** An appointment as an event of a calendar. */
data class CalendarEvent(
    val appointmentId: UUID,
    val title: String,
    val location: String,
    val description: String,
    val start: Instant,
    val end: Instant,
)

/** The calendar is not there any more: its owner deleted it in Google Calendar. */
class CalendarMissingException : RuntimeException("The calendar was deleted in Google Calendar")

/**
 * The calendar of the connected account, through the Google Calendar API. Every failure is a [SyncFailure] with its
 * reason. An event has the id of its appointment, so that sending it again never makes a second one.
 */
@Component
class CalendarApi(
    properties: GoogleContactsProperties,
) {
    private val google = timedRestClient(properties.calendarUrl, properties.timeout)

    /** Creates a calendar in the account, and returns its id. */
    fun createCalendar(
        token: String,
        name: String,
        zone: ZoneId,
    ): String =
        callGoogle {
            google
                .post()
                .uri("/calendar/v3/calendars")
                .headers { it.setBearerAuth(token) }
                .body(Calendar(summary = name, timeZone = zone.id))
                .retrieve()
                .body<Calendar>()
                ?.id
        } ?: throw SyncFailure(SyncFailureReason.GOOGLE_REFUSED)

    /**
     * Writes the event over the one of the same appointment, or creates it: also when it was deleted in Google
     * Calendar. Throws a [CalendarMissingException] when the calendar itself is not there.
     */
    fun save(
        token: String,
        calendarId: String,
        event: CalendarEvent,
        zone: ZoneId,
    ) {
        val body = Event.of(event, zone)
        if (update(token, calendarId, body)) return
        if (insert(token, calendarId, body)) return
        // Created meanwhile, by a request whose answer was lost.
        if (!update(token, calendarId, body)) throw SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE)
    }

    /** Deletes the event of the appointment; nothing if it is not there any more. */
    fun delete(
        token: String,
        calendarId: String,
        appointmentId: UUID,
    ) {
        callGoogle {
            try {
                google
                    .delete()
                    .uri(EVENT, calendarId, eventId(appointmentId))
                    .headers { it.setBearerAuth(token) }
                    .retrieve()
                    .toBodilessEntity()
            } catch (_: HttpClientErrorException.NotFound) {
                // Never created, or deleted with the calendar.
            } catch (_: HttpClientErrorException.Gone) {
                // Already deleted in Google Calendar.
            }
        }
    }

    /** Returns false when there is no such event. A patch keeps what the owner added, such as a color or a reminder. */
    private fun update(
        token: String,
        calendarId: String,
        event: Event,
    ): Boolean =
        callGoogle {
            try {
                google
                    .patch()
                    .uri(EVENT, calendarId, event.id)
                    .headers { it.setBearerAuth(token) }
                    .body(event)
                    .retrieve()
                    .toBodilessEntity()
                true
            } catch (_: HttpClientErrorException.NotFound) {
                false
            }
        }

    /** Returns false when the event is already there. */
    private fun insert(
        token: String,
        calendarId: String,
        event: Event,
    ): Boolean =
        callGoogle {
            try {
                google
                    .post()
                    .uri("/calendar/v3/calendars/{calendar}/events", calendarId)
                    .headers { it.setBearerAuth(token) }
                    .body(event)
                    .retrieve()
                    .toBodilessEntity()
                true
            } catch (_: HttpClientErrorException.Conflict) {
                false
            } catch (_: HttpClientErrorException.NotFound) {
                throw CalendarMissingException()
            }
        }

    // The JSON of the Calendar API, reduced to what the synchronization reads and writes.
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Calendar(
        val id: String? = null,
        val summary: String? = null,
        val timeZone: String? = null,
    )

    data class Event(
        val id: String,
        val summary: String,
        val location: String,
        val description: String,
        val start: Time,
        val end: Time,
        /** Brings back an event deleted in Google Calendar. */
        val status: String = "confirmed",
    ) {
        companion object {
            fun of(
                event: CalendarEvent,
                zone: ZoneId,
            ) = Event(
                id = eventId(event.appointmentId),
                summary = event.title,
                location = event.location,
                description = event.description,
                start = Time(event.start.toString(), zone.id),
                end = Time(event.end.toString(), zone.id),
            )
        }
    }

    data class Time(
        val dateTime: String,
        val timeZone: String,
    )

    private companion object {
        const val EVENT = "/calendar/v3/calendars/{calendar}/events/{event}"

        /** The digits of the UUID: Google accepts the letters a to v and the digits in the id of an event. */
        fun eventId(appointmentId: UUID): String = appointmentId.toString().replace("-", "")
    }
}
