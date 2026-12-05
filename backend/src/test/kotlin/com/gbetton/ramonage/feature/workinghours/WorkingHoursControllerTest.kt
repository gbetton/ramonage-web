package com.gbetton.ramonage.feature.workinghours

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
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put

// Each test starts from the default hours: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(WorkingHoursController::class)
@WithAppSecurity
@Import(WorkingHoursSettings::class, WorkingHoursControllerTest.InMemoryWorkingHoursStoreConfig::class)
class WorkingHoursControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val store: WorkingHoursStore,
) {
    @TestConfiguration
    class InMemoryWorkingHoursStoreConfig {
        @Bean
        fun workingHoursStore(): WorkingHoursStore = InMemoryWorkingHoursStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }

    private fun body(afternoonStart: String = "13:30") =
        """{"morning": {"start": "07:30", "end": "12:00"}, "afternoon": {"start": "$afternoonStart", "end": "18:30"}}"""

    @Test
    fun `gives the working hours`() {
        mockMvc.get("/api/working-hours") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.morning.start") { value("08:00") }
            jsonPath("$.morning.end") { value("12:00") }
            jsonPath("$.afternoon.start") { value("13:00") }
            jsonPath("$.afternoon.end") { value("18:00") }
        }
    }

    @Test
    fun `changes the working hours`() {
        mockMvc.put("/api/working-hours") { json(mockMvc, admin, body()) }.andExpect {
            status { isOk() }
            jsonPath("$.morning.start") { value("07:30") }
            jsonPath("$.afternoon.start") { value("13:30") }
            jsonPath("$.afternoon.end") { value("18:30") }
        }
        mockMvc.get("/api/working-hours") { with(admin) }.andExpect {
            jsonPath("$.afternoon.start") { value("13:30") }
        }
        assertEquals("admin@example.com", (store as InMemoryWorkingHoursStore).updatedBy)
    }

    @Test
    fun `refuses invalid working hours`() {
        for (afternoonStart in listOf("11:30", "13:15", "1:30")) {
            mockMvc
                .put("/api/working-hours") { json(mockMvc, admin, body(afternoonStart)) }
                .andExpect { status { isBadRequest() } }
        }
        mockMvc.get("/api/working-hours") { with(admin) }.andExpect {
            jsonPath("$.afternoon.start") { value("13:00") }
        }
    }

    @Test
    fun `is only for the administrators`() {
        mockMvc.get("/api/working-hours").andExpect { status { isUnauthorized() } }
    }
}
