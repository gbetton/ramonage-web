package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

@WebMvcTest(SessionController::class)
@WithAppSecurity
class SessionControllerTest(
    @Autowired private val mockMvc: MockMvc,
) {
    private val admin =
        oidcLogin().idToken {
            it.claim("email", "admin@example.com")
            it.claim("name", "Alex Bernard")
        }

    // Like the front end: read the XSRF-TOKEN cookie, then send it back in the X-XSRF-TOKEN header. The csrf()
    // helper of Spring Security is not used: it replaces the token store of the context for the following tests.
    private fun xsrfToken(): Cookie =
        checkNotNull(
            mockMvc
                .get("/api/instance")
                .andReturn()
                .response
                .getCookie("XSRF-TOKEN"),
        )

    @Test
    fun `answers 401 when nobody is signed in`() {
        mockMvc.get("/api/me").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `returns the signed-in administrator`() {
        mockMvc.get("/api/me") { with(admin) }.andExpect {
            status { isOk() }
            jsonPath("$.email") { value("admin@example.com") }
            jsonPath("$.name") { value("Alex Bernard") }
        }
    }

    @Test
    fun `gives the front end the token to send back on changes`() {
        mockMvc.get("/api/me") { with(admin) }.andExpect { cookie { exists("XSRF-TOKEN") } }
    }

    @Test
    fun `refuses to sign out without the token`() {
        mockMvc.post("/api/logout") { with(admin) }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `signs out with the token`() {
        mockMvc
            .post("/api/logout") {
                with(admin)
                val token = xsrfToken()
                cookie(token)
                header("X-XSRF-TOKEN", token.value)
            }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `starts the sign-in at Google`() {
        mockMvc.get("/oauth2/authorization/google").andExpect {
            status { is3xxRedirection() }
            redirectedUrlPattern("https://accounts.google.com/**")
        }
    }

    @Test
    fun `does not offer any other way to sign in`() {
        mockMvc.get("/login").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/login") {
                val token = xsrfToken()
                cookie(token)
                header("X-XSRF-TOKEN", token.value)
                param("username", "admin@example.com")
                param("password", "secret")
            }.andExpect { status { isUnauthorized() } }
    }
}
