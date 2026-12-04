package com.gbetton.ramonage.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class FrenchPhoneTest {
    @ParameterizedTest
    @ValueSource(strings = ["06 12 34 56 78", "04 50 11 22 33", "+33 6 12 34 56 78", "+33 1 23 45 67 89"])
    fun `accepts a number in its usual form`(phone: String) {
        assertTrue(FrenchPhone.isValid(phone))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "0612345678", "06.12.34.56.78", "06-12-34-56-78", "06  12 34 56 78", "+33612345678",
            "0033 6 12 34 56 78", "+33 06 12 34 56 78", "+33 (0)6 12 34 56 78", "06 12 34 56", "06 12 34 56 78 90",
            "00 12 34 56 78", "+44 20 79 46 09 58", "06 12 34 56 7a",
        ],
    )
    fun `refuses any other writing`(phone: String) {
        assertFalse(FrenchPhone.isValid(phone))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "06 12 34 56 78", "0612345678", "06.12.34.56.78", "+33 6 12 34 56 78", "+33612345678",
            "+33 (0)6 12 34 56 78", "0033 6 12 34 56 78",
        ],
    )
    fun `gives the 10 digits of a french number however it is written`(phone: String) {
        assertEquals("0612345678", FrenchPhone.digits(phone))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "+44 20 7946 0958", "06 12 34 56", "00 12 34 56 78"])
    fun `gives no digits for a number that is not french`(phone: String) {
        assertNull(FrenchPhone.digits(phone))
    }
}
