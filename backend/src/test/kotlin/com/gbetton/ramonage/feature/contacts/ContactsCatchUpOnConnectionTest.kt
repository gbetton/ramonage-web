package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.customer.camilleFields
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant

/**
 * From the answer of Google's consent to the customers sent, through the real events and the real queue. Skipped on
 * machines without Docker; CI always runs it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class ContactsCatchUpOnConnectionTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val customers: CustomerStore,
    @Autowired private val links: GoogleContactLinks,
    @Autowired private val history: ContactSyncHistory,
    @Autowired private val queue: ContactSyncQueueStore,
    @Autowired private val runs: BackgroundRuns,
) {
    @MockkBean
    private lateinit var google: GoogleOAuth

    @MockkBean
    private lateinit var people: PeopleApi

    // Relaxed: the back end asks for work at its start too, before the test says what to do of it.
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    @Test
    fun `sends the customers without a contact as soon as the account is connected`() {
        // At once, in the same thread: work asked for before it waits in the queue always misses it.
        every { dispatcher.dispatch(any()) } answers { runs.runAlone(firstArg()) }
        every { google.authorizationRequest(any()) } returns contactsAuthorization
        every { google.exchange(contactsAuthorization, "code-1") } returns
            GoogleGrant("admin@example.com", "1//refresh-token", everythingGranted = true)
        every { google.refresh("1//refresh-token") } returns
            GoogleAccessToken("ya29.access", Instant.now().plusSeconds(3600))
        every { people.search(any(), any()) } returns emptyList()
        every { people.create("ya29.access", any()) } returns "people/c1"
        // In the database only: a customer from before the connection, whose change does not wait in the queue.
        val camille = customers.insert(camilleFields, "admin@example.com")

        // The sessions are in the database: the browser comes back from Google with the cookie of its own.
        val cookies =
            mockMvc
                .get("/oauth2/google-contacts") { with(primaryAdmin) }
                .andReturn()
                .response.cookies
        mockMvc
            .get("/oauth2/google-contacts/callback") {
                with(primaryAdmin)
                cookie(*cookies)
                param("code", "code-1")
                param("state", "state-1")
            }.andExpect { header { string("Location", "/clients") } }

        assertEquals("people/c1", links.find(camille.id))
        assertEquals(SyncAction.CREATE, history.last(camille.id)?.action)
        assertNull(history.last(camille.id)?.failure)
        assertNull(queue.next())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
