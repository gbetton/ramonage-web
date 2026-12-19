package com.gbetton.ramonage.feature.auth

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.gbetton.ramonage.common.timedRestClient
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.URI
import java.time.Duration

/** Exchanges the one-time code that Google gave to the Android app. */
fun interface GoogleCodeExchange {
    /**
     * The ID token of the account the code was issued to, still to check with [GoogleIdTokenCheck], or null when the
     * code is not valid: malformed, expired, already used, issued for another OAuth client or without `openid`.
     *
     * @throws GoogleUnreachableException when Google does not answer, or refuses for another reason than the code.
     */
    fun idToken(code: String): String?
}

/**
 * Exchanges the code at Google's token endpoint, with the OAuth client of the web sign-in. Only the ID token is read
 * from the answer: the access token, and the refresh token Google may add, are dropped at once.
 */
@Component
class GoogleTokenEndpoint(
    registrations: ClientRegistrationRepository,
) : GoogleCodeExchange {
    private val registration = checkNotNull(registrations.findByRegistrationId("google"))
    private val http = timedRestClient(URI.create(registration.providerDetails.tokenUri), TIMEOUT)

    override fun idToken(code: String): String? {
        val form =
            LinkedMultiValueMap<String, String>().apply {
                add("grant_type", "authorization_code")
                add("code", code)
                add("client_id", registration.clientId)
                add("client_secret", registration.clientSecret)
                // The code was given to the app, not through a redirect: Google expects an empty address.
                add("redirect_uri", "")
            }
        val answer =
            try {
                http
                    .post()
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    // Read like a success: its error field tells whether the code is to blame.
                    .onStatus({ it == HttpStatus.BAD_REQUEST }) { _, _ -> }
                    .body<Answer>()
            } catch (e: RestClientException) {
                throw GoogleUnreachableException(e)
            }
        // Any other refusal comes from the back end's request: another code would not help.
        if (answer?.error != null && answer.error != INVALID_CODE) {
            throw GoogleUnreachableException(IllegalStateException("Google answered ${answer.error}"))
        }
        return answer?.idToken
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Answer(
        @param:JsonProperty("id_token") val idToken: String?,
        @param:JsonProperty("error") val error: String?,
    )

    private companion object {
        const val INVALID_CODE = "invalid_grant"

        /** The app waits for the answer. */
        val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
