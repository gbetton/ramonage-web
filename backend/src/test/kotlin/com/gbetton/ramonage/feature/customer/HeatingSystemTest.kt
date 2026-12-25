package com.gbetton.ramonage.feature.customer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class HeatingSystemTest {
    @Test
    fun `finds each heating system by its value`() {
        HeatingSystem.entries.forEach { assertEquals(it, HeatingSystem.of(it.value)) }
    }

    @Test
    fun `tells which value is unknown`() {
        assertEquals(
            "Unknown heating system: heat-pump",
            assertThrows<IllegalArgumentException> {
                HeatingSystem.of("heat-pump")
            }.message,
        )
    }
}
