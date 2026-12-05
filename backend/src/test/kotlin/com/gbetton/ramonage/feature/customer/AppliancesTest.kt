package com.gbetton.ramonage.feature.customer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class AppliancesTest {
    @Test
    fun `finds each appliance by its value`() {
        Insert.entries.forEach { assertEquals(it, Insert.of(it.value)) }
        HeatingSystem.entries.forEach { assertEquals(it, HeatingSystem.of(it.value)) }
    }

    @Test
    fun `tells which value is unknown`() {
        assertEquals("Unknown insert type: coal", assertThrows<IllegalArgumentException> { Insert.of("coal") }.message)
        assertEquals(
            "Unknown heating system: heat-pump",
            assertThrows<IllegalArgumentException> { HeatingSystem.of("heat-pump") }.message,
        )
    }
}
