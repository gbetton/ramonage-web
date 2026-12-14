package com.gbetton.ramonage.feature.history

import com.gbetton.ramonage.feature.contacts.JdbcContactSyncHistory
import com.gbetton.ramonage.feature.contacts.SentChange
import com.gbetton.ramonage.feature.contacts.SyncAction
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import org.junit.jupiter.api.Assertions.assertEquals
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
) {
    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()

    private fun customerChange(
        id: UUID,
        name: String,
        action: ChangeAction,
        changedFields: Set<ChangedField> = emptySet(),
    ) = Change(ChangeSubject.CUSTOMER, id, name, action, changedFields, by = "admin@example.com")

    private val failure = SyncFailureReason.GOOGLE_UNAVAILABLE

    @BeforeEach
    fun emptyTheTables() {
        jdbcClient.sql("DELETE FROM change_log").update()
        jdbcClient.sql("DELETE FROM contact_sync").update()
    }

    @Test
    fun `keeps a change as it was made`() {
        val move =
            Change(
                subject = ChangeSubject.APPOINTMENT,
                recordId = UUID.randomUUID(),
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
                admins = listOf("admin@example.com", "secretariat@example.com"),
            ),
            changes.suggestions(),
        )
    }

    @Test
    fun `forgets the changes older than 90 days`() {
        changes.add(customerChange(paul, "Paul Lefèvre", ChangeAction.CREATE))
        changes.add(customerChange(camille, "Camille Durand", ChangeAction.CREATE))
        jdbcClient
            .sql("UPDATE change_log SET done_at = now() - interval '91 days' WHERE record_id = :id")
            .param("id", paul)
            .update()
        jdbcClient
            .sql("UPDATE change_log SET done_at = now() - interval '89 days' WHERE record_id = :id")
            .param("id", camille)
            .update()

        changes.add(customerChange(camille, "Camille Durand", ChangeAction.UPDATE))

        assertEquals(listOf("Camille Durand", "Camille Durand"), changes.latest(10).map { it.change.customerName })
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
