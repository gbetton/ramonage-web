package com.gbetton.ramonage.feature.contacts

import java.time.Instant

/** The Google account connected, with what lets the back end reach its contacts. */
data class ConnectedAccount(
    val email: String,
    val refreshToken: String,
    /** The administrator who connected it. */
    val connectedBy: String,
    val connectedAt: Instant,
)

/** Where the connected Google account is kept: one at most. */
interface GoogleAccountStore {
    fun find(): ConnectedAccount?

    /** Connects [email], in place of the account connected before, if any. */
    fun save(
        email: String,
        refreshToken: String,
        by: String,
    ): ConnectedAccount

    /** Forgets [account], whose access was withdrawn, unless a new connection replaced it since. */
    fun delete(account: ConnectedAccount)
}
