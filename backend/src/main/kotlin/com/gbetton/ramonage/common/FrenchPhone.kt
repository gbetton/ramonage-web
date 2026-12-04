package com.gbetton.ramonage.common

/**
 * French phone numbers, in their usual form only: 10 digits starting with 0, in pairs separated by spaces
 * (`06 12 34 56 78`), or +33 and the 9 digits after the 0 (`+33 6 12 34 56 78`). Any other writing is refused.
 */
object FrenchPhone {
    private val NATIONAL = Regex("^0[1-9]( \\d{2}){4}$")
    private val INTERNATIONAL = Regex("^\\+33 [1-9]( \\d{2}){4}$")
    private val NATIONAL_DIGITS = Regex("^0[1-9]\\d{8}$")

    fun isValid(phone: String): Boolean = NATIONAL.matches(phone) || INTERNATIONAL.matches(phone)

    /**
     * The 10 digits of a French number however it is written (`06 12 34 56 78`, `+33612345678`, `+33 (0)6...`), to
     * compare numbers written differently; null for a number that is not French.
     */
    fun digits(phone: String): String? {
        val digits = phone.filter { it.isDigit() }
        val national =
            when {
                phone.trimStart().startsWith("+33") -> "0" + digits.removePrefix("33").removePrefix("0")
                digits.startsWith("0033") -> "0" + digits.removePrefix("0033").removePrefix("0")
                else -> digits
            }
        return national.takeIf { NATIONAL_DIGITS.matches(it) }
    }
}
