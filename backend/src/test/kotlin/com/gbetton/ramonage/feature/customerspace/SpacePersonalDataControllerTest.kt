package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequest
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.RequestState
import com.gbetton.ramonage.feature.appointmentrequest.SentAppointmentRequest
import com.gbetton.ramonage.feature.appointmentrequest.StoredAppointmentRequest
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.callback.CallbackRequest
import com.gbetton.ramonage.feature.callback.CustomerCallbackRequests
import com.gbetton.ramonage.feature.callback.StoredCallbackRequest
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.HeatingSystem
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customeraccount.CustomerSignInDates
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.time.Instant
import java.util.UUID

@WebMvcTest(SpacePersonalDataController::class)
@WithAppSecurity
class SpacePersonalDataControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    // Strict mocks: reading anything of another customer fails the test.
    @MockkBean
    private lateinit var customers: CustomerBook

    @MockkBean
    private lateinit var appointments: AppointmentBook

    @MockkBean
    private lateinit var requests: AppointmentRequests

    @MockkBean
    private lateinit var callbacks: CustomerCallbackRequests

    @MockkBean
    private lateinit var signIns: CustomerSignInDates

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )
    private val equipped =
        CustomerFields(
            firstName = "Camille",
            lastName = "Durand",
            phone = "06 39 98 45 67",
            email = "camille@example.com",
            address = "Annecy",
            notes = "Chien dans le jardin",
            inserts = linkedSetOf(Insert.OIL, Insert.WOOD),
            fluePipe = true,
            heatingSystems = setOf(HeatingSystem.WOOD_STOVE),
        )
    private val visits =
        listOf(
            appointmentOf(camille, "2027-01-14T08:00:00Z", ServiceKind.entries.reversed().toSet()),
            appointmentOf(camille, "2026-01-13T13:00:00Z"),
        )
    private val accepted =
        SentAppointmentRequest(
            StoredAppointmentRequest(
                AppointmentRequest(
                    setOf(ServiceKind.ROOF_CLEANING),
                    listOf(Instant.parse("2027-01-20T13:30:00Z"), Instant.parse("2027-01-14T08:00:00Z")),
                    "Le portail est au fond.",
                ),
                RequestState.ACCEPTED,
            ),
            sentAt = Instant.parse("2026-12-20T17:00:00Z"),
        )
    private val callback =
        StoredCallbackRequest(
            UUID.randomUUID(),
            CallbackRequest(
                setOf(ServiceKind.CHIMNEY_SWEEPING),
                setOf(Insert.WOOD),
                lastName = "Durand",
                firstName = "Camille",
                phone = "06 39 98 45 67",
                town = "Annecy",
            ),
            sentAt = Instant.parse("2026-11-20T17:30:00Z"),
            customerId = camille,
        )
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun personalData(by: RequestPostProcessor? = signedIn) =
        mockMvc.get("/api/customer-space/personal-data") { by?.let { with(it) } }

    private fun assertAnswers(expected: String) {
        personalData().andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    private fun keep(fields: CustomerFields) {
        every { customers.find(camille) } returns StoredCustomer(camille, fields, Instant.EPOCH, Instant.EPOCH)
    }

    @Test
    fun `gives all that is kept about the signed-in customer, the notes included`() {
        keep(equipped)
        every { appointments.ofCustomer(camille) } returns visits
        every { requests.sentBy(camille) } returns listOf(accepted)
        every { callbacks.of(camille) } returns listOf(callback)
        every { signIns.lastSignIn(camille) } returns Instant.parse("2027-01-01T19:10:00Z")

        assertAnswers(
            """
            {
              "firstName": "Camille",
              "lastName": "Durand",
              "phone": "06 39 98 45 67",
              "email": "camille@example.com",
              "address": "Annecy",
              "inserts": ["wood", "oil"],
              "fluePipe": true,
              "heatingSystems": ["wood-stove"],
              "notes": "Chien dans le jardin",
              "appointments": [
                {
                  "startsAt": "2027-01-14T08:00:00Z",
                  "endsAt": "2027-01-14T09:00:00Z",
                  "services": ["chimney-sweeping", "roof-cleaning"],
                  "notes": "Prévoir l'échelle"
                },
                {
                  "startsAt": "2026-01-13T13:00:00Z",
                  "endsAt": "2026-01-13T14:00:00Z",
                  "services": ["chimney-sweeping"],
                  "notes": "Prévoir l'échelle"
                }
              ],
              "appointmentRequests": [
                {
                  "sentAt": "2026-12-20T17:00:00Z",
                  "state": "accepted",
                  "services": ["roof-cleaning"],
                  "slots": ["2027-01-20T13:30:00Z", "2027-01-14T08:00:00Z"],
                  "message": "Le portail est au fond."
                }
              ],
              "callbackRequests": [
                {
                  "sentAt": "2026-11-20T17:30:00Z",
                  "services": ["chimney-sweeping"],
                  "inserts": ["wood"],
                  "lastName": "Durand",
                  "firstName": "Camille",
                  "phone": "06 39 98 45 67",
                  "town": "Annecy"
                }
              ],
              "lastSignInAt": "2027-01-01T19:10:00Z"
            }
            """,
        )
    }

    @Test
    fun `leaves out what the record does not have`() {
        keep(CustomerFields(null, "Durand", "06 39 98 45 67", null, "Annecy", null, emptySet(), false, emptySet()))
        every { appointments.ofCustomer(camille) } returns emptyList()
        every { requests.sentBy(camille) } returns emptyList()
        every { callbacks.of(camille) } returns emptyList()
        every { signIns.lastSignIn(camille) } returns null

        assertAnswers(
            """
            {
              "lastName": "Durand",
              "phone": "06 39 98 45 67",
              "address": "Annecy",
              "inserts": [],
              "fluePipe": false,
              "heatingSystems": [],
              "appointments": [],
              "appointmentRequests": [],
              "callbackRequests": []
            }
            """,
        )
    }

    @Test
    fun `answers nobody else`() {
        personalData(by = null).andExpect { status { isUnauthorized() } }
        personalData(by = admin).andExpect { status { isForbidden() } }
        verify { listOf(customers, appointments, requests, callbacks, signIns) wasNot Called }
    }
}
