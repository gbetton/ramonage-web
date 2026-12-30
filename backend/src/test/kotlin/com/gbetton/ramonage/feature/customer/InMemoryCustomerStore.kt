package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.FrenchPhone
import java.text.Normalizer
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

    // A single thread uses it.
    override fun findToChange(id: UUID): StoredCustomer? = find(id)

    override fun findByEmail(email: String): List<StoredCustomer> = findAll().filter { it.fields.email == email }

    override fun findPage(
        search: String?,
        sharedEmail: Boolean,
        offset: Long,
        limit: Int,
    ): StoredPage {
        val found =
            (if (sharedEmail) withSharedEmail() else findAll()).filter { customer ->
                val fields = customer.fields
                search == null ||
                    listOfNotNull(
                        listOfNotNull(fields.lastName, fields.firstName).joinToString(" "),
                        fields.fullName(),
                        fields.phone,
                        fields.email,
                        fields.address,
                    ).any { it.simplified().contains(search.simplified()) }
            }
        return StoredPage(
            found
                .asSequence()
                .drop(offset.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                .take(limit)
                .toList(),
            found.size,
            withSharedEmail().size,
        )
    }

    // As the database's simplified(): lower case, without accents nor spaces.
    private fun String.simplified() =
        Normalizer
            .normalize(this, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase()
            .replace(Regex("\\s+"), "")

    override fun findByPhone(phone: String): StoredCustomer? =
        customers.values.firstOrNull { FrenchPhone.digits(it.fields.phone) == FrenchPhone.digits(phone) }

    override fun lockUnique(
        phone: String,
        email: String?,
    ) {
        // A single thread uses it.
    }

    private fun withSharedEmail() =
        findAll()
            .filter { it.fields.email != null }
            .groupBy { it.fields.email }
            .toSortedMap(compareBy { it })
            .values
            .filter { it.size > 1 }
            .flatten()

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
