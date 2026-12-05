package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.common.FrenchPhone
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.util.UUID

/** The details of a customer, as typed. */
data class CustomerInput(
    val firstName: String?,
    val lastName: String,
    val phone: String,
    val email: String?,
    val address: String,
    val notes: String?,
    val inserts: Set<Insert>,
    val fluePipe: Boolean,
    val heatingSystems: Set<HeatingSystem>,
)

/** Manages the customers: checks their details before storing them, and tells each change to the other features. */
@Component
class CustomerBook(
    private val store: CustomerStore,
    private val events: ApplicationEventPublisher,
) {
    fun list(): List<StoredCustomer> = store.findAll()

    /** Adds a customer, on behalf of the signed-in administrator [by]. */
    fun create(
        input: CustomerInput,
        by: String,
    ): StoredCustomer = store.insert(validate(input), by).also { published(it, CustomerChanged.Change.CREATED, by) }

    /** Replaces the details of a customer, on behalf of the signed-in administrator [by]. */
    fun update(
        id: UUID,
        input: CustomerInput,
        by: String,
    ): StoredCustomer {
        val updated = store.update(id, validate(input), by) ?: throw UnknownCustomerException(id)
        published(updated, CustomerChanged.Change.UPDATED, by)
        return updated
    }

    /** Deletes a customer, on behalf of the signed-in administrator [by]. */
    fun delete(
        id: UUID,
        by: String,
    ) {
        val deleted = store.delete(id) ?: throw UnknownCustomerException(id)
        published(deleted, CustomerChanged.Change.DELETED, by)
    }

    private fun published(
        customer: StoredCustomer,
        change: CustomerChanged.Change,
        by: String,
    ) = events.publishEvent(CustomerChanged(customer, change, by))

    /**
     * Trims every field and drops the empty optional ones; at least one insert type and one heating system are
     * required. The phone and the e-mail must already be written in their
     * usual form (`06 12 34 56 78`, an address in lower case): they are not rewritten.
     */
    fun validate(input: CustomerInput): CustomerFields {
        val email = input.email.optional()
        val fields =
            CustomerFields(
                firstName = input.firstName.optional(),
                lastName = input.lastName.trim(),
                phone = input.phone.trim(),
                email = email,
                address = input.address.trim(),
                notes = input.notes.optional(),
                inserts = input.inserts,
                fluePipe = input.fluePipe,
                heatingSystems = input.heatingSystems,
            )
        val invalid =
            listOfNotNull(
                "firstName".takeIf { (fields.firstName?.length ?: 0) > MAX_NAME_LENGTH },
                "lastName".takeIf { fields.lastName.isEmpty() || fields.lastName.length > MAX_NAME_LENGTH },
                "phone".takeIf { !FrenchPhone.isValid(fields.phone) },
                "email".takeIf { email != null && (email != email.lowercase() || !EmailAddress.isValid(email)) },
                "address".takeIf { fields.address.isEmpty() || fields.address.length > MAX_ADDRESS_LENGTH },
                "notes".takeIf { (fields.notes?.length ?: 0) > MAX_NOTES_LENGTH },
                "inserts".takeIf { fields.inserts.isEmpty() },
                "heatingSystems".takeIf { fields.heatingSystems.isEmpty() },
            )
        if (invalid.isNotEmpty()) {
            throw InvalidCustomerException(invalid.joinToString())
        }
        return fields
    }

    private fun String?.optional(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val MAX_NAME_LENGTH = 100
        const val MAX_ADDRESS_LENGTH = 300
        const val MAX_NOTES_LENGTH = 2000
    }
}

class InvalidCustomerException(
    fields: String,
) : RuntimeException("Not valid: $fields")

class UnknownCustomerException(
    id: UUID,
) : RuntimeException("There is no customer $id")
