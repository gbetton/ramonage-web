package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.GeneralSecurityException

class TokenCipherTest {
    private val cipher = TokenCipher("00".repeat(32))

    @Test
    fun `gives the token back`() {
        assertEquals("1//refresh-token", cipher.decrypt(cipher.encrypt("1//refresh-token")))
    }

    @Test
    fun `hides the token, differently each time`() {
        val first = cipher.encrypt("1//refresh-token")

        assertFalse(first.contains("refresh"))
        assertNotEquals(first, cipher.encrypt("1//refresh-token"))
    }

    @Test
    fun `refuses a changed value`() {
        val encrypted = cipher.encrypt("1//refresh-token")
        val changed = encrypted.dropLast(1) + if (encrypted.last() == '0') "1" else "0"

        assertThrows<GeneralSecurityException> { cipher.decrypt(changed) }
    }

    @Test
    fun `refuses a value encrypted with another key`() {
        val encrypted = TokenCipher("11".repeat(32)).encrypt("1//refresh-token")

        assertThrows<GeneralSecurityException> { cipher.decrypt(encrypted) }
    }
}
