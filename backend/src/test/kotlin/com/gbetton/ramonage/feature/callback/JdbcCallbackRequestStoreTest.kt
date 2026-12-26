package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.time.Instant
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCallbackRequestStoreTest(
    @Autowired private val store: JdbcCallbackRequestStore,
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val callbackCustomers: CallbackCustomers,
    @Autowired private val customers: CustomerBook,
) {
    @BeforeEach
    fun forgetRequests() {
        jdbcClient.sql("DELETE FROM callback_request").update()
    }

    @Test
    fun `keeps every request, even repeated, with the time it was sent`() {
        val before = Instant.now().minusSeconds(60)
        store.insert(REQUEST)
        store.insert(REQUEST)

        val stored = store.findAll()
        assertEquals(listOf(REQUEST, REQUEST), stored.map { it.request })
        assertEquals(2, stored.distinctBy { it.id }.size)
        assertTrue(stored.all { it.sentAt > before })
    }

    @Test
    fun `lists the oldest request first`() {
        listOf("Second" to 1, "First" to 2, "Third" to 0).forEach { (name, daysAgo) ->
            store.insert(REQUEST.copy(lastName = name))
            jdbcClient
                .sql(
                    """
                    UPDATE callback_request SET sent_at = now() - make_interval(days => :days)
                    WHERE last_name = :name
                    """.trimIndent(),
                ).param("days", daysAgo)
                .param("name", name)
                .update()
        }

        assertEquals(listOf("First", "Second", "Third"), store.findAll().map { it.request.lastName })
    }

    @Test
    fun `lists the handled requests after the others, the latest handled first`() {
        val ids = insertInOrder("First", "Second", "Third", "Fourth")

        assertTrue(store.setHandled(ids.getValue("First"), true))
        assertTrue(store.setHandled(ids.getValue("Third"), true))

        assertEquals(listOf("Second", "Fourth", "Third", "First"), store.findAll().map { it.request.lastName })
        assertEquals(listOf(false, false, true, true), store.findAll().map { it.handledAt != null })
    }

    @Test
    fun `keeps the time a request was first handled, until it is put back`() {
        val id = insertInOrder("First").getValue("First")

        store.setHandled(id, true)
        val handledAt = store.findAll().single().handledAt
        store.setHandled(id, true)
        assertEquals(handledAt, store.findAll().single().handledAt)

        assertTrue(store.setHandled(id, false))
        assertNull(store.findAll().single().handledAt)
    }

    @Test
    fun `tells that there is no such request`() {
        assertFalse(store.setHandled(UUID.randomUUID(), true))
    }

    @Test
    fun `links a request to the customer created from it, and deletes it with them`() {
        val ids = insertInOrder("First", "Second")
        val id = ids.getValue("First")

        val customer = callbackCustomers.create(id, CUSTOMER, "admin@example.com")

        val linked = store.find(id)
        assertEquals(customer.id, linked?.customerId)
        assertNotNull(linked?.handledAt)

        customers.delete(customer.id, "admin@example.com")
        assertEquals(listOf("Second"), store.findAll().map { it.request.lastName })
    }

    @Test
    fun `keeps the time a request was handled when its customer is created later`() {
        val id = insertInOrder("First").getValue("First")
        store.setHandled(id, true)
        val handledAt = store.find(id)?.handledAt

        val customer = callbackCustomers.create(id, CUSTOMER, "admin@example.com")

        assertEquals(handledAt, store.find(id)?.handledAt)
        customers.delete(customer.id, "admin@example.com")
    }

    @Test
    fun `adds no second customer from the same request`() {
        val id = insertInOrder("First").getValue("First")
        val customer = callbackCustomers.create(id, CUSTOMER, "admin@example.com")
        val before = customers.list()

        assertThrows<CallbackCustomerExistsException> {
            callbackCustomers.create(id, CUSTOMER, "other@example.com")
        }

        assertEquals(before, customers.list())
        assertEquals(customer.id, store.find(id)?.customerId)
        customers.delete(customer.id, "admin@example.com")
    }

    /** One request for each last name, and their identifiers. */
    private fun insertInOrder(vararg names: String): Map<String, UUID> {
        names.forEach { store.insert(REQUEST.copy(lastName = it)) }
        return store.findAll().associate { it.request.lastName to it.id }
    }

    @Test
    fun `refuses a request without a service`() {
        assertThrows<DataIntegrityViolationException> { store.insert(REQUEST.copy(services = emptySet())) }
    }

    @Test
    fun `keeps a request without an insert type, but refuses one with roof cleaning alone`() {
        val roof = REQUEST.copy(services = setOf(ServiceKind.ROOF_CLEANING))
        store.insert(roof.copy(inserts = emptySet()))
        assertEquals(
            emptySet<Insert>(),
            store
                .findAll()
                .single()
                .request.inserts,
        )

        assertThrows<DataIntegrityViolationException> { store.insert(roof) }
    }

    companion object {
        val CUSTOMER =
            CustomerInput(
                firstName = "Camille",
                lastName = "Durand",
                phone = "06 39 98 45 67",
                email = null,
                address = "Annecy",
                notes = null,
                inserts = setOf(Insert.WOOD),
                fluePipe = false,
                heatingSystems = emptySet(),
            )

        val REQUEST =
            CallbackRequest(
                services = setOf(ServiceKind.CHIMNEY_SWEEPING, ServiceKind.ROOF_CLEANING),
                inserts = setOf(Insert.WOOD, Insert.OIL),
                lastName = "Durand",
                firstName = "Camille",
                phone = "06 39 98 45 67",
                town = "Annecy",
            )

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
