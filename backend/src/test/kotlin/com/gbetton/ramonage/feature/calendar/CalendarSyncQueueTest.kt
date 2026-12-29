package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.contacts.GoogleAccessTokens
import com.gbetton.ramonage.feature.contacts.GoogleContactsConnected
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.sample.SampleAppointment
import com.gbetton.ramonage.feature.sample.SampleDataAdded
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

// From an appointment saved to its event, with a real database and a Google Calendar made up.
// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class CalendarSyncQueueTest(
    @Autowired private val queue: CalendarSyncQueue,
    @Autowired private val waiting: CalendarSyncQueueStore,
    @Autowired private val history: CalendarSyncHistory,
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val customers: CustomerBook,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @MockkBean
    private lateinit var google: CalendarApi

    @MockkBean(relaxUnitFun = true)
    private lateinit var tokens: GoogleAccessTokens

    // Nothing runs the queue meanwhile: each test does.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @Autowired
    private lateinit var events: ApplicationEventPublisher

    private val by = "admin@example.com"

    /** The events of the made-up calendars, by calendar then appointment. */
    private val calendars = mutableMapOf<String, MutableMap<UUID, CalendarEvent>>()

    private lateinit var camille: UUID

    // On the hour, in a week: at 9 h UTC, so that it ends the same day in France.
    private val nextWeek: Instant =
        Instant
            .now()
            .truncatedTo(ChronoUnit.DAYS)
            .plus(Duration.ofDays(7))
            .plus(Duration.ofHours(9))

    @BeforeEach
    fun startEmpty() {
        listOf(
            "customer",
            "change_log",
            "calendar_sync",
            "calendar_sync_queue",
            "google_calendar",
            "google_calendar_event",
        ).forEach { jdbcClient.sql("DELETE FROM $it").update() }
        queue.pause = {}
        every { tokens.currentForCalendar() } returns "ya29.access"
        every { google.createCalendar("ya29.access", "Ramonage", any()) } answers {
            "calendar-${calendars.size + 1}".also { calendars[it] = mutableMapOf() }
        }
        every { google.save("ya29.access", any(), any(), any()) } answers {
            val calendar = calendars[secondArg<String>()] ?: throw CalendarMissingException()
            calendar[thirdArg<CalendarEvent>().appointmentId] = thirdArg()
        }
        every { google.delete("ya29.access", any(), any()) } answers {
            calendars[secondArg<String>()]?.remove(thirdArg<UUID>())
        }
        camille = customers.create(details(camilleFields.phone), Author.Admin(by)).id
    }

    private fun visit(
        startsAt: Instant = nextWeek,
        notes: String? = null,
    ) = AppointmentInput(camille, startsAt, durationMinutes = 60, notes)

    private fun details(phone: String) =
        with(camilleFields) {
            CustomerInput(firstName, lastName, phone, email, address, notes, inserts, fluePipe, heatingSystems)
        }

    private fun sent() = calendars.values.flatMap { it.values }

    private fun failGoogle(reason: SyncFailureReason) {
        every { google.save(any(), any(), any(), any()) } throws SyncFailure(reason)
    }

    @Test
    fun `creates, changes then deletes the event of an appointment`() {
        val visit = appointments.create(visit(notes = "Prévoir l'échelle."), by)
        queue.run()

        assertEquals(
            CalendarEvent(
                appointmentId = visit.id,
                title = "Camille Durand",
                location = camilleFields.address,
                description = "Téléphone : ${camilleFields.phone}\nNotes : Prévoir l'échelle.",
                start = nextWeek,
                end = nextWeek.plus(Duration.ofHours(1)),
            ),
            sent().single(),
        )

        appointments.update(visit.id, visit(nextWeek.plus(Duration.ofDays(1))), by)
        queue.run()

        assertEquals(nextWeek.plus(Duration.ofDays(1)), sent().single().start)
        assertEquals("Téléphone : ${camilleFields.phone}", sent().single().description)

        appointments.delete(visit.id, by)
        queue.run()

        assertTrue(sent().isEmpty())
        verify(exactly = 1) { google.createCalendar(any(), any(), any()) }
        assertNull(waiting.next())
    }

    @Test
    fun `follows the customer, changed then deleted`() {
        appointments.create(visit(), by)
        appointments.create(visit(nextWeek.minus(Duration.ofDays(14))), by)
        queue.run()

        customers.update(camille, details(phone = "06 98 76 54 32"), Author.Admin(by))
        queue.run()

        // Only the upcoming one: the past is left as it was.
        assertEquals(
            listOf("Téléphone : ${camilleFields.phone}", "Téléphone : 06 98 76 54 32"),
            sent().sortedBy { it.start }.map { it.description },
        )

        customers.delete(camille, Author.Admin(by))
        queue.run()

        assertTrue(sent().isEmpty())
    }

    @Test
    fun `keeps one sending of an appointment for several changes of its customer, even one on its way`() {
        appointments.create(visit(), by)
        queue.run()
        customers.update(camille, details(phone = "06 11 11 11 11"), Author.Admin(by))
        val onItsWay = checkNotNull(waiting.next())

        customers.update(camille, details(phone = "06 22 22 22 22"), Author.Admin(by))

        // The one on its way ends, successful or not, and the new one still goes.
        assertEquals(0, waiting.failed(onItsWay.id))
        waiting.remove(onItsWay.id)
        assertEquals(1, jdbcClient.sql("SELECT count(*) FROM calendar_sync_queue").query(Int::class.java).single())
        queue.run()
        assertEquals("Téléphone : 06 22 22 22 22", sent().single().description)
    }

    @Test
    fun `sends the upcoming appointments once the account is connected`() {
        every { tokens.currentForCalendar() } throws SyncFailure(SyncFailureReason.NOT_CONNECTED)
        val failed = appointments.create(visit(), by)
        queue.run()
        assertTrue(history.hasFailed(failed.id))
        // Those from before the synchronization: nothing waits for them.
        val before = appointments.create(visit(nextWeek.plus(Duration.ofDays(1))), by)
        appointments.create(visit(nextWeek.minus(Duration.ofDays(14))), by)
        jdbcClient.sql("DELETE FROM calendar_sync_queue").update()

        every { tokens.currentForCalendar() } returns "ya29.access"
        events.publishEvent(GoogleContactsConnected(by))
        queue.run()

        assertEquals(setOf(failed.id, before.id), sent().map { it.appointmentId }.toSet())
        assertFalse(history.hasFailed(failed.id))
    }

    @Test
    fun `keeps an appointment waiting while Google is unavailable, ten times at most`() {
        failGoogle(SyncFailureReason.GOOGLE_UNAVAILABLE)
        val visit = appointments.create(visit(), by)

        repeat(9) { assertThrows<CalendarUnavailableException> { queue.run() } }
        assertEquals(visit.id, waiting.next()?.appointmentId)
        queue.run()

        assertNull(waiting.next())
        assertTrue(history.hasFailed(visit.id))
    }

    @Test
    fun `sends again an appointment refused, when asked to`() {
        failGoogle(SyncFailureReason.GOOGLE_REFUSED)
        val visit = appointments.create(visit(), by)
        queue.run()
        queue.retry(visit.id, by)
        queue.run()

        assertTrue(history.hasFailed(visit.id))
        // One line of the history for all the attempts.
        assertEquals(1, jdbcClient.sql("SELECT count(*) FROM calendar_sync").query(Int::class.java).single())

        every { google.save(any(), any(), any(), any()) } returns Unit
        queue.retry(visit.id, by)
        queue.run()

        assertFalse(history.hasFailed(visit.id))
    }

    @Test
    fun `creates the calendar again once deleted, with the upcoming appointments`() {
        appointments.create(visit(), by)
        val second = appointments.create(visit(nextWeek.plus(Duration.ofDays(1))), by)
        queue.run()
        calendars.remove("calendar-1")
        calendars["other"] = mutableMapOf()

        appointments.update(second.id, visit(nextWeek.plus(Duration.ofDays(2))), by)
        queue.run()

        assertEquals(2, sent().size)
        assertEquals(setOf("other", "calendar-2"), calendars.keys)
    }

    @Test
    fun `sends the sample appointments once added, the upcoming ones only`() {
        val upcoming = appointments.create(visit(), by)
        val past = appointments.create(visit(nextWeek.minus(Duration.ofDays(14))), by)
        // Stored without a change for each.
        jdbcClient.sql("DELETE FROM calendar_sync_queue").update()

        val added = listOf(upcoming, past).map { SampleAppointment(it.id, camille, it.fields.startsAt, 60) }
        events.publishEvent(SampleDataAdded(added, by))
        queue.run()

        assertEquals(listOf(upcoming.id), sent().map { it.appointmentId })
    }

    @Test
    fun `forgets a token that Google refused`() {
        failGoogle(SyncFailureReason.ACCESS_REVOKED)
        appointments.create(visit(), by)

        queue.run()

        verify { tokens.forget() }
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
