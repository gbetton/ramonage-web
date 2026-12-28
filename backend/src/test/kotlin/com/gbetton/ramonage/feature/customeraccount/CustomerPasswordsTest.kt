package com.gbetton.ramonage.feature.customeraccount

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** The same cases as common/password.test.ts of the front end. */
class CustomerPasswordsTest {
    @ParameterizedTest
    @ValueSource(strings = ["Ramonage7", "ramonage-7", "RAMONAGE 7", "Ramonage!", "Été-doux", "Ab1😀😀😀😀😀"])
    fun `accepts 8 characters of 3 kinds`(password: String) {
        assertTrue(CustomerPasswords.isValid(password))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["", "Abcde-7", "ramonage", "ramonage7", "RAMONAGE7", "12345678", "1234-5678", "Ab1😀😀😀😀"],
    )
    fun `refuses less than 8 characters, or less than 3 kinds`(password: String) {
        assertFalse(CustomerPasswords.isValid(password))
    }

    @Test
    fun `refuses more than bcrypt reads`() {
        assertTrue(CustomerPasswords.isValid("Aa1" + "a".repeat(69)))
        assertFalse(CustomerPasswords.isValid("Aa1" + "a".repeat(70)))
        assertFalse(CustomerPasswords.isValid("Aa1" + "é".repeat(35)))
    }

    @Test
    fun `reads an accent written in two characters like the one written in one`() {
        assertEquals("\u00c9t\u00e9-7", CustomerPasswords.normalize("E\u0301te\u0301-7"))
    }

    @Test
    fun `makes a new token of 32 bytes for each link, with a hash that does not hold it`() {
        val token = LinkToken.create()

        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(token.value), token.value)
        assertNotEquals(token.value, LinkToken.create().value)
        assertEquals(32, token.hash.size)
        assertArrayEquals(token.hash, LinkToken(token.value).hash)
    }
}
