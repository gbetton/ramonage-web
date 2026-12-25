package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.SwitchedPublicSite
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID

@WebMvcTest(CallbackController::class)
@WithAppSecurity
@Import(CallbackControllerTest.InMemoryCallbackRequestStoreConfig::class)
class CallbackControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: InMemoryCallbackRequestStore,
    @Autowired private val publicSite: SwitchedPublicSite,
) {
    class InMemoryCallbackRequestStore : CallbackRequestStore {
        val stored = mutableListOf<StoredCallbackRequest>()
        val requests get() = stored.map { it.request }

        override fun insert(request: CallbackRequest) {
            stored += StoredCallbackRequest(UUID.randomUUID(), request, Instant.now())
        }

        override fun findAll() = stored.sortedBy { it.sentAt }
    }

    @TestConfiguration
    class InMemoryCallbackRequestStoreConfig {
        @Bean
        fun callbackRequestStore() = InMemoryCallbackRequestStore()
    }

    @BeforeEach
    fun forgetRequests() {
        store.stored.clear()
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
                "Durand",
                "Camille",
                PHONE,
                "Annecy",
            )
        val roof = CallbackRequest(setOf(ServiceKind.ROOF_CLEANING), "Faure", "Inès", "+33 6 39 98 45 67", "Thônes")
        val id = UUID.randomUUID()
        store.stored += StoredCallbackRequest(UUID.randomUUID(), roof, Instant.parse("2026-12-22T19:17:00Z"))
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
                    jsonPath("$[0].lastName") { value("Durand") }
                    jsonPath("$[0].firstName") { value("Camille") }
                    jsonPath("$[0].phone") { value(PHONE) }
                    jsonPath("$[0].town") { value("Annecy") }
                    jsonPath("$[0].sentAt") { value("2026-12-21T17:42:00Z") }
                    jsonPath("$[1].lastName") { value("Faure") }
                }
        }
    }

    @Test
    fun `keeps the list from visitors and customers`() {
        mockMvc.get("/api/callback-requests").andExpect { status { isUnauthorized() } }

        val customer =
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(UUID.randomUUID()), null, emptyList())
        mockMvc
            .get("/api/callback-requests") { with(authentication(customer)) }
            .andExpect { status { isForbidden() } }
    }

    private companion object {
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
