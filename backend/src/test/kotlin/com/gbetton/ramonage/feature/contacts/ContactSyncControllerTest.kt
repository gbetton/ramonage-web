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

@WebMvcTest(ContactSyncController::class)
@WithAppSecurity
@Import(InMemoryGoogleAccountStoreConfig::class)
@EnableConfigurationProperties(GoogleContactsProperties::class)
@TestPropertySource(properties = ["ramonage.google-contacts.account=ramonage@example.com"])
class ContactSyncControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val accounts: GoogleAccountStore,
) {
    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @BeforeEach
    fun forgetTheAccount() {
        accounts.delete()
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
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/contact-sync").andExpect { status { isUnauthorized() } }
    }
}
