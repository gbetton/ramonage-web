package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.api.model.SpaceCustomer
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequest
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.RequestAlreadyWaitingException
import com.gbetton.ramonage.feature.appointmentrequest.RequestAnsweredException
import com.gbetton.ramonage.feature.appointmentrequest.SlotNotOfferedException
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.availability.OfferedDay
import com.gbetton.ramonage.feature.availability.OfferedMonth
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.justRun
import io.mockk.verify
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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

@WebMvcTest(SpaceRequestController::class)
@WithAppSecurity
class SpaceRequestControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var requests: AppointmentRequests

    @MockkBean
    private lateinit var customers: CustomerBook

    @MockkBean
    private lateinit var space: SpaceCustomers

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private val slot = Instant.parse("2027-01-14T08:00:00Z")
    private val body = """{"services": ["chimney-sweeping"], "slots": [
        "2027-01-15T14:00:00+01:00", "2027-01-14T09:00:00+01:00", "2027-01-14T10:30:00+01:00"
        ]}"""

    private fun freeSlots(
        query: String,
        by: RequestPostProcessor? = signedIn,
    ) = mockMvc.get("/api/customer-space/free-slots$query") { by?.let { with(it) } }

    private fun send(
        body: String,
        by: RequestPostProcessor? = signedIn,
    ) = mockMvc.post("/api/customer-space/appointment-request") {
        by?.let { with(it) }
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun cancel(by: RequestPostProcessor? = signedIn) =
        mockMvc.delete("/api/customer-space/appointment-request") {
            by?.let { with(it) }
            with(csrf())
        }

    @Test
    fun `gives only times, the days without a free slot included`() {
        val thursday = LocalDate.of(2027, 1, 14)
        every { requests.offeredTo(camille, ServiceKind.entries.toSet(), YearMonth.of(2027, 1)) } returns
            OfferedMonth(
                firstDay = thursday,
                lastDay = LocalDate.of(2027, 4, 13),
                listOf(
                    OfferedDay(thursday, listOf(OfferedSlot(slot, 180))),
                    OfferedDay(thursday.plusDays(1), emptyList()),
                ),
            )

        freeSlots("?services=roof-cleaning&services=chimney-sweeping&month=2027-01").andExpect {
            status { isOk() }
            content {
                json(
                    """
                    {
                      "firstDay": "2027-01-14",
                      "lastDay": "2027-04-13",
                      "days": [
                        {
                          "date": "2027-01-14",
                          "slots": [{"startsAt": "2027-01-14T08:00:00Z", "endsAt": "2027-01-14T11:00:00Z"}]
                        },
                        {"date": "2027-01-15", "slots": []}
                      ]
                    }
                    """,
                    JsonCompareMode.STRICT,
                )
            }
        }
    }

    @Test
    fun `gives the first month with a free slot when none is asked for`() {
        val day = LocalDate.of(2027, 1, 14)
        every { requests.offeredTo(camille, setOf(ServiceKind.ROOF_CLEANING), null) } returns
            OfferedMonth(day, day, emptyList())

        freeSlots("?services=roof-cleaning").andExpect {
            status { isOk() }
            jsonPath("$.firstDay") { value("2027-01-14") }
        }
    }

    @Test
    fun `needs a known service, and a month if any, to give the free slots`() {
        val month = "?services=roof-cleaning&month="
        for (query in listOf("", "?services=", "?services=plumbing", "${month}2027-13", "${month}janvier")) {
            freeSlots(query).andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `sends the slots of the signed-in customer in their order, and gives what their space then shows`() {
        val request =
            AppointmentRequest(
                setOf(ServiceKind.CHIMNEY_SWEEPING),
                listOf(Instant.parse("2027-01-15T13:00:00Z"), slot, Instant.parse("2027-01-14T09:30:00Z")),
            )
        val stored = StoredCustomer(camille, camilleFields, Instant.EPOCH, Instant.EPOCH)
        justRun { requests.send(camille, request) }
        every { customers.find(camille) } returns stored
        every { space.of(stored) } returns
            SpaceCustomer("Durand", "06 12 34 56 78", "Annecy", emptySet(), false, emptySet())

        send(body).andExpect {
            status { isCreated() }
            jsonPath("$.lastName") { value("Durand") }
        }
        verify(exactly = 1) { requests.send(camille, request) }
    }

    @Test
    fun `cancels the request of the signed-in customer, and gives what their space then shows`() {
        val stored = StoredCustomer(camille, camilleFields, Instant.EPOCH, Instant.EPOCH)
        justRun { requests.cancel(camille) }
        every { customers.find(camille) } returns stored
        every { space.of(stored) } returns
            SpaceCustomer("Durand", "06 12 34 56 78", "Annecy", emptySet(), false, emptySet())

        cancel().andExpect {
            status { isOk() }
            jsonPath("$.lastName") { value("Durand") }
        }
        verify(exactly = 1) { requests.cancel(camille) }
    }

    @Test
    fun `tells that a request was answered before it was cancelled`() {
        every { requests.cancel(camille) } throws RequestAnsweredException()

        cancel().andExpect {
            status { isConflict() }
            content { json("""{"code": "request_answered"}""", JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `sends the message of the customer, up to 2000 characters`() {
        fun withMessage(length: Int) =
            """{"services": ["roof-cleaning"], "slots": ["2027-01-14T08:00:00Z"], "message": "${"a".repeat(length)}"}"""
        every { requests.send(any(), any()) } throws SlotNotOfferedException()

        send(withMessage(2001)).andExpect { status { isBadRequest() } }
        verify { requests wasNot Called }

        send(withMessage(2000))
        verify { requests.send(camille, match { it.message == "a".repeat(2000) }) }
    }

    @Test
    fun `counts a slot given twice once`() {
        val slots = "[\"2027-01-14T09:00:00+01:00\", \"2027-01-14T08:00:00Z\"]"
        every { requests.send(any(), any()) } throws SlotNotOfferedException()

        send("""{"services": ["roof-cleaning"], "slots": $slots}""")

        verify { requests.send(camille, AppointmentRequest(setOf(ServiceKind.ROOF_CLEANING), listOf(slot))) }
    }

    @Test
    fun `tells why a request is refused`() {
        for ((error, code) in listOf(
            SlotNotOfferedException() to "slot_taken",
            RequestAlreadyWaitingException() to "request_waiting",
        )) {
            every { requests.send(any(), any()) } throws error
            send(body).andExpect {
                status { isConflict() }
                content { json("""{"code": "$code"}""", JsonCompareMode.STRICT) }
            }
        }
    }

    @Test
    fun `refuses a request without a service, without a slot, or with a fourth one`() {
        val start = "\"2027-01-14T09:00:00+01:00\""
        val four = (9..12).joinToString { "\"2027-01-14T%02d:00:00+01:00\"".format(it) }
        for (invalid in listOf(
            """{"services": [], "slots": [$start]}""",
            """{"services": ["plumbing"], "slots": [$start]}""",
            """{"services": ["roof-cleaning"], "slots": []}""",
            """{"services": ["roof-cleaning"], "slots": [$four]}""",
        )) {
            send(invalid).andExpect { status { isBadRequest() } }
        }
        verify { requests wasNot Called }
    }

    @Test
    fun `answers nobody else`() {
        freeSlots("?services=roof-cleaning", by = null).andExpect { status { isUnauthorized() } }
        freeSlots("?services=roof-cleaning", by = admin).andExpect { status { isForbidden() } }
        send(body, by = null).andExpect { status { isUnauthorized() } }
        send(body, by = admin).andExpect { status { isForbidden() } }
        cancel(by = null).andExpect { status { isUnauthorized() } }
        cancel(by = admin).andExpect { status { isForbidden() } }
        verify { requests wasNot Called }
    }
}
