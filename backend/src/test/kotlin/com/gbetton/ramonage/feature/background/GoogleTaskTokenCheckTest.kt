package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.testing.GoogleTestTokens
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import java.time.Instant

class GoogleTaskTokenCheckTest {
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    /** Whether the token made of [payload] may ask for [work]. */
    private fun allows(
        payload: GoogleIdToken.Payload,
        work: BackgroundWork = BackgroundWork.CONTACT_SYNC,
    ) = allows(GoogleTestTokens.sign(payload), work)

    // A check per token: the made-up Google answers its keys once.
    private fun allows(
        idToken: String,
        work: BackgroundWork = BackgroundWork.CONTACT_SYNC,
        nightlyAccount: String? = NIGHTLY_ACCOUNT,
    ) = GoogleTaskTokenCheck(GoogleTestTokens.verifier(SERVICE_URL, now), TASKS_ACCOUNT, nightlyAccount)
        .allows(idToken, work)

    private fun payload(): GoogleIdToken.Payload =
        GoogleIdToken
            .Payload()
            .setIssuer("https://accounts.google.com")
            .setAudience(SERVICE_URL)
            .setSubject("1234567890")
            .setEmail(TASKS_ACCOUNT)
            .setEmailVerified(true)
            .setIssuedAtTimeSeconds(now.minusSeconds(60).epochSecond)
            .setExpirationTimeSeconds(now.plusSeconds(3600).epochSecond)

    @Test
    fun `accepts a token of the tasks for all but the daily work`() {
        BackgroundWork.entries.forEach { work ->
            assertEquals(work != BackgroundWork.DAILY, allows(payload(), work), work.path)
        }
    }

    @Test
    fun `accepts a token of the nightly job for the daily work only`() {
        BackgroundWork.entries.forEach { work ->
            assertEquals(work == BackgroundWork.DAILY, allows(payload().setEmail(NIGHTLY_ACCOUNT), work), work.path)
        }
    }

    @Test
    fun `accepts nobody for the daily work without a nightly job`() {
        val withoutEmail = GoogleTestTokens.sign(payload().setEmail(null))

        assertFalse(allows(withoutEmail, BackgroundWork.DAILY, nightlyAccount = null))
    }

    @Test
    fun `refuses a token of another account, even one Google signed`() {
        assertFalse(allows(payload().setEmail("someone@example.com")))
        assertFalse(allows(payload().setEmailVerified(false)))
    }

    @Test
    fun `refuses a token for another audience`() {
        assertFalse(allows(payload().setAudience("https://elsewhere.run.app")))
    }

    @Test
    fun `refuses what is not a token`() {
        assertFalse(allows("not-a-token"))
        assertFalse(allows(""))
    }

    private companion object {
        const val SERVICE_URL = "https://ramonage-abc123-ew.a.run.app"
        const val TASKS_ACCOUNT = "tasks@ramonage-betton-test.iam.gserviceaccount.com"
        const val NIGHTLY_ACCOUNT = "backup@ramonage-betton-test.iam.gserviceaccount.com"
    }
}
