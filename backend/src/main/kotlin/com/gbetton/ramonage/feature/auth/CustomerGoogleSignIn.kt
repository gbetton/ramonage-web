package com.gbetton.ramonage.feature.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.security.web.authentication.AuthenticationSuccessHandler
import org.springframework.web.filter.OncePerRequestFilter

/**
 * What follows the return of a customer from Google. The Google account is only used here, for its address: the session
 * keeps a [SignedInCustomer], as after a sign-in with a password, never the account, which would make them an
 * administrator (see [signedInAdmin]). On failure, the browser goes back to the sign-in screen of the customers, which
 * shows why: `erreur=compte-inconnu` for an account that is no customer's, `erreur=echec` for any other failure, and
 * `erreur=trop-de-tentatives`, sent by [ClientLimitFilter], beyond the limit. The address is neither sent nor logged.
 */
class CustomerGoogleSignIn(
    private val customers: GoogleCustomers,
) : AuthenticationSuccessHandler,
    AuthenticationFailureHandler {
    override fun onAuthenticationSuccess(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authentication: Authentication,
    ) {
        val email = (authentication.principal as? OidcUser)?.takeIf { it.emailVerified == true }?.email
        val customerId = email?.let(customers::signIn)
        if (customerId == null) {
            log.warn("Refused the sign-in of a customer with Google: no record, or several, with this address")
            response.sendRedirect(signInPage(UNKNOWN_ACCOUNT))
            return
        }
        val customer = SignedInCustomer(customerId)
        openSession(UsernamePasswordAuthenticationToken.authenticated(customer, null, emptyList()), request, response)
        response.sendRedirect(SPACE_PAGE)
    }

    override fun onAuthenticationFailure(
        request: HttpServletRequest,
        response: HttpServletResponse,
        exception: AuthenticationException,
    ) {
        log.warn("The sign-in of a customer with Google failed: {}", exception.message)
        response.sendRedirect(signInPage(FAILED))
    }

    companion object {
        /** The client registration of the customers, which asks Google for their identity only. */
        const val REGISTRATION = "google-customer"

        /** Where the sign-in starts, and where Google sends the browser back. */
        const val START_PATH = "/oauth2/authorization/$REGISTRATION"
        const val RETURN_PATH = "/login/oauth2/code/$REGISTRATION"

        /** The customer space, and its sign-in: the front end has the same addresses. */
        const val SPACE_PAGE = "/espace-client"
        const val SIGN_IN_PAGE = "/espace-client/connexion"

        /** No customer record, or several, with the address of the account. */
        const val UNKNOWN_ACCOUNT = "compte-inconnu"

        /** Too many sign-ins from the same client. */
        const val TOO_MANY_ATTEMPTS = "trop-de-tentatives"
        private const val FAILED = "echec"

        private val log = LoggerFactory.getLogger(CustomerGoogleSignIn::class.java)

        /** The sign-in screen of the customers, telling the [error]. */
        fun signInPage(error: String): String = "$SIGN_IN_PAGE?erreur=$error"
    }
}

/**
 * Refuses the sign-in of the customers with Google while the customer accounts are closed, as [RouteAccess] does for
 * their routes. The browser goes to their sign-in screen, which the front end closes too.
 */
class ClosedCustomerGoogleSignInFilter(
    private val customerAccounts: CustomerAccounts,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        if (customerAccounts.areOpen()) {
            filterChain.doFilter(request, response)
        } else {
            response.sendRedirect(CustomerGoogleSignIn.SIGN_IN_PAGE)
        }
    }
}
