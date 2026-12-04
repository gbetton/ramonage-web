package com.gbetton.ramonage.feature.customer

/** Published once a customer is stored, changed or deleted, for the features that follow the customers. */
data class CustomerChanged(
    /** The customer as stored, or as it was before its deletion. */
    val customer: StoredCustomer,
    val change: Change,
    /** The administrator who made the change. */
    val by: String,
) {
    enum class Change { CREATED, UPDATED, DELETED }
}
