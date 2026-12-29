package com.gbetton.ramonage.feature.services

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put

// Each test starts from the default durations: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(ServiceDurationController::class)
@WithAppSecurity
@Import(ServiceDurationSettings::class, ServiceDurationControllerTest.InMemoryServiceDurationStoreConfig::class)
class ServiceDurationControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: ServiceDurationStore,
) {
    @TestConfiguration
    class InMemoryServiceDurationStoreConfig {
        @Bean
        fun serviceDurationStore(): ServiceDurationStore = InMemoryServiceDurationStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun assertAnswers(expected: String) {
        mockMvc.get("/api/service-durations") { with(admin) }.andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives the durations, then those an administrator chose`() {
        assertAnswers("""{"chimneySweeping": 60, "roofCleaning": 120}""")

        val chosen = """{"chimneySweeping": 90, "roofCleaning": 180}"""
        mockMvc.put("/api/service-durations") { json(mockMvc, admin, chosen) }.andExpect {
            status { isOk() }
            content { json(chosen, JsonCompareMode.STRICT) }
        }
        assertAnswers(chosen)
        assertEquals("admin@example.com", (store as InMemoryServiceDurationStore).updatedBy)
    }

    @Test
    fun `refuses durations that are not multiples of 30 minutes, up to 8 hours`() {
        for (minutes in listOf(0, 45, 510)) {
            for (body in listOf(
                """{"chimneySweeping": $minutes, "roofCleaning": 120}""",
                """{"chimneySweeping": 60, "roofCleaning": $minutes}""",
            )) {
                mockMvc
                    .put("/api/service-durations") { json(mockMvc, admin, body) }
                    .andExpect { status { isBadRequest() } }
            }
        }
        assertAnswers("""{"chimneySweeping": 60, "roofCleaning": 120}""")
    }

    @Test
    fun `is only for the administrators`() {
        mockMvc.get("/api/service-durations").andExpect { status { isUnauthorized() } }
    }
}
