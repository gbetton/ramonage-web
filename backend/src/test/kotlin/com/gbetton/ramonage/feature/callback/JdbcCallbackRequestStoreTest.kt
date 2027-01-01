package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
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
    @Autowired private val runs: BackgroundRuns,
) {
    @Autowired
    private lateinit var customerRequests: CustomerCallbackRequests

    // Nothing runs in the background meanwhile: the test does the daily work itself.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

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
    fun `keeps a request with its own times and customer`() {
        val customer = customers.create(CUSTOMER, Author.Admin("admin@example.com"))
        val sentAt = Instant.parse("2026-12-01T09:00:00Z")
        val toHandle = StoredCallbackRequest(UUID.randomUUID(), REQUEST, sentAt)
        val handled = StoredCallbackRequest(UUID.randomUUID(), REQUEST, sentAt, sentAt.plusSeconds(60), customer.id)

        store.insert(toHandle)
        store.insert(handled)

        val camille = PhoneCustomer(customer.id, "Camille", "Durand")
        assertEquals(listOf(toHandle, handled).map { it.copy(phoneCustomer = camille) }, store.findAll())
        assertEquals(1, store.countToHandle())
        // The other one only has the phone number of the customer: nothing tells that it is theirs.
        assertEquals(listOf(handled.copy(phoneCustomer = camille)), customerRequests.of(customer.id))
        customers.delete(customer.id, Author.Admin("admin@example.com"))
    }

    @Test
    fun `gives the customer who has the number of a request, in either form, and none for the others`() {
        val international = CUSTOMER.copy(firstName = null, phone = "+33 6 39 98 45 67")
        val customer = customers.create(international, Author.Admin("admin@example.com"))
        store.insert(REQUEST)
        store.insert(REQUEST.copy(phone = "+33 6 39 98 45 67"))
        store.insert(REQUEST.copy(phone = "06 39 98 45 68"))

        val known = PhoneCustomer(customer.id, null, "Durand")
        assertEquals(listOf(known, known, null), store.findAll().map { it.phoneCustomer })
        // The search is still about what the visitor gave.
        assertEquals(
            listOf(known, known, null),
            store.findPage("camille", offset = 0, limit = 10).requests.map { it.phoneCustomer },
        )

        customers.delete(customer.id, Author.Admin("admin@example.com"))
        assertEquals(listOf(null, null, null), store.findAll().map { it.phoneCustomer })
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
    fun `cuts the list into pages, from the requests to handle to the handled ones`() {
        val ids = insertInOrder("First", "Second", "Third", "Fourth", "Fifth")
        listOf("First", "Fourth").forEach { store.setHandled(ids.getValue(it), true) }

        val pages = listOf(0L, 2L, 4L, 6L).map { store.findPage(null, it, 2) }

        assertEquals(
            listOf(listOf("Second", "Third"), listOf("Fifth", "Fourth"), listOf("First"), emptyList()),
            pages.map { page -> page.requests.map { it.request.lastName } },
        )
        assertTrue(pages.all { it.total == 5 && it.toHandle == 3 })
    }

    @Test
    fun `finds the requests by name, phone or town, whatever the case, the accents and the spaces`() {
        val elise = REQUEST.copy(lastName = "Lefèvre", firstName = "Élise", phone = "06 39 98 11 22", town = "Thônes")
        store.insert(elise)
        store.insert(REQUEST)

        listOf("lefevre", "elise LEFEVRE", "Lefèvre Élise", "0639981122", "thones").forEach { search ->
            val found = store.findPage(search, 0, 10)
            assertEquals(listOf(elise), found.requests.map { it.request }, search)
            assertEquals(1, found.total, search)
            assertEquals(1, found.toHandle, search)
        }
        assertEquals(0, store.findPage("100%", 0, 10).total)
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

        customers.delete(customer.id, Author.Admin("admin@example.com"))
        assertEquals(listOf("Second"), store.findAll().map { it.request.lastName })
    }

    @Test
    fun `keeps the time a request was handled when its customer is created later`() {
        val id = insertInOrder("First").getValue("First")
        store.setHandled(id, true)
        val handledAt = store.find(id)?.handledAt

        val customer = callbackCustomers.create(id, CUSTOMER, "admin@example.com")

        assertEquals(handledAt, store.find(id)?.handledAt)
        customers.delete(customer.id, Author.Admin("admin@example.com"))
    }

    @Test
    fun `deletes every day the requests sent more than 6 months ago, handled or not, but not their customer`() {
        val ids = insertInOrder("Old", "Old handled", "Old with a customer", "Recent", "Recent handled")
        listOf("Old handled", "Recent handled").forEach { store.setHandled(ids.getValue(it), true) }
        val customer = callbackCustomers.create(ids.getValue("Old with a customer"), CUSTOMER, "admin@example.com")
        jdbcClient
            .sql(
                """
                UPDATE callback_request SET sent_at = now() - interval '6 months' +
                    CASE WHEN last_name LIKE 'Old%' THEN interval '-1 day' ELSE interval '1 day' END
                """.trimIndent(),
            ).update()

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertEquals(listOf("Recent", "Recent handled"), store.findAll().map { it.request.lastName })
        assertTrue(customers.list().any { it.id == customer.id })
        customers.delete(customer.id, Author.Admin("admin@example.com"))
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
        customers.delete(customer.id, Author.Admin("admin@example.com"))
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
