package com.gbetton.ramonage.common

/** E-mail addresses, compared and stored in lower case. */
object EmailAddress {
    /** The longest address allowed (RFC 5321). */
    const val MAX_LENGTH = 254

    /** A single address such as `name@domain.tld`, in lower case. */
    private val PATTERN = Regex("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$")

    // Addresses are case-insensitive in practice (Google ignores the case).
    fun normalize(email: String): String = email.trim().lowercase()

    /** Whether the address, once normalized, is valid. */
    fun isValid(email: String): Boolean = normalize(email).let { it.length <= MAX_LENGTH && PATTERN.matches(it) }
}
