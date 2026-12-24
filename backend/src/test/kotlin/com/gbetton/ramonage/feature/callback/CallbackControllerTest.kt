package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.SwitchedPublicSite
import com.gbetton.ramonage.feature.auth.WithAppSecurity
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
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post

@WebMvcTest(CallbackController::class)
@WithAppSecurity
@Import(CallbackControllerTest.InMemoryCallbackRequestStoreConfig::class)
class CallbackControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: InMemoryCallbackRequestStore,
    @Autowired private val publicSite: SwitchedPublicSite,
) {
    class InMemoryCallbackRequestStore : CallbackRequestStore {
        val requests = mutableListOf<CallbackRequest>()

        override fun insert(request: CallbackRequest) {
            requests += request
        }
    }

    @TestConfiguration
    class InMemoryCallbackRequestStoreConfig {
        @Bean
        fun callbackRequestStore() = InMemoryCallbackRequestStore()
    }

    @BeforeEach
    fun forgetRequests() {
        store.requests.clear()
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

    private fun body(
        lastName: String = "Durand",
        firstName: String = "Camille",
        phone: String = "06 39 98 45 67",
        town: String = "Annecy",
    ) = """{"lastName": "$lastName", "firstName": "$firstName", "phone": "$phone", "town": "$town"}"""

    @Test
    fun `stores the request of a visitor, without opening a session`() {
        send(body(lastName = " Durand ", firstName = " Camille ", town = " Annecy ")).andExpect {
            status { isNoContent() }
            match { assertNull(it.request.getSession(false)) }
        }

        assertEquals(listOf(CallbackRequest("Durand", "Camille", "06 39 98 45 67", "Annecy")), store.requests)
    }

    @Test
    fun `accepts a phone in its international form`() {
        send(body(phone = "+33 6 39 98 45 67")).andExpect { status { isNoContent() } }

        assertEquals(listOf("+33 6 39 98 45 67"), store.requests.map { it.phone })
    }

    @Test
    fun `refuses a request with a field missing, blank, too long or not valid`() {
        val refused =
            listOf(
                """{"firstName": "Camille", "phone": "06 39 98 45 67", "town": "Annecy"}""",
                """{"lastName": "Durand", "phone": "06 39 98 45 67", "town": "Annecy"}""",
                """{"lastName": "Durand", "firstName": "Camille", "town": "Annecy"}""",
                """{"lastName": "Durand", "firstName": "Camille", "phone": "06 39 98 45 67"}""",
                body(lastName = " "),
                body(firstName = " "),
                body(phone = ""),
                body(town = " "),
                body(lastName = "a".repeat(101)),
                body(firstName = "a".repeat(101)),
                body(town = "a".repeat(101)),
                body(phone = "0639984567"),
                body(phone = "06 39 98"),
                body(phone = "+1 212 555 0100"),
            )

        for (request in refused) {
            send(request).andExpect { status { isBadRequest() } }
        }

        assertEquals(emptyList<CallbackRequest>(), store.requests)
    }

    @Test
    fun `refuses a request with the hidden field filled in, as only a robot does`() {
        send(body().replace("}", """, "subject": "Buy now"}""")).andExpect { status { isBadRequest() } }
        assertEquals(emptyList<CallbackRequest>(), store.requests)

        send(body().replace("}", """, "subject": ""}""")).andExpect { status { isNoContent() } }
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

    private companion object {
        var nextAddress = 1
    }
}
