package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class ContactsConsentAtSignInTest {
    private val accounts = InMemoryGoogleAccountStore()
    private val properties = GoogleContactsProperties(account = "Ramonage@example.com", tokenKey = "00".repeat(32))
    private var handler = ContactsConsentAtSignIn(accounts, properties)

    @Test
    fun `asks the configured account for its contacts while they are not connected`() {
        assertEquals("/oauth2/google-contacts", redirectAfterSignIn("ramonage@example.com"))
        // Its session is only good for the consent until it is given.
        assertEquals("ramonage@example.com", request.session.getAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE))
    }

    @Test
    fun `asks again once another account was connected, or the access withdrawn`() {
        accounts.save("ancien@example.com", "1//refresh-token", by = "admin@example.com")

        assertEquals("/oauth2/google-contacts", redirectAfterSignIn("RAMONAGE@example.com"))
    }

    @Test
    fun `asks again an account connected before the app asked for its calendar, to send emails or to keep backups`() {
        val account = accounts.save("ramonage@example.com", "1//refresh-token", by = "ramonage@example.com")

        listOf(
            account.copy(calendarGranted = false),
            account.copy(emailGranted = false),
            account.copy(driveGranted = false),
        ).forEach {
            accounts.account = it
            assertEquals("/oauth2/google-contacts", redirectAfterSignIn("ramonage@example.com"))
        }
    }

    @Test
    fun `asks again from 5 days after the consent, before Google ends the access`() {
        val consent = accounts.save("ramonage@example.com", "1//refresh-token", by = "ramonage@example.com").connectedAt

        signInAt(consent.plus(Duration.ofDays(5)).minusSeconds(1))
        assertEquals("/clients", redirectAfterSignIn("ramonage@example.com"))
        signInAt(consent.plus(Duration.ofDays(5)))
        assertEquals("/oauth2/google-contacts", redirectAfterSignIn("ramonage@example.com"))
        assertEquals("/clients", redirectAfterSignIn("admin@example.com"))
    }

    @Test
    fun `never asks again for an instance whose access does not end`() {
        handler = ContactsConsentAtSignIn(accounts, properties.copy(renewConsent = false))
        val consent = accounts.save("ramonage@example.com", "1//refresh-token", by = "ramonage@example.com").connectedAt

        signInAt(consent.plus(Duration.ofDays(365)))

        assertEquals("/clients", redirectAfterSignIn("ramonage@example.com"))
    }

    @Test
    fun `opens the app for the configured account once connected, and for any other administrator`() {
        assertEquals("/clients", redirectAfterSignIn("admin@example.com"))
        accounts.save("ramonage@example.com", "1//refresh-token", by = "ramonage@example.com")

        assertEquals("/clients", redirectAfterSignIn("ramonage@example.com"))
        assertNull(request.getSession(false)?.getAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE))
    }

    private fun signInAt(now: Instant) {
        handler.clock = Clock.fixed(now, ZoneOffset.UTC)
    }

    private var request = MockHttpServletRequest()

    private fun redirectAfterSignIn(email: String): String? {
        request = MockHttpServletRequest()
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
            request,
            response,
            OAuth2AuthenticationToken(user, user.authorities, "google"),
        )
        return response.redirectedUrl
    }
}
