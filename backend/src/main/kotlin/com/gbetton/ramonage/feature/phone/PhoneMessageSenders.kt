package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.common.timedRestClient
import com.gbetton.ramonage.feature.background.ApplicationDefaultAccessToken
import com.gbetton.ramonage.feature.background.GoogleCloudAccessToken
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import java.net.URI
import java.time.Duration

/** How this instance tells the phones. */
@ConfigurationProperties("ramonage.phones")
data class PhoneProperties(
    /** The Firebase project of the instance, the one of the Android app that it serves; without it, nothing is sent. */
    val firebaseProject: String? = null,
    /** The Firebase Cloud Messaging API. */
    val messagingUrl: URI = URI.create("https://fcm.googleapis.com"),
    /** How long to wait for Firebase: the sending happens in the background, nobody waits for it. */
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}

/** Tells a phone about a new request now, or throws. */
fun interface PhoneMessageSender {
    fun send(
        installationId: String,
        kind: RequestKind,
    )
}

/** The message was not sent, for a [reason] that can be logged. */
class PhoneMessageException(
    val reason: String,
    cause: Throwable,
) : RuntimeException(reason, cause)

/** Firebase no longer knows the phone: the app was removed, or no longer takes messages. */
class UnknownPhoneException(
    cause: Throwable,
) : RuntimeException("Firebase does not know the phone", cause)

@Configuration
class PhoneConfig {
    @Bean
    fun phoneMessageSender(properties: PhoneProperties): PhoneMessageSender =
        properties.firebaseProject?.takeIf { it.isNotBlank() }?.let {
            FirebaseMessageSender(it, properties, ApplicationDefaultAccessToken())
        } ?: LoggingMessageSender()
}

/**
 * Sends the messages through the Firebase Cloud Messaging API, as the service account of the back end. The message only
 * has data: the Android app writes the notification, in the channel of its kind.
 */
class FirebaseMessageSender(
    private val project: String,
    properties: PhoneProperties,
    private val accessToken: GoogleCloudAccessToken,
) : PhoneMessageSender {
    private val firebase = timedRestClient(properties.messagingUrl, properties.timeout)

    override fun send(
        installationId: String,
        kind: RequestKind,
    ) {
        val message =
            mapOf(
                "message" to
                    mapOf(
                        "fid" to installationId,
                        "data" to mapOf("kind" to kind.value),
                        // High: also wakes up a phone that sleeps. Dropped when the phone stays off for a day.
                        "android" to mapOf("priority" to "HIGH", "ttl" to "86400s"),
                    ),
            )
        val token = accessToken.current()
        try {
            firebase
                .post()
                .uri("/v1/projects/{project}/messages:send", project)
                .headers { it.setBearerAuth(token) }
                .body(message)
                .retrieve()
                .toBodilessEntity()
        } catch (error: RestClientResponseException) {
            if (error.isUnknownPhone()) throw UnknownPhoneException(error)
            throw PhoneMessageException("Firebase answered ${error.statusCode.value()}", error)
        } catch (error: RestClientException) {
            throw PhoneMessageException("Firebase out of reach", error)
        }
    }

    /** Not any 404: a wrong project would otherwise remove every phone. */
    private fun RestClientResponseException.isUnknownPhone() =
        statusCode.isSameCodeAs(HttpStatus.NOT_FOUND) && responseBodyAsString.contains("\"UNREGISTERED\"")
}

/** Only tells the log, on an instance without Firebase, such as a local one. */
class LoggingMessageSender : PhoneMessageSender {
    override fun send(
        installationId: String,
        kind: RequestKind,
    ) {
        log.info("Phone not told of a new {}, only logged here: no Firebase project is set", kind.value)
    }

    private companion object {
        val log = LoggerFactory.getLogger(LoggingMessageSender::class.java)
    }
}
