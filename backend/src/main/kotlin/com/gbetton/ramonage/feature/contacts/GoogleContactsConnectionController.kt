package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.auth.SignInFailureHandler
import com.gbetton.ramonage.feature.auth.signedInAdmin
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.client.RestClientException
import org.springframework.web.util.UriComponentsBuilder
import java.net.URI

/**
 * Connects the Google account of the instance, as [ContactsConsentAtSignIn] asks when it signs in: sends the browser
 * to Google for the consent, then keeps the access it gives, and goes on to the front end. When it fails, the history
 * page of the front end tells why: `connexion=autre-compte` (with the account chosen in `compte`) for an account other
 * than the configured one, `connexion=echec` otherwise. When the consent was asked at the sign-in of the configured
 * account, a failure signs it out instead, and the sign-in screen tells it to grant every permission.
 */
@Controller
class GoogleContactsConnectionController(
    private val google: GoogleOAuth,
    private val accounts: GoogleAccountStore,
    private val properties: GoogleContactsProperties,
    private val events: ApplicationEventPublisher,
) {
    @GetMapping(START_PATH)
    fun start(
        request: HttpServletRequest,
        session: HttpSession,
    ): ResponseEntity<Unit> {
        val authorization = google.authorizationRequest(request)
        session.setAttribute(SESSION_ATTRIBUTE, authorization)
        return redirect(URI.create(authorization.authorizationRequestUri))
    }

    @GetMapping(CALLBACK_PATH)
    fun callback(
        @RequestParam code: String?,
        @RequestParam state: String?,
        request: HttpServletRequest,
        response: HttpServletResponse,
        session: HttpSession,
    ): ResponseEntity<Unit> {
        val pending = session.getAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE) as? String
        session.removeAttribute(ContactsConsentAtSignIn.PENDING_ATTRIBUTE)
        // Used once: the same answer from Google cannot be replayed.
        val authorization = session.getAttribute(SESSION_ATTRIBUTE) as? OAuth2AuthorizationRequest
        session.removeAttribute(SESSION_ATTRIBUTE)
        // No code when the consent was refused or cancelled at Google; another state when the answer is forged.
        val grant =
            if (authorization != null && code != null && state == authorization.state) {
                exchange(authorization, code)
            } else {
                log.warn("Could not connect Google Contacts: no valid answer from Google")
                null
            }
        val failure = if (grant == null) historyPage("echec", null) else connect(grant)
        return when {
            failure == null -> redirect(URI.create(ContactsConsentAtSignIn.APP_PAGE))
            pending != null -> signOut(request, response, pending)
            else -> redirect(failure)
        }
    }

    private fun signOut(
        request: HttpServletRequest,
        response: HttpServletResponse,
        account: String,
    ): ResponseEntity<Unit> {
        log.warn("Signing out {}: it did not grant every permission asked", account)
        SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        return redirect(URI.create(SignInFailureHandler.signInPage(SignInFailureHandler.MISSING_PERMISSIONS, account)))
    }

    private fun exchange(
        authorization: OAuth2AuthorizationRequest,
        code: String,
    ): GoogleGrant? =
        try {
            google.exchange(authorization, code)
        } catch (error: OAuth2AuthorizationException) {
            log.warn("Could not connect Google Contacts: {}", error.error.errorCode)
            null
        } catch (error: RestClientException) {
            log.warn("Could not connect Google Contacts: {}", error.javaClass.simpleName)
            null
        }

    /** Keeps the access that [grant] gives, or returns the page that tells why it cannot. */
    private fun connect(grant: GoogleGrant): URI? {
        val account = properties.account.lowercase()
        return when {
            grant.email == null || !grant.everythingGranted || grant.refreshToken == null -> {
                log.warn(
                    "Could not connect Google Contacts: no verified address, permission missing or no refresh token",
                )
                historyPage("echec", null)
            }

            grant.email != account -> {
                log.warn("Refused to connect {} to Google Contacts: {} is expected", grant.email, account)
                historyPage("autre-compte", grant.email)
            }

            else -> {
                // Every request that reaches this controller is signed in, checked by SecurityConfig.
                val by = checkNotNull(signedInAdmin()?.email)
                accounts.save(account, grant.refreshToken, by)
                log.info("Connected {} to Google Contacts", account)
                events.publishEvent(GoogleContactsConnected(by))
                null
            }
        }
    }

    private fun historyPage(
        result: String,
        account: String?,
    ): URI {
        val target = UriComponentsBuilder.fromPath(HISTORY_PAGE).queryParam("connexion", result)
        // A template variable, so that encode() also encodes the + of an address such as name+tag@gmail.com.
        account?.let { target.queryParam("compte", "{compte}") }
        return target.encode().buildAndExpand(mapOf("compte" to account)).toUri()
    }

    private fun redirect(location: URI): ResponseEntity<Unit> =
        ResponseEntity.status(HttpStatus.FOUND).location(location).build()

    companion object {
        /** Where the front end sends the browser to connect the account. */
        const val START_PATH = "/oauth2/google-contacts"

        /** Where Google sends the browser back: to add to the authorized redirect URIs of the OAuth client. */
        const val CALLBACK_PATH = "/oauth2/google-contacts/callback"

        /** The history page of the front end, which tells why a connection failed. */
        const val HISTORY_PAGE = "/historique"

        private val SESSION_ATTRIBUTE = "${GoogleContactsConnectionController::class.java.name}.authorization"
        private val log = LoggerFactory.getLogger(GoogleContactsConnectionController::class.java)
    }
}
