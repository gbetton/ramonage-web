package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import jakarta.servlet.http.Cookie
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.io.IOException
import java.time.Instant

@WebMvcTest(GoogleSignInController::class, SessionController::class)
@WithAppSecurity
@Import(FakeGoogleIdTokens::class)
@ExtendWith(OutputCaptureExtension::class)
class GoogleSignInControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val admins: AdminDirectory,
) {
    @Test
    fun `opens a session for an administrator`() {
        val session =
            signIn(ADMIN_TOKEN)
                .andExpect {
                    status { isOk() }
                    jsonPath("$.email") { value("admin@example.com") }
                    jsonPath("$.name") { value("Alex Bernard") }
                }.httpSession()

        mockMvc.get("/api/me") { this.session = checkNotNull(session) }.andExpect {
            status { isOk() }
            jsonPath("$.email") { value("admin@example.com") }
        }
    }

    @Test
    fun `gives a new session id to a session opened before the sign-in`() {
        val session = MockHttpSession()
        val idBefore = session.id

        val after = signIn(ADMIN_TOKEN, session).andExpect { status { isOk() } }.httpSession()

        assertNotEquals(idBefore, checkNotNull(after).id)
    }

    @Test
    fun `refuses an account that is not an administrator`() {
        val session =
            signIn(GUEST_TOKEN)
                .andExpect {
                    status { isForbidden() }
                    jsonPath("$.code") { value("not_admin") }
                }.httpSession()

        assertNoSignedInSession(session)
    }

    @Test
    fun `refuses an address that Google has not verified`() {
        val session =
            signIn(UNVERIFIED_TOKEN)
                .andExpect {
                    status { isForbidden() }
                    jsonPath("$.code") { value("not_admin") }
                }.httpSession()

        assertNoSignedInSession(session)
    }

    @Test
    fun `refuses a token that is not valid`() {
        val session = signIn("invalid-token").andExpect { status { isUnauthorized() } }.httpSession()

        assertNoSignedInSession(session)
    }

    @Test
    fun `answers 503 when Google cannot be reached`() {
        signIn(UNREACHABLE_TOKEN).andExpect { status { isServiceUnavailable() } }
    }

    @Test
    fun `refuses a request without an ID token`() {
        val token = xsrfToken()
        mockMvc
            .post("/api/sign-in/google") {
                cookie(token)
                header("X-XSRF-TOKEN", token.value)
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `refuses to sign in without the CSRF token`() {
        mockMvc
            .post("/api/sign-in/google") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"idToken":"$ADMIN_TOKEN"}"""
            }.andExpect {
                status { isForbidden() }
                jsonPath("$.code") { doesNotExist() }
            }
    }

    @Test
    fun `signs out an administrator removed since signing in from the app`() {
        admins.add("secretariat@example.com", null, addedBy = "admin@example.com")
        val session = checkNotNull(signIn(SECRETARIAT_TOKEN).andExpect { status { isOk() } }.httpSession())

        admins.remove("secretariat@example.com", removedBy = "admin@example.com")

        mockMvc.get("/api/me") { this.session = session }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `signs out the app like the web`() {
        val session = checkNotNull(signIn(ADMIN_TOKEN).andExpect { status { isOk() } }.httpSession())
        val token = xsrfToken()

        mockMvc
            .post("/api/logout") {
                this.session = session
                cookie(token)
                header("X-XSRF-TOKEN", token.value)
            }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/me") { this.session = session }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `logs a refused sign-in, never the token`(output: CapturedOutput) {
        signIn(GUEST_TOKEN).andExpect { status { isForbidden() } }
        signIn("invalid-token").andExpect { status { isUnauthorized() } }

        assertTrue(output.out.contains("Refused the sign-in of guest@example.com from the app"))
        assertTrue(output.out.contains("Refused a sign-in from the app"))
        assertFalse(output.out.contains(GUEST_TOKEN))
        assertFalse(output.out.contains("invalid-token"))
    }

    @Test
    fun `never sends the token back`() {
        signIn(ADMIN_TOKEN).andExpect { content { string(not(containsString(ADMIN_TOKEN))) } }
        signIn(GUEST_TOKEN).andExpect { content { string(not(containsString(GUEST_TOKEN))) } }
    }

    // Like the Android app: read the XSRF-TOKEN cookie of an earlier answer, then send it back in the X-XSRF-TOKEN
    // header.
    private fun xsrfToken(): Cookie =
        checkNotNull(
            mockMvc
                .get("/api/instance")
                .andReturn()
                .response
                .getCookie("XSRF-TOKEN"),
        )

    private fun signIn(
        idToken: String,
        session: MockHttpSession? = null,
    ): ResultActionsDsl {
        val token = xsrfToken()
        return mockMvc.post("/api/sign-in/google") {
            this.session = session
            cookie(token)
            header("X-XSRF-TOKEN", token.value)
            contentType = MediaType.APPLICATION_JSON
            content = """{"idToken":"$idToken"}"""
        }
    }

    private fun ResultActionsDsl.httpSession(): MockHttpSession? =
        andReturn().request.getSession(false) as MockHttpSession?

    private fun assertNoSignedInSession(session: MockHttpSession?) {
        assertNull(session?.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
    }

    companion object {
        const val ADMIN_TOKEN = "made-up-token-of-admin"
        const val SECRETARIAT_TOKEN = "made-up-token-of-secretariat"
        const val GUEST_TOKEN = "made-up-token-of-guest"
        const val UNVERIFIED_TOKEN = "made-up-token-unverified"
        const val UNREACHABLE_TOKEN = "made-up-token-while-google-is-down"
    }
}

/** Made-up tokens instead of Google's: see [GoogleApiIdTokenCheckTest] for the checks of real ones. */
@TestConfiguration
class FakeGoogleIdTokens {
    @Bean
    fun googleIdTokenCheck() =
        GoogleIdTokenCheck { idToken ->
            when (idToken) {
                GoogleSignInControllerTest.ADMIN_TOKEN -> user(idToken, "admin@example.com", name = "Alex Bernard")
                GoogleSignInControllerTest.SECRETARIAT_TOKEN -> user(idToken, "secretariat@example.com")
                GoogleSignInControllerTest.GUEST_TOKEN -> user(idToken, "guest@example.com")
                GoogleSignInControllerTest.UNVERIFIED_TOKEN -> user(idToken, "admin@example.com", verified = false)
                GoogleSignInControllerTest.UNREACHABLE_TOKEN -> throw GoogleUnreachableException(IOException("down"))
                else -> null
            }
        }

    private fun user(
        idToken: String,
        email: String,
        verified: Boolean = true,
        name: String? = null,
    ): DefaultOidcUser {
        val claims = mutableMapOf<String, Any>("sub" to "123", "email" to email, "email_verified" to verified)
        name?.let { claims["name"] = it }
        val now = Instant.now()
        return DefaultOidcUser(emptyList(), OidcIdToken(idToken, now, now.plusSeconds(3600), claims))
    }
}
