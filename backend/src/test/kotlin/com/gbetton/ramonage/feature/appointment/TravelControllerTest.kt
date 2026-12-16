package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.location.Route
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Instant
import java.util.UUID

@WebMvcTest(TravelController::class)
@WithAppSecurity
class TravelControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var travels: TravelsToNext

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }
    private val from = Instant.parse("2026-12-06T23:00:00Z")
    private val to = Instant.parse("2026-12-13T23:00:00Z")

    @Test
    fun `gives the road from each appointment to the next one, rounded`() {
        val appointmentId = UUID.fromString("0f8e2d7a-4b1c-4e9d-8a6f-3c2b1a0d9e8f")
        every { travels.between(from, to) } returns listOf(appointmentId to Route(9362.5, 1724.4))

        mockMvc
            .get("/api/appointments/travels") {
                with(admin)
                param("from", "2026-12-07T00:00:00+01:00")
                param("to", "2026-12-14T00:00:00+01:00")
            }.andExpect {
                status { isOk() }
                content {
                    json(
                        """[{"appointmentId": "$appointmentId", "meters": 9363, "seconds": 1724}]""",
                        JsonCompareMode.STRICT,
                    )
                }
            }
    }

    @Test
    fun `refuses a period that is not valid`() {
        every { travels.between(any(), any()) } throws InvalidAppointmentException("period")

        mockMvc
            .get("/api/appointments/travels") {
                with(admin)
                param("from", "2026-12-14T00:00:00+01:00")
                param("to", "2026-12-07T00:00:00+01:00")
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `refuses anyone not signed in`() {
        mockMvc
            .get("/api/appointments/travels") {
                param("from", "2026-12-07T00:00:00+01:00")
                param("to", "2026-12-14T00:00:00+01:00")
            }.andExpect { status { isUnauthorized() } }
    }
}
