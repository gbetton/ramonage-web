package com.gbetton.ramonage.common

/**
 * French phone numbers, in their usual form only: 10 digits starting with 0, in pairs separated by spaces
 * (`06 12 34 56 78`), or +33 and the 9 digits after the 0 (`+33 6 12 34 56 78`). Any other writing is refused.
 */
object FrenchPhone {
    private val NATIONAL = Regex("^0[1-9]( \\d{2}){4}$")
    private val INTERNATIONAL = Regex("^\\+33 [1-9]( \\d{2}){4}$")

    fun isValid(phone: String): Boolean = NATIONAL.matches(phone) || INTERNATIONAL.matches(phone)
}
