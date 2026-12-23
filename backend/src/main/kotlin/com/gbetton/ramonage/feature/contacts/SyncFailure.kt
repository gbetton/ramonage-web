package com.gbetton.ramonage.feature.contacts

/** Why a change did not reach Google Contacts or Google Calendar, as stored and exposed by the API. */
enum class SyncFailureReason(
    val value: String,
) {
    /** No account connected. */
    NOT_CONNECTED("not-connected"),

    /** The account withdrew the access: to connect again. */
    ACCESS_REVOKED("access-revoked"),

    /**
     * Google did not answer, not in time, or refused for too many requests: the change waits and is sent again later.
     */
    GOOGLE_UNAVAILABLE("google-unavailable"),

    /** Google refused the contact, the event or the request. */
    GOOGLE_REFUSED("google-refused"),
}

/** A change that could not be sent to Google Contacts or Google Calendar. */
class SyncFailure(
    val reason: SyncFailureReason,
    cause: Throwable? = null,
) : RuntimeException("Not sent to Google: ${reason.value}", cause)
