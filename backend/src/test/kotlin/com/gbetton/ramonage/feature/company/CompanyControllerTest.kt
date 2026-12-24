package com.gbetton.ramonage.feature.company

import com.gbetton.ramonage.feature.auth.SwitchedPublicSite
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put

@WebMvcTest(CompanyController::class)
@WithAppSecurity
@Import(CompanyControllerTest.InMemoryCompanySettingsStoreConfig::class)
class CompanyControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: InMemoryCompanySettingsStore,
    @Autowired private val publicSite: SwitchedPublicSite,
) {
    @TestConfiguration
    class InMemoryCompanySettingsStoreConfig {
        @Bean
        fun companySettingsStore() = InMemoryCompanySettingsStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    @BeforeEach
    fun setPhone() {
        store.save(CompanySettings(phone = "06 39 98 12 34"), by = "secretariat@example.com")
    }

    @Test
    fun `gives the phone to a visitor, without opening a session`() {
        mockMvc.get("/api/company").andExpect {
            status { isOk() }
            jsonPath("$.phone") { value("06 39 98 12 34") }
            match { assertNull(it.request.getSession(false)) }
        }
    }

    @Test
    fun `gives no phone when none is set`() {
        store.save(CompanySettings(phone = null), by = "admin@example.com")

        mockMvc.get("/api/company").andExpect {
            status { isOk() }
            jsonPath("$.phone") { doesNotExist() }
        }
    }

    @Test
    fun `changes the phone, on behalf of the administrator`() {
        mockMvc
            .put("/api/company-settings") { json(mockMvc, admin, """{"phone": " +33 6 39 98 56 78 "}""") }
            .andExpect {
                status { isOk() }
                jsonPath("$.phone") { value("+33 6 39 98 56 78") }
            }

        mockMvc.get("/api/company-settings") { with(admin) }.andExpect {
            jsonPath("$.phone") { value("+33 6 39 98 56 78") }
        }
        assertEquals("admin@example.com", store.updatedBy)
    }

    @Test
    fun `removes the phone when it is blank or missing`() {
        for (body in listOf("""{"phone": " "}""", "{}")) {
            setPhone()

            mockMvc.put("/api/company-settings") { json(mockMvc, admin, body) }.andExpect { status { isOk() } }

            assertNull(store.settings.phone, body)
        }
    }

    @Test
    fun `refuses a phone that is not a French number in its usual form`() {
        for (phone in listOf("0639981234", "06 39 98 12", "+1 212 555 0100", "Appelez-nous")) {
            mockMvc
                .put("/api/company-settings") { json(mockMvc, admin, """{"phone": "$phone"}""") }
                .andExpect { status { isBadRequest() } }
        }

        assertEquals("06 39 98 12 34", store.settings.phone)
    }

    @Test
    fun `gives nothing to a visitor while the public site is closed, but lets the administrators prepare it`() {
        publicSite.whileClosed {
            mockMvc.get("/api/company").andExpect {
                status { isUnauthorized() }
                content { string("") }
            }
            mockMvc.get("/api/company") { with(admin) }.andExpect { status { isForbidden() } }

            mockMvc
                .put("/api/company-settings") { json(mockMvc, admin, """{"phone": "06 39 98 56 78"}""") }
                .andExpect { status { isOk() } }
        }

        assertEquals("06 39 98 56 78", store.settings.phone)
    }

    @Test
    fun `lets only the administrators read and change the settings`() {
        mockMvc.get("/api/company-settings").andExpect { status { isUnauthorized() } }
    }
}
