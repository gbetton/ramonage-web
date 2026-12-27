package com.gbetton.ramonage.feature.opening

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class SiteOpeningMemoryTest {
    private class CountingStore : SiteOpeningStore {
        var opening = SiteOpening(publicSite = false, customerAccount = false)
        var reads = 0

        override fun find(): SiteOpening {
            reads++
            return opening
        }

        override fun save(
            opening: SiteOpening,
            by: String,
        ) {
            this.opening = opening
        }
    }

    private val store = CountingStore()
    private val memory = SiteOpeningMemory(store).apply { clock = at(Duration.ZERO) }
    private val publicSite = StoredPublicSite(memory)
    private val customerAccounts = StoredCustomerAccounts(memory)

    @Test
    fun `reads the database once for all the requests of the period`() {
        repeat(100) { assertFalse(publicSite.isOpen()) }

        assertEquals(1, store.reads)
    }

    @Test
    fun `sees the change of another instance once the period is over`() {
        publicSite.isOpen()
        store.opening = SiteOpening(publicSite = true, customerAccount = false)

        memory.clock = at(SiteOpeningMemory.KEPT_FOR.minusMillis(1))
        assertFalse(publicSite.isOpen())

        memory.clock = at(SiteOpeningMemory.KEPT_FOR)
        assertTrue(publicSite.isOpen())
    }

    @Test
    fun `reads the database again once told to forget`() {
        publicSite.isOpen()
        store.opening = SiteOpening(publicSite = true, customerAccount = false)

        memory.forget()

        assertTrue(publicSite.isOpen())
    }

    @ParameterizedTest
    @CsvSource("true, true, true", "true, false, false", "false, true, false", "false, false, false")
    fun `opens the customer accounts only while the public site is open too`(
        site: Boolean,
        account: Boolean,
        expected: Boolean,
    ) {
        store.opening = SiteOpening(publicSite = site, customerAccount = account)

        assertEquals(site, publicSite.isOpen())
        assertEquals(expected, customerAccounts.areOpen())
    }

    private fun at(elapsed: Duration): Clock =
        Clock.fixed(Instant.parse("2026-12-25T10:00:00Z") + elapsed, ZoneOffset.UTC)
}
