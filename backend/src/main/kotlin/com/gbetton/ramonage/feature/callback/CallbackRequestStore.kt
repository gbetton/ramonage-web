package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.services.ServiceKind
import java.time.Instant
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
)

/** Where the callback requests are kept, each with the time it was sent. */
interface CallbackRequestStore {
    fun insert(request: CallbackRequest)

    /** The requests to handle, the oldest first, then the handled ones, the latest handled first. */
    fun findAll(): List<StoredCallbackRequest>

    /**
     * Marks a request as handled now, unless it already is, or puts it back among the ones to handle. Returns whether
     * there is such a request.
     */
    fun setHandled(
        id: UUID,
        handled: Boolean,
    ): Boolean
}
