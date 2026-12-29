package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.common.Insert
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
     * that match [search], if it has more than spaces, and with [sharedEmail], only those whose e-mail is also another
     * customer's.
     */
    fun page(
        number: Int,
        search: String?,
        sharedEmail: Boolean,
    ): StoredPage {
        if (number < 1) throw InvalidCustomerException("page")
        if ((search?.length ?: 0) > MAX_SEARCH_LENGTH) throw InvalidCustomerException("search")
        val wanted = search?.takeIf { it.isNotBlank() }
        // In Long: the offset of the last pages would overflow an Int.
        return store.findPage(wanted, sharedEmail, (number - 1L) * PAGE_SIZE, PAGE_SIZE)
    }

    /** Adds a customer, on behalf of [by]; their e-mail must be no other customer's. */
    @Transactional
    fun create(
        input: CustomerInput,
        by: Author,
    ): StoredCustomer {
        val fields = validate(input)
        store.lockFor(fields.email)
        store.refuseUsed(fields.email, except = null)
        return store.insert(fields, by.recorded).also { published(it, CustomerChanged.Change.CREATED, emptySet(), by) }
    }

    /**
     * Replaces the details of a customer, on behalf of [by]. A new e-mail must be no other
     * customer's; one shared since before this rule does not keep the rest from being changed.
     */
    @Transactional
    fun update(
        id: UUID,
        input: CustomerInput,
        by: Author,
    ): StoredCustomer {
        val fields = validate(input)
        // Before reading the e-mail that the customer has: it could change meanwhile.
        store.lockFor(fields.email)
        val previous = store.find(id) ?: throw UnknownCustomerException(id)
        val emailChanged = fields.email != previous.fields.email
        if (emailChanged) store.refuseUsed(fields.email, except = id)
        val updated = store.update(id, fields, by.recorded) ?: throw UnknownCustomerException(id)
        if (emailChanged) events.publishEvent(CustomerEmailChanged(id))
        published(updated, CustomerChanged.Change.UPDATED, fields.changedFrom(previous.fields), by)
        return updated
    }

    /** Deletes a customer, on behalf of [by]. */
    @Transactional
    fun delete(
        id: UUID,
        by: Author,
    ) {
        events.publishEvent(CustomerDeleting(id, by.recorded))
        val deleted = store.delete(id) ?: throw UnknownCustomerException(id)
        published(deleted, CustomerChanged.Change.DELETED, emptySet(), by)
    }

    private fun published(
        customer: StoredCustomer,
        change: CustomerChanged.Change,
        changedFields: Set<ChangedField>,
        by: Author,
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
                    by = by.recorded,
                ),
            )
        events.publishEvent(CustomerChanged(customer, change, by.recorded, changeId))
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
     * Trims every field and drops the empty optional ones. The phone and the e-mail must already be written in their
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

/** Without an [email], there is nothing to keep unique, and nobody has to wait. */
private fun CustomerStore.lockFor(email: String?) {
    if (email != null) lockEmail(email)
}

/** Refuses the [email] of a customer other than [except]; it must be locked, so that it stays free. */
private fun CustomerStore.refuseUsed(
    email: String?,
    except: UUID?,
) {
    if (email != null && emailUsed(email, except)) throw CustomerEmailUsedException()
}

class InvalidCustomerException(
    fields: String,
) : RuntimeException("Not valid: $fields")

/** Without the address: the message may be logged. */
class CustomerEmailUsedException : RuntimeException("The e-mail address is already the one of another customer")

class UnknownCustomerException(
    id: UUID,
) : RuntimeException("There is no customer $id")
