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

/**
 * Refuses the sign-ins beyond the limit of [GoogleSignInAttempts] before their code is sent to Google: 429 for the
 * Android app, and the sign-in screen with `erreur=trop-de-tentatives` for the browser on its return from Google.
 */
class GoogleSignInLimitFilter(
    private val attempts: GoogleSignInAttempts,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val fromBrowser = WEB_RETURN.matches(request)
        if ((!fromBrowser && !APP_SIGN_IN.matches(request)) || attempts.allow(clientNetwork(request))) {
            filterChain.doFilter(request, response)
            return
        }
        log.warn("Refused a Google sign-in: too many attempts from the same client")
        if (fromBrowser) {
            response.sendRedirect(SignInFailureHandler.signInPage(SignInFailureHandler.TOO_MANY_ATTEMPTS, null))
        } else {
            response.status = HttpStatus.TOO_MANY_REQUESTS.value()
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(GoogleSignInLimitFilter::class.java)
        private val paths = PathPatternRequestMatcher.withDefaults()

        /** The same path as Spring Security's filter, which exchanges the code. */
        val WEB_RETURN: PathPatternRequestMatcher =
            paths.matcher(OAuth2LoginAuthenticationFilter.DEFAULT_FILTER_PROCESSES_URI)
        val APP_SIGN_IN: PathPatternRequestMatcher = paths.matcher(HttpMethod.POST, "/api/sign-in/google/code")
    }
}
