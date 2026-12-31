package com.gbetton.ramonage.feature.availability

import org.springframework.stereotype.Component

/** The nearness is not valid. */
class InvalidCustomerNearnessException : RuntimeException("The nearness is not valid")

/** Gives and changes how near another appointment a slot is offered to the customers of the instance. */
@Component
class CustomerNearnessSettings(
    private val store: CustomerNearnessStore,
) {
    fun get(): CustomerNearness = store.find()

    /** Replaces the nearness, on behalf of the signed-in administrator [by], if it is valid. */
    fun change(
        nearness: CustomerNearness,
        by: String,
    ): CustomerNearness {
        if (nearness.maximum !in ALLOWED) throw InvalidCustomerNearnessException()
        store.save(nearness, by)
        return nearness
    }

    private companion object {
        // Like the slider of the appointment form.
        @Suppress("MagicNumber")
        val ALLOWED = 10..60 step 10
    }
}
