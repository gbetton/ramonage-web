package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.testing.GoogleTestTokens
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class GoogleTaskTokenCheckTest {
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    /** Whether the token made of [payload] is one of [caller]. */
    private fun allows(
        payload: GoogleIdToken.Payload,
        caller: TaskCaller = TaskCaller.QUEUE,
    ) = allows(GoogleTestTokens.sign(payload), caller)

    // A check per token: the made-up Google answers its keys once.
    private fun allows(
        idToken: String,
        caller: TaskCaller = TaskCaller.QUEUE,
        nightlyAccount: String? = NIGHTLY_ACCOUNT,
    ) = GoogleTaskTokenCheck(GoogleTestTokens.verifier(SERVICE_URL, now), TASKS_ACCOUNT, nightlyAccount)
        .allows(idToken, caller)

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
    fun `accepts the token of each caller for itself only`() {
        assertTrue(allows(payload(), TaskCaller.QUEUE))
        assertFalse(allows(payload(), TaskCaller.NIGHTLY_JOB))
        assertTrue(allows(payload().setEmail(NIGHTLY_ACCOUNT), TaskCaller.NIGHTLY_JOB))
        assertFalse(allows(payload().setEmail(NIGHTLY_ACCOUNT), TaskCaller.QUEUE))
    }

    @Test
    fun `leaves the daily work to the nightly job, and all the others to the queue`() {
        BackgroundWork.entries.forEach { work ->
            val caller = if (work == BackgroundWork.DAILY) TaskCaller.NIGHTLY_JOB else TaskCaller.QUEUE
            assertEquals(caller, work.caller, work.path)
        }
    }

    @Test
    fun `accepts nobody as the nightly job of an instance without one`() {
        val withoutEmail = GoogleTestTokens.sign(payload().setEmail(null))

        assertFalse(allows(withoutEmail, TaskCaller.NIGHTLY_JOB, nightlyAccount = null))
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
