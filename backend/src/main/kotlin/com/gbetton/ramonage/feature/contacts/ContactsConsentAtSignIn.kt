package com.gbetton.ramonage.feature.contacts

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.DefaultRedirectStrategy
import org.springframework.security.web.authentication.AuthenticationSuccessHandler
import org.springframework.stereotype.Component

/**
 * After a sign-in, sends the browser to the front end; but first to Google's consent for the contacts when the
 * account signed in is the one of the configuration and its contacts are not connected, or not any more: the
 * synchronization then starts without anyone asking for it. The other administrators never see that consent.
 * Until that account gives it, its session is only good for the consent: [PendingContactsConsentFilter] and
 * [GoogleContactsConnectionController] sign it out otherwise, so that it never gets into the app without it.
 */
@Component
class ContactsConsentAtSignIn(
    private val accounts: GoogleAccountStore,
    private val properties: GoogleContactsProperties,
) : AuthenticationSuccessHandler {
    private val redirectStrategy = DefaultRedirectStrategy()

    override fun onAuthenticationSuccess(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authentication: Authentication,
    ) {
        val account = properties.account.lowercase()
        val signedIn = (authentication.principal as? OidcUser)?.email?.lowercase()
        val target =
            if (signedIn == account && accounts.find()?.email != account) {
                log.info("Asking {} for its contacts", account)
                request.getSession(true).setAttribute(PENDING_ATTRIBUTE, account)
                GoogleContactsConnectionController.START_PATH
            } else {
                APP_PAGE
            }
        redirectStrategy.sendRedirect(request, response, target)
    }

    companion object {
        /** The front end, which opens on its first page. */
        const val APP_PAGE = "/"

        /** In the session, the configured account signed in but whose contacts consent is still to come. */
        val PENDING_ATTRIBUTE = "${ContactsConsentAtSignIn::class.java.name}.pending"

        private val log = LoggerFactory.getLogger(ContactsConsentAtSignIn::class.java)
    }
}
