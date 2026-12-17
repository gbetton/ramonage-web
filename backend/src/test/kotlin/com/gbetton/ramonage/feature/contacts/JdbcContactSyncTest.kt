package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcContactSyncTest(
    @Autowired private val links: JdbcGoogleContactLinks,
    @Autowired private val history: JdbcContactSyncHistory,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val camille = UUID.randomUUID()
    private val paul = UUID.randomUUID()

    @BeforeEach
    fun emptyTheTables() {
        jdbcClient.sql("DELETE FROM google_contact_link").update()
        jdbcClient.sql("DELETE FROM contact_sync").update()
    }

    @Test
    fun `keeps the contact of each customer`() {
        links.save(camille, "people/c1")
        links.save(camille, "people/c2")
        links.save(paul, "people/c3")

        assertEquals("people/c2", links.find(camille))
        links.delete(camille)
        assertNull(links.find(camille))
        assertEquals("people/c3", links.find(paul))
        assertEquals(paul, links.customerOf("people/c3"))
        assertEquals(mapOf(paul to "people/c3"), links.all())
        assertNull(links.customerOf("people/c2"))
    }

    @Test
    fun `links a contact to one customer at most`() {
        links.save(camille, "people/c1")

        assertThrows<DataIntegrityViolationException> { links.save(paul, "people/c1") }
    }

    @Test
    fun `forgets the operations older than 90 days`() {
        history.add(SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "admin@example.com"), null)
        history.add(SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com"), null)
        jdbcClient
            .sql("UPDATE contact_sync SET done_at = now() - interval '91 days' WHERE customer_id = :id")
            .param("id", paul)
            .update()
        jdbcClient
            .sql("UPDATE contact_sync SET done_at = now() - interval '89 days' WHERE customer_id = :id")
            .param("id", camille)
            .update()

        history.add(SentChange(camille, "Camille Durand", SyncAction.UPDATE, "admin@example.com"), null)

        assertNull(history.last(paul))
        assertEquals(
            2,
            jdbcClient.sql("SELECT count(*) FROM contact_sync").query(Int::class.java).single(),
        )
    }

    @Test
    fun `gives the latest operation of a customer, with the change it sent`() {
        history.add(SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com", 7), null)
        history.add(
            SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "admin@example.com"),
            SyncFailureReason.GOOGLE_UNAVAILABLE,
        )
        history.add(SentChange(camille, "Camille Durand", SyncAction.DELETE, "secretariat@example.com", 8), null)

        val last = checkNotNull(history.last(camille))

        assertEquals(SyncAction.DELETE, last.action)
        assertEquals("secretariat@example.com", last.doneBy)
        assertEquals(8L, last.changeId)
        assertEquals(SyncFailureReason.GOOGLE_UNAVAILABLE, history.last(paul)?.failure)
        assertNull(history.last(paul)?.changeId)
        assertNull(history.last(UUID.randomUUID()))
    }

    @Test
    fun `keeps one operation for a change sent again after it failed`() {
        val change = SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com", 7)
        history.add(change, SyncFailureReason.GOOGLE_REFUSED)
        history.add(change, SyncFailureReason.GOOGLE_UNAVAILABLE)
        history.add(SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com"), null)
        history.add(change.copy(action = SyncAction.UPDATE, changeId = 8), SyncFailureReason.GOOGLE_UNAVAILABLE)
        history.add(change.copy(action = SyncAction.UPDATE, changeId = 8), null)
        history.add(change.copy(action = SyncAction.UPDATE, changeId = 8), SyncFailureReason.GOOGLE_UNAVAILABLE)

        val kept =
            jdbcClient
                .sql("SELECT failure, change_id FROM contact_sync WHERE customer_id = :id ORDER BY id")
                .param("id", camille)
                .query { rs, _ -> rs.getString("failure") to rs.getObject("change_id") }
                .list()

        // A success, or another change, is kept apart; a failure sent again replaces the last one.
        assertEquals(
            listOf("google-unavailable" to 7L, null to null, null to 8L, "google-unavailable" to 8L),
            kept,
        )
    }

    @Test
    fun `tells when a change last reached Google Contacts, whatever failed after`() {
        assertNull(history.lastSuccess())
        history.add(
            SentChange(camille, "Camille Durand", SyncAction.CREATE, "admin@example.com"),
            SyncFailureReason.NOT_CONNECTED,
        )
        assertNull(history.lastSuccess())

        history.add(SentChange(camille, "Camille Durand", SyncAction.UPDATE, "admin@example.com"), null)
        val success = history.last(camille)?.doneAt
        history.add(
            SentChange(paul, "Paul Lefèvre", SyncAction.CREATE, "admin@example.com"),
            SyncFailureReason.GOOGLE_UNAVAILABLE,
        )

        assertEquals(success, history.lastSuccess())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
