package com.gbetton.ramonage.feature.auth

import java.util.UUID

/** Which customer a Google account signs in. */
fun interface GoogleCustomers {
    /**
     * Opens the account of the customer whose record has this [email], which Google has verified, unless they have one,
     * and keeps that they sign in now. Null when no record has it, or several.
     */
    fun signIn(email: String): UUID?
}
