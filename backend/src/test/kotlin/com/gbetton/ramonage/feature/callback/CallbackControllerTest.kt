package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.SwitchedPublicSite
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerEmailUsedException
import com.gbetton.ramonage.feature.customer.CustomerPhoneUsedException
import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.services.ServiceKind
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.hamcrest.Matchers.contains
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID

@WebMvcTest(CallbackController::class)
@WithAppSecurity
@Import(
    CallbackControllerTest.InMemoryCallbackRequestStoreConfig::class,
    CallbackCustomers::class,
    CallbackRequests::class,
)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class CallbackControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: InMemoryCallbackRequestStore,
    @Autowired private val publicSite: SwitchedPublicSite,
    @Autowired private val customers: CustomerBook,
) {
    class InMemoryCallbackRequestStore : CallbackRequestStore {
        val stored = mutableListOf<StoredCallbackRequest>()
        val requests get() = stored.map { it.request }

        override fun insert(request: CallbackRequest) {
            insert(StoredCallbackRequest(UUID.randomUUID(), request, Instant.now()))
        }

        override fun insert(stored: StoredCallbackRequest) {
            this.stored += stored
        }

        override fun findAll() = stored.sortedBy { it.sentAt }

        override fun findPage(
            search: String?,
            offset: Long,
            limit: Int,
        ): StoredCallbackPage {
            val (handled, toHandle) =
                findAll()
                    .filter { search == null || it.request.lastName == search }
                    .partition { it.handledAt != null }
            val found = toHandle + handled
            return StoredCallbackPage(found.drop(offset.toInt()).take(limit), found.size, toHandle.size)
        }

        override fun setHandled(
            id: UUID,
            handled: Boolean,
        ): Boolean {
            val index = stored.indexOfFirst { it.id == id }
            if (index >= 0) {
                stored[index] = stored[index].copy(handledAt = if (handled) Instant.now() else null)
            }
            return index >= 0
        }

        override fun countToHandle() = stored.count { it.handledAt == null }

        override fun find(id: UUID) = stored.find { it.id == id }

        override fun setCustomer(
            id: UUID,
            customerId: UUID,
        ): Boolean {
            val index = stored.indexOfFirst { it.id == id && it.customerId == null }
            if (index >= 0) {
                stored[index] = stored[index].copy(handledAt = Instant.now(), customerId = customerId)
            }
            return index >= 0
        }

        override fun deleteOld() = error("Only the database deletes the old requests")
    }

    @TestConfiguration
    class InMemoryCallbackRequestStoreConfig {
        @Bean
        fun callbackRequestStore() = InMemoryCallbackRequestStore()

        @Bean
        fun customerBook() = mockk<CustomerBook>()
    }

    @BeforeEach
    fun forgetRequests() {
        store.stored.clear()
        clearMocks(customers)
    }

    /**
     * Sent as a visitor does: without a session, so without a CSRF token. Each request comes from its own address
     * unless a test gives one, as the requests of an address are limited, and their count outlasts a test.
     */
    private fun send(
        body: String,
        address: String = "203.0.113.${nextAddress++}",
    ) = mockMvc
        .post("/api/callback") {
            header("X-Forwarded-For", address)
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    /** A valid request, but for the [changes]: a field changed to null is not sent. */
    private fun body(vararg changes: Pair<String, Any?>): String =
        JsonMapper.shared().writeValueAsString((VALID + changes).filterValues { it != null })

    // Before the tests that use csrf(): it replaces the token repository of the context they share, for good, with one
    // that opens a session.
    @Order(1)
    @Test
    fun `stores the request of a visitor, without opening a session`() {
        send(body("lastName" to " Durand ", "firstName" to " Camille ", "town" to " Annecy ")).andExpect {
            status { isNoContent() }
            match { assertNull(it.request.getSession(false)) }
        }

        assertEquals(
            listOf(
                CallbackRequest(
                    services = setOf(ServiceKind.CHIMNEY_SWEEPING),
                    inserts = emptySet(),
                    lastName = "Durand",
                    firstName = "Camille",
                    phone = "06 39 98 45 67",
                    town = "Annecy",
                ),
            ),
            store.requests,
        )
    }

    @Test
    fun `stores the other service, or both`() {
        send(body("services" to listOf("roof-cleaning"))).andExpect { status { isNoContent() } }
        send(body("services" to listOf("roof-cleaning", "chimney-sweeping"))).andExpect { status { isNoContent() } }

        assertEquals(
            listOf(setOf(ServiceKind.ROOF_CLEANING), ServiceKind.entries.toSet()),
            store.requests.map { it.services },
        )
    }

    @Test
    fun `stores the insert types given for chimney sweeping`() {
        val both = listOf("chimney-sweeping", "roof-cleaning")
        send(body("inserts" to listOf("oil", "wood"))).andExpect { status { isNoContent() } }
        send(body("inserts" to listOf("gas"), "services" to both)).andExpect { status { isNoContent() } }
        send(body("inserts" to emptyList<String>(), "services" to listOf("roof-cleaning"))).andExpect {
            status { isNoContent() }
        }

        assertEquals(
            listOf(setOf(Insert.WOOD, Insert.OIL), setOf(Insert.GAS), emptySet()),
            store.requests.map { it.inserts },
        )
    }

    @Test
    fun `accepts a phone in its international form`() {
        send(body("phone" to "+33 6 39 98 45 67")).andExpect { status { isNoContent() } }

        assertEquals(listOf("+33 6 39 98 45 67"), store.requests.map { it.phone })
    }

    @Test
    fun `refuses a request with a field missing, blank, too long or not valid`() {
        val refused =
            listOf(
                body("services" to null),
                body("lastName" to null),
                body("firstName" to null),
                body("phone" to null),
                body("town" to null),
                body("services" to emptyList<String>()),
                body("services" to listOf("window-cleaning")),
                body("inserts" to listOf("coal")),
                body("inserts" to listOf("wood"), "services" to listOf("roof-cleaning")),
                body("lastName" to " "),
                body("firstName" to " "),
                body("phone" to ""),
                body("town" to " "),
                body("lastName" to "a".repeat(101)),
                body("firstName" to "a".repeat(101)),
                body("town" to "a".repeat(101)),
                body("phone" to "0639984567"),
                body("phone" to "06 39 98"),
                body("phone" to "+1 212 555 0100"),
            )

        for (request in refused) {
            send(request).andExpect { status { isBadRequest() } }
        }

        assertEquals(emptyList<CallbackRequest>(), store.requests)
    }

    @Test
    fun `refuses a request with the hidden field filled in, as only a robot does`() {
        send(body("subject" to "Buy now")).andExpect { status { isBadRequest() } }
        assertEquals(emptyList<CallbackRequest>(), store.requests)

        send(body("subject" to "")).andExpect { status { isNoContent() } }
    }

    @Test
    fun `stores nothing while the public site is closed`() {
        publicSite.whileClosed { send(body()).andExpect { status { isUnauthorized() } } }

        assertEquals(emptyList<CallbackRequest>(), store.requests)
    }

    @Test
    fun `refuses the requests of a client beyond the limit, and stores nothing`() {
        val client = "198.51.100.1"
        repeat(ClientLimitFilter.MAX_CALLBACK_REQUESTS) { send(body(), client).andExpect { status { isNoContent() } } }

        send(body(), client).andExpect { status { isTooManyRequests() } }

        assertEquals(ClientLimitFilter.MAX_CALLBACK_REQUESTS, store.requests.size)
        send(body(), "198.51.100.2").andExpect { status { isNoContent() } }
    }

    @Test
    fun `lists the requests for an administrator, the oldest first, even while the public site is closed`() {
        val both =
            CallbackRequest(
                setOf(ServiceKind.ROOF_CLEANING, ServiceKind.CHIMNEY_SWEEPING),
                setOf(Insert.OIL, Insert.WOOD),
                "Durand",
                "Camille",
                PHONE,
                "Annecy",
            )
        val roof =
            CallbackRequest(
                setOf(ServiceKind.ROOF_CLEANING),
                emptySet(),
                "Faure",
                "Inès",
                "+33 6 39 98 45 67",
                "Thônes",
            )
        val id = UUID.randomUUID()
        store.stored +=
            StoredCallbackRequest(UUID.randomUUID(), roof, Instant.parse("2026-12-22T19:17:00Z"), HANDLED_AT)
        store.stored += StoredCallbackRequest(id, both, Instant.parse("2026-12-21T17:42:00Z"))

        publicSite.whileClosed {
            mockMvc
                .get("/api/callback-requests") {
                    with(oidcLogin().idToken { it.claim("email", "admin@example.com") })
                }.andExpect {
                    status { isOk() }
                    jsonPath("$.length()") { value(2) }
                    jsonPath("$[0].id") { value(id.toString()) }
                    jsonPath("$[0].services.length()") { value(2) }
                    jsonPath("$[0].services[0]") { value("chimney-sweeping") }
                    jsonPath("$[0].services[1]") { value("roof-cleaning") }
                    jsonPath("$[0].inserts.length()") { value(2) }
                    jsonPath("$[0].inserts[0]") { value("wood") }
                    jsonPath("$[0].inserts[1]") { value("oil") }
                    jsonPath("$[0].lastName") { value("Durand") }
                    jsonPath("$[0].firstName") { value("Camille") }
                    jsonPath("$[0].phone") { value(PHONE) }
                    jsonPath("$[0].town") { value("Annecy") }
                    jsonPath("$[0].sentAt") { value("2026-12-21T17:42:00Z") }
                    jsonPath("$[0].handledAt") { doesNotExist() }
                    jsonPath("$[1].lastName") { value("Faure") }
                    jsonPath("$[1].inserts.length()") { value(0) }
                    jsonPath("$[1].handledAt") { value(HANDLED_AT.toString()) }
                }
        }
    }

    @Test
    fun `keeps the lists from visitors and customers`() {
        val customer =
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList())
        listOf("/api/callback-requests", "/api/callback-requests/page").forEach { route ->
            mockMvc.get(route).andExpect { status { isUnauthorized() } }
            mockMvc.get(route) { with(authentication(customer)) }.andExpect { status { isForbidden() } }
        }
    }

    private fun page(vararg params: Pair<String, String>) =
        mockMvc.get("/api/callback-requests/page") {
            with(oidcLogin().idToken { it.claim("email", "admin@example.com") })
            params.forEach { (name, value) -> param(name, value) }
        }

    /** A stored request for each last name, a minute after the one before. */
    private fun storeInOrder(
        lastNames: List<String>,
        handledAt: Instant? = null,
    ) = lastNames.forEachIndexed { index, name ->
        val request =
            CallbackRequest(setOf(ServiceKind.ROOF_CLEANING), emptySet(), name, "Camille", PHONE, "Annecy")
        val sentAt = Instant.parse("2026-12-21T17:42:00Z").plusSeconds(index * 60L)
        store.stored += StoredCallbackRequest(UUID.randomUUID(), request, sentAt, handledAt)
    }

    @Test
    fun `gives ten requests a page, those to handle first, with how many there are`() {
        storeInOrder(List(12) { "Demande%02d".format(it) })
        storeInOrder(listOf("Traitée"), HANDLED_AT)

        page().andExpect {
            status { isOk() }
            jsonPath("$.requests.length()") { value(10) }
            jsonPath("$.requests[0].lastName") { value("Demande00") }
            jsonPath("$.total") { value(13) }
            jsonPath("$.toHandle") { value(12) }
            jsonPath("$.pageSize") { value(10) }
        }
        page("page" to "2").andExpect {
            jsonPath("$.requests[*].lastName") { value(contains("Demande10", "Demande11", "Traitée")) }
        }
    }

    @Test
    fun `gives only the requests that match the search, every one when it is blank`() {
        storeInOrder(listOf("Durand", "Faure"))

        page("search" to "Faure").andExpect {
            jsonPath("$.requests[*].lastName") { value(contains("Faure")) }
            jsonPath("$.total") { value(1) }
        }
        page("search" to "  ").andExpect { jsonPath("$.total") { value(2) } }
    }

    @Test
    fun `refuses a page before the first or a search too long`() {
        page("page" to "0").andExpect { status { isBadRequest() } }
        page("search" to "a".repeat(201)).andExpect { status { isBadRequest() } }
    }

    private fun change(
        id: UUID,
        body: String,
        person: RequestPostProcessor = oidcLogin().idToken { it.claim("email", "admin@example.com") },
    ) = mockMvc.patch("/api/callback-requests/$id") {
        with(person)
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `marks a request as handled, and puts it back`() {
        send(body())
        val id = store.stored.single().id

        change(id, HANDLED).andExpect { status { isNoContent() } }
        assertNotNull(store.stored.single().handledAt)

        change(id, "{\"handled\": false}").andExpect { status { isNoContent() } }
        assertNull(store.stored.single().handledAt)
    }

    @Test
    fun `refuses to change an unknown request, or without saying how`() {
        send(body())

        change(UUID.randomUUID(), HANDLED).andExpect { status { isNotFound() } }
        change(store.stored.single().id, "{}").andExpect { status { isBadRequest() } }

        assertNull(store.stored.single().handledAt)
    }

    @Test
    fun `keeps visitors and customers from changing a request`() {
        send(body())
        val id = store.stored.single().id
        val customer =
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList())

        change(id, HANDLED, anonymous()).andExpect { status { isUnauthorized() } }
        change(id, HANDLED, authentication(customer)).andExpect { status { isForbidden() } }

        assertNull(store.stored.single().handledAt)
    }

    private fun createCustomer(
        id: UUID,
        body: String = CUSTOMER,
        person: RequestPostProcessor = oidcLogin().idToken { it.claim("email", "admin@example.com") },
    ) = mockMvc.post("/api/callback-requests/$id/customer") {
        with(person)
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `creates the customer of a request once, and gives their identifier with the request`() {
        send(body())
        val id = store.stored.single().id
        val customer = StoredCustomer(UUID.randomUUID(), camilleFields, Instant.now(), Instant.now())
        every { customers.create(any(), Author.Admin("admin@example.com")) } returns customer

        createCustomer(id).andExpect {
            status { isCreated() }
            jsonPath("$.id") { value(customer.id.toString()) }
        }
        createCustomer(id).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("customer_exists") }
        }

        verify { customers.create(match { it.lastName == "Durand" }, any()) }
        assertNotNull(store.stored.single().handledAt)
        mockMvc
            .get("/api/callback-requests") {
                with(oidcLogin().idToken { it.claim("email", "admin@example.com") })
            }.andExpect { jsonPath("$[0].customerId") { value(customer.id.toString()) } }
    }

    @Test
    fun `creates no customer with the e-mail of another one, and leaves the request to handle`() {
        send(body())
        val id = store.stored.single().id
        every { customers.create(any(), any()) } throws CustomerEmailUsedException()

        createCustomer(id).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("email_used") }
        }

        assertNull(store.stored.single().handledAt)
    }

    @Test
    fun `creates no customer with the phone of another one, says whose it is, and leaves the request to handle`() {
        send(body())
        val id = store.stored.single().id
        val holder = StoredCustomer(UUID.randomUUID(), camilleFields, Instant.now(), Instant.now())
        every { customers.create(any(), any()) } throws CustomerPhoneUsedException(holder)

        createCustomer(id).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("phone_used") }
            jsonPath("$.customer.id") { value(holder.id.toString()) }
        }

        assertNull(store.stored.single().handledAt)
    }

    @Test
    fun `creates no customer from an unknown request, nor with details that are not valid`() {
        send(body())
        val id = store.stored.single().id
        every { customers.create(any(), any()) } throws InvalidCustomerException("phone")

        createCustomer(UUID.randomUUID()).andExpect { status { isNotFound() } }
        createCustomer(id).andExpect { status { isBadRequest() } }

        assertNull(store.stored.single().handledAt)
    }

    @Test
    fun `keeps visitors and customers from creating a customer`() {
        send(body())
        val id = store.stored.single().id
        val customer =
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList())

        createCustomer(id, person = anonymous()).andExpect { status { isUnauthorized() } }
        createCustomer(id, person = authentication(customer)).andExpect { status { isForbidden() } }

        verify(exactly = 0) { customers.create(any(), any()) }
    }

    private companion object {
        const val CUSTOMER =
            """{"lastName": "Durand", "phone": "06 39 98 45 67", "address": "Annecy", "inserts": [], "fluePipe": false,
            "heatingSystems": []}"""
        const val HANDLED = "{\"handled\": true}"
        val HANDLED_AT: Instant = Instant.parse("2026-12-23T09:30:00Z")
        const val PHONE = "06 39 98 45 67"
        var nextAddress = 1

        val VALID =
            mapOf(
                "services" to listOf("chimney-sweeping"),
                "lastName" to "Durand",
                "firstName" to "Camille",
                "phone" to PHONE,
                "town" to "Annecy",
            )
    }
}
