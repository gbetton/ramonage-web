package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import java.time.Instant

class ContactsConsentAtSignInTest {
    private val accounts = InMemoryGoogleAccountStore()
    private val handler =
        ContactsConsentAtSignIn(
            accounts,
            GoogleContactsProperties(account = "Ramonage@example.com", tokenKey = "00".repeat(32)),
        )

    @Test
    fun `asks the configured account for its contacts while they are not connected`() {
        assertEquals("/oauth2/google-contacts", redirectAfterSignIn("ramonage@example.com"))
    }

    @Test
    fun `asks again once another account was connected, or the access withdrawn`() {
        accounts.save("ancien@example.com", "1//refresh-token", by = "admin@example.com")

        assertEquals("/oauth2/google-contacts", redirectAfterSignIn("RAMONAGE@example.com"))
    }

    @Test
    fun `opens the app for the configured account once connected, and for any other administrator`() {
        assertEquals("/", redirectAfterSignIn("admin@example.com"))
        accounts.save("ramonage@example.com", "1//refresh-token", by = "ramonage@example.com")

        assertEquals("/", redirectAfterSignIn("ramonage@example.com"))
    }

    private fun redirectAfterSignIn(email: String): String? {
        val token =
            OidcIdToken
                .withTokenValue("id-token")
                .subject("123")
                .claim("email", email)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build()
        val user = DefaultOidcUser(emptyList(), token)
        val response = MockHttpServletResponse()
        handler.onAuthenticationSuccess(
            MockHttpServletRequest(),
            response,
            OAuth2AuthenticationToken(user, user.authorities, "google"),
        )
        return response.redirectedUrl
    }
}
