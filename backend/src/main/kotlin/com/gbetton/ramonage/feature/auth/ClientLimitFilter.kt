package com.gbetton.ramonage.feature.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Duration

/**
 * Refuses what a client asks too many times, before any work is done for it: 429, or the sign-in screen with
 * `erreur=trop-de-tentatives` for a browser on its return from Google, the one of the customers for a customer. Every
 * attempt counts, whatever its outcome.
 */
class ClientLimitFilter(
    repeated: RepeatedAttempts,
) : OncePerRequestFilter() {
    /** What is counted together, on [routes], with a count of its own. */
    private class Limit(
        val client: ClientLimit,
        vararg val routes: PathPatternRequestMatcher,
    )

    private val limits =
        listOf(
            // So that a robot does not try passwords, on one account or on many. First, as the return of a customer
            // from Google is also one of those below.
            Limit(
                ClientLimit(LimitedAttempt.CUSTOMER_SIGN_IN, MAX_CUSTOMER_SIGN_INS, CUSTOMER_SIGN_IN_PERIOD, repeated),
                CUSTOMER_SIGN_IN,
                CUSTOMER_WEB_RETURN,
            ),
            // So that nobody can have Google limit the OAuth client of the instance with made-up codes.
            Limit(
                ClientLimit(LimitedAttempt.ADMIN_SIGN_IN, MAX_SIGN_INS, SIGN_IN_PERIOD, repeated),
                WEB_RETURN,
                APP_SIGN_IN,
            ),
            // So that a robot does not fill the list of the visitors to call back.
            Limit(
                ClientLimit(LimitedAttempt.CALLBACK_REQUEST, MAX_CALLBACK_REQUESTS, CALLBACK_PERIOD, repeated),
                CALLBACK,
            ),
            // So that nobody can have the public geocoding service refuse the back end.
            Limit(
                ClientLimit(LimitedAttempt.PLACE_SEARCH, MAX_PLACE_SEARCHES, PLACE_PERIOD, repeated),
                TOWNS,
                CUSTOMER_ADDRESSES,
            ),
            // So that a robot does not have the company write to all its customers, nor try many addresses.
            Limit(
                ClientLimit(LimitedAttempt.CUSTOMER_LINK, MAX_CUSTOMER_LINKS, CUSTOMER_LINK_PERIOD, repeated),
                CUSTOMER_LINK,
            ),
        )

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val limit = limits.find { limit -> limit.routes.any { it.matches(request) } }
        if (limit == null || limit.client.allow(request)) {
            filterChain.doFilter(request, response)
            return
        }
        log.warn("Refused, too many attempts from the same client: {}", limit.client.attempt)
        if (CUSTOMER_WEB_RETURN.matches(request)) {
            response.sendRedirect(CustomerGoogleSignIn.signInPage(CustomerGoogleSignIn.TOO_MANY_ATTEMPTS))
        } else if (WEB_RETURN.matches(request)) {
            response.sendRedirect(SignInFailureHandler.signInPage(SignInFailureHandler.TOO_MANY_ATTEMPTS, null))
        } else {
            response.status = HttpStatus.TOO_MANY_REQUESTS.value()
        }
    }

    companion object {
        /** Enough for several administrators behind the same address. */
        internal const val MAX_SIGN_INS = 20

        /** The sign-in screen of the front end tells to wait this long. */
        private val SIGN_IN_PERIOD = Duration.ofMinutes(10)

        /** A visitor sends one, or two to correct a mistake; several may share an address. */
        internal const val MAX_CALLBACK_REQUESTS = 5

        /** The callback form tells to wait this long. */
        private val CALLBACK_PERIOD = Duration.ofHours(1)

        /** A visitor sends about ten while typing a town, one at each pause, and a customer as many for an address. */
        internal const val MAX_PLACE_SEARCHES = 100
        private val PLACE_PERIOD = Duration.ofMinutes(10)

        /** A customer asks for one, or a few when the email is late; each address has a lower limit of its own. */
        internal const val MAX_CUSTOMER_LINKS = 5

        /** The customer space tells to wait this long. */
        private val CUSTOMER_LINK_PERIOD = Duration.ofHours(1)

        /** Enough for a family or a company behind the same address; each account has a lower limit of its own. */
        internal const val MAX_CUSTOMER_SIGN_INS = 20

        /** The sign-in of the customers tells to wait this long. */
        private val CUSTOMER_SIGN_IN_PERIOD = Duration.ofHours(1)

        private val log = LoggerFactory.getLogger(ClientLimitFilter::class.java)
        private val paths = PathPatternRequestMatcher.withDefaults()

        /** The same path as Spring Security's filter, which exchanges the code. */
        private val WEB_RETURN = paths.matcher(OAuth2LoginAuthenticationFilter.DEFAULT_FILTER_PROCESSES_URI)
        private val CUSTOMER_WEB_RETURN = paths.matcher(CustomerGoogleSignIn.RETURN_PATH)
        private val APP_SIGN_IN = paths.matcher(HttpMethod.POST, "/api/sign-in/google/code")

        // Whatever the method, so that no other one, such as HEAD, gets around the count.
        private val CALLBACK = paths.matcher("/api/callback")
        private val TOWNS = paths.matcher("/api/towns")
        private val CUSTOMER_ADDRESSES = paths.matcher("/api/customer-space/addresses")
        private val CUSTOMER_LINK = paths.matcher("/api/customer-sign-in/link")
        private val CUSTOMER_SIGN_IN = paths.matcher("/api/customer-sign-in")
    }
}
