package com.gbetton.ramonage.feature.admin

import java.time.Instant

/** An administrator added in the app. */
data class StoredAdmin(
    /** In lower case. */
    val email: String,
    val name: String?,
    val addedBy: String,
    val addedAt: Instant,
)

/** Where the administrators added in the app are kept. Addresses are given in lower case. */
interface AdminStore {
    /** Every administrator, in the order they were added. */
    fun findAll(): List<StoredAdmin>

    fun exists(email: String): Boolean

    /** Adds the administrator, and returns null if the address is already there. */
    fun insert(
        email: String,
        name: String?,
        addedBy: String,
    ): StoredAdmin?

    /** Changes the name of the administrator, and returns it, or null if it is not there. */
    fun updateName(
        email: String,
        name: String?,
    ): StoredAdmin?

    /** Removes the administrator, and returns whether it was there. */
    fun delete(email: String): Boolean
}
