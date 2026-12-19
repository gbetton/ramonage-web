package com.gbetton.ramonage.feature.auth

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.StandardClaimNames
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Instant

/** Checks a Google ID token sent by the Android app. */
fun interface GoogleIdTokenCheck {
    /**
     * The Google account the token was issued to, or null when the token is not valid: malformed, wrongly signed,
     * expired, or issued by someone else than Google or for another OAuth client than the instance's.
     *
     * @throws GoogleUnreachableException when Google's keys, needed to check the signature, cannot be fetched.
     */
    fun verify(idToken: String): OidcUser?
}

/** Google does not answer, or not as expected, so nobody can sign in from the app for now. */
class GoogleUnreachableException(
    cause: Exception,
) : RuntimeException("Google cannot be reached", cause)

/**
 * Checks the token with Google's own library: signature against Google's keys (cached until they expire), issuer,
 * expiry, and audience. The account is given in the same form as a web sign-in, so that the rest of the app, such as
 * [signedInAdmin], treats both alike.
 */
class GoogleApiIdTokenCheck(
    private val verifier: GoogleIdTokenVerifier,
) : GoogleIdTokenCheck {
    override fun verify(idToken: String): OidcUser? {
        val token = parse(idToken) ?: return null
        val valid =
            try {
                verifier.verify(token)
            } catch (e: IOException) {
                throw GoogleUnreachableException(e)
            } catch (e: GeneralSecurityException) {
                throw GoogleUnreachableException(e)
            }
        return if (valid) token.toOidcUser(idToken) else null
    }

    private fun parse(idToken: String): GoogleIdToken? =
        // A token that is not even a JWT is just not valid: it says nothing about Google.
        @Suppress("SwallowedException")
        try {
            GoogleIdToken.parse(verifier.jsonFactory, idToken)
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }

    private fun GoogleIdToken.toOidcUser(value: String): OidcUser? {
        val expiresAt = payload.expirationTimeSeconds?.let(Instant::ofEpochSecond) ?: return null
        val issuedAt = payload.issuedAtTimeSeconds?.let(Instant::ofEpochSecond)
        val claims =
            buildMap<String, Any> {
                put(IdTokenClaimNames.SUB, payload.subject)
                put(IdTokenClaimNames.ISS, payload.issuer)
                put(IdTokenClaimNames.AUD, payload.audienceAsList)
                put(IdTokenClaimNames.EXP, expiresAt)
                issuedAt?.let { put(IdTokenClaimNames.IAT, it) }
                payload.email?.let { put(StandardClaimNames.EMAIL, it) }
                payload.emailVerified?.let { put(StandardClaimNames.EMAIL_VERIFIED, it) }
                (payload[StandardClaimNames.NAME] as? String)?.let { put(StandardClaimNames.NAME, it) }
            }
        val oidcToken = OidcIdToken(value, issuedAt, expiresAt, claims)
        return DefaultOidcUser(listOf(OidcUserAuthority(oidcToken)), oidcToken)
    }
}

@Configuration
class GoogleIdTokenConfig {
    /** The Android app asks Google for a token addressed to the instance's OAuth client, its `serverClientId`. */
    @Bean
    fun googleIdTokenCheck(
        @Value("\${spring.security.oauth2.client.registration.google.client-id}") clientId: String,
    ): GoogleIdTokenCheck =
        GoogleApiIdTokenCheck(
            GoogleIdTokenVerifier
                .Builder(NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(listOf(clientId))
                .setIssuers(GOOGLE_ISSUERS)
                .build(),
        )

    companion object {
        /** Google signs its ID tokens with either issuer. */
        val GOOGLE_ISSUERS = listOf("https://accounts.google.com", "accounts.google.com")
    }
}
