package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.contacts.FakeGoogle
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository

class GoogleTokenEndpointTest {
    private val google = FakeGoogle()
    private val codes = GoogleTokenEndpoint(InMemoryClientRegistrationRepository(google.registration))

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `exchanges the code for the ID token`() {
        google.answer(
            "/token",
            """{"access_token": "ya29.a", "refresh_token": "1//r", "expires_in": 3599, "id_token": "id-token-1"}""",
        )

        assertEquals("id-token-1", codes.idToken("4/code"))

        val sent = google.received.getValue("/token").single()
        val fields = sent.split("&")
        assertTrue("grant_type=authorization_code" in fields, sent)
        assertTrue("code=4%2Fcode" in fields, sent)
        assertTrue("client_id=test-client-id" in fields, sent)
        assertTrue(fields.any { it.startsWith("client_secret=") && it != "client_secret=" }, sent)
        assertTrue("redirect_uri=" in fields, sent)
    }

    @Test
    fun `refuses a code that is expired, already used or made up`() {
        google.answer("/token", """{"error": "invalid_grant", "error_description": "Bad Request"}""", 400)

        assertNull(codes.idToken("4/code"))
    }

    @Test
    fun `refuses a code asked without openid, which gives no ID token`() {
        google.answer("/token", """{"access_token": "ya29.a", "expires_in": 3599}""")

        assertNull(codes.idToken("4/code"))
    }

    @Test
    fun `does not blame the code when Google refuses the back end`() {
        google.answer("/token", """{"error": "invalid_client"}""", 401)

        assertThrows<GoogleUnreachableException> { codes.idToken("4/code") }
    }

    @Test
    fun `reads the error of Google, not its description`() {
        google.answer("/token", """{"error": "invalid_request", "error_description": "not invalid_grant"}""", 400)

        assertThrows<GoogleUnreachableException> { codes.idToken("4/code") }
    }

    @Test
    fun `reports an answer that is not from the token endpoint`() {
        google.answer("/token", "<html>", 400)

        assertThrows<GoogleUnreachableException> { codes.idToken("4/code") }
    }

    @Test
    fun `reports that Google fails`() {
        google.answer("/token", "{}", 503)

        assertThrows<GoogleUnreachableException> { codes.idToken("4/code") }
    }

    @Test
    fun `reports that Google cannot be reached`() {
        google.close()

        assertThrows<GoogleUnreachableException> { codes.idToken("4/code") }
    }
}
