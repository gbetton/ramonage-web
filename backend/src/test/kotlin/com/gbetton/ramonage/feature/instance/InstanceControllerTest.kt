package com.gbetton.ramonage.feature.instance

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

class InstanceControllerTest {
    @Nested
    @WebMvcTest(InstanceController::class)
    @WithAppSecurity
    inner class DefaultInstance(
        @Autowired private val mockMvc: MockMvc,
    ) {
        @Test
        fun `serves the test instance by default, even before signing in`() {
            mockMvc.get("/api/instance").andExpect {
                status { isOk() }
                jsonPath("$.id") { value("test") }
            }
        }
    }

    @Nested
    @WebMvcTest(InstanceController::class)
    @WithAppSecurity
    @ActiveProfiles("production")
    inner class ProductionInstance(
        @Autowired private val mockMvc: MockMvc,
    ) {
        @Test
        fun `serves the production instance with the production profile`() {
            mockMvc.get("/api/instance").andExpect {
                status { isOk() }
                jsonPath("$.id") { value("production") }
            }
        }
    }
}
