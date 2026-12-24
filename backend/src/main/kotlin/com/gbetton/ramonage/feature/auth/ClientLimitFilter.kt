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
 * `erreur=trop-de-tentatives` for a browser on its return from Google. Every attempt counts, whatever its outcome.
 */
class ClientLimitFilter : OncePerRequestFilter() {
    /** What is counted together, on [routes], with a count of its own. */
    private class Limit(
        val what: String,
        val attempts: ClientAttempts,
        vararg val routes: PathPatternRequestMatcher,
    )

    private val limits =
        listOf(
            // So that nobody can have Google limit the OAuth client of the instance with made-up codes.
            Limit("Google sign-in", ClientAttempts(MAX_SIGN_INS, SIGN_IN_PERIOD), WEB_RETURN, APP_SIGN_IN),
        )

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val limit = limits.find { limit -> limit.routes.any { it.matches(request) } }
        if (limit == null || limit.attempts.allow(clientNetwork(request))) {
            filterChain.doFilter(request, response)
            return
        }
        log.warn("Refused a {}: too many attempts from the same client", limit.what)
        if (WEB_RETURN.matches(request)) {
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

        private val log = LoggerFactory.getLogger(ClientLimitFilter::class.java)
        private val paths = PathPatternRequestMatcher.withDefaults()

        /** The same path as Spring Security's filter, which exchanges the code. */
        private val WEB_RETURN = paths.matcher(OAuth2LoginAuthenticationFilter.DEFAULT_FILTER_PROCESSES_URI)
        private val APP_SIGN_IN = paths.matcher(HttpMethod.POST, "/api/sign-in/google/code")
    }
}
