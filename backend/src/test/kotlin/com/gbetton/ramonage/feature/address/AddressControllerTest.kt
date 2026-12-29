package com.gbetton.ramonage.feature.address

import com.gbetton.ramonage.feature.auth.ClientLimitFilter
import com.gbetton.ramonage.feature.auth.SwitchedPublicSite
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertNull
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
    @Autowired private val publicSite: SwitchedPublicSite,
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
    fun `suggests towns to a visitor, without opening a session`() {
        every { addresses.suggestTowns("anne") } returns listOf(SuggestedTown("Annecy", "74"))

        mockMvc.get("/api/towns") { param("q", "anne") }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0].label") { value("Annecy (74)") }
            jsonPath("$[0].name") { value("Annecy") }
            jsonPath("$[0].department") { value("74") }
            match { assertNull(it.request.getSession(false)) }
        }
    }

    @Test
    fun `answers 502 when the towns cannot be asked, and refuses a text too long`() {
        every { addresses.suggestTowns(any()) } throws AddressServiceException(IllegalStateException("timeout"))

        mockMvc.get("/api/towns") { param("q", "anne") }.andExpect { status { isBadGateway() } }
        mockMvc.get("/api/towns") { param("q", "a".repeat(101)) }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `answers 429 to a visitor beyond the limit, without asking for the towns`() {
        every { addresses.suggestTowns("anne") } returns emptyList()
        repeat(ClientLimitFilter.MAX_PLACE_SEARCHES) { searchTowns("198.51.100.1").andExpect { status { isOk() } } }

        searchTowns("198.51.100.1").andExpect { status { isTooManyRequests() } }

        verify(exactly = ClientLimitFilter.MAX_PLACE_SEARCHES) { addresses.suggestTowns(any()) }
        searchTowns("198.51.100.2").andExpect { status { isOk() } }
    }

    @Test
    fun `suggests no towns while the public site is closed, and still suggests addresses to the administrators`() {
        every { addresses.suggest(any()) } returns emptyList()

        publicSite.whileClosed {
            searchTowns("198.51.100.3").andExpect { status { isUnauthorized() } }
            verify { addresses wasNot Called }

            mockMvc
                .get("/api/addresses") {
                    with(admin)
                    param("q", "12 rue des lilas")
                }.andExpect { status { isOk() } }
        }
    }

    private fun searchTowns(address: String) =
        mockMvc.get("/api/towns") {
            header("X-Forwarded-For", address)
            param("q", "anne")
        }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/addresses") { param("q", "12 rue des lilas") }.andExpect { status { isUnauthorized() } }
    }
}
