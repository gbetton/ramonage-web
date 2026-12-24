package com.gbetton.ramonage.feature.opening

import com.gbetton.ramonage.feature.admin.AdminStore
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
import org.junit.jupiter.api.Assertions.assertEquals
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

@WebMvcTest(SiteOpeningController::class)
@WithAppSecurity
@Import(SiteOpeningControllerTest.InMemorySiteOpeningStoreConfig::class, SiteOpeningMemory::class)
class SiteOpeningControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: InMemorySiteOpeningStore,
    @Autowired private val memory: SiteOpeningMemory,
    @Autowired private val admins: AdminStore,
) {
    class InMemorySiteOpeningStore : SiteOpeningStore {
        var opening = SiteOpening(publicSite = false)
        var updatedBy: String? = null

        override fun find() = opening

        override fun save(
            opening: SiteOpening,
            by: String,
        ) {
            this.opening = opening
            updatedBy = by
        }
    }

    @TestConfiguration
    class InMemorySiteOpeningStoreConfig {
        @Bean
        fun siteOpeningStore() = InMemorySiteOpeningStore()
    }

    // The primary administrator: see WithAppSecurity. Google may write the address with capitals.
    private val primary = oidcLogin().idToken { it.claim("email", "Admin@example.com") }
    private val other = oidcLogin().idToken { it.claim("email", "secretariat@example.com") }

    @BeforeEach
    fun close() {
        store.opening = SiteOpening(publicSite = false)
        store.updatedBy = null
        memory.forget()
        admins.insert("secretariat@example.com", name = null, addedBy = "admin@example.com")
    }

    @Test
    fun `lets the primary administrator open and close the public site`() {
        assertEquals(SiteOpening(publicSite = false), memory.find())
        for (open in listOf(true, false)) {
            mockMvc.put(PATH) { json(mockMvc, primary, body(open)) }.andExpect {
                status { isOk() }
                jsonPath("$.publicSite") { value(open) }
            }

            assertEquals(SiteOpening(publicSite = open), store.opening)
            assertEquals("Admin@example.com", store.updatedBy)
            // At once for the visitors, not once the time it is kept is over.
            assertEquals(SiteOpening(publicSite = open), memory.find())
        }
    }

    @Test
    fun `shows the opening to another administrator, who cannot change it`() {
        mockMvc.get(PATH) { with(other) }.andExpect {
            status { isOk() }
            jsonPath("$.publicSite") { value(false) }
        }

        mockMvc.put(PATH) { json(mockMvc, other, body(true)) }.andExpect { status { isForbidden() } }

        assertEquals(SiteOpening(publicSite = false), store.opening)
        // The primary administrator gets through with the same request: the refusal is not about its CSRF token.
        mockMvc.put(PATH) { json(mockMvc, primary, body(true)) }.andExpect { status { isOk() } }
    }

    @Test
    fun `refuses a change that does not say what to open`() {
        mockMvc.put(PATH) { json(mockMvc, primary, "{}") }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get(PATH).andExpect { status { isUnauthorized() } }
    }

    private fun body(open: Boolean) = """{"publicSite": $open}"""

    private companion object {
        const val PATH = "/api/site-opening"
    }
}
