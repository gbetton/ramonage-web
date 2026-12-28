package com.gbetton.ramonage.feature.customer

import java.util.UUID

/** Published once a customer is stored, changed or deleted, for the features that follow the customers. */
data class CustomerChanged(
    /** The customer as stored, or as it was before its deletion. */
    val customer: StoredCustomer,
    val change: Change,
    /** The administrator who made the change. */
    val by: String,
    /** The change in the history, or null for a customer sent to Google Contacts without a change. */
    val changeId: Long? = null,
) {
    enum class Change { CREATED, UPDATED, DELETED }
}

/**
 * Published once the e-mail of a customer is changed or removed, in the same transaction, for what was only granted to
 * whoever reads the previous one, such as their account.
 */
data class CustomerEmailChanged(
    val customerId: UUID,
)

/**
 * Published just before a customer is deleted, in the same transaction, for the features whose records go with it,
 * such as its appointments, which the database deletes with the customer.
 */
data class CustomerDeleting(
    val customerId: UUID,
    /** The administrator who deletes the customer. */
    val by: String,
)
