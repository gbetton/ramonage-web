package com.gbetton.ramonage.feature.auth

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.json.webtoken.JsonWebSignature
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.client.util.Clock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.Base64

class GoogleApiIdTokenCheckTest {
    private val jsonFactory = GsonFactory.getDefaultInstance()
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
        key: PrivateKey = testKeys.privateKey,
    ): String {
        val header =
            JsonWebSignature
                .Header()
                .setAlgorithm("RS256")
                .setType("JWT")
                .setKeyId(KEY_ID)
        return JsonWebSignature.signUsingRsaSha256(key, jsonFactory, header, payload)
    }

    /** Google's keys, as its certificates URL gives them: the made-up certificate of the tests. */
    private fun checkWithGoogleKeys() =
        check(
            MockLowLevelHttpResponse()
                .setContentType("application/json")
                .setContent(jsonFactory.toString(mapOf(KEY_ID to testKeys.certificatePem))),
        )

    private fun check(certificates: MockLowLevelHttpResponse): GoogleApiIdTokenCheck {
        val transport = MockHttpTransport.Builder().setLowLevelHttpResponse(certificates).build()
        val verifier =
            GoogleIdTokenVerifier
                .Builder(GooglePublicKeysManager(transport, jsonFactory))
                .setAudience(listOf(CLIENT_ID))
                .setIssuers(GoogleIdTokenConfig.GOOGLE_ISSUERS)
                .setClock(Clock { now.toEpochMilli() })
                .build()
        return GoogleApiIdTokenCheck(verifier)
    }

    private class TestKeys(
        val privateKey: PrivateKey,
        val certificatePem: String,
    )

    private companion object {
        const val CLIENT_ID = "test-client-id"
        const val KEY_ID = "test-key"

        /**
         * A made-up key pair, never used by Google, with its self-signed certificate, made with:
         * `keytool -genkeypair -alias google-test -keyalg RSA -keysize 2048 -validity 36500 -storetype PKCS12
         * -keystore google-test-keys.p12 -storepass made-up-for-tests`. A certificate cannot be made with the JDK
         * alone, and Google's library reads its keys from certificates.
         */
        val testKeys: TestKeys =
            KeyStore.getInstance("PKCS12").run {
                val password = "made-up-for-tests".toCharArray()
                checkNotNull(GoogleApiIdTokenCheckTest::class.java.getResourceAsStream("/auth/google-test-keys.p12"))
                    .use { load(it, password) }
                val certificate = getCertificate("google-test") as X509Certificate
                val pem =
                    "-----BEGIN CERTIFICATE-----\n" +
                        Base64.getMimeEncoder().encodeToString(certificate.encoded) +
                        "\n-----END CERTIFICATE-----\n"
                TestKeys(getKey("google-test", password) as PrivateKey, pem)
            }
    }
}
