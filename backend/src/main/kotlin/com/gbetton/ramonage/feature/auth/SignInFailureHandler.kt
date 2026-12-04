package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.DefaultRedirectStrategy
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder

/**
 * Sends the browser back to the sign-in screen of the front end, which shows why the sign-in failed:
 * `erreur=acces-refuse` (with the account in `compte`) for an account that is not an administrator,
 * `erreur=echec` for any other failure (cancelled at Google, Google unreachable...).
 */
@Component
class SignInFailureHandler : AuthenticationFailureHandler {
    private val redirectStrategy = DefaultRedirectStrategy()

    override fun onAuthenticationFailure(
        request: HttpServletRequest,
        response: HttpServletResponse,
        exception: AuthenticationException,
    ) {
        val target = UriComponentsBuilder.fromPath(SIGN_IN_PAGE)
        val email = (exception as? NotAnAdminException)?.email
        if (exception is NotAnAdminException) {
            logger.warn("Refused the sign-in of {}: not an administrator", email)
            target.queryParam("erreur", "acces-refuse")
            // A template variable, so that encode() also encodes the + of an address such as name+tag@gmail.com.
            email?.let { target.queryParam("compte", "{compte}") }
        } else {
            logger.warn("Google sign-in failed: {}", exception.message)
            target.queryParam("erreur", "echec")
        }
        val url = target.encode().buildAndExpand(mapOf("compte" to email)).toUriString()
        redirectStrategy.sendRedirect(request, response, url)
    }

    companion object {
        /** The sign-in screen of the front end. */
        const val SIGN_IN_PAGE = "/connexion"
        private val logger = LoggerFactory.getLogger(SignInFailureHandler::class.java)
    }
}
