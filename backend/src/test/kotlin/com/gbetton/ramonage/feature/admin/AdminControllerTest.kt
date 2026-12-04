package com.gbetton.ramonage.feature.admin

import com.gbetton.ramonage.feature.auth.WithAppSecurity
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post

/** The primary administrator of the instance: see [WithAppSecurity]. */
private const val PRIMARY = "admin@example.com"

// Each test starts from an empty list of added administrators: the in-memory store is part of the context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WebMvcTest(AdminController::class)
@WithAppSecurity
class AdminControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val admins: AdminDirectory,
) {
    private val primary = signedIn(PRIMARY)

    private fun signedIn(email: String) = oidcLogin().idToken { it.claim("email", email) }

    // Like the front end: read the XSRF-TOKEN cookie, then send it back in the X-XSRF-TOKEN header.
    private fun MockHttpServletRequestDsl.withXsrfToken() {
        val token: Cookie =
            checkNotNull(
                mockMvc
                    .get("/api/instance")
                    .andReturn()
                    .response
                    .getCookie("XSRF-TOKEN"),
            )
        cookie(token)
        header("X-XSRF-TOKEN", token.value)
    }

    @Test
    fun `lists the administrators`() {
        admins.add("secretariat@example.com", "Secrétariat", addedBy = PRIMARY)

        mockMvc.get("/api/admins") { with(primary) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].email") { value(PRIMARY) }
            jsonPath("$[0].primary") { value(true) }
            jsonPath("$[0].addedAt") { doesNotExist() }
            jsonPath("$[1].email") { value("secretariat@example.com") }
            jsonPath("$[1].name") { value("Secrétariat") }
            jsonPath("$[1].primary") { value(false) }
            jsonPath("$[1].addedAt") { exists() }
        }
    }

    @Test
    fun `adds an administrator`() {
        mockMvc
            .post("/api/admins") {
                with(primary)
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "Secretariat@Example.com", "name": "Secrétariat"}"""
            }.andExpect {
                status { isCreated() }
                jsonPath("$.email") { value("secretariat@example.com") }
                jsonPath("$.name") { value("Secrétariat") }
                jsonPath("$.primary") { value(false) }
            }
        check(admins.isAdmin("secretariat@example.com"))
    }

    @Test
    fun `refuses an address that is not valid`() {
        listOf("""{"email": "secretariat"}""", """{"email": "secretariat@example"}""", """{}""").forEach { body ->
            mockMvc
                .post("/api/admins") {
                    with(primary)
                    withXsrfToken()
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `refuses an account that is already an administrator`() {
        mockMvc
            .post("/api/admins") {
                with(primary)
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "$PRIMARY"}"""
            }.andExpect { status { isConflict() } }
    }

    @Test
    fun `renames an administrator`() {
        admins.add("secretariat@example.com", "Secrétariat", addedBy = PRIMARY)

        mockMvc
            .patch("/api/admins/{email}", "secretariat@example.com") {
                with(primary)
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": "Accueil"}"""
            }.andExpect {
                status { isOk() }
                jsonPath("$.email") { value("secretariat@example.com") }
                jsonPath("$.name") { value("Accueil") }
            }
        mockMvc
            .patch("/api/admins/{email}", "secretariat@example.com") {
                with(primary)
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isOk() }
                jsonPath("$.name") { doesNotExist() }
            }
    }

    @Test
    fun `does not rename the primary administrator, an unknown account, or with a name too long`() {
        admins.add("secretariat@example.com", null, addedBy = PRIMARY)
        listOf(
            Triple(PRIMARY, """{"name": "Principal"}""", 409),
            Triple("guest@example.com", """{"name": "Invité"}""", 404),
            Triple("secretariat@example.com", """{"name": "${"a".repeat(121)}"}""", 400),
        ).forEach { (email, body, expected) ->
            mockMvc
                .patch("/api/admins/{email}", email) {
                    with(primary)
                    withXsrfToken()
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isEqualTo(expected) } }
        }
    }

    @Test
    fun `removes an administrator`() {
        admins.add("secretariat+test@example.com", null, addedBy = PRIMARY)

        mockMvc
            .delete("/api/admins/{email}", "secretariat+test@example.com") {
                with(primary)
                withXsrfToken()
            }.andExpect { status { isNoContent() } }
        check(!admins.isAdmin("secretariat+test@example.com"))
    }

    @Test
    fun `never removes the primary or the signed-in administrator`() {
        admins.add("secretariat@example.com", null, addedBy = PRIMARY)

        mockMvc
            .delete("/api/admins/{email}", PRIMARY) {
                with(signedIn("secretariat@example.com"))
                withXsrfToken()
            }.andExpect { status { isConflict() } }
        mockMvc
            .delete("/api/admins/{email}", "secretariat@example.com") {
                with(signedIn("secretariat@example.com"))
                withXsrfToken()
            }.andExpect { status { isConflict() } }
    }

    @Test
    fun `tells when the account is not an administrator`() {
        mockMvc
            .delete("/api/admins/{email}", "guest@example.com") {
                with(primary)
                withXsrfToken()
            }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `is closed to anybody who is not signed in`() {
        mockMvc.get("/api/admins").andExpect { status { isUnauthorized() } }
        mockMvc
            .post("/api/admins") {
                withXsrfToken()
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "intruder@example.com"}"""
            }.andExpect { status { isUnauthorized() } }
        mockMvc
            .delete("/api/admins/{email}", PRIMARY) { withXsrfToken() }
            .andExpect { status { isUnauthorized() } }
        check(!admins.isAdmin("intruder@example.com"))
    }

    @Test
    fun `refuses changes without the token`() {
        mockMvc
            .post("/api/admins") {
                with(primary)
                contentType = MediaType.APPLICATION_JSON
                content = """{"email": "secretariat@example.com"}"""
            }.andExpect { status { isForbidden() } }
    }
}
