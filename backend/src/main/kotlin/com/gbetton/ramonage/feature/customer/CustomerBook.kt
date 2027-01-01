package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import com.gbetton.ramonage.feature.history.FORGOTTEN_NAME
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
    private val conflicts: CustomerConflicts,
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

    /** Adds a customer, on behalf of [by]; their phone and e-mail must be no other customer's. */
    @Transactional
    fun create(
        input: CustomerInput,
        by: Author,
    ): StoredCustomer {
        val fields = input.validated()
        store.lockUnique(fields.phone, fields.email)
        conflicts.checkPhone(fields.phone, except = null)
        conflicts.checkEmail(fields.email, except = null)
        return store.insert(fields, by.recorded).also { published(it, CustomerChanged.Change.CREATED, emptySet(), by) }
    }

    /**
     * Replaces the details of a customer, on behalf of [by]. Their phone must be no other customer's, and neither must
     * a new e-mail; one shared since before this rule does not keep the rest from being changed. The address stays the
     * same while an appointment is planned.
     */
    @Transactional
    fun update(
        id: UUID,
        input: CustomerInput,
        by: Author,
    ): StoredCustomer {
        val fields = input.validated()
        // Before reading the e-mail that the customer has: it could change meanwhile.
        store.lockUnique(fields.phone, fields.email)
        val previous = store.findToChange(id) ?: throw UnknownCustomerException(id)
        conflicts.checkPhone(fields.phone, except = id)
        val emailChanged = fields.email != previous.fields.email
        if (emailChanged) conflicts.checkEmail(fields.email, except = id)
        conflicts.checkAddress(fields.address, previous)
        val updated = store.update(id, fields, by.recorded) ?: throw UnknownCustomerException(id)
        if (emailChanged) events.publishEvent(CustomerEmailChanged(id))
        published(updated, CustomerChanged.Change.UPDATED, fields.changedFrom(previous.fields), by)
        return updated
    }

    /**
     * Changes how to reach a customer, on behalf of [by], and nothing else: only the [phone] and the [address] are
     * checked, since the rest may have been stored before its rules. The phone must be no other customer's, and the
     * address stays the same while an appointment is planned.
     */
    @Transactional
    fun updateContactDetails(
        id: UUID,
        phone: String,
        address: String,
        by: Author,
    ): StoredCustomer {
        val newPhone = phone.trim()
        val newAddress = address.trim()
        refuse("phone".takeIf { !FrenchPhone.isValid(newPhone) }, "address".takeIf { !isValidAddress(newAddress) })
        store.lockUnique(newPhone, email = null)
        conflicts.checkPhone(newPhone, except = id)
        return change(id, by) { it.copy(phone = newPhone, address = newAddress) }
    }

    /** Changes what a customer heats with, on behalf of [by], and nothing else. */
    @Transactional
    fun updateInstallation(
        id: UUID,
        inserts: Set<Insert>,
        fluePipe: Boolean,
        heatingSystems: Set<HeatingSystem>,
        by: Author,
    ): StoredCustomer =
        change(id, by) { it.copy(inserts = inserts, fluePipe = fluePipe, heatingSystems = heatingSystems) }

    /** Stores what [changed] makes of the details of a customer, and tells it; nothing when they stay the same. */
    private fun change(
        id: UUID,
        by: Author,
        changed: (CustomerFields) -> CustomerFields,
    ): StoredCustomer {
        val previous = store.findToChange(id) ?: throw UnknownCustomerException(id)
        val fields = changed(previous.fields)
        if (fields == previous.fields) return previous
        conflicts.checkAddress(fields.address, previous)
        val updated = store.update(id, fields, by.recorded) ?: throw UnknownCustomerException(id)
        published(updated, CustomerChanged.Change.UPDATED, fields.changedFrom(previous.fields), by)
        return updated
    }

    /**
     * Deletes a customer, on behalf of [by], and their name from the history, which tells the deletion without it. The
     * customer cannot do it while an appointment is planned, as nobody would be told that it is cancelled; an
     * administrator can.
     */
    @Transactional
    fun delete(
        id: UUID,
        by: Author,
    ) {
        if (by == Author.Customer) {
            store.findToChange(id) ?: throw UnknownCustomerException(id)
            conflicts.checkNothingPlanned(id)
        }
        events.publishEvent(CustomerDeleting(id, by.recorded))
        val deleted = store.delete(id) ?: throw UnknownCustomerException(id)
        changes.forgetNameOf(id)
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
                    customerId = customer.id,
                    customerName =
                        if (change == CustomerChanged.Change.DELETED) FORGOTTEN_NAME else customer.fields.fullName(),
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

    companion object {
        const val PAGE_SIZE = 10
        private const val MAX_SEARCH_LENGTH = 200
    }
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

class UnknownCustomerException(
    id: UUID,
) : RuntimeException("There is no customer $id")
