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
import java.time.Duration
import java.time.Instant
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
        history.add(paul, "Paul Lefèvre", SyncAction.CREATE, null, "admin@example.com")
        history.add(camille, "Camille Durand", SyncAction.CREATE, null, "admin@example.com")
        jdbcClient
            .sql("UPDATE contact_sync SET done_at = now() - interval '91 days' WHERE customer_id = :id")
            .param("id", paul)
            .update()
        jdbcClient
            .sql("UPDATE contact_sync SET done_at = now() - interval '89 days' WHERE customer_id = :id")
            .param("id", camille)
            .update()

        history.add(camille, "Camille Durand", SyncAction.UPDATE, null, "admin@example.com")

        assertEquals(listOf("Camille Durand", "Camille Durand"), history.latest(10).map { it.customerName })
    }

    @Test
    fun `gives the latest operations first`() {
        history.add(camille, "Camille Durand", SyncAction.CREATE, null, "admin@example.com")
        history.add(paul, "Paul Lefèvre", SyncAction.CREATE, SyncFailureReason.GOOGLE_UNAVAILABLE, "admin@example.com")
        history.add(camille, "Camille Durand", SyncAction.DELETE, null, "secretariat@example.com")

        val latest = history.latest(2)

        assertEquals(listOf(SyncAction.DELETE, SyncAction.CREATE), latest.map { it.action })
        assertEquals("secretariat@example.com", latest[0].doneBy)
        assertEquals(SyncFailureReason.GOOGLE_UNAVAILABLE, latest[1].failure)
        assertEquals("Paul Lefèvre", latest[1].customerName)
        assertEquals(SyncAction.DELETE, history.last(camille)?.action)
        assertNull(history.last(UUID.randomUUID()))
    }

    @Test
    fun `gives the customers whose latest change failed`() {
        val elise = UUID.randomUUID()
        history.add(camille, "Camille Durand", SyncAction.CREATE, SyncFailureReason.NOT_CONNECTED, "admin@example.com")
        history.add(paul, "Paul Lefèvre", SyncAction.CREATE, SyncFailureReason.GOOGLE_REFUSED, "admin@example.com")
        history.add(elise, "Élise Martin", SyncAction.CREATE, SyncFailureReason.GOOGLE_UNAVAILABLE, "admin@example.com")
        // Sent again since, this time to Google Contacts.
        history.add(camille, "Camille Durand", SyncAction.UPDATE, null, "admin@example.com")
        jdbcClient
            .sql("UPDATE contact_sync SET done_at = now() - interval '8 days' WHERE customer_id = :id")
            .param("id", paul)
            .update()

        assertEquals(listOf("Élise Martin"), history.failingCustomers(Instant.now().minus(Duration.ofDays(7))))
    }

    @Test
    fun `tells when a change last reached Google Contacts, whatever failed after`() {
        assertNull(history.lastSuccess())
        history.add(camille, "Camille Durand", SyncAction.CREATE, SyncFailureReason.NOT_CONNECTED, "admin@example.com")
        assertNull(history.lastSuccess())

        history.add(camille, "Camille Durand", SyncAction.UPDATE, null, "admin@example.com")
        val success = history.latest(1).single().doneAt
        history.add(paul, "Paul Lefèvre", SyncAction.CREATE, SyncFailureReason.GOOGLE_UNAVAILABLE, "admin@example.com")

        assertEquals(success, history.lastSuccess())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
