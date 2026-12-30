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
 * After a sign-in, sends the browser to the front end; but first to Google's consent for the contacts, the calendar,
 * the emails and the backups when the account signed in is the one of the configuration and is not connected, not any
 * more, or was before the app asked for all of them: the synchronization then starts without anyone asking for it.
 * The other administrators never see that consent. Until that account gives it, its session is only good for the
 * consent: [PendingContactsConsentFilter] and [GoogleContactsConnectionController] sign it out otherwise, so that it
 * never gets into the app without it.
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
            if (signedIn == account && !connected(account)) {
                log.info("Asking {} for its contacts, calendar, emails and backups", account)
                request.getSession(true).setAttribute(PENDING_ATTRIBUTE, account)
                GoogleContactsConnectionController.START_PATH
            } else {
                APP_PAGE
            }
        redirectStrategy.sendRedirect(request, response, target)
    }

    /** Whether [account] gave every permission. */
    private fun connected(account: String): Boolean =
        accounts.find()?.let { it.email == account && it.calendarGranted && it.emailGranted && it.driveGranted } == true

    companion object {
        /** The first page of the app: the customers, not `/`, which is the public home page. */
        const val APP_PAGE = "/clients"

        /** In the session, the configured account signed in but whose contacts consent is still to come. */
        val PENDING_ATTRIBUTE = "${ContactsConsentAtSignIn::class.java.name}.pending"

        private val log = LoggerFactory.getLogger(ContactsConsentAtSignIn::class.java)
    }
}
