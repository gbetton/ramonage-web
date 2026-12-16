package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@WebMvcTest(NextAppointmentController::class)
@WithAppSecurity
class NextAppointmentControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired controller: NextAppointmentController,
) {
    @MockkBean
    private lateinit var nextAppointments: NextAppointments

    private val now = Instant.parse("2026-12-07T10:00:00Z")

    init {
        controller.clock = Clock.fixed(now, ZoneOffset.UTC)
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @Test
    fun `gives the next appointment of each customer that has one, from now on`() {
        val customerId = UUID.fromString("7c2f3c1e-1d3a-4c55-9d8e-0a1b2c3d4e5f")
        val appointmentId = UUID.fromString("0f8e2d7a-4b1c-4e9d-8a6f-3c2b1a0d9e8f")
        every { nextAppointments.from(now) } returns
            mapOf(customerId to AppointmentDate(appointmentId, Instant.parse("2026-12-10T13:30:00Z")))

        mockMvc.get("/api/customers/next-appointments") { with(admin) }.andExpect {
            status { isOk() }
            content {
                json(
                    """
                    [{"customerId": "$customerId",
                      "appointment": {"id": "$appointmentId", "startsAt": "2026-12-10T13:30:00Z"}}]
                    """,
                    JsonCompareMode.STRICT,
                )
            }
        }
    }

    @Test
    fun `refuses anyone not signed in`() {
        mockMvc.get("/api/customers/next-appointments").andExpect { status { isUnauthorized() } }
    }
}
