package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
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

/**
 * Manages the customers: checks their details before storing them, keeps each change in the history, and tells it to
 * the other features once it is committed.
 */
@Component
class CustomerBook(
    private val store: CustomerStore,
    private val changes: ChangeLog,
    private val events: ApplicationEventPublisher,
) {
    fun list(): List<StoredCustomer> = store.findAll()

    fun find(id: UUID): StoredCustomer = store.find(id) ?: throw UnknownCustomerException(id)

    /**
     * The page [number] of the customers, from 1, [PAGE_SIZE] at most, with how many there are in all; only those
     * that match [search], if it has more than spaces.
     */
    fun page(
        number: Int,
        search: String?,
    ): StoredPage {
        if (number < 1) throw InvalidCustomerException("page")
        if ((search?.length ?: 0) > MAX_SEARCH_LENGTH) throw InvalidCustomerException("search")
        val wanted = search?.takeIf { it.isNotBlank() }
        // In Long: the offset of the last pages would overflow an Int.
        return store.findPage(wanted, (number - 1L) * PAGE_SIZE, PAGE_SIZE)
    }

    /** Adds a customer, on behalf of the signed-in administrator [by]. */
    @Transactional
    fun create(
        input: CustomerInput,
        by: String,
    ): StoredCustomer =
        store.insert(validate(input), by).also { published(it, CustomerChanged.Change.CREATED, emptySet(), by) }

    /** Replaces the details of a customer, on behalf of the signed-in administrator [by]. */
    @Transactional
    fun update(
        id: UUID,
        input: CustomerInput,
        by: String,
    ): StoredCustomer {
        val fields = validate(input)
        val previous = store.find(id) ?: throw UnknownCustomerException(id)
        val updated = store.update(id, fields, by) ?: throw UnknownCustomerException(id)
        published(updated, CustomerChanged.Change.UPDATED, fields.changedFrom(previous.fields), by)
        return updated
    }

    /** Deletes a customer, on behalf of the signed-in administrator [by]. */
    @Transactional
    fun delete(
        id: UUID,
        by: String,
    ) {
        events.publishEvent(CustomerDeleting(id, by))
        val deleted = store.delete(id) ?: throw UnknownCustomerException(id)
        published(deleted, CustomerChanged.Change.DELETED, emptySet(), by)
    }

    private fun published(
        customer: StoredCustomer,
        change: CustomerChanged.Change,
        changedFields: Set<ChangedField>,
        by: String,
    ) {
        val changeId =
            changes.add(
                Change(
                    subject = ChangeSubject.CUSTOMER,
                    recordId = customer.id,
                    customerName = customer.fields.fullName(),
                    action =
                        when (change) {
                            CustomerChanged.Change.CREATED -> ChangeAction.CREATE
                            CustomerChanged.Change.UPDATED -> ChangeAction.UPDATE
                            CustomerChanged.Change.DELETED -> ChangeAction.DELETE
                        },
                    changedFields = changedFields,
                    by = by,
                ),
            )
        events.publishEvent(CustomerChanged(customer, change, by, changeId))
    }

    /** The fields that differ from [previous]. */
    private fun CustomerFields.changedFrom(previous: CustomerFields): Set<ChangedField> =
        listOfNotNull(
            ChangedField.FIRST_NAME.takeIf { firstName != previous.firstName },
            ChangedField.LAST_NAME.takeIf { lastName != previous.lastName },
            ChangedField.PHONE.takeIf { phone != previous.phone },
            ChangedField.EMAIL.takeIf { email != previous.email },
            ChangedField.ADDRESS.takeIf { address != previous.address },
            ChangedField.NOTES.takeIf { notes != previous.notes },
            ChangedField.INSERTS.takeIf { inserts != previous.inserts },
            ChangedField.FLUE_PIPE.takeIf { fluePipe != previous.fluePipe },
            ChangedField.HEATING_SYSTEMS.takeIf { heatingSystems != previous.heatingSystems },
        ).toSet()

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

    companion object {
        const val PAGE_SIZE = 10
        private const val MAX_NAME_LENGTH = 100
        private const val MAX_ADDRESS_LENGTH = 300
        private const val MAX_NOTES_LENGTH = 2000
        private const val MAX_SEARCH_LENGTH = 200
    }
}

class InvalidCustomerException(
    fields: String,
) : RuntimeException("Not valid: $fields")

class UnknownCustomerException(
    id: UUID,
) : RuntimeException("There is no customer $id")
