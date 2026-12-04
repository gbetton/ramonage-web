package com.gbetton.ramonage.feature.contacts

import java.security.SecureRandom
import java.util.HexFormat
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts the tokens kept in the database with AES-GCM, from the JDK, and a random 256-bit key of the configuration:
 * a copy of the database alone gives no access, and a changed or swapped value fails to decrypt.
 */
class TokenCipher(
    hexKey: String,
) {
    private val key = SecretKeySpec(HexFormat.of().parseHex(hexKey), "AES")
    private val random = SecureRandom()

    /** The token encrypted, in hexadecimal, after the random initialization vector used for it. */
    fun encrypt(token: String): String {
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val cipher =
            Cipher
                .getInstance(
                    ALGORITHM,
                ).apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv)) }
        return HexFormat.of().formatHex(iv + cipher.doFinal(token.toByteArray()))
    }

    /** The token, from what [encrypt] gave; fails if it was changed or encrypted with another key. */
    fun decrypt(encrypted: String): String {
        val bytes = HexFormat.of().parseHex(encrypted)
        val cipher =
            Cipher.getInstance(ALGORITHM).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_LENGTH))
            }
        return String(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH))
    }

    private companion object {
        const val ALGORITHM = "AES/GCM/NoPadding"

        // The sizes recommended for AES-GCM (NIST SP 800-38D): a 96-bit vector, never reused, and a 128-bit tag.
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}
