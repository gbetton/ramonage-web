package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.util.UUID

@WebMvcTest(ContactSyncController::class)
@WithAppSecurity
@Import(InMemoryGoogleAccountStoreConfig::class, InMemoryContactSyncHistoryConfig::class)
@EnableConfigurationProperties(GoogleContactsProperties::class)
@TestPropertySource(properties = ["ramonage.google-contacts.account=ramonage@example.com"])
class ContactSyncControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val accounts: GoogleAccountStore,
    @Autowired history: ContactSyncHistory,
) {
    private val history = history as InMemoryContactSyncHistory

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @BeforeEach
    fun forgetTheAccount() {
        (accounts as InMemoryGoogleAccountStore).account = null
        history.operations.clear()
    }

    @Test
    fun `shows the account of the configuration, not connected`() {
        mockMvc.get("/api/contact-sync") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.account") { value("ramonage@example.com") }
            jsonPath("$.connected") { value(false) }
            jsonPath("$.connectedBy") { doesNotExist() }
        }
    }

    @Test
    fun `shows who connected the account`() {
        accounts.save("ramonage@example.com", "1//refresh-token", by = "secretariat@example.com")

        mockMvc.get("/api/contact-sync") { with(admin) }.andExpect {
            jsonPath("$.connected") { value(true) }
            jsonPath("$.connectedBy") { value("secretariat@example.com") }
            jsonPath("$.connectedAt") { exists() }
        }
    }

    @Test
    fun `does not count an account connected before the configuration changed`() {
        accounts.save("ancien@example.com", "1//refresh-token", by = "secretariat@example.com")

        mockMvc.get("/api/contact-sync") { with(admin) }.andExpect { jsonPath("$.connected") { value(false) } }
    }

    @Test
    fun `shows the latest operations and the customers to check`() {
        val elise = UUID.randomUUID()
        history.add(UUID.randomUUID(), "Camille Durand", SyncAction.UPDATE, null, "admin@example.com")
        history.add(
            elise,
            "Élise Martin",
            SyncAction.CREATE,
            SyncFailureReason.GOOGLE_UNAVAILABLE,
            "secretariat@example.com",
        )

        mockMvc.get("/api/contact-sync") { with(admin) }.andExpect {
            jsonPath("$.operations.length()") { value(2) }
            jsonPath("$.operations[0].customerId") { value(elise.toString()) }
            jsonPath("$.operations[0].customerName") { value("Élise Martin") }
            jsonPath("$.operations[0].action") { value("create") }
            jsonPath("$.operations[0].failure") { value("google-unavailable") }
            jsonPath("$.operations[0].doneBy") { value("secretariat@example.com") }
            jsonPath("$.operations[0].doneAt") { exists() }
            jsonPath("$.operations[1].failure") { doesNotExist() }
            jsonPath("$.failingCustomers.length()") { value(1) }
            jsonPath("$.failingCustomers[0]") { value("Élise Martin") }
            jsonPath("$.lastSuccessAt") { exists() }
        }
    }

    @Test
    fun `tells no last success before any change reached Google Contacts`() {
        history.add(
            UUID.randomUUID(),
            "Élise Martin",
            SyncAction.CREATE,
            SyncFailureReason.NOT_CONNECTED,
            "admin@example.com",
        )

        mockMvc.get("/api/contact-sync") { with(admin) }.andExpect { jsonPath("$.lastSuccessAt") { doesNotExist() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/contact-sync").andExpect { status { isUnauthorized() } }
    }
}
