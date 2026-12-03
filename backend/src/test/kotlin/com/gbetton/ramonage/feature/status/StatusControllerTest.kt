package com.gbetton.ramonage.feature.status

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@WebMvcTest(StatusController::class)
class StatusControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @Test
    fun `status is UP`() {
        mockMvc.get("/api/status").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("UP") }
            jsonPath("$.version") { isString() }
        }
    }
}
