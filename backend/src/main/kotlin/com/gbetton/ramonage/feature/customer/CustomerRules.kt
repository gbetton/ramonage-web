package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.EmailAddress
import com.gbetton.ramonage.common.FrenchPhone

private const val MAX_NAME_LENGTH = 100
private const val MAX_ADDRESS_LENGTH = 300
private const val MAX_NOTES_LENGTH = 2000

/**
 * Trims every field and drops the empty optional ones. The phone and the e-mail must already be written in their
 * usual form (`06 12 34 56 78`, an address in lower case): they are not rewritten.
 */
internal fun CustomerInput.validated(): CustomerFields {
    val email = email.optional()
    val fields =
        CustomerFields(
            firstName = firstName.optional(),
            lastName = lastName.trim(),
            phone = phone.trim(),
            email = email,
            address = address.trim(),
            notes = notes.optional(),
            inserts = inserts,
            fluePipe = fluePipe,
            heatingSystems = heatingSystems,
        )
    refuse(
        "firstName".takeIf { (fields.firstName?.length ?: 0) > MAX_NAME_LENGTH },
        "lastName".takeIf { fields.lastName.isEmpty() || fields.lastName.length > MAX_NAME_LENGTH },
        "phone".takeIf { !FrenchPhone.isValid(fields.phone) },
        "email".takeIf { email != null && (email != email.lowercase() || !EmailAddress.isValid(email)) },
        "address".takeIf { !isValidAddress(fields.address) },
        "notes".takeIf { (fields.notes?.length ?: 0) > MAX_NOTES_LENGTH },
    )
    return fields
}

internal fun isValidAddress(address: String) = address.isNotEmpty() && address.length <= MAX_ADDRESS_LENGTH

/** Refuses the details when some of them are [invalid], by their names. */
internal fun refuse(vararg invalid: String?) {
    val names = invalid.filterNotNull()
    if (names.isNotEmpty()) throw InvalidCustomerException(names.joinToString())
}

private fun String?.optional(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

class InvalidCustomerException(
    fields: String,
) : RuntimeException("Not valid: $fields")
