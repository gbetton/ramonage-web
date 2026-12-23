package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.contacts.FakeGoogle
import com.gbetton.ramonage.feature.contacts.GoogleContactsProperties
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class CalendarApiTest {
    private val google = FakeGoogle()
    private val calendar = CalendarApi(properties(google))
    private val zone = ZoneId.of("Europe/Paris")
    private val appointmentId = UUID.fromString("3f2b8c1e-0a4d-4e6f-9b7a-5c1d2e3f4a5b")
    private val events = "/calendar/v3/calendars/ramonage/events"
    private val event = "$events/3f2b8c1e0a4d4e6f9b7a5c1d2e3f4a5b"
    private val notFound = """{"error": {"code": 404}}"""

    private val visit =
        CalendarEvent(
            appointmentId = appointmentId,
            title = "Camille Durand",
            location = "12 Rue des Lilas 74000 Annecy",
            description = "Téléphone : 06 12 34 56 78",
            start = Instant.parse("2026-12-15T09:00:00Z"),
            end = Instant.parse("2026-12-15T10:00:00Z"),
        )

    private fun properties(google: FakeGoogle) =
        GoogleContactsProperties(
            account = "ramonage@example.com",
            tokenKey = "00".repeat(32),
            calendarUrl = URI.create(google.url),
            timeout = Duration.ofSeconds(2),
        )

    private fun save() = calendar.save("ya29.access", "ramonage", visit, zone)

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `creates a calendar in the time of France`() {
        google.answer("/calendar/v3/calendars", """{"id": "ramonage", "kind": "calendar#calendar"}""")

        assertEquals("ramonage", calendar.createCalendar("ya29.access", "Ramonage", zone))

        assertEquals("""{"summary":"Ramonage","timeZone":"Europe/Paris"}""", google.requests.single().body)
        assertEquals("Bearer ya29.access", google.headers.single()["Authorization"])
    }

    @Test
    fun `writes over the event of the appointment`() {
        google.answer(event, "{}")

        save()

        val request = google.requests.single()
        assertEquals("PATCH", request.method)
        listOf(
            """"summary":"Camille Durand"""",
            """"location":"12 Rue des Lilas 74000 Annecy"""",
            """"description":"Téléphone : 06 12 34 56 78"""",
            """"start":{"dateTime":"2026-12-15T09:00:00Z","timeZone":"Europe/Paris"}""",
            """"end":{"dateTime":"2026-12-15T10:00:00Z","timeZone":"Europe/Paris"}""",
            """"status":"confirmed"""",
        ).forEach { assertTrue(request.body.contains(it), "$it in ${request.body}") }
    }

    @Test
    fun `creates the event with the id of its appointment when there is none`() {
        google.answer(event, notFound, status = 404)
        google.answer(events, "{}")

        save()

        assertEquals(listOf("PATCH", "POST"), google.requests.map { it.method })
        assertTrue(
            google.requests
                .last()
                .body
                .contains(""""id":"3f2b8c1e0a4d4e6f9b7a5c1d2e3f4a5b""""),
        )
    }

    @Test
    fun `never makes a second event for an appointment`() {
        google.answer(event, notFound, status = 404)
        google.answer(events, """{"error": {"code": 409}}""", status = 409)

        val failure = assertThrows<SyncFailure> { save() }

        assertEquals(listOf("PATCH", "POST", "PATCH"), google.requests.map { it.method })
        assertEquals(SyncFailureReason.GOOGLE_UNAVAILABLE, failure.reason)
    }

    @Test
    fun `tells when the calendar was deleted`() {
        google.answer(events, notFound, status = 404)

        assertThrows<CalendarMissingException> { save() }
    }

    @Test
    fun `deletes an event, even one already deleted`() {
        listOf(204 to "", 404 to notFound, 410 to """{"error": {"code": 410}}""").forEach { (status, body) ->
            FakeGoogle().use { answering ->
                answering.answer(event, body, status)

                CalendarApi(properties(answering)).delete("ya29.access", "ramonage", appointmentId)

                assertEquals("DELETE", answering.requests.single().method)
            }
        }
    }

    @Test
    fun `tells why Google did not take the event`() {
        listOf(
            Triple(401, "", SyncFailureReason.ACCESS_REVOKED),
            Triple(403, "accessNotConfigured", SyncFailureReason.GOOGLE_REFUSED),
            Triple(403, "rateLimitExceeded", SyncFailureReason.GOOGLE_UNAVAILABLE),
            Triple(403, "userRateLimitExceeded", SyncFailureReason.GOOGLE_UNAVAILABLE),
            Triple(403, "quotaExceeded", SyncFailureReason.GOOGLE_UNAVAILABLE),
            Triple(429, "rateLimitExceeded", SyncFailureReason.GOOGLE_UNAVAILABLE),
            Triple(503, "backendError", SyncFailureReason.GOOGLE_UNAVAILABLE),
        ).forEach { (status, reason, expected) ->
            FakeGoogle().use { failing ->
                failing.answer(event, """{"error": {"errors": [{"reason": "$reason"}]}}""", status)

                val failure =
                    assertThrows<SyncFailure> {
                        CalendarApi(properties(failing)).save("ya29.access", "ramonage", visit, zone)
                    }

                assertEquals(expected, failure.reason, "$status $reason")
            }
        }
    }
}
