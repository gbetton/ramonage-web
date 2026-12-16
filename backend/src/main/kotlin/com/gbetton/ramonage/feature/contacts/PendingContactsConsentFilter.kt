package com.gbetton.ramonage.feature.contacts

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Signs out the configured account that left its contacts consent for another page, by going back in the browser
 * for example: until it gives the consent, its session is only good for it. The request then goes on as if nobody
 * were signed in, so the API answers 401 and the front end shows the sign-in screen.
 */
class PendingContactsConsentFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val account = request.getSession(false)?.getAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE) as? String
        if (account != null && request.requestURI !in CONSENT_PATHS) {
            log.warn("Signing out {}: it left the consent for its contacts", account)
            SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        }
        filterChain.doFilter(request, response)
    }

    private companion object {
        val CONSENT_PATHS =
            setOf(GoogleContactsConnectionController.START_PATH, GoogleContactsConnectionController.CALLBACK_PATH)
        val log = LoggerFactory.getLogger(PendingContactsConsentFilter::class.java)
    }
}
