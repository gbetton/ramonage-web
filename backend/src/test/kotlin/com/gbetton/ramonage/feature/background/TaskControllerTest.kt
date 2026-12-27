package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post

@WebMvcTest(TaskController::class)
@WithAppSecurity
@Import(TaskControllerTest.Queue::class)
class TaskControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val worker: CountingWorker,
    @Autowired private val runs: SwitchableRuns,
) {
    /** Counts its runs. */
    class CountingWorker : BackgroundWorker {
        override val work = BackgroundWork.CONTACT_SYNC
        var runs = 0

        override fun run() {
            runs++
        }
    }

    @TestConfiguration
    class Queue {
        @Bean
        fun taskTokenCheck() = TaskTokenCheck { idToken, _ -> idToken == QUEUE_TOKEN }

        @Bean
        fun countingWorker() = CountingWorker()

        @Bean
        fun backgroundRuns(worker: CountingWorker) = SwitchableRuns(worker)
    }

    /** Runs the worker, unless [busy]: another run goes on. */
    class SwitchableRuns(
        private val worker: CountingWorker,
    ) : BackgroundRuns {
        var busy = false

        override fun runAlone(work: BackgroundWork): Boolean {
            if (!busy) worker.run()
            return !busy
        }
    }

    @BeforeEach
    fun resetTheRuns() {
        worker.runs = 0
        runs.busy = false
    }

    @Test
    fun `does the work for a task of the queue, without a session or a CSRF token`() {
        mockMvc
            .post("/tasks/contact-sync") { header("Authorization", "Bearer $QUEUE_TOKEN") }
            .andExpect {
                status { isNoContent() }
                cookie { doesNotExist("__session") }
            }

        assertEquals(1, worker.runs)
    }

    @Test
    fun `refuses a call without the token of the queue`() {
        mockMvc.post("/tasks/contact-sync").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/tasks/contact-sync") { header("Authorization", "Bearer someone-else") }
            .andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/tasks/contact-sync") { header("Authorization", QUEUE_TOKEN) }
            .andExpect { status { isUnauthorized() } }

        assertEquals(0, worker.runs)
    }

    @Test
    fun `has the task tried again later while another run of the work goes on`() {
        runs.busy = true

        mockMvc
            .post("/tasks/contact-sync") { header("Authorization", "Bearer $QUEUE_TOKEN") }
            .andExpect { status { isConflict() } }

        assertEquals(0, worker.runs)
    }

    @Test
    fun `knows no other work`() {
        mockMvc
            .post("/tasks/everything") { header("Authorization", "Bearer $QUEUE_TOKEN") }
            .andExpect { status { isNotFound() } }
    }

    private companion object {
        const val QUEUE_TOKEN = "made-up-id-token-of-the-queue"
    }
}
