package com.gbetton.ramonage.feature.customeraccount

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** The secret of a link sent by email. The database only keeps its [hash], from which no link can be made again. */
class LinkToken(
    val value: String,
) {
    // A plain hash is enough, unlike for a password: 32 random bytes cannot be guessed.
    val hash: ByteArray get() = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())

    companion object {
        private const val BYTES = 32
        private val random = SecureRandom()

        fun create(): LinkToken {
            val bytes = ByteArray(BYTES).also(random::nextBytes)
            return LinkToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }
    }
}
