package com.gbetton.ramonage.feature.customerspace

import com.gbetton.ramonage.feature.auth.ClientAttempts
import com.gbetton.ramonage.feature.auth.ClientLimit
import com.gbetton.ramonage.feature.auth.LimitedAttempt
import com.gbetton.ramonage.feature.auth.RepeatedAttempts
import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Component
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import java.time.Duration
import java.util.UUID

/**
 * Limits how many times a phone number is changed, by customer and by client address: the refusal of a number tells
 * that it is another customer's, so that many attempts would tell which numbers are.
 */
@Component
class PhoneChangeLimit(
    repeated: RepeatedAttempts,
) {
    private val byCustomer = ClientAttempts(MAX_BY_CUSTOMER, PERIOD)
    private val byClient = ClientLimit(LimitedAttempt.PHONE_CHANGE, MAX_BY_CLIENT, PERIOD, repeated)

    /** Counts an attempt of the customer in the current request, whatever its outcome; false beyond a limit. */
    fun allow(customerId: UUID): Boolean {
        // Both count it, even when the first already refuses it.
        val customerAllowed = byCustomer.allow(customerId.toString())
        val clientAllowed = byClient.allow(currentRequest())
        return customerAllowed && clientAllowed
    }

    /** The request itself: the proxy that Spring injects hides the header that holds the client's address. */
    private fun currentRequest(): HttpServletRequest =
        (RequestContextHolder.currentRequestAttributes() as ServletRequestAttributes).request

    internal companion object {
        /** A customer changes it once, or a few times to correct a mistake. */
        const val MAX_BY_CUSTOMER = 5

        /** Enough for a family or a company behind the same address. */
        const val MAX_BY_CLIENT = 20

        /** The customer space tells to wait this long. */
        private val PERIOD = Duration.ofHours(1)
    }
}
