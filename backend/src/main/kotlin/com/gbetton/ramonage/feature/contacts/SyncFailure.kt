package com.gbetton.ramonage.feature.contacts

/** Why a customer change did not reach Google Contacts, as stored and exposed by the API. */
enum class SyncFailureReason(
    val value: String,
) {
    /** No account connected. */
    NOT_CONNECTED("not-connected"),

    /** The account withdrew the access: to connect again. */
    ACCESS_REVOKED("access-revoked"),

    /**
     * Google did not answer, or not in time: the customer goes at its next change, or at the next connection if it has
     * no contact yet. The contact of a deleted customer is deleted at the next connection or start of the back end.
     */
    GOOGLE_UNAVAILABLE("google-unavailable"),

    /** Google refused the contact or the request. */
    GOOGLE_REFUSED("google-refused"),
}

/** A customer change that could not be sent to Google Contacts. */
class SyncFailure(
    val reason: SyncFailureReason,
    cause: Throwable? = null,
) : RuntimeException("Not sent to Google Contacts: ${reason.value}", cause)
