package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.services.ServiceKind
import java.time.Instant
import java.time.Period
import java.util.UUID

/** What a visitor gave to be called back, valid and in its stored form. */
data class CallbackRequest(
    /** At least one. */
    val services: Set<ServiceKind>,
    /** Empty when the visitor gave none, and always without chimney sweeping. */
    val inserts: Set<Insert>,
    val lastName: String,
    val firstName: String,
    /** A French number in its usual form. */
    val phone: String,
    val town: String,
)

/** A callback request as it is kept. */
data class StoredCallbackRequest(
    val id: UUID,
    val request: CallbackRequest,
    val sentAt: Instant,
    /** Null while the request is to handle. */
    val handledAt: Instant? = null,
    /** The customer created from the request, with whom it is deleted; null without one. */
    val customerId: UUID? = null,
    /** The customer whose number is the one to call back, now; null when it is no customer's. */
    val phoneCustomer: PhoneCustomer? = null,
)

/** The customer who has a phone number. */
data class PhoneCustomer(
    val id: UUID,
    val firstName: String?,
    val lastName: String,
)

/** Some of the callback requests, with how many there are in all, and how many of these are to handle. */
data class StoredCallbackPage(
    val requests: List<StoredCallbackRequest>,
    val total: Int,
    val toHandle: Int,
)

/** Where the callback requests are kept, each with the time it was sent. */
interface CallbackRequestStore {
    /** Keeps a request sent now, to handle. */
    fun insert(request: CallbackRequest)

    /**
     * Keeps a request as it is, with its own times and customer, such as a sample one. Its [phoneCustomer] is not kept:
     * it is looked for at each reading.
     */
    fun insert(stored: StoredCallbackRequest)

    /** The requests to handle, the oldest first, then the handled ones, the latest handled first. */
    fun findAll(): List<StoredCallbackRequest>

    /**
     * At most [limit] requests after the first [offset], sorted like [findAll], with how many there are in all;
     * only those whose name, phone or town contains [search], if any, ignoring the case, the accents and the spaces.
     */
    fun findPage(
        search: String?,
        offset: Long,
        limit: Int,
    ): StoredCallbackPage

    fun countToHandle(): Int

    fun find(id: UUID): StoredCallbackRequest?

    /**
     * Marks a request as handled now, unless it already is, or puts it back among the ones to handle. Returns whether
     * there is such a request.
     */
    fun setHandled(
        id: UUID,
        handled: Boolean,
    ): Boolean

    /**
     * Links a request to the customer created from it, and marks it as handled now, unless it already is. Returns
     * whether it did: not when the request is gone, or already has a customer.
     */
    fun setCustomer(
        id: UUID,
        customerId: UUID,
    ): Boolean

    /**
     * Deletes the requests sent more than [RETENTION] ago, handled or not. The customer created from one stays, with a
     * period of their own.
     */
    fun deleteOld()

    companion object {
        /** How long a request is kept once sent: see docs/PERSONAL_DATA.md. */
        val RETENTION: Period = Period.ofMonths(6)
    }
}
