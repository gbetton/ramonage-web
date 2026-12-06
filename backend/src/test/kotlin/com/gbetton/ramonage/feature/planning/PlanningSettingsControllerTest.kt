package com.gbetton.ramonage.feature.planning

import com.gbetton.ramonage.feature.admin.AdminStore
import com.gbetton.ramonage.feature.auth.WithAppSecurity
import com.gbetton.ramonage.testing.json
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

// Each test starts from the defaults: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(PlanningSettingsController::class)
@WithAppSecurity
@Import(PlanningSettingsControllerTest.InMemoryPlanningSettingsStoreConfig::class)
class PlanningSettingsControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val adminStore: AdminStore,
) {
    @TestConfiguration
    class InMemoryPlanningSettingsStoreConfig {
        @Bean
        fun planningSettingsStore(): PlanningSettingsStore = InMemoryPlanningSettingsStore()
    }

    // The primary administrator: see WithAppSecurity.
    private val admin = oidcLogin().idToken { it.claim("email", "admin@example.com") }
    private val secretariat = oidcLogin().idToken { it.claim("email", "Secretariat@Example.com") }

    @Test
    fun `shows the distance until the administrator changes it`() {
        mockMvc.get("/api/planning-settings") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.travel") { value("distance") }
        }
    }

    @Test
    fun `changes the planning settings of the administrator signed in only`() {
        mockMvc.put("/api/planning-settings") { json(mockMvc, admin, """{"travel": "time"}""") }.andExpect {
            status { isOk() }
            jsonPath("$.travel") { value("time") }
        }
        mockMvc.get("/api/planning-settings") { with(admin) }.andExpect {
            jsonPath("$.travel") { value("time") }
        }
        adminStore.insert("secretariat@example.com", name = null, addedBy = "admin@example.com")
        mockMvc.get("/api/planning-settings") { with(secretariat) }.andExpect {
            jsonPath("$.travel") { value("distance") }
        }
    }

    @Test
    fun `refuses another way of showing the road`() {
        mockMvc.put("/api/planning-settings") { json(mockMvc, admin, """{"travel": "walking"}""") }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `needs to be signed in`() {
        mockMvc.get("/api/planning-settings").andExpect { status { isUnauthorized() } }
    }
}
