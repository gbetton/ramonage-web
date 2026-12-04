package com.gbetton.ramonage.feature.status

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@WebMvcTest(StatusController::class)
@WithAppSecurity
class StatusControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @Test
    fun `status is UP, even before signing in`() {
        mockMvc.get("/api/status").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("UP") }
            jsonPath("$.version") { isString() }
        }
    }
}
