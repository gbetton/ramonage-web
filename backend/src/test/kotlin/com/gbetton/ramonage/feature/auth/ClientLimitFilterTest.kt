package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.testing.withXsrfToken
import com.gbetton.ramonage.testing.xsrfToken
import com.ninjasquad.springmockk.MockkBean
import io.mockk.Called
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

/** Each test signs in from its own addresses, as the count outlasts a test. */
@WebMvcTest(GoogleSignInController::class)
@WithAppSecurity
@RecordApplicationEvents
class ClientLimitFilterTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockkBean
    private lateinit var codes: GoogleCodeExchange

    @MockkBean
    private lateinit var tokens: GoogleIdTokenCheck

    @Test
    fun `answers 429 to the app beyond the limit, without calling Google`() {
        every { codes.idToken(any()) } returns null
        repeat(MAX_SIGN_INS) { signInFromApp("203.0.113.$it,198.51.100.1").andExpect { status { isUnauthorized() } } }

        signInFromApp("203.0.113.99,198.51.100.1").andExpect { status { isTooManyRequests() } }

        verify(exactly = MAX_SIGN_INS) { codes.idToken(any()) }
        verify { tokens wasNot Called }
        signInFromApp("198.51.100.2").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `sends the browser back to the sign-in screen beyond the limit`() {
        repeat(MAX_SIGN_INS) { returnFromGoogle("198.51.100.3").andExpect { redirectedUrl("/connexion?erreur=echec") } }

        returnFromGoogle("198.51.100.3").andExpect { redirectedUrl("/connexion?erreur=trop-de-tentatives") }
    }

    @Test
    fun `sends a customer back to their own sign-in screen beyond the limit, without counting the administrators`() {
        val path = CustomerGoogleSignIn.RETURN_PATH
        repeat(ClientLimitFilter.MAX_CUSTOMER_SIGN_INS) {
            returnFromGoogle("198.51.100.5", path)
                .andExpect { redirectedUrl("/espace-client/connexion?erreur=echec") }
        }

        returnFromGoogle("198.51.100.5", path)
            .andExpect { redirectedUrl("/espace-client/connexion?erreur=trop-de-tentatives") }
        returnFromGoogle("198.51.100.5").andExpect { redirectedUrl("/connexion?erreur=echec") }
    }

    @Test
    fun `counts the web and the app together, and leaves the other routes alone`() {
        repeat(MAX_SIGN_INS) { returnFromGoogle("198.51.100.4") }

        signInFromApp("198.51.100.4").andExpect { status { isTooManyRequests() } }

        mockMvc
            .get("/api/me") { header(FORWARDED_FOR, "198.51.100.4") }
            .andExpect { status { isUnauthorized() } }
        mockMvc
            .get("/oauth2/authorization/google") { header(FORWARDED_FOR, "198.51.100.4") }
            .andExpect { status { is3xxRedirection() } }
    }

    @Test
    fun `tells once of a client that goes on until twice the limit, not of one that stops`(events: ApplicationEvents) {
        repeat(MAX_SIGN_INS * 2 - 1) { returnFromGoogle("198.51.100.6") }
        assertEquals(0, events.stream(AttemptsRepeated::class.java).count())

        repeat(MAX_SIGN_INS) { returnFromGoogle("198.51.100.6") }

        assertEquals(
            listOf(AttemptsRepeated(LimitedAttempt.ADMIN_SIGN_IN, "198.51.100.6", customerId = null)),
            events.stream(AttemptsRepeated::class.java).toList(),
        )
    }

    private fun returnFromGoogle(
        forwardedFor: String,
        path: String = "/login/oauth2/code/google",
    ) = mockMvc.get("$path?code=made-up&state=made-up") { header(FORWARDED_FOR, forwardedFor) }

    private fun signInFromApp(forwardedFor: String) =
        mockMvc.xsrfToken(MockHttpSession()).let { token ->
            mockMvc.post("/api/sign-in/google/code") {
                withXsrfToken(token)
                header(FORWARDED_FOR, forwardedFor)
                contentType = MediaType.APPLICATION_JSON
                content = """{"code":"made-up"}"""
            }
        }

    private companion object {
        const val FORWARDED_FOR = "X-Forwarded-For"
        const val MAX_SIGN_INS = ClientLimitFilter.MAX_SIGN_INS
    }
}
