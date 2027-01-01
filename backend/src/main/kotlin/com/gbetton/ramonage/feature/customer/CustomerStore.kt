package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Insert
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
    /** None for a customer without any, such as for roof cleaning only. */
    val inserts: Set<Insert>,
    val fluePipe: Boolean,
    /** None for a customer without any, such as for roof cleaning only. */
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

/**
 * Some of the customers, with how many there are in all, and how many, whatever the search, have an e-mail that is also
 * another customer's: since before this was refused.
 */
data class StoredPage(
    val customers: List<StoredCustomer>,
    val total: Int,
    val sharedEmailCount: Int,
)

/** Where the customers are kept. */
interface CustomerStore {
    /** Every customer, sorted by last name, then first name, ignoring the case. */
    fun findAll(): List<StoredCustomer>

    fun find(id: UUID): StoredCustomer?

    /**
     * Like [find], and makes whoever else changes or deletes the customer wait until the end of the transaction, so
     * that changing some of the details does not bring back the previous value of the others, that the history tells
     * what really changed, and that what is written about a customer goes with them.
     */
    fun findToChange(id: UUID): StoredCustomer?

    /** The customers with this [email]: one at most, but for those who share it since before this was refused. */
    fun findByEmail(email: String): List<StoredCustomer>

    /**
     * At most [limit] customers after the first [offset], sorted like [findAll], with how many there are in all; only
     * those whose name, phone, e-mail or address contains [search], if any, ignoring the case, the accents and the
     * spaces. With [sharedEmail], only those whose e-mail is also another customer's, sorted by e-mail first.
     */
    fun findPage(
        search: String?,
        sharedEmail: Boolean,
        offset: Long,
        limit: Int,
    ): StoredPage

    /** The customer with this [phone], in either of its forms: `06 12 34 56 78` or `+33 6 12 34 56 78`. */
    fun findByPhone(phone: String): StoredCustomer?

    /**
     * Makes whoever else locks the same [phone], in either of its forms, or the same [email], if any, wait until the
     * end of the transaction, so that two customers saved at the same time cannot both take it. The customers with
     * others are saved meanwhile. The database refuses a phone twice anyway: with the lock, the refusal tells whose.
     */
    fun lockUnique(
        phone: String,
        email: String?,
    )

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
