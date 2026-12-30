package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Instant
import java.util.UUID

@WebMvcTest(AppointmentRequestController::class)
@WithAppSecurity
class AppointmentRequestControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var requests: AppointmentRequests

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @Test
    fun `gives the waiting requests, with what became of each slot`() {
        val id = UUID.randomUUID()
        val customer =
            AppointmentCustomer(UUID.randomUUID(), "Hugo", "Roux", "06 39 98 00 04", "3 Rue du Lac 74940 Annecy")
        val slots = listOf(Instant.parse("2027-01-22T08:00:00Z"), Instant.parse("2027-01-20T14:00:00Z"))
        val request = AppointmentRequest(ServiceKind.entries.reversed().toSet(), slots, "Merci")
        every { requests.toAnswer() } returns
            listOf(
                RequestToAnswer(
                    WaitingAppointmentRequest(id, customer, request, Instant.parse("2026-12-21T10:00:00Z")),
                    durationMinutes = 180,
                    listOf(
                        RequestedSlot(OfferedSlot(slots.first(), 180), RequestedSlotState.TAKEN),
                        RequestedSlot(OfferedSlot(slots.last(), 180), RequestedSlotState.FREE),
                    ),
                ),
            )

        mockMvc.get(PATH) { with(admin) }.andExpect {
            status { isOk() }
            content {
                json(
                    """
                    [{
                      "id": "$id",
                      "customer": {
                        "id": "${customer.id}", "firstName": "Hugo", "lastName": "Roux",
                        "phone": "06 39 98 00 04", "address": "3 Rue du Lac 74940 Annecy"
                      },
                      "services": ["chimney-sweeping", "roof-cleaning"],
                      "slots": [
                        {"startsAt": "2027-01-22T08:00:00Z", "durationMinutes": 180, "state": "taken"},
                        {"startsAt": "2027-01-20T14:00:00Z", "durationMinutes": 180, "state": "free"}
                      ],
                      "message": "Merci",
                      "sentAt": "2026-12-21T10:00:00Z"
                    }]
                    """,
                    JsonCompareMode.STRICT,
                )
            }
        }
    }

    @Test
    fun `is only for the administrators`() {
        val customer = SignedInCustomer(UUID.randomUUID())
        val signedIn = authentication(UsernamePasswordAuthenticationToken.authenticated(customer, null, emptyList()))

        mockMvc.get(PATH).andExpect { status { isUnauthorized() } }
        mockMvc.get(PATH) { with(signedIn) }.andExpect { status { isForbidden() } }
    }

    private companion object {
        const val PATH = "/api/appointment-requests"
    }
}
