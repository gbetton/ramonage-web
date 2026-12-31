package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.just
import io.mockk.runs
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID

@WebMvcTest(AppointmentRequestController::class)
@WithAppSecurity
class AppointmentRequestControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var requests: AppointmentRequests

    @MockkBean
    private lateinit var answers: RequestAnswers

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val hugo =
        AppointmentCustomer(
            UUID.randomUUID(),
            "Hugo",
            "Roux",
            "06 39 98 00 04",
            "3 Rue du Lac 74940 Annecy",
            hasEmail = true,
        )

    @Test
    fun `gives the waiting requests, with what became of each slot`() {
        val id = UUID.randomUUID()
        val slots = listOf(Instant.parse("2027-01-22T08:00:00Z"), Instant.parse("2027-01-20T14:00:00Z"))
        val request = AppointmentRequest(ServiceKind.entries.reversed().toSet(), slots, "Merci")
        every { requests.toAnswer() } returns
            listOf(
                RequestToAnswer(
                    WaitingAppointmentRequest(id, hugo, request, Instant.parse("2026-12-21T10:00:00Z")),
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
                        "id": "${hugo.id}", "firstName": "Hugo", "lastName": "Roux",
                        "phone": "06 39 98 00 04", "address": "3 Rue du Lac 74940 Annecy", "hasEmail": true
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

    private fun accept(body: String = """{"startsAt": "2027-01-20T15:00:00+01:00"}""") =
        mockMvc.post("$PATH/$REQUEST_ID/acceptance") {
            with(admin)
            with(csrf())
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    @Test
    fun `accepts a slot on behalf of the administrator, and gives the appointment`() {
        val fields = AppointmentFields(hugo.id, SLOT, 60, "Merci")
        val appointment = StoredAppointment(UUID.randomUUID(), fields, hugo)
        every { answers.accept(REQUEST_ID, SLOT, "admin@example.com") } returns appointment

        accept().andExpect {
            status { isCreated() }
            jsonPath("$.id") { value(appointment.id.toString()) }
            jsonPath("$.startsAt") { value("2027-01-20T14:00:00Z") }
            jsonPath("$.notes") { value("Merci") }
        }
    }

    @Test
    fun `says why a slot is not accepted`() {
        val conflicts =
            mapOf(
                AppointmentConflictException() to "slot_taken",
                SlotStartedException() to "slot_taken",
                RequestNotWaitingException() to "not_waiting",
            )
        for ((failure, code) in conflicts) {
            every { answers.accept(any(), any(), any()) } throws failure
            accept().andExpect {
                status { isConflict() }
                jsonPath("$.code") { value(code) }
            }
        }

        every { answers.accept(any(), any(), any()) } throws UnknownRequestException(REQUEST_ID)
        accept().andExpect { status { isNotFound() } }
        every { answers.accept(any(), any(), any()) } throws SlotNotAskedException()
        accept().andExpect { status { isBadRequest() } }
        accept("{}").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `refuses a request on behalf of the administrator, unless it no longer waits`() {
        val refuse = {
            mockMvc.post("$PATH/$REQUEST_ID/refusal") {
                with(admin)
                with(csrf())
            }
        }
        every { answers.refuse(REQUEST_ID, "admin@example.com") } just runs
        refuse().andExpect { status { isNoContent() } }

        every { answers.refuse(any(), any()) } throws RequestNotWaitingException()
        refuse().andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("not_waiting") }
        }
        every { answers.refuse(any(), any()) } throws UnknownRequestException(REQUEST_ID)
        refuse().andExpect { status { isNotFound() } }
    }

    @Test
    fun `is only for the administrators`() {
        val customer = SignedInCustomer(UUID.randomUUID())
        val signedIn = authentication(UsernamePasswordAuthenticationToken.authenticated(customer, null, emptyList()))

        mockMvc.get(PATH).andExpect { status { isUnauthorized() } }
        mockMvc.get(PATH) { with(signedIn) }.andExpect { status { isForbidden() } }
        for (answer in listOf("acceptance", "refusal")) {
            mockMvc
                .post("$PATH/$REQUEST_ID/$answer") {
                    with(signedIn)
                    with(csrf())
                }.andExpect { status { isForbidden() } }
        }
    }

    private companion object {
        const val PATH = "/api/appointment-requests"
        val REQUEST_ID: UUID = UUID.randomUUID()
        val SLOT: Instant = Instant.parse("2027-01-20T14:00:00Z")
    }
}
