package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID

@WebMvcTest(CalendarSyncController::class)
@WithAppSecurity
class CalendarSyncControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean(relaxUnitFun = true)
    private lateinit var queue: CalendarSyncQueue

    @MockkBean
    private lateinit var history: CalendarSyncHistory

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }
    private val id = UUID.randomUUID()

    private fun retry() =
        mockMvc.post("/api/appointments/$id/calendar-sync") {
            with(admin)
            with(csrf())
        }

    @Test
    fun `sends again an appointment that failed, on behalf of whoever asks`() {
        every { history.hasFailed(id) } returns true

        retry().andExpect { status { isAccepted() } }

        verify { queue.retry(id, "admin@example.com") }
    }

    @Test
    fun `has nothing to send again without a failure`() {
        every { history.hasFailed(id) } returns false

        retry().andExpect { status { isNotFound() } }

        verify(exactly = 0) { queue.retry(any(), any()) }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc
            .post("/api/appointments/$id/calendar-sync") { with(csrf()) }
            .andExpect { status { isUnauthorized() } }
    }
}
