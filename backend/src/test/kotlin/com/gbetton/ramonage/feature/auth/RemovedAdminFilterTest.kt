package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

// Each test starts from an empty list of added administrators: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(SessionController::class)
@WithAppSecurity
class RemovedAdminFilterTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val admins: AdminDirectory,
) {
    private val secretariat = oidcLogin().idToken { it.claim("email", "secretariat@example.com") }

    @Test
    fun `keeps the session of an administrator`() {
        admins.add("secretariat@example.com", null, addedBy = "admin@example.com")

        mockMvc.get("/api/me") { with(secretariat) }.andExpect { status { isOk() } }
    }

    @Test
    fun `signs out an administrator who was removed since signing in`() {
        admins.add("secretariat@example.com", null, addedBy = "admin@example.com")
        mockMvc.get("/api/me") { with(secretariat) }.andExpect { status { isOk() } }

        admins.remove("secretariat@example.com", removedBy = "admin@example.com")

        mockMvc.get("/api/me") { with(secretariat) }.andExpect { status { isUnauthorized() } }
    }
}
