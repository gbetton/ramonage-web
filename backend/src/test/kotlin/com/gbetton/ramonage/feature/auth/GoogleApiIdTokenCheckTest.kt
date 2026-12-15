package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.testing.GoogleTestTokens
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.time.Instant

class GoogleApiIdTokenCheckTest {
    private val now = Instant.parse("2026-03-02T09:00:00Z")

    @Test
    fun `gives the account of a valid token`() {
        val token = sign(payload())

        val user = checkWithGoogleKeys().verify(token)

        checkNotNull(user)
        assertEquals("secretariat@example.com", user.email)
        assertEquals(true, user.emailVerified)
        assertEquals("Camille Martin", user.fullName)
        assertEquals("1234567890", user.subject)
        assertEquals(now.plusSeconds(3600), user.idToken.expiresAt)
    }

    @Test
    fun `accepts both issuers of Google`() {
        assertTrue(checkWithGoogleKeys().verify(sign(payload().setIssuer("accounts.google.com"))) != null)
    }

    @Test
    fun `keeps an address that Google has not verified as such`() {
        val user = checkWithGoogleKeys().verify(sign(payload().setEmailVerified(false)))

        assertEquals(false, checkNotNull(user).emailVerified)
    }

    @Test
    fun `refuses a token for another OAuth client`() {
        assertNull(checkWithGoogleKeys().verify(sign(payload().setAudience("another-client-id"))))
    }

    @Test
    fun `refuses a token from another issuer`() {
        assertNull(checkWithGoogleKeys().verify(sign(payload().setIssuer("https://issuer.example.com"))))
    }

    @Test
    fun `refuses an expired token`() {
        val expired =
            payload()
                .setIssuedAtTimeSeconds(now.minusSeconds(7200).epochSecond)
                .setExpirationTimeSeconds(now.minusSeconds(3600).epochSecond)

        assertNull(checkWithGoogleKeys().verify(sign(expired)))
    }

    @Test
    fun `refuses a token signed with another key`() {
        val otherKey =
            KeyPairGenerator
                .getInstance("RSA")
                .apply { initialize(2048) }
                .generateKeyPair()
                .private

        assertNull(checkWithGoogleKeys().verify(sign(payload(), otherKey)))
    }

    @Test
    fun `refuses what is not a token`() {
        val check = checkWithGoogleKeys()

        assertNull(check.verify("not-a-token"))
        assertNull(check.verify("a.b.c"))
        assertNull(check.verify(""))
    }

    @Test
    fun `reports that Google cannot be reached`() {
        val unreachable = MockLowLevelHttpResponse().setStatusCode(503)

        assertThrows<GoogleUnreachableException> { check(unreachable).verify(sign(payload())) }
    }

    private fun payload(): GoogleIdToken.Payload =
        GoogleIdToken
            .Payload()
            .setIssuer("https://accounts.google.com")
            .setAudience(CLIENT_ID)
            .setSubject("1234567890")
            .setEmail("secretariat@example.com")
            .setEmailVerified(true)
            .setIssuedAtTimeSeconds(now.minusSeconds(60).epochSecond)
            .setExpirationTimeSeconds(now.plusSeconds(3600).epochSecond)
            .set("name", "Camille Martin")

    private fun sign(
        payload: GoogleIdToken.Payload,
        key: PrivateKey? = null,
    ) = if (key == null) GoogleTestTokens.sign(payload) else GoogleTestTokens.sign(payload, key)

    private fun checkWithGoogleKeys() = check(GoogleTestTokens.googleKeys())

    private fun check(certificates: MockLowLevelHttpResponse) =
        GoogleApiIdTokenCheck(GoogleTestTokens.verifier(CLIENT_ID, now, certificates))

    private companion object {
        const val CLIENT_ID = "test-client-id"
    }
}
