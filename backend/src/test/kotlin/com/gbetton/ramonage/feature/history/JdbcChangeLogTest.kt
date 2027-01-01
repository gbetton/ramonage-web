package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.appointment.camilleCustomer
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.calendar.CalendarSyncHistory
import com.gbetton.ramonage.feature.calendar.CalendarSyncQueueStore
import com.gbetton.ramonage.feature.calendar.QueuedAppointment
import com.gbetton.ramonage.feature.contacts.JdbcContactSyncHistory
import com.gbetton.ramonage.feature.contacts.SentChange
import com.gbetton.ramonage.feature.contacts.SyncAction
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import com.ninjasquad.springmockk.MockkBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcChangeLogTest(
    @Autowired private val changes: JdbcChangeLog,
    @Autowired private val syncs: JdbcContactSyncHistory,
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val runs: BackgroundRuns,
) {
    // Nothing runs in the background meanwhile: the test does the daily work itself.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @Autowired
    private lateinit var calendar: CalendarSyncHistory

    @Autowired
    private lateinit var waiting: CalendarSyncQueueStore

    @Autowired
    private lateinit var customers: CustomerStore

    private lateinit var camille: UUID
    private lateinit var paul: UUID

    private fun customer() = customers.insert(camilleFields.copy(phone = anotherPhone()), "admin@example.com").id

    private fun customerChange(
        id: UUID,
        name: String,
        action: ChangeAction,
        changedFields: Set<ChangedField> = emptySet(),
    ) = Change(ChangeSubject.CUSTOMER, id, id, name, action, changedFields, by = "admin@example.com")

    private val failure = SyncFailureReason.GOOGLE_UNAVAILABLE

    @BeforeEach
    fun emptyTheTables() {
        jdbcClient.sql("DELETE FROM change_log").update()
        jdbcClient.sql("DELETE FROM contact_sync").update()
        jdbcClient.sql("DELETE FROM calendar_sync").update()
        jdbcClient.sql("DELETE FROM calendar_sync_queue").update()
        camille = customer()
        paul = customer()
    }

    @Test
    fun `keeps a change as it was made`() {
        val move =
            Change(
                subject = ChangeSubject.APPOINTMENT,
                recordId = UUID.randomUUID(),
                customerId = camille,
                customerName = "Camille Durand",
                action = ChangeAction.UPDATE,
                changedFields = setOf(ChangedField.STARTS_AT, ChangedField.NOTES),
                time = AppointmentTime(Instant.parse("2026-12-11T13:00:00Z"), 90),
                previousTime = AppointmentTime(Instant.parse("2026-12-10T08:00:00Z"), 60),
                by = "secretariat@example.com",
            )
        val id = changes.add(move)

        val entry = changes.latest(10).single()

        assertEquals("change-$id", entry.id)
        assertEquals(move, entry.change)
        assertEquals(move, changes.find(id))
        assertEquals(null, changes.find(id + 1))
        assertEquals(null, entry.sync)
    }

    @Test
    fun `shows each change with its latest synchronization, and the synchronizations without a change`() {
        val created = changes.add(customerChange(camille, "Camille Durand", ChangeAction.CREATE))
        syncs.add(
            SentChange(camille, "Camille Durand", SyncAction.CREATE, "a@b.fr", created),
            SyncFailureReason.GOOGLE_UNAVAILABLE,
        )
        // Sent when the account was connected.
        syncs.add(SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "secretariat@example.com"), null)
        val deleted = changes.add(customerChange(camille, "Camille Durand", ChangeAction.DELETE))
        syncs.add(
            SentChange(camille, "Camille Durand", SyncAction.DELETE, "a@b.fr", deleted),
            SyncFailureReason.GOOGLE_UNAVAILABLE,
        )
        // Deleted again at the next start.
        syncs.add(SentChange(camille, "Camille Durand", SyncAction.DELETE, "a@b.fr", deleted), null)
        changes.add(customerChange(paul, "Paul Lefèvre", ChangeAction.UPDATE, setOf(ChangedField.PHONE)))

        val latest = changes.latest(10)

        assertEquals(
            listOf(
                Triple("Paul Lefèvre", ChangeAction.UPDATE, null),
                Triple("Camille Durand", ChangeAction.DELETE, SyncResult.SUCCEEDED),
                Triple("Paul Lefèvre", ChangeAction.CREATE, SyncResult.SUCCEEDED),
                Triple("Camille Durand", ChangeAction.CREATE, SyncResult.FAILED),
            ),
            latest.map { Triple(it.change.customerName, it.change.action, it.sync) },
        )
        assertEquals(setOf(ChangedField.PHONE), latest[0].change.changedFields)
        assertEquals("secretariat@example.com", latest[2].change.by)
        assertEquals(paul, latest[2].change.recordId)
        assertEquals(latest.size, latest.map { it.id }.toSet().size)
        assertEquals(2, changes.latest(2).size)
    }

    @Test
    fun `shows what became of the appointments sent to Google Calendar, and those that wait to go again`() {
        fun change(name: String) =
            Change(
                ChangeSubject.APPOINTMENT,
                UUID.randomUUID(),
                UUID.randomUUID(),
                name,
                ChangeAction.CREATE,
                time = AppointmentTime(Instant.parse("2026-12-11T13:00:00Z"), 60),
                by = "admin@example.com",
            )

        val sent = change("Camille Durand")
        calendar.succeeded(QueuedAppointment(1, sent.recordId, changes.add(sent), "admin@example.com"))
        val failed = change("Paul Lefèvre")
        calendar.failed(QueuedAppointment(2, failed.recordId, changes.add(failed), "admin@example.com"), null, failure)
        // Failed without a change, such as once the account was connected.
        val late = UUID.randomUUID()
        val appointment =
            StoredAppointment(
                late,
                AppointmentFields(camille, Instant.parse("2026-12-12T13:00:00Z"), 30, notes = null),
                camilleCustomer.copy(id = camille),
            )
        calendar.failed(QueuedAppointment(3, late, null, "secretariat@example.com"), appointment, failure)

        assertEquals(
            listOf(
                Triple("Camille Durand", SyncResult.FAILED, false),
                Triple("Paul Lefèvre", SyncResult.FAILED, false),
                Triple("Camille Durand", SyncResult.SUCCEEDED, false),
            ),
            changes.latest(10).map { Triple(it.change.customerName, it.sync, it.retrying) },
        )
        assertEquals(
            AppointmentTime(appointment.fields.startsAt, 30),
            changes
                .latest(1)
                .single()
                .change.time,
        )
        assertEquals(listOf("admin@example.com", "secretariat@example.com"), changes.suggestions().admins)
        // Each line tells whom it is about, like the change it sent, or the appointment without one.
        assertEquals(
            listOf(sent.customerId, failed.customerId, camille),
            jdbcClient.sql("SELECT customer_id FROM calendar_sync ORDER BY id").query(UUID::class.java).list(),
        )

        listOf(failed.recordId, late).forEach { waiting.add(it, null, "admin@example.com") }

        assertEquals(listOf(true, true, false), changes.latest(10).map { it.retrying })
    }

    @Test
    fun `keeps only the entries that each filter matches`() {
        val created = changes.add(customerChange(camille, "Camille Durand", ChangeAction.CREATE))
        syncs.add(SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com", created), null)
        changes.add(customerChange(paul, "Paul Lefèvre", ChangeAction.UPDATE, setOf(ChangedField.PHONE)))
        // Sent when the account was connected, and failed.
        syncs.add(SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "secretariat@example.com"), failure)
        val appointment = UUID.randomUUID()
        val time = AppointmentTime(Instant.parse("2026-12-11T13:00:00Z"), 60)

        fun appointmentChange(
            action: ChangeAction,
            changedFields: Set<ChangedField>,
        ) = Change(
            ChangeSubject.APPOINTMENT,
            appointment,
            camille,
            "Camille Durand",
            action,
            changedFields,
            time,
            time,
            "a@b.fr",
        )
        changes.add(appointmentChange(ChangeAction.UPDATE, setOf(ChangedField.STARTS_AT)))
        changes.add(appointmentChange(ChangeAction.UPDATE, setOf(ChangedField.NOTES)))
        changes.add(appointmentChange(ChangeAction.DELETE, emptySet()))
        jdbcClient
            .sql(
                "UPDATE change_log SET done_at = '2026-12-01T10:00:00Z' WHERE record_id = :id",
            ).param("id", camille)
            .update()

        fun found(filter: HistoryFilter) =
            changes.latest(10, filter).map { "${it.change.customerName} ${it.change.action}" }

        assertEquals(
            listOf("Camille Durand DELETE", "Camille Durand UPDATE", "Camille Durand UPDATE", "Camille Durand CREATE"),
            found(HistoryFilter(customer = "durand")),
        )
        assertEquals(listOf("Paul Lefèvre CREATE"), found(HistoryFilter(by = "SECRETARIAT")))
        assertEquals(listOf("Paul Lefèvre CREATE"), found(HistoryFilter(sync = SyncFilter.FAILED)))
        assertEquals(listOf("Camille Durand CREATE"), found(HistoryFilter(sync = SyncFilter.SUCCEEDED)))
        assertEquals(4, found(HistoryFilter(sync = SyncFilter.NONE)).size)
        assertEquals(3, found(HistoryFilter(subject = ChangeSubject.APPOINTMENT)).size)
        assertEquals(
            listOf(ChangedField.STARTS_AT),
            changes.latest(10, HistoryFilter(action = ActionFilter.MOVE)).map { it.change.changedFields.single() },
        )
        assertEquals(
            listOf("Camille Durand UPDATE", "Paul Lefèvre UPDATE"),
            found(HistoryFilter(action = ActionFilter.UPDATE)),
        )
        assertEquals(
            listOf("Camille Durand CREATE"),
            found(
                HistoryFilter(
                    from = Instant.parse("2026-12-01T00:00:00Z"),
                    until = Instant.parse("2026-12-02T00:00:00Z"),
                ),
            ),
        )
        assertEquals(emptyList<String>(), found(HistoryFilter(customer = "%")))
    }

    @Test
    fun `suggests the names and the addresses of the history, once each`() {
        changes.add(customerChange(camille, "Camille Durand", ChangeAction.CREATE))
        changes.add(customerChange(camille, "Camille Durand", ChangeAction.UPDATE))
        syncs.add(SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "secretariat@example.com"), null)

        assertEquals(
            HistorySuggestions(
                customers = listOf("Camille Durand", "Paul Lefèvre"),
                customersDeleted = false,
                admins = listOf("admin@example.com", "secretariat@example.com"),
            ),
            changes.suggestions(),
        )
    }

    @Test
    fun `finds the changes of the deleted customers, without those whose customer is not known`() {
        changes.add(customerChange(camille, "Camille Durand", ChangeAction.CREATE))
        syncs.add(SentChange(camille, "Camille Durand", SyncAction.UPDATE, "admin@example.com"), null)
        changes.add(customerChange(paul, "Paul Lefèvre", ChangeAction.CREATE))
        // Written before the customer of each change was kept.
        changes.add(customerChange(camille, FORGOTTEN_NAME, ChangeAction.DELETE).copy(customerId = null))
        val deleted = HistoryFilter(customerDeleted = true)
        assertEquals(emptyList<HistoryEntry>(), changes.latest(10, deleted))

        changes.forgetNameOf(camille)

        assertEquals(
            listOf(camille to ChangeAction.UPDATE, camille to ChangeAction.CREATE),
            changes.latest(10, deleted).map { it.change.customerId to it.change.action },
        )
        assertEquals(listOf("Paul Lefèvre"), changes.suggestions().customers)
        assertTrue(changes.suggestions().customersDeleted)
    }

    @Test
    fun `forgets every day what is older than 6 months, without a new change`() {
        fun visitOf(
            name: String,
            age: String,
        ) {
            val id = customer()
            val change = changes.add(customerChange(id, name, ChangeAction.UPDATE))
            syncs.add(SentChange(id, name, SyncAction.UPDATE, "admin@example.com", change), null)
            calendar.succeeded(QueuedAppointment(1, id, change, "admin@example.com"))
            mapOf("change_log" to "record_id", "contact_sync" to "customer_id", "calendar_sync" to "appointment_id")
                .forEach { (table, column) ->
                    jdbcClient
                        .sql("UPDATE $table SET done_at = now() - CAST(:age AS INTERVAL) WHERE $column = :id")
                        .param("age", age)
                        .param("id", id)
                        .update()
                }
        }
        visitOf("Paul Lefèvre", "6 months 1 day")
        visitOf("Camille Durand", "6 months -1 day")

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertEquals(listOf("Camille Durand"), changes.latest(10).map { it.change.customerName })
        listOf("change_log", "contact_sync", "calendar_sync").forEach { table ->
            assertEquals(1, jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single(), table)
        }
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
