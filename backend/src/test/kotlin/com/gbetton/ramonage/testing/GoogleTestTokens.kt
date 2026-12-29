package com.gbetton.ramonage.testing

import com.gbetton.ramonage.feature.auth.GoogleIdTokenConfig
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.json.webtoken.JsonWebSignature
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.client.util.Clock
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64

/** ID tokens signed as Google signs them, with a made-up key, and the verifiers that check them against it. */
object GoogleTestTokens {
    private val jsonFactory = GsonFactory.getDefaultInstance()
    private const val KEY_ID = "test-key"

    /**
     * A made-up key pair, never used by Google, with its self-signed certificate, made with:
     * `keytool -genkeypair -alias google-test -keyalg RSA -keysize 2048 -validity 36500 -storetype PKCS12
     * -keystore google-test-keys.p12 -storepass made-up-for-tests`. A certificate cannot be made with the JDK
     * alone, and Google's library reads its keys from certificates.
     */
    private val keyStore: KeyStore =
        KeyStore.getInstance("PKCS12").apply {
            checkNotNull(GoogleTestTokens::class.java.getResourceAsStream("/auth/google-test-keys.p12"))
                .use { load(it, PASSWORD) }
        }

    private val PASSWORD get() = "made-up-for-tests".toCharArray()

    private val privateKey = keyStore.getKey("google-test", PASSWORD) as PrivateKey

    private val certificatePem: String =
        "-----BEGIN CERTIFICATE-----\n" +
            Base64.getMimeEncoder().encodeToString(
                (keyStore.getCertificate("google-test") as X509Certificate).encoded,
            ) +
            "\n-----END CERTIFICATE-----\n"

    /** The payload signed with the made-up key, or with [key]. */
    fun sign(
        payload: GoogleIdToken.Payload,
        key: PrivateKey = privateKey,
    ): String {
        val header =
            JsonWebSignature
                .Header()
                .setAlgorithm("RS256")
                .setType("JWT")
                .setKeyId(KEY_ID)
        return JsonWebSignature.signUsingRsaSha256(key, jsonFactory, header, payload)
    }

    /** Google's keys, as the address of its key set gives them: the made-up key. */
    fun googleKeySet(): String {
        val publicKey = keyStore.getCertificate("google-test").publicKey as RSAPublicKey
        return JWKSet(RSAKey.Builder(publicKey).keyID(KEY_ID).build()).toString()
    }

    /** Google's keys, as its certificates URL gives them: the made-up certificate. */
    fun googleKeys(): MockLowLevelHttpResponse =
        MockLowLevelHttpResponse()
            .setContentType("application/json")
            .setContent(jsonFactory.toString(mapOf(KEY_ID to certificatePem)))

    /** A verifier of the tokens for [audience] at [now], which fetches Google's keys from [certificates]. */
    fun verifier(
        audience: String,
        now: Instant,
        certificates: MockLowLevelHttpResponse = googleKeys(),
    ): GoogleIdTokenVerifier {
        val transport = MockHttpTransport.Builder().setLowLevelHttpResponse(certificates).build()
        return GoogleIdTokenVerifier
            .Builder(GooglePublicKeysManager(transport, jsonFactory))
            .setAudience(listOf(audience))
            .setIssuers(GoogleIdTokenConfig.GOOGLE_ISSUERS)
            .setClock(Clock { now.toEpochMilli() })
            .build()
    }
}
