package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.auth.SessionController
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@WebMvcTest(SessionController::class)
@WithAppSecurity
class PendingContactsConsentFilterTest(
    @Autowired private val mockMvc: MockMvc,
) {
    // The primary administrator, signed in: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }
    private val browser = MockHttpSession()

    @Test
    fun `keeps the session of an administrator without a consent to give`() {
        mockMvc
            .get("/api/me") {
                with(admin)
                session = browser
            }.andExpect { status { isOk() } }

        assertFalse(browser.isInvalid)
    }

    @Test
    fun `signs out the configured account that left its contacts consent for the app`() {
        browser.setAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE, "ramonage@example.com")

        mockMvc
            .get("/api/me") {
                with(admin)
                session = browser
            }.andExpect { status { isUnauthorized() } }

        assertTrue(browser.isInvalid)
    }
}
