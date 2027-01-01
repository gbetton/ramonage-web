package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.HttpServletRequest
import java.time.Duration

/**
 * Limits an [attempt] by client address, at most [max] in the [period], and tells the administrators of a client that
 * goes on: a person stops once told to wait, a robot does not.
 */
class ClientLimit(
    val attempt: LimitedAttempt,
    private val max: Int,
    period: Duration,
    private val repeated: RepeatedAttempts,
) {
    private val attempts = ClientAttempts(max, period)

    /** Counts the attempt of [request]; false beyond the limit. */
    fun allow(request: HttpServletRequest): Boolean {
        val client = clientNetwork(request)
        val count = attempts.count(client)
        if (count >= max * FAR_BEYOND) {
            repeated.tell(AttemptsRepeated(attempt, client, signedInCustomer()?.customerId))
        }
        return count <= max
    }

    internal companion object {
        /** How many times the limit an alert takes. */
        const val FAR_BEYOND = 2
    }
}
