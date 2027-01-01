package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.address.AddressSearch
import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.address.SuggestedAddress
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.CustomerVisits
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequests
import com.gbetton.ramonage.feature.appointmentrequest.RequestState
import com.gbetton.ramonage.feature.appointmentrequest.ShownRequest
import com.gbetton.ramonage.feature.auth.AttemptsRepeated
import com.gbetton.ramonage.feature.auth.LimitedAttempt
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.availability.OfferedSlot
import com.gbetton.ramonage.feature.customer.CustomerAppointmentPlannedException
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.CustomerPhoneUsedException
import com.gbetton.ramonage.feature.customer.HeatingSystem
import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.services.ServiceKind
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import org.springframework.test.web.servlet.request
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.time.Instant
import java.util.UUID

@WebMvcTest(CustomerSpaceController::class)
@WithAppSecurity
@Import(SpaceCustomers::class, PhoneChangeLimit::class)
@ExtendWith(OutputCaptureExtension::class)
@RecordApplicationEvents
class CustomerSpaceControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var customers: CustomerBook

    @MockkBean
    private lateinit var appointments: AppointmentBook

    @MockkBean
    private lateinit var addresses: AddressSearch

    @MockkBean
    private lateinit var requests: AppointmentRequests

    // Another one for each test, as the count of the changes outlasts it.
    private val camille = UUID.randomUUID()
    private val signedIn = customer(camille)

    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @BeforeEach
    fun noRequest() {
        every { requests.shownTo(any()) } returns null
        every { customers.find(any()) } returns stored(fields("Camille"))
    }

    private fun customer(id: UUID) =
        authentication(UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(id), null, emptyList()))

    private fun fields(firstName: String?) =
        CustomerFields(
            firstName = firstName,
            lastName = "Durand",
            phone = "06 39 98 45 67",
            email = "camille@example.com",
            address = "Annecy",
            notes = "Chien dans le jardin",
            inserts = emptySet(),
            fluePipe = false,
            heatingSystems = emptySet(),
        )

    private fun stored(fields: CustomerFields) = StoredCustomer(camille, fields, Instant.EPOCH, Instant.EPOCH)

    private fun assertAnswers(expected: String) {
        mockMvc.get("/api/customer-space/me") { with(signedIn) }.andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives the signed-in customer what their space shows, and nothing else of the record`() {
        val equipped =
            fields("Camille").copy(
                inserts = linkedSetOf(Insert.OIL, Insert.WOOD),
                fluePipe = true,
                heatingSystems = linkedSetOf(HeatingSystem.OPEN_FIREPLACE, HeatingSystem.WOOD_STOVE),
            )
        every { customers.find(camille) } returns stored(equipped)
        every { appointments.visitsOf(camille) } returns
            CustomerVisits(
                next = appointmentOf(camille, "2027-01-14T08:00:00Z", ServiceKind.entries.reversed().toSet()),
                past =
                    listOf(
                        appointmentOf(camille, "2026-01-13T13:00:00Z", setOf(ServiceKind.CHIMNEY_SWEEPING)),
                        appointmentOf(camille, "2025-01-16T09:00:00Z", setOf(ServiceKind.ROOF_CLEANING)),
                    ),
            )
        assertAnswers(
            """
            {
              "firstName": "Camille", "lastName": "Durand", "phone": "06 39 98 45 67",
              "email": "camille@example.com", "address": "Annecy",
              "inserts": ["wood", "oil"], "fluePipe": true, "heatingSystems": ["wood-stove", "open-fireplace"],
              "nextAppointment": {
                "startsAt": "2027-01-14T08:00:00Z", "services": ["chimney-sweeping", "roof-cleaning"]
              },
              "lastAppointment": {"startsAt": "2026-01-13T13:00:00Z", "services": ["chimney-sweeping"]}
            }
            """,
        )
    }

    @Test
    fun `gives a record with nothing optional`() {
        every { customers.find(camille) } returns stored(fields(null).copy(email = null))
        every { appointments.visitsOf(camille) } returns CustomerVisits(next = null, past = emptyList())
        assertAnswers(
            """
            {
              "lastName": "Durand", "phone": "06 39 98 45 67",
              "address": "Annecy",
              "inserts": [], "fluePipe": false, "heatingSystems": []
            }
            """,
        )
    }

    @Test
    fun `gives the last request of the customer, waiting or refused`() {
        val slots = listOf("2027-01-15T13:00:00Z", "2027-01-14T08:00:00Z").map { OfferedSlot(Instant.parse(it), 180) }
        every { customers.find(camille) } returns stored(fields(null))
        every { appointments.visitsOf(camille) } returns CustomerVisits(next = null, past = emptyList())
        for (state in listOf(RequestState.WAITING, RequestState.REFUSED)) {
            every { requests.shownTo(camille) } returns
                ShownRequest(state, ServiceKind.entries.toSet(), slots, "<b>Merci</b>")
            assertAnswers(
                """
                {
                  "lastName": "Durand", "phone": "06 39 98 45 67",
                  "email": "camille@example.com", "address": "Annecy",
                  "inserts": [], "fluePipe": false, "heatingSystems": [],
                  "appointmentRequest": {
                    "state": "${state.value}", "services": ["chimney-sweeping", "roof-cleaning"],
                    "slots": [
                      {"startsAt": "2027-01-15T13:00:00Z", "endsAt": "2027-01-15T16:00:00Z"},
                      {"startsAt": "2027-01-14T08:00:00Z", "endsAt": "2027-01-14T11:00:00Z"}
                    ],
                    "message": "<b>Merci</b>"
                  }
                }
                """,
            )
        }
    }

    @Test
    fun `changes how to reach the signed-in customer, and gives what their space then shows`() {
        val changed = stored(fields("Camille").copy(phone = "04 50 11 22 33", address = "Thônes"))
        every {
            customers.updateContactDetails(camille, "04 50 11 22 33", "Thônes", Author.Customer)
        } returns changed
        every { appointments.visitsOf(camille) } returns CustomerVisits(next = null, past = emptyList())

        change("contact-details", """{"phone": "04 50 11 22 33", "address": "Thônes"}""").andExpect {
            status { isOk() }
            content {
                json(
                    """
                    {
                      "firstName": "Camille", "lastName": "Durand", "phone": "04 50 11 22 33",
                      "email": "camille@example.com", "address": "Thônes",
                      "inserts": [], "fluePipe": false, "heatingSystems": []
                    }
                    """,
                    JsonCompareMode.STRICT,
                )
            }
        }
    }

    @Test
    fun `refuses contact details that are not valid`() {
        every { customers.updateContactDetails(any(), any(), any(), any()) } throws InvalidCustomerException("phone")

        for (body in listOf("""{"phone": "04 50", "address": "Thônes"}""", """{"phone": "04 50 11 22 33"}""")) {
            change("contact-details", body).andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `refuses the phone of another customer, without telling whose it is`() {
        every { customers.updateContactDetails(any(), any(), any(), any()) } throws
            CustomerPhoneUsedException(stored(fields("Paul")))

        change("contact-details", """{"phone": "04 50 11 22 33", "address": "Thônes"}""").andExpect {
            status { isConflict() }
            content { json("""{"code": "phone_used"}""", JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `refuses another address while an appointment is planned, and says why`() {
        every { customers.updateContactDetails(any(), any(), any(), any()) } throws
            CustomerAppointmentPlannedException(camille)

        change("contact-details", """{"phone": "04 50 11 22 33", "address": "Thônes"}""").andExpect {
            status { isConflict() }
            content { json("""{"code": "appointment_planned"}""", JsonCompareMode.STRICT) }
        }
    }

    private fun phoneChange(
        client: String,
        by: RequestPostProcessor = signedIn,
        phone: String = "04 50 11 22 33",
    ) = change("contact-details", """{"phone": "$phone", "address": "Thônes"}""", by, client)

    private fun acceptChanges() {
        every { customers.updateContactDetails(any(), any(), any(), any()) } returns stored(fields("Camille"))
        every { appointments.visitsOf(any()) } returns CustomerVisits(next = null, past = emptyList())
    }

    @Test
    fun `refuses too many phone numbers from a customer, free or used, whatever the network address`() {
        acceptChanges()
        repeat(PhoneChangeLimit.MAX_BY_CUSTOMER - 1) {
            phoneChange("198.51.100.$it").andExpect { status { isOk() } }
        }
        every { customers.updateContactDetails(any(), any(), any(), any()) } throws
            CustomerPhoneUsedException(stored(fields("Paul")))
        phoneChange("198.51.100.90").andExpect { status { isConflict() } }

        phoneChange("198.51.100.91").andExpect { status { isTooManyRequests() } }

        verify(exactly = PhoneChangeLimit.MAX_BY_CUSTOMER) {
            customers.updateContactDetails(any(), any(), any(), any())
        }
    }

    @Test
    fun `still changes the address alone beyond the limit of the phone numbers`() {
        acceptChanges()
        repeat(PhoneChangeLimit.MAX_BY_CUSTOMER + 1) { phoneChange("198.51.100.92") }

        phoneChange("198.51.100.92", phone = "06 39 98 45 67").andExpect { status { isOk() } }
    }

    @Test
    fun `refuses too many phone numbers from a network address, then tells of it once without the numbers`(
        events: ApplicationEvents,
        output: CapturedOutput,
    ) {
        acceptChanges()
        repeat(PhoneChangeLimit.MAX_BY_CLIENT) {
            phoneChange("203.0.113.7", by = customer(UUID.randomUUID())).andExpect { status { isOk() } }
        }
        phoneChange("203.0.113.7").andExpect { status { isTooManyRequests() } }
        assertEquals(0, events.stream(AttemptsRepeated::class.java).count())

        repeat(PhoneChangeLimit.MAX_BY_CLIENT * 2) { phoneChange("203.0.113.7") }

        assertEquals(
            listOf(AttemptsRepeated(LimitedAttempt.PHONE_CHANGE, "203.0.113.7", camille)),
            events.stream(AttemptsRepeated::class.java).toList(),
        )
        assertFalse(output.all.contains("04 50 11 22 33"))
    }

    @Test
    fun `changes the installation of the signed-in customer`() {
        val changed = fields("Camille").copy(inserts = setOf(Insert.GAS), heatingSystems = setOf(HeatingSystem.CESA))
        every {
            customers.updateInstallation(camille, setOf(Insert.GAS), false, setOf(HeatingSystem.CESA), Author.Customer)
        } returns stored(changed)
        every { appointments.visitsOf(camille) } returns CustomerVisits(next = null, past = emptyList())

        change("installation", """{"inserts": ["gas"], "fluePipe": false, "heatingSystems": ["cesa"]}""").andExpect {
            status { isOk() }
            jsonPath("$.inserts[0]") { value("gas") }
            jsonPath("$.heatingSystems[0]") { value("cesa") }
        }
    }

    @Test
    fun `refuses an installation that is not complete, or with an unknown appliance`() {
        for (body in listOf(
            """{"inserts": [], "heatingSystems": []}""",
            """{"inserts": ["coal"], "fluePipe": false, "heatingSystems": []}""",
        )) {
            change("installation", body).andExpect { status { isBadRequest() } }
        }
    }

    private fun suggest(
        text: String,
        by: RequestPostProcessor? = signedIn,
    ) = mockMvc.get("/api/customer-space/addresses") {
        by?.let { with(it) }
        param("q", text)
    }

    @Test
    fun `suggests addresses to the signed-in customer`() {
        every { addresses.suggest("12 rue des lilas") } returns
            listOf(SuggestedAddress("12 Rue des Lilas 74000 Annecy", "12 Rue des Lilas", "74000", "Annecy"))

        suggest("12 rue des lilas").andExpect {
            status { isOk() }
            content {
                json(
                    """
                    [{
                      "label": "12 Rue des Lilas 74000 Annecy", "street": "12 Rue des Lilas",
                      "postcode": "74000", "city": "Annecy"
                    }]
                    """,
                    JsonCompareMode.STRICT,
                )
            }
        }
    }

    @Test
    fun `suggests no address when the service fails, for a text too long, nor to anybody else`() {
        every { addresses.suggest(any()) } throws AddressServiceException(IllegalStateException("timeout"))

        suggest("12 rue des lilas").andExpect { status { isBadGateway() } }
        suggest("a".repeat(201)).andExpect { status { isBadRequest() } }
        suggest("12 rue des lilas", by = null).andExpect { status { isUnauthorized() } }
        suggest("12 rue des lilas", by = admin).andExpect { status { isForbidden() } }
        verify(exactly = 1) { addresses.suggest(any()) }
    }

    @Test
    fun `lets nobody else change a record`() {
        val body = """{"phone": "04 50 11 22 33", "address": "Thônes"}"""

        change("contact-details", body, by = null).andExpect { status { isUnauthorized() } }
        change("contact-details", body, by = admin).andExpect { status { isForbidden() } }
        change("installation", "{}", by = null).andExpect { status { isUnauthorized() } }
        change("installation", "{}", by = admin).andExpect { status { isForbidden() } }
        verify { customers wasNot Called }
    }

    private fun change(
        path: String,
        body: String,
        by: RequestPostProcessor? = signedIn,
        client: String? = null,
    ) = mockMvc.put("/api/customer-space/$path") {
        by?.let { with(it) }
        client?.let { header("X-Forwarded-For", it) }
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `has no route to change the whole record`() {
        for (method in listOf(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            mockMvc
                .request(method, "/api/customer-space/me") {
                    with(signedIn)
                    with(csrf())
                }.andExpect { status { isMethodNotAllowed() } }
        }
    }

    @Test
    fun `answers nobody else`() {
        mockMvc.get("/api/customer-space/me").andExpect { status { isUnauthorized() } }
        mockMvc
            .get("/api/customer-space/me") {
                with(admin)
            }.andExpect { status { isForbidden() } }
    }
}
