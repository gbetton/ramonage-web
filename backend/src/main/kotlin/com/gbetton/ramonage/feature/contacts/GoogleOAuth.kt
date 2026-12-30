package com.gbetton.ramonage.feature.contacts

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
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
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.net.http.HttpClient
import java.time.Clock
import java.time.Instant

/** What Google gave for the consent of an account. */
data class GoogleGrant(
    /** The address of the account, or null if Google has not verified it. */
    val email: String?,
    /** Absent if Google gave none, which the back end cannot work without. */
    val refreshToken: String?,
    /** Whether the account granted every permission: Google lets it refuse one and grant the others. */
    val everythingGranted: Boolean,
)

/** A token that gives access to what the account granted until [expiresAt]. */
data class GoogleAccessToken(
    val value: String,
    val expiresAt: Instant,
)

/** Google will not give an access token anymore: the account withdrew the access, or it expired. */
class GoogleAccessRevokedException : RuntimeException("Google withdrew the access to the account")

/** The OAuth exchanges with Google that connect an account: its contacts, its calendar, its emails and the backups. */
interface GoogleOAuth {
    /** Where to send the browser for the consent, with the state to check when it comes back. */
    fun authorizationRequest(request: HttpServletRequest): OAuth2AuthorizationRequest

    /** Trades the code Google sent back for the tokens of the account, and finds out which account it is. */
    fun exchange(
        authorization: OAuth2AuthorizationRequest,
        code: String,
    ): GoogleGrant

    /**
     * A new access token from the refresh token kept at the connection: for everything the account granted, or only for
     * [scope], one of its permissions.
     */
    fun refresh(
        refreshToken: String,
        scope: String? = null,
    ): GoogleAccessToken
}

/**
 * The OAuth exchanges with Google, through Spring Security. They use the OAuth client of the sign-in, with other
 * permissions (the contacts, a calendar of the app's own, sending emails, and the files of the app's own in Google
 * Drive) and another return address, so that the sign-in never sees them.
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
            .scope("email", CONTACTS_SCOPE, CALENDAR_SCOPE, EMAIL_SCOPE, DRIVE_SCOPE)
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

    /** The clock of the access tokens' expiry, the same as [GoogleAccessTokens]'s in the tests. */
    internal var clock: Clock = Clock.systemUTC()

    private val tokens = RestClientAuthorizationCodeTokenResponseClient()
    private val users = DefaultOAuth2UserService()
    private val http =
        RestClient
            .builder()
            .requestFactory(
                JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(properties.timeout).build())
                    .apply { setReadTimeout(properties.timeout) },
            ).build()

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
            everythingGranted =
                token.accessToken.scopes.containsAll(
                    setOf(CONTACTS_SCOPE, CALENDAR_SCOPE, EMAIL_SCOPE, DRIVE_SCOPE),
                ),
        )
    }

    override fun refresh(
        refreshToken: String,
        scope: String?,
    ): GoogleAccessToken {
        val form =
            LinkedMultiValueMap<String, String>().apply {
                add("grant_type", "refresh_token")
                add("refresh_token", refreshToken)
                add("client_id", registration.clientId)
                add("client_secret", registration.clientSecret)
                scope?.let { add("scope", it) }
            }
        val token =
            try {
                http
                    .post()
                    .uri(registration.providerDetails.tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body<RefreshedToken>()
            } catch (error: HttpClientErrorException) {
                // The answer once the account withdrew the access, or the refresh token expired.
                if (error.responseBodyAsString.contains("invalid_grant")) throw GoogleAccessRevokedException()
                throw error
            }
        return checkNotNull(token).let { GoogleAccessToken(it.accessToken, clock.instant().plusSeconds(it.expiresIn)) }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class RefreshedToken(
        @param:JsonProperty("access_token") val accessToken: String,
        @param:JsonProperty("expires_in") val expiresIn: Long,
    )

    companion object {
        const val REGISTRATION_ID = "google-contacts"
        const val CONTACTS_SCOPE = "https://www.googleapis.com/auth/contacts"

        /** The calendars that the app creates, and no other calendar of the account. */
        const val CALENDAR_SCOPE = "https://www.googleapis.com/auth/calendar.app.created"

        /** Sending emails, without reading nor changing anything in the mailbox. */
        const val EMAIL_SCOPE = "https://www.googleapis.com/auth/gmail.send"

        /** The files that the app creates in Google Drive, its backups, and no other file of the account. */
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
