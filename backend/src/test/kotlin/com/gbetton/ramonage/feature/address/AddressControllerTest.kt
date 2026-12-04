package com.gbetton.ramonage.feature.address

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@WebMvcTest(AddressController::class)
@WithAppSecurity
class AddressControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var addresses: AddressSearch

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @Test
    fun `suggests addresses`() {
        every { addresses.suggest("12 rue des lilas") } returns
            listOf(SuggestedAddress("12 Rue des Lilas 74000 Annecy", "12 Rue des Lilas", "74000", "Annecy"))

        mockMvc
            .get("/api/addresses") {
                with(admin)
                param("q", "12 rue des lilas")
            }.andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(1) }
                jsonPath("$[0].label") { value("12 Rue des Lilas 74000 Annecy") }
                jsonPath("$[0].street") { value("12 Rue des Lilas") }
                jsonPath("$[0].postcode") { value("74000") }
                jsonPath("$[0].city") { value("Annecy") }
            }
    }

    @Test
    fun `answers 502 when the address service fails`() {
        every { addresses.suggest(any()) } throws AddressServiceException(IllegalStateException("timeout"))

        mockMvc
            .get("/api/addresses") {
                with(admin)
                param("q", "12 rue des lilas")
            }.andExpect { status { isBadGateway() } }
    }

    @Test
    fun `refuses a text too long`() {
        mockMvc
            .get("/api/addresses") {
                with(admin)
                param("q", "a".repeat(201))
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/addresses") { param("q", "12 rue des lilas") }.andExpect { status { isUnauthorized() } }
    }
}
