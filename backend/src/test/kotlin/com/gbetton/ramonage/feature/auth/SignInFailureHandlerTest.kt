package com.gbetton.ramonage.feature.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error

class SignInFailureHandlerTest {
    private val handler = SignInFailureHandler()

    @Test
    fun `tells the front end that the account is not an administrator`() {
        assertEquals(
            "/connexion?erreur=acces-refuse&compte=guest%2Btest%40example.com",
            redirectAfter(NotAnAdminException("guest+test@example.com")),
        )
    }

    @Test
    fun `tells the front end that the sign-in failed for any other reason`() {
        assertEquals(
            "/connexion?erreur=echec",
            redirectAfter(OAuth2AuthenticationException(OAuth2Error("access_denied"))),
        )
    }

    private fun redirectAfter(exception: AuthenticationException): String? {
        val response = MockHttpServletResponse()
        handler.onAuthenticationFailure(MockHttpServletRequest(), response, exception)
        return response.redirectedUrl
    }
}
