package com.gbetton.ramonage.feature.customer

import java.time.Instant
import java.util.UUID

/** The details of a customer, valid and in their stored form. */
data class CustomerFields(
    val firstName: String?,
    val lastName: String,
    val phone: String,
    val email: String?,
    val address: String,
    val notes: String?,
    /** At least one, except for the customers added before they were recorded. */
    val inserts: Set<Insert>,
    val fluePipe: Boolean,
    /** At least one, except for the customers added before they were recorded. */
    val heatingSystems: Set<HeatingSystem>,
)

/** The name of a customer, first name first, as the history and the contacts show it. */
fun fullName(
    firstName: String?,
    lastName: String,
) = listOfNotNull(firstName, lastName).joinToString(" ")

fun CustomerFields.fullName() = fullName(firstName, lastName)

data class StoredCustomer(
    val id: UUID,
    val fields: CustomerFields,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Where the customers are kept. */
interface CustomerStore {
    /** Every customer, sorted by last name, then first name, ignoring the case. */
    fun findAll(): List<StoredCustomer>

    fun find(id: UUID): StoredCustomer?

    fun insert(
        fields: CustomerFields,
        by: String,
    ): StoredCustomer

    /** Replaces the details of the customer, and returns it, or null if it is not there. */
    fun update(
        id: UUID,
        fields: CustomerFields,
        by: String,
    ): StoredCustomer?

    /** Removes the customer, and returns it as it was, or null if it was not there. */
    fun delete(id: UUID): StoredCustomer?
}
