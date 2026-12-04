package com.gbetton.ramonage.feature.admin

import java.time.Instant

/** An [AdminStore] in memory, for tests without a database. */
class InMemoryAdminStore : AdminStore {
    private val admins = linkedMapOf<String, StoredAdmin>()

    override fun findAll(): List<StoredAdmin> = admins.values.toList()

    override fun exists(email: String): Boolean = email in admins

    override fun insert(
        email: String,
        name: String?,
        addedBy: String,
    ): StoredAdmin? {
        if (email in admins) return null
        return StoredAdmin(email, name, addedBy, Instant.now()).also { admins[email] = it }
    }

    override fun updateName(
        email: String,
        name: String?,
    ): StoredAdmin? = admins[email]?.copy(name = name)?.also { admins[email] = it }

    override fun delete(email: String): Boolean = admins.remove(email) != null
}
