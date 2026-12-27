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
        var opening = CLOSED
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
        store.opening = CLOSED
        store.updatedBy = null
        memory.forget()
        admins.insert("secretariat@example.com", name = null, addedBy = "admin@example.com")
    }

    @Test
    fun `lets the primary administrator open and close the public site and the customer account`() {
        assertEquals(CLOSED, memory.find())
        val openings =
            listOf(
                SiteOpening(publicSite = true, customerAccount = false),
                SiteOpening(publicSite = true, customerAccount = true),
                // The setting of the customer account is kept while the public site is closed.
                SiteOpening(publicSite = false, customerAccount = true),
                CLOSED,
            )
        for (opening in openings) {
            mockMvc.put(PATH) { json(mockMvc, primary, body(opening)) }.andExpect {
                status { isOk() }
                jsonPath("$.publicSite") { value(opening.publicSite) }
                jsonPath("$.customerAccount") { value(opening.customerAccount) }
            }

            assertEquals(opening, store.opening)
            assertEquals("Admin@example.com", store.updatedBy)
            // At once for the visitors, not once the time it is kept is over.
            assertEquals(opening, memory.find())
        }
    }

    @Test
    fun `shows the opening to another administrator, who cannot change it`() {
        mockMvc.get(PATH) { with(other) }.andExpect {
            status { isOk() }
            jsonPath("$.publicSite") { value(false) }
            jsonPath("$.customerAccount") { value(false) }
        }

        mockMvc.put(PATH) { json(mockMvc, other, body(OPEN)) }.andExpect { status { isForbidden() } }

        assertEquals(CLOSED, store.opening)
        // The primary administrator gets through with the same request: the refusal is not about its CSRF token.
        mockMvc.put(PATH) { json(mockMvc, primary, body(OPEN)) }.andExpect { status { isOk() } }
    }

    @Test
    fun `refuses a change that does not say what to open`() {
        listOf("{}", """{"publicSite": true}""", """{"customerAccount": true}""").forEach { incomplete ->
            mockMvc.put(PATH) { json(mockMvc, primary, incomplete) }.andExpect { status { isBadRequest() } }
        }
        assertEquals(CLOSED, store.opening)
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get(PATH).andExpect { status { isUnauthorized() } }
    }

    private fun body(opening: SiteOpening) =
        """{"publicSite": ${opening.publicSite}, "customerAccount": ${opening.customerAccount}}"""

    private companion object {
        const val PATH = "/api/site-opening"
        val CLOSED = SiteOpening(publicSite = false, customerAccount = false)
        val OPEN = SiteOpening(publicSite = true, customerAccount = true)
    }
}
