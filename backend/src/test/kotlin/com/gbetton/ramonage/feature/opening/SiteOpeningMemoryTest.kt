package com.gbetton.ramonage.feature.opening

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class SiteOpeningMemoryTest {
    private class CountingStore : SiteOpeningStore {
        var open = false
        var reads = 0

        override fun find(): SiteOpening {
            reads++
            return SiteOpening(publicSite = open)
        }

        override fun save(
            opening: SiteOpening,
            by: String,
        ) {
            open = opening.publicSite
        }
    }

    private val store = CountingStore()
    private val memory = SiteOpeningMemory(store).apply { clock = at(Duration.ZERO) }
    private val publicSite = StoredPublicSite(memory)

    @Test
    fun `reads the database once for all the requests of the period`() {
        repeat(100) { assertFalse(publicSite.isOpen()) }

        assertEquals(1, store.reads)
    }

    @Test
    fun `sees the change of another instance once the period is over`() {
        publicSite.isOpen()
        store.open = true

        memory.clock = at(SiteOpeningMemory.KEPT_FOR.minusMillis(1))
        assertFalse(publicSite.isOpen())

        memory.clock = at(SiteOpeningMemory.KEPT_FOR)
        assertTrue(publicSite.isOpen())
    }

    @Test
    fun `reads the database again once told to forget`() {
        publicSite.isOpen()
        store.open = true

        memory.forget()

        assertTrue(publicSite.isOpen())
    }

    private fun at(elapsed: Duration): Clock =
        Clock.fixed(Instant.parse("2026-12-25T10:00:00Z") + elapsed, ZoneOffset.UTC)
}
