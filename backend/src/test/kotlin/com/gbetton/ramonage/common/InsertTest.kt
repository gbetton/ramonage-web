package com.gbetton.ramonage.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class InsertTest {
    @Test
    fun `finds each insert type by its value`() {
        Insert.entries.forEach { assertEquals(it, Insert.of(it.value)) }
    }

    @Test
    fun `tells which value is unknown`() {
        assertEquals("Unknown insert type: coal", assertThrows<IllegalArgumentException> { Insert.of("coal") }.message)
    }
}
