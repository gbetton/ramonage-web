package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.feature.auth.SignedInCustomer
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.StoredCustomer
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

@WebMvcTest(CustomerSpaceController::class)
@WithAppSecurity
class CustomerSpaceControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var customers: CustomerBook

    private val camille = UUID.randomUUID()
    private val signedIn =
        authentication(
            UsernamePasswordAuthenticationToken.authenticated(SignedInCustomer(camille), null, emptyList()),
        )

    private fun recordOf(firstName: String?) {
        val fields =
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
        every { customers.find(camille) } returns StoredCustomer(camille, fields, Instant.EPOCH, Instant.EPOCH)
    }

    private fun assertAnswers(expected: String) {
        mockMvc.get("/api/customer-space/me") { with(signedIn) }.andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives the signed-in customer their name and contact details, and nothing else of the record`() {
        recordOf("Camille")
        assertAnswers(
            """{"firstName": "Camille", "lastName": "Durand", "phone": "06 39 98 45 67", "address": "Annecy"}""",
        )
        recordOf(null)
        assertAnswers("""{"lastName": "Durand", "phone": "06 39 98 45 67", "address": "Annecy"}""")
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
