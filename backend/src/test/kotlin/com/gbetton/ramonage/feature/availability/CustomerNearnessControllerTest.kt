package com.gbetton.ramonage.feature.availability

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

// Each test starts from the default nearness: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(CustomerNearnessController::class)
@WithAppSecurity
@Import(CustomerNearnessSettings::class, CustomerNearnessControllerTest.InMemoryCustomerNearnessStoreConfig::class)
class CustomerNearnessControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: CustomerNearnessStore,
) {
    @TestConfiguration
    class InMemoryCustomerNearnessStoreConfig {
        @Bean
        fun customerNearnessStore(): CustomerNearnessStore = InMemoryCustomerNearnessStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun assertAnswers(expected: String) {
        mockMvc.get("/api/customer-nearness") { with(admin) }.andExpect {
            status { isOk() }
            content { json(expected, JsonCompareMode.STRICT) }
        }
    }

    @Test
    fun `gives 10 km, then the nearness an administrator chose`() {
        assertAnswers("""{"travel": "distance", "maximum": 10}""")

        val chosen = """{"travel": "time", "maximum": 60}"""
        mockMvc.put("/api/customer-nearness") { json(mockMvc, admin, chosen) }.andExpect {
            status { isOk() }
            content { json(chosen, JsonCompareMode.STRICT) }
        }
        assertAnswers(chosen)
        assertEquals("admin@example.com", (store as InMemoryCustomerNearnessStore).updatedBy)
    }

    @Test
    fun `refuses a maximum that is not a multiple of 10 from 10 to 60, and another way of counting`() {
        val bodies =
            listOf(0, 15, 70).map { """{"travel": "distance", "maximum": $it}""" } +
                """{"travel": "walking", "maximum": 10}"""
        for (body in bodies) {
            mockMvc
                .put("/api/customer-nearness") { json(mockMvc, admin, body) }
                .andExpect { status { isBadRequest() } }
        }
        assertAnswers("""{"travel": "distance", "maximum": 10}""")
    }

    @Test
    fun `is only for the administrators`() {
        mockMvc.get("/api/customer-nearness").andExpect { status { isUnauthorized() } }
    }
}
