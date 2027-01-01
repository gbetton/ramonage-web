package com.gbetton.ramonage.feature.auth

import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/** What is limited by client address. */
enum class LimitedAttempt(
    /** As the database keeps it: never changed once used. */
    val value: String,
) {
    CUSTOMER_SIGN_IN("customer-sign-in"),
    ADMIN_SIGN_IN("admin-sign-in"),
    CALLBACK_REQUEST("callback-request"),
    PLACE_SEARCH("place-search"),
    CUSTOMER_LINK("customer-link"),
    PHONE_CHANGE("phone-change"),
}

/** Published when a client goes on with an attempt far beyond its limit. It never holds what was typed. */
data class AttemptsRepeated(
    val attempt: LimitedAttempt,
    /** An IPv4 address, or the network of an IPv6 one: see [clientNetwork]. */
    val client: String,
    /** The customer signed in, if any. */
    val customerId: UUID?,
)

/**
 * Tells of a client that goes on far beyond a limit, once a day for each kind of attempt. What was told is kept in
 * memory, so that a robot that goes on does not make a query each time.
 */
@Component
class RepeatedAttempts(
    private val events: ApplicationEventPublisher,
) {
    private val told = ClientAttempts(max = 1, PERIOD)

    /** Never throws: the attempt is refused all the same. What could not be told is told at the next one. */
    fun tell(repeated: AttemptsRepeated) {
        val key = "${repeated.attempt.value} ${repeated.client}"
        if (!told.allow(key)) return
        log.warn("A client goes on far beyond a limit: {}", repeated.attempt)
        try {
            events.publishEvent(repeated)
        } catch (
            // Whatever the listener meets, such as a database that is down. Its message may hold the address.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            told.forget(key)
            log.error("Not told: {}", error.javaClass.simpleName)
        }
    }

    private companion object {
        val PERIOD: Duration = Duration.ofDays(1)
        val log = LoggerFactory.getLogger(RepeatedAttempts::class.java)
    }
}
