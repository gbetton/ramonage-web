package com.gbetton.ramonage.feature.waiting

import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequestStore
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.callback.CallbackRequestStore
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@WebMvcTest(WaitingCountController::class)
@WithAppSecurity
class WaitingCountControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var callbackRequests: CallbackRequestStore

    @MockkBean
    private lateinit var appointmentRequests: AppointmentRequestStore

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @Test
    fun `counts the requests of each kind that wait`() {
        every { callbackRequests.countToHandle() } returns 1
        every { appointmentRequests.countWaiting() } returns 3

        mockMvc.get(PATH) { with(admin) }.andExpect {
            status { isOk() }
            content { json("""{"callbackRequests": 1, "appointmentRequests": 3}""", JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `is only for the administrators`() {
        mockMvc.get(PATH).andExpect { status { isUnauthorized() } }
    }

    private companion object {
        const val PATH = "/api/waiting-counts"
    }
}
