package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.util.UriComponentsBuilder
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SpringGoogleOAuthTest {
    private val google = FakeGoogle()
    private val oauth =
        SpringGoogleOAuth(
            InMemoryClientRegistrationRepository(google.registration),
            GoogleContactsProperties(account = "ramonage@example.com", tokenKey = "00".repeat(32)),
        )

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    private fun startConsent() =
        oauth.authorizationRequest(
            MockHttpServletRequest("GET", "/oauth2/google-contacts").apply {
                serverName = "localhost"
                serverPort = 5173
            },
        )

    @Test
    fun `asks for every permission and a lasting access, for the configured account`() {
        val consent = UriComponentsBuilder.fromUriString(startConsent().authorizationRequestUri).build()
        val asked = consent.queryParams.toSingleValueMap()

        assertEquals("accounts.google.com", consent.host)
        assertEquals("test-client-id", asked["client_id"])
        assertEquals(
            "email%20https://www.googleapis.com/auth/contacts%20https://www.googleapis.com/auth/calendar.app.created" +
                "%20https://www.googleapis.com/auth/gmail.send%20https://www.googleapis.com/auth/drive.file",
            asked["scope"],
        )
        assertEquals("http://localhost:5173/oauth2/google-contacts/callback", asked["redirect_uri"])
        assertEquals("offline", asked["access_type"])
        assertEquals("consent", asked["prompt"])
        assertEquals("ramonage@example.com", asked["login_hint"])
        assertEquals("S256", asked["code_challenge_method"])
        assertTrue(asked["state"].orEmpty().isNotEmpty())
    }

    @Test
    fun `trades the code for the tokens and finds out the account`() {
        google.answer("/token", TOKENS)
        google.answer("/userinfo", """{"sub": "42", "email": "Ramonage@example.com", "email_verified": true}""")

        val grant = oauth.exchange(startConsent(), "code-1")

        assertEquals(GoogleGrant("ramonage@example.com", "1//refresh-token", everythingGranted = true), grant)
        val sent = google.received.getValue("/token").single()
        assertTrue(sent.contains("code=code-1"))
        // The proof of the PKCE challenge sent with the consent.
        assertTrue(sent.contains("code_verifier="))
    }

    @Test
    fun `gives no address that Google has not verified, and tells when a permission was not granted`() {
        google.answer("/token", TOKENS.replace("https://www.googleapis.com/auth/drive.file ", ""))
        google.answer("/userinfo", """{"sub": "42", "email": "ramonage@example.com", "email_verified": false}""")

        val grant = oauth.exchange(startConsent(), "code-1")

        assertNull(grant.email)
        assertFalse(grant.everythingGranted)
    }

    @Test
    fun `fails when Google refuses the code`() {
        google.answer("/token", """{"error": "invalid_grant"}""", status = 400)

        val error = assertThrows<OAuth2AuthorizationException> { oauth.exchange(startConsent(), "code-1") }

        assertEquals("invalid_grant", error.error.errorCode)
    }

    @Test
    fun `gets a new access token from the refresh token`() {
        google.answer("/token", """{"access_token": "ya29.new", "token_type": "Bearer", "expires_in": 3599}""")

        val now = Instant.parse("2026-12-04T10:00:00Z")
        oauth.clock = Clock.fixed(now, ZoneOffset.UTC)

        val token = oauth.refresh("1//refresh-token")

        assertEquals("ya29.new", token.value)
        assertEquals(now.plusSeconds(3599), token.expiresAt)
        val sent = google.received.getValue("/token").single()
        assertTrue(sent.contains("grant_type=refresh_token"), sent)
        assertTrue(sent.contains("refresh_token=1%2F%2Frefresh-token"), sent)
        assertTrue(sent.contains("client_id=test-client-id"), sent)
        // Everything the account granted.
        assertFalse(sent.contains("scope="), sent)
    }

    @Test
    fun `gets an access token for one permission only`() {
        google.answer("/token", """{"access_token": "ya29.new", "token_type": "Bearer", "expires_in": 3599}""")

        oauth.refresh("1//refresh-token", SpringGoogleOAuth.DRIVE_SCOPE)

        val sent = google.received.getValue("/token").single()
        assertTrue(sent.contains("scope=https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fdrive.file"), sent)
    }

    @Test
    fun `tells when the access was withdrawn`() {
        google.answer("/token", """{"error": "invalid_grant", "error_description": "Token has been revoked."}""", 400)

        assertThrows<GoogleAccessRevokedException> { oauth.refresh("1//refresh-token") }
    }

    @Test
    fun `lets other refusals through`() {
        google.answer("/token", """{"error": "invalid_client"}""", 401)

        assertThrows<HttpClientErrorException> { oauth.refresh("1//refresh-token") }
    }

    private companion object {
        val TOKENS =
            """{"access_token": "ya29.access", "token_type": "Bearer", "expires_in": 3599,
            "refresh_token": "1//refresh-token", "scope": "https://www.googleapis.com/auth/contacts
            https://www.googleapis.com/auth/calendar.app.created https://www.googleapis.com/auth/gmail.send
            https://www.googleapis.com/auth/drive.file openid email"}""".replace(Regex("\\s+"), " ")
    }
}
