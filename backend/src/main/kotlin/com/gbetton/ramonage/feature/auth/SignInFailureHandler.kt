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
 * `erreur=echec` for any other failure (cancelled at Google, Google unreachable...). The contacts consent that follows
 * the sign-in of the configured account sends it there too, with `erreur=autorisations`, when it is not given, and so
 * does [GoogleSignInLimitFilter], with `erreur=trop-de-tentatives`, beyond the limit.
 */
@Component
class SignInFailureHandler : AuthenticationFailureHandler {
    private val redirectStrategy = DefaultRedirectStrategy()

    override fun onAuthenticationFailure(
        request: HttpServletRequest,
        response: HttpServletResponse,
        exception: AuthenticationException,
    ) {
        val url =
            if (exception is NotAnAdminException) {
                logger.warn("Refused the sign-in of {}: not an administrator", exception.email)
                signInPage(ACCESS_DENIED, exception.email)
            } else {
                logger.warn("Google sign-in failed: {}", exception.message)
                signInPage(FAILED, null)
            }
        redirectStrategy.sendRedirect(request, response, url)
    }

    companion object {
        /** The sign-in screen of the front end. */
        const val SIGN_IN_PAGE = "/connexion"

        /** The account is not an administrator. */
        const val ACCESS_DENIED = "acces-refuse"

        /** The configured account did not grant every permission asked. */
        const val MISSING_PERMISSIONS = "autorisations"

        /** Too many sign-ins from the same client. */
        const val TOO_MANY_ATTEMPTS = "trop-de-tentatives"

        private const val FAILED = "echec"
        private val logger = LoggerFactory.getLogger(SignInFailureHandler::class.java)

        /** The sign-in screen, telling the [error] and, when known, the [account] refused. */
        fun signInPage(
            error: String,
            account: String?,
        ): String {
            val target = UriComponentsBuilder.fromPath(SIGN_IN_PAGE).queryParam("erreur", error)
            // A template variable, so that encode() also encodes the + of an address such as name+tag@gmail.com.
            account?.let { target.queryParam("compte", "{compte}") }
            return target.encode().buildAndExpand(mapOf("compte" to account)).toUriString()
        }
    }
}
