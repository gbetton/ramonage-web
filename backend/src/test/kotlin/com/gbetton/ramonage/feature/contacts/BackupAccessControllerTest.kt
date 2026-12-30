package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.background.TaskCaller
import com.gbetton.ramonage.feature.background.TaskTokenCheck
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.time.Instant

@WebMvcTest(BackupAccessController::class)
@WithAppSecurity
@Import(BackupAccessControllerTest.Access::class)
class BackupAccessControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var tokens: GoogleAccessTokens

    @TestConfiguration
    class Access {
        @Bean
        fun taskTokenCheck() =
            TaskTokenCheck { idToken, caller ->
                idToken == if (caller == TaskCaller.NIGHTLY_JOB) JOB_TOKEN else QUEUE_TOKEN
            }
    }

    private fun ask(authorization: String?) =
        mockMvc.post("/tasks/backup-access") { authorization?.let { header("Authorization", it) } }

    @Test
    fun `gives the nightly job a temporary access, without a session or a CSRF token`() {
        every { tokens.forBackups() } returns GoogleAccessToken("ya29.drive", Instant.parse("2026-12-30T04:30:00Z"))

        ask("Bearer $JOB_TOKEN").andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { value("ya29.drive") }
            jsonPath("$.expiresAt") { value("2026-12-30T04:30:00Z") }
            header { string("Cache-Control", containsString("no-store")) }
            cookie { doesNotExist("__session") }
        }
    }

    @Test
    fun `refuses anyone else, the tasks included`() {
        listOf(null, JOB_TOKEN, "Bearer someone-else", "Bearer $QUEUE_TOKEN").forEach { authorization ->
            ask(authorization).andExpect {
                status { isUnauthorized() }
                content { string("") }
            }
        }

        verify(exactly = 0) { tokens.forBackups() }
    }

    @Test
    fun `fails while the account is not connected or Google does not answer`() {
        listOf(SyncFailureReason.NOT_CONNECTED, SyncFailureReason.GOOGLE_UNAVAILABLE).forEach { reason ->
            every { tokens.forBackups() } throws SyncFailure(reason)

            ask("Bearer $JOB_TOKEN").andExpect { status { isServiceUnavailable() } }
        }
    }

    private companion object {
        const val JOB_TOKEN = "made-up-id-token-of-the-nightly-job"
        const val QUEUE_TOKEN = "made-up-id-token-of-the-queue"
    }
}
