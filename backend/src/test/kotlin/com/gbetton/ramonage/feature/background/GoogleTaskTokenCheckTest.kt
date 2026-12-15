package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.testing.GoogleTestTokens
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class GoogleTaskTokenCheckTest {
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    // A check per token: the made-up Google answers its keys once.
    private val check get() = GoogleTaskTokenCheck(GoogleTestTokens.verifier(SERVICE_URL, now), SERVICE_ACCOUNT)

    private fun payload(): GoogleIdToken.Payload =
        GoogleIdToken
            .Payload()
            .setIssuer("https://accounts.google.com")
            .setAudience(SERVICE_URL)
            .setSubject("1234567890")
            .setEmail(SERVICE_ACCOUNT)
            .setEmailVerified(true)
            .setIssuedAtTimeSeconds(now.minusSeconds(60).epochSecond)
            .setExpirationTimeSeconds(now.plusSeconds(3600).epochSecond)

    @Test
    fun `accepts a token of the service account for the back end`() {
        assertTrue(check.isFromQueue(GoogleTestTokens.sign(payload())))
    }

    @Test
    fun `refuses a token of another account, even one Google signed`() {
        assertFalse(check.isFromQueue(GoogleTestTokens.sign(payload().setEmail("someone@example.com"))))
        assertFalse(check.isFromQueue(GoogleTestTokens.sign(payload().setEmailVerified(false))))
    }

    @Test
    fun `refuses a token for another audience`() {
        assertFalse(check.isFromQueue(GoogleTestTokens.sign(payload().setAudience("https://elsewhere.run.app"))))
    }

    @Test
    fun `refuses what is not a token`() {
        assertFalse(check.isFromQueue("not-a-token"))
        assertFalse(check.isFromQueue(""))
    }

    private companion object {
        const val SERVICE_URL = "https://ramonage-abc123-ew.a.run.app"
        const val SERVICE_ACCOUNT = "tasks@ramonage-betton-test.iam.gserviceaccount.com"
    }
}
