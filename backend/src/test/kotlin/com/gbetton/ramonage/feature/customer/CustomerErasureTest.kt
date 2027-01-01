package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.calendar.CalendarApi
import com.gbetton.ramonage.feature.calendar.CalendarSyncHistory
import com.gbetton.ramonage.feature.calendar.CalendarSyncQueue
import com.gbetton.ramonage.feature.calendar.QueuedAppointment
import com.gbetton.ramonage.feature.contacts.ContactSyncHistory
import com.gbetton.ramonage.feature.contacts.ContactSyncQueue
import com.gbetton.ramonage.feature.contacts.GoogleAccessTokens
import com.gbetton.ramonage.feature.contacts.PeopleApi
import com.gbetton.ramonage.feature.contacts.SentChange
import com.gbetton.ramonage.feature.contacts.SyncAction
import com.gbetton.ramonage.feature.contacts.SyncFailure
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

// What is left of a customer once deleted, in every table of a real database, with Google made up.
// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class CustomerErasureTest(
    @Autowired private val customers: CustomerBook,
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val history: ChangeLog,
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val runs: BackgroundRuns,
) {
    @MockkBean
    private lateinit var people: PeopleApi

    @MockkBean
    private lateinit var google: CalendarApi

    @MockkBean(relaxUnitFun = true)
    private lateinit var tokens: GoogleAccessTokens

    // Nothing runs in the background meanwhile: each test does the work itself.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @Autowired
    private lateinit var contactQueue: ContactSyncQueue

    @Autowired
    private lateinit var calendarQueue: CalendarSyncQueue

    @Autowired
    private lateinit var contactHistory: ContactSyncHistory

    @Autowired
    private lateinit var calendarHistory: CalendarSyncHistory

    private val admin = Author.Admin("admin@example.com")

    private val details =
        CustomerInput(
            firstName = "Zéphirine",
            lastName = "Quenouille",
            phone = "06 39 98 11 22",
            email = "zephirine@example.com",
            address = "7 Impasse du Pressoir 74000 Annecy",
            notes = "Un portail bleu.",
            inserts = emptySet(),
            fluePipe = false,
            heatingSystems = emptySet(),
        )

    /** What no table may hold once the customer is deleted. */
    private val traces =
        with(details) { listOfNotNull("Zéphirine", lastName, phone, "0639981122", email, "Impasse du Pressoir", notes) }

    private val nextWeek =
        Instant
            .now()
            .truncatedTo(ChronoUnit.DAYS)
            .plus(Duration.ofDays(7))
            .plus(Duration.ofHours(9))

    private lateinit var customer: UUID

    @BeforeEach
    fun fillEveryTable() {
        val emptied = tables().filter { it !in listOf("flyway_schema_history", "instance") }
        jdbcClient.sql("TRUNCATE ${emptied.joinToString()} CASCADE").update()
        contactQueue.pause = {}
        calendarQueue.pause = {}
        every { tokens.current() } returns "ya29.access"
        every { tokens.currentForCalendar() } returns "ya29.access"
        every { people.search(any(), any()) } returns emptyList()
        every { people.create(any(), any()) } returns "people/c1"
        every { people.delete(any(), any()) } returns Unit
        every { google.createCalendar(any(), any(), any()) } returns "calendar-1"
        every { google.save(any(), any(), any(), any()) } returns Unit
        every { google.delete(any(), any(), any()) } returns Unit

        customer = customers.create(details, admin).id
        val visit = appointments.create(AppointmentInput(customer, nextWeek, 60, details.notes), admin.email)
        sendToGoogle()
        // What a failure keeps of an appointment sent without a change.
        calendarHistory.failed(QueuedAppointment(1, visit.id, null, admin.email), visit, UNAVAILABLE)
        fillTheOtherTables()
    }

    private fun fillTheOtherTables() {
        val request = UUID.randomUUID()
        listOf(
            "INSERT INTO customer_account (customer_id) VALUES (:customer)",
            """
            INSERT INTO customer_link (token_hash, customer_id, email, expires_at)
            VALUES (sha256('token'), :customer, :email, now())
            """,
            "INSERT INTO customer_location (customer_id, address) VALUES (:customer, :address)",
            """
            INSERT INTO callback_request (id, last_name, first_name, phone, town, customer_id)
            VALUES (:request, :lastName, :firstName, :phone, 'Annecy', :customer)
            """,
            """
            INSERT INTO appointment_request (id, customer_id, services, message)
            VALUES (:request, :customer, '{roof-cleaning}', :notes)
            """,
            "INSERT INTO appointment_request_slot (request_id, position, starts_at) VALUES (:request, 1, now())",
            "INSERT INTO attempt_alert (attempt, client, customer_id) VALUES ('phone', '192.0.2.1', :customer)",
        ).forEach { sql ->
            jdbcClient
                .sql(sql)
                .param("customer", customer)
                .param("request", request)
                .param("firstName", details.firstName)
                .param("lastName", details.lastName)
                .param("phone", details.phone)
                .param("email", details.email)
                .param("address", details.address)
                .param("notes", details.notes)
                .update()
        }
    }

    private fun tables(): List<String> =
        jdbcClient
            .sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY 1")
            .query { rs, _ -> rs.getString(1) }
            .list()

    /** The tables that hold one of the [traces], in any of their columns: a table added later is read too. */
    private fun tablesWithTraces(): List<String> =
        tables().filter { table ->
            val rows = jdbcClient.sql("SELECT CAST(t AS TEXT) FROM $table t").query { rs, _ -> rs.getString(1) }.list()
            rows.any { row -> traces.any { it in row } }
        }

    private fun sendToGoogle() = TO_GOOGLE.forEach { assertTrue(runs.runAlone(it)) }

    private fun waitingFor(table: String): Int =
        jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single()

    @Test
    fun `leaves nothing of a deleted customer in any table, even while Google cannot be reached`() {
        every { tokens.current() } throws SyncFailure(UNAVAILABLE)
        every { tokens.currentForCalendar() } throws SyncFailure(UNAVAILABLE)
        // A change that waits holds the whole record.
        customers.update(customer, details.copy(fluePipe = true), admin)
        assertEquals(
            listOf(
                "appointment",
                "appointment_request",
                "calendar_sync",
                "callback_request",
                "change_log",
                "contact_sync",
                "contact_sync_queue",
                "customer",
                "customer_link",
                "customer_location",
            ),
            tablesWithTraces(),
        )

        customers.delete(customer, Author.Customer)

        assertEquals(emptyList<String>(), tablesWithTraces())
        TO_GOOGLE.forEach { work -> assertThrows<RuntimeException> { runs.runAlone(work) } }
        assertEquals(emptyList<String>(), tablesWithTraces())
        assertEquals(1, waitingFor("contact_sync_queue"))

        every { tokens.current() } returns "ya29.access"
        every { tokens.currentForCalendar() } returns "ya29.access"
        sendToGoogle()

        verify(exactly = 1) { people.delete("ya29.access", "people/c1") }
        verify(exactly = 1) { google.delete("ya29.access", "calendar-1", any()) }
        assertEquals(0, waitingFor("contact_sync_queue") + waitingFor("calendar_sync_queue"))
        assertEquals(emptyList<String>(), tablesWithTraces())
    }

    @Test
    fun `still tells that a customer was deleted, when and by whom, and keeps the name of another one with the same`() {
        val namesake = customers.create(details.copy(phone = "06 39 98 33 44", email = null), admin).id

        customers.delete(customer, Author.Customer)

        val latest = history.latest(20).map { it.change }
        assertEquals(
            listOf(ChangeSubject.CUSTOMER to "customer", ChangeSubject.APPOINTMENT to "customer"),
            latest.filter { it.action == ChangeAction.DELETE }.map { it.subject to it.by },
        )
        assertEquals(setOf(""), latest.filter { it.customerId == customer }.map { it.customerName }.toSet())
        assertEquals("Zéphirine Quenouille", latest.single { it.customerId == namesake }.customerName)
        assertEquals(listOf("Zéphirine Quenouille"), history.suggestions().customers)
    }

    @Test
    fun `writes no name for what was on its way to Google when the customer was deleted`() {
        val visit = appointments.ofCustomer(customer).single()
        customers.delete(customer, admin)

        contactHistory.add(SentChange(customer, "Zéphirine Quenouille", SyncAction.UPDATE, admin.email), null)
        jdbcClient.sql("DELETE FROM calendar_sync").update()
        calendarHistory.failed(QueuedAppointment(1, visit.id, null, admin.email), visit, UNAVAILABLE)

        assertEquals(1, waitingFor("calendar_sync"))
        assertEquals(emptyList<String>(), tablesWithTraces())
    }

    private companion object {
        val UNAVAILABLE = SyncFailureReason.GOOGLE_UNAVAILABLE
        val TO_GOOGLE = listOf(BackgroundWork.CONTACT_SYNC, BackgroundWork.CALENDAR_SYNC)

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
