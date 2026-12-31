package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.CustomerVisits
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.util.UUID

@WebMvcTest(SpaceVisitController::class)
@WithAppSecurity
@Import(SpaceCustomers::class)
class SpaceVisitControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var appointments: AppointmentBook

    @MockkBean
    private lateinit var requests: AppointmentRequests

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun pastAppointments(by: RequestPostProcessor? = signedIn) =
        mockMvc.get("/api/customer-space/past-appointments") { by?.let { with(it) } }

    private fun assertAnswers(expected: String) {
        pastAppointments().andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives the past appointments of the signed-in customer only, without the next one nor the notes`() {
        every { appointments.visitsOf(camille) } returns
            CustomerVisits(
                next = appointmentOf(camille, "2027-01-14T08:00:00Z"),
                past =
                    listOf(
                        appointmentOf(camille, "2026-01-13T13:00:00Z", ServiceKind.entries.reversed().toSet()),
                        appointmentOf(camille, "2025-01-16T09:00:00Z"),
                    ),
            )

        assertAnswers(
            """
            [
              {"startsAt": "2026-01-13T13:00:00Z", "services": ["chimney-sweeping", "roof-cleaning"]},
              {"startsAt": "2025-01-16T09:00:00Z", "services": ["chimney-sweeping"]}
            ]
            """,
        )
    }

    @Test
    fun `gives an empty list to a customer without a past appointment`() {
        every { appointments.visitsOf(camille) } returns
            CustomerVisits(next = appointmentOf(camille, "2027-01-14T08:00:00Z"), past = emptyList())

        assertAnswers("[]")
    }

    @Test
    fun `answers nobody else`() {
        pastAppointments(by = null).andExpect { status { isUnauthorized() } }
        pastAppointments(by = admin).andExpect { status { isForbidden() } }
        verify { listOf(appointments, requests) wasNot Called }
    }
}
