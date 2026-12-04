package com.gbetton.ramonage.feature.contacts

import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse
import org.springframework.stereotype.Component

/** What Google gave for the consent of an account. */
data class GoogleGrant(
    /** The address of the account, or null if Google has not verified it. */
    val email: String?,
    /** Absent if Google gave none, which the back end cannot work without. */
    val refreshToken: String?,
    /** Whether the account let the app manage its contacts: Google lets it refuse one permission and grant others. */
    val contactsGranted: Boolean,
)

/** The OAuth exchanges with Google that connect an account's contacts. */
interface GoogleOAuth {
    /** Where to send the browser for the consent, with the state to check when it comes back. */
    fun authorizationRequest(request: HttpServletRequest): OAuth2AuthorizationRequest

    /** Trades the code Google sent back for the tokens of the account, and finds out which account it is. */
    fun exchange(
        authorization: OAuth2AuthorizationRequest,
        code: String,
    ): GoogleGrant
}

/**
 * The OAuth exchanges with Google, through Spring Security. They use the OAuth client of the sign-in, with other
 * permissions (the contacts) and another return address, so that the sign-in never sees them.
 */
@Component
class SpringGoogleOAuth(
    registrations: ClientRegistrationRepository,
    properties: GoogleContactsProperties,
) : GoogleOAuth {
    private val registration: ClientRegistration =
        ClientRegistration
            .withClientRegistration(checkNotNull(registrations.findByRegistrationId("google")))
            .registrationId(REGISTRATION_ID)
            .scope("email", CONTACTS_SCOPE)
            .redirectUri("{baseUrl}${GoogleContactsConnectionController.CALLBACK_PATH}")
            .build()

    private val resolver =
        DefaultOAuth2AuthorizationRequestResolver(
            InMemoryClientRegistrationRepository(registration),
            GoogleContactsConnectionController.START_PATH,
        ).apply {
            setAuthorizationRequestCustomizer(
                OAuth2AuthorizationRequestCustomizers.withPkce().andThen { request ->
                    request.additionalParameters {
                        // A refresh token, so that the back end keeps the access after the consent...
                        it["access_type"] = "offline"
                        // ...given again at every connection, since Google only gives one at the first consent.
                        it["prompt"] = "consent"
                        // Offers the account of the configuration first in Google's account chooser.
                        it["login_hint"] = properties.account
                    }
                },
            )
        }

    private val tokens = RestClientAuthorizationCodeTokenResponseClient()
    private val users = DefaultOAuth2UserService()

    override fun authorizationRequest(request: HttpServletRequest): OAuth2AuthorizationRequest =
        checkNotNull(resolver.resolve(request, REGISTRATION_ID))

    override fun exchange(
        authorization: OAuth2AuthorizationRequest,
        code: String,
    ): GoogleGrant {
        val response =
            OAuth2AuthorizationResponse
                .success(code)
                // Both are set by the resolver for every request it builds.
                .redirectUri(checkNotNull(authorization.redirectUri))
                .state(checkNotNull(authorization.state))
                .build()
        val token =
            tokens.getTokenResponse(
                OAuth2AuthorizationCodeGrantRequest(
                    registration,
                    OAuth2AuthorizationExchange(authorization, response),
                ),
            )
        val account = users.loadUser(OAuth2UserRequest(registration, token.accessToken)).attributes
        return GoogleGrant(
            email = (account["email"] as? String)?.lowercase()?.takeIf { account["email_verified"] == true },
            refreshToken = token.refreshToken?.tokenValue,
            contactsGranted = CONTACTS_SCOPE in token.accessToken.scopes,
        )
    }

    companion object {
        const val REGISTRATION_ID = "google-contacts"
        const val CONTACTS_SCOPE = "https://www.googleapis.com/auth/contacts"
    }
}
