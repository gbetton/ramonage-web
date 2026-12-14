package com.gbetton.ramonage.feature.customer

import java.time.Instant
import java.util.UUID

/** A [CustomerStore] in memory, for tests without a database. */
class InMemoryCustomerStore : CustomerStore {
    private val customers = linkedMapOf<UUID, StoredCustomer>()

    override fun findAll(): List<StoredCustomer> =
        customers.values.sortedWith(
            compareBy({ it.fields.lastName.lowercase() }, { it.fields.firstName?.lowercase() ?: "" }),
        )

    override fun find(id: UUID): StoredCustomer? = customers[id]

    override fun insert(
        fields: CustomerFields,
        by: String,
    ): StoredCustomer {
        val now = Instant.now()
        return StoredCustomer(UUID.randomUUID(), fields, now, now).also { customers[it.id] = it }
    }

    override fun update(
        id: UUID,
        fields: CustomerFields,
        by: String,
    ): StoredCustomer? = customers[id]?.copy(fields = fields, updatedAt = Instant.now())?.also { customers[id] = it }

    override fun delete(id: UUID): StoredCustomer? = customers.remove(id)
}
