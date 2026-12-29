package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.CustomerVisits
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.HeatingSystem
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request
import java.time.Instant
import java.util.UUID

@WebMvcTest(CustomerSpaceController::class)
@WithAppSecurity
class CustomerSpaceControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var customers: CustomerBook

    @MockkBean
    private lateinit var appointments: AppointmentBook

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )

    private fun recordOf(
        firstName: String?,
        inserts: Set<Insert> = emptySet(),
        fluePipe: Boolean = false,
        heatingSystems: Set<HeatingSystem> = emptySet(),
    ) {
        val fields =
            CustomerFields(
                firstName = firstName,
                lastName = "Durand",
                phone = "06 39 98 45 67",
                email = "camille@example.com",
                address = "Annecy",
                notes = "Chien dans le jardin",
                inserts = inserts,
                fluePipe = fluePipe,
                heatingSystems = heatingSystems,
            )
        every { customers.find(camille) } returns StoredCustomer(camille, fields, Instant.EPOCH, Instant.EPOCH)
    }

    private fun appointmentAt(startsAt: String) =
        StoredAppointment(
            id = UUID.randomUUID(),
            fields = AppointmentFields(camille, Instant.parse(startsAt), 60, notes = "Prévoir l'échelle"),
            customer = AppointmentCustomer(camille, "Camille", "Durand", "06 39 98 45 67", "Annecy"),
        )

    private fun assertAnswers(expected: String) {
        mockMvc.get("/api/customer-space/me") { with(signedIn) }.andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives the signed-in customer what their space shows, and nothing else of the record`() {
        recordOf(
            "Camille",
            inserts = linkedSetOf(Insert.OIL, Insert.WOOD),
            fluePipe = true,
            heatingSystems = linkedSetOf(HeatingSystem.OPEN_FIREPLACE, HeatingSystem.WOOD_STOVE),
        )
        every { appointments.visitsOf(camille) } returns
            CustomerVisits(
                next = appointmentAt("2027-01-14T08:00:00Z"),
                last = appointmentAt("2026-01-13T13:00:00Z"),
            )
        assertAnswers(
            """
            {
              "firstName": "Camille", "lastName": "Durand", "phone": "06 39 98 45 67", "address": "Annecy",
              "inserts": ["wood", "oil"], "fluePipe": true, "heatingSystems": ["wood-stove", "open-fireplace"],
              "nextAppointment": {"startsAt": "2027-01-14T08:00:00Z"},
              "lastAppointment": {"startsAt": "2026-01-13T13:00:00Z"}
            }
            """,
        )
    }

    @Test
    fun `gives a record with nothing optional`() {
        recordOf(null)
        every { appointments.visitsOf(camille) } returns CustomerVisits(next = null, last = null)
        assertAnswers(
            """
            {
              "lastName": "Durand", "phone": "06 39 98 45 67", "address": "Annecy",
              "inserts": [], "fluePipe": false, "heatingSystems": []
            }
            """,
        )
    }

    @Test
    fun `has no route to change the record`() {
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
                with(oidcLogin().idToken { it.claim("email", "admin@example.com") })
            }.andExpect { status { isForbidden() } }
    }
}
