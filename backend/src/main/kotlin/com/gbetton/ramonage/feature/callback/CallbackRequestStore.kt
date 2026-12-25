package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.services.ServiceKind

/** What a visitor gave to be called back, valid and in its stored form. */
data class CallbackRequest(
    /** At least one. */
    val services: Set<ServiceKind>,
    val lastName: String,
    val firstName: String,
    /** A French number in its usual form. */
    val phone: String,
    val town: String,
)

/** Where the callback requests are kept, each with the time it was sent. */
interface CallbackRequestStore {
    fun insert(request: CallbackRequest)
}
