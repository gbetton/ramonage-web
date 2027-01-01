package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.ninjasquad.springmockk.MockkBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
import java.time.temporal.ChronoUnit
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcContactSyncQueueStoreTest(
    @Autowired private val store: JdbcContactSyncQueueStore,
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val accounts: JdbcGoogleAccountStore,
) {
    // Nothing runs the queue meanwhile, as the back end would at start. Only there to replace the bean: the test
    // never calls it.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @BeforeEach
    fun emptyTheQueue() {
        jdbcClient.sql("DELETE FROM contact_sync_queue").update()
        jdbcClient.sql("DELETE FROM google_contacts_account").update()
    }

    private fun takeAll(): List<QueuedSync> = generateSequence { store.next()?.also { store.remove(it.id) } }.toList()

    @Test
    fun `gives back what waits, in the order it came, the changes as they were`() {
        val now = Instant.now().truncatedTo(ChronoUnit.MICROS)
        val change =
            CustomerChanged(
                StoredCustomer(UUID.randomUUID(), camilleFields, now, now),
                CustomerChanged.Change.UPDATED,
                "admin@example.com",
                changeId = 42,
            )

        store.addDeleteOrphans()
        store.addChange(change)
        store.addCatchUp("admin@example.com")

        val taken = takeAll()
        assertEquals(3, taken.size)
        assertEquals(QueuedSync.DeleteOrphans::class, taken[0]::class)
        assertEquals(change, (taken[1] as QueuedSync.Change).change)
        assertEquals("admin@example.com", (taken[2] as QueuedSync.CatchUp).by)
        assertNull(store.next())
    }

    @Test
    fun `tells of a change it cannot read any more, and still gives the next ones`() {
        jdbcClient
            .sql("INSERT INTO contact_sync_queue (kind, change) VALUES ('change', CAST(:change AS JSONB))")
            .param("change", """{"customer": {"id": "not-a-uuid"}}""")
            .update()
        store.addCatchUp("admin@example.com")

        val taken = takeAll()
        assertEquals(QueuedSync.Unreadable::class, taken[0]::class)
        assertEquals(QueuedSync.CatchUp::class, taken[1]::class)
    }

    @Test
    fun `keeps one deletion of the contacts of deleted customers at a time`() {
        store.addDeleteOrphans()
        store.addDeleteOrphans()

        assertEquals(1, takeAll().size)
        store.addDeleteOrphans()
        assertEquals(1, takeAll().size)
    }

    @Test
    fun `keeps one sending of the customers without a contact at a time`() {
        store.addCatchUp("admin@example.com")
        store.addCatchUp("other@example.com")

        val taken = takeAll()
        assertEquals(1, taken.size)
        assertEquals("admin@example.com", (taken[0] as QueuedSync.CatchUp).by)
        store.addCatchUp("other@example.com")
        assertEquals(1, takeAll().size)
    }

    @Test
    fun `puts the deletion of a customer in place of their changes, one on its way included`() {
        val now = Instant.now()
        val (camille, paul) =
            List(2) {
                CustomerChanged(
                    StoredCustomer(UUID.randomUUID(), camilleFields, now, now),
                    CustomerChanged.Change.UPDATED,
                    "admin@example.com",
                )
            }
        listOf(camille, paul, camille).forEach(store::addChange)
        val onItsWay = checkNotNull(store.next())

        store.addDeletion(camille.customer.id, "customer", changeId = 42)
        store.addDeletion(paul.customer.id, "admin@example.com", changeId = null)

        assertEquals(0, store.failed(onItsWay.id))
        assertEquals(
            listOf(Triple(camille.customer.id, "customer", 42L), Triple(paul.customer.id, "admin@example.com", null)),
            takeAll().map { it as QueuedSync.Deletion }.map { Triple(it.customerId, it.by, it.changeId) },
        )
    }

    @Test
    fun `counts the failed attempts of each`() {
        store.addDeleteOrphans()
        store.addCatchUp("admin@example.com")
        val (first, second) = takeAllIds()

        assertEquals(listOf(1, 2, 1), listOf(store.failed(first), store.failed(first), store.failed(second)))
    }

    @Test
    fun `queues once the sending of the customers without a contact on behalf of whoever connected the account`() {
        val migration = checkNotNull(javaClass.getResource("/db/migration/V24__catch_up_contacts_once.sql")).readText()
        jdbcClient.sql(migration).update()
        assertNull(store.next())

        accounts.save("ramonage@example.com", "refresh-token", "admin@example.com")
        repeat(2) { jdbcClient.sql(migration).update() }

        assertEquals(listOf(QueuedSync.CatchUp(checkNotNull(store.next()).id, "admin@example.com")), takeAll())
    }

    private fun takeAllIds(): List<Long> =
        jdbcClient.sql("SELECT id FROM contact_sync_queue ORDER BY id").query { rs, _ -> rs.getLong("id") }.list()

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
