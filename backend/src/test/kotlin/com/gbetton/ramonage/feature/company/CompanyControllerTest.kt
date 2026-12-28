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
    fun setSettings() {
        store.save(
            CompanySettings(phone = "06 39 98 12 34", email = "contact@example.com"),
            by = "secretariat@example.com",
        )
    }

    @Test
    fun `gives the phone and the address to a visitor, without opening a session`() {
        mockMvc.get("/api/company").andExpect {
            status { isOk() }
            jsonPath("$.phone") { value("06 39 98 12 34") }
            jsonPath("$.email") { value("contact@example.com") }
            match { assertNull(it.request.getSession(false)) }
        }
    }

    @Test
    fun `gives neither the phone nor the address when none is set`() {
        store.save(CompanySettings(phone = null, email = null), by = "admin@example.com")

        mockMvc.get("/api/company").andExpect {
            status { isOk() }
            jsonPath("$.phone") { doesNotExist() }
            jsonPath("$.email") { doesNotExist() }
        }
    }

    @Test
    fun `changes the phone and the address, on behalf of the administrator`() {
        mockMvc
            .put("/api/company-settings") {
                json(mockMvc, admin, """{"phone": " +33 6 39 98 56 78 ", "email": " Bonjour@Example.com "}""")
            }.andExpect {
                status { isOk() }
                jsonPath("$.phone") { value("+33 6 39 98 56 78") }
            }

        mockMvc.get("/api/company-settings") { with(admin) }.andExpect {
            jsonPath("$.phone") { value("+33 6 39 98 56 78") }
            jsonPath("$.email") { value("bonjour@example.com") }
        }
        assertEquals("admin@example.com", store.updatedBy)
    }

    @Test
    fun `removes the phone and the address when they are blank or missing`() {
        for (body in listOf("""{"phone": " ", "email": " "}""", "{}")) {
            setSettings()

            mockMvc.put("/api/company-settings") { json(mockMvc, admin, body) }.andExpect { status { isOk() } }

            assertEquals(CompanySettings(phone = null, email = null), store.settings, body)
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
    fun `refuses what is not a single address`() {
        for (email in listOf("contact", "contact@example", "a@example.com, b@example.com", "${"a".repeat(250)}@b.fr")) {
            mockMvc
                .put("/api/company-settings") { json(mockMvc, admin, """{"email": "$email"}""") }
                .andExpect { status { isBadRequest() } }
        }

        assertEquals("contact@example.com", store.settings.email)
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
