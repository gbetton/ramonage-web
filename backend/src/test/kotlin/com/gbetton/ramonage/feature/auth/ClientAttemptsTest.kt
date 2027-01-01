package com.gbetton.ramonage.feature.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class ClientAttemptsTest {
    private val start = Instant.parse("2026-12-19T10:00:00Z")
    private val attempts = ClientAttempts(MAX, PERIOD).apply { clock = at(Duration.ZERO) }

    @Test
    fun `refuses the attempts beyond the limit, for this client only`() {
        useUp("a")

        assertFalse(attempts.allow("a"))
        assertTrue(attempts.allow("b"))
    }

    @Test
    fun `allows the client again once the period is over, even if it kept trying`() {
        useUp("a")
        attempts.clock = at(PERIOD.minusSeconds(1))
        assertFalse(attempts.allow("a"))

        attempts.clock = at(PERIOD)

        useUp("a")
        assertFalse(attempts.allow("a"))
    }

    @Test
    fun `counts the attempts beyond the limit too`() {
        useUp("a")

        assertEquals(MAX + 1, attempts.count("a"))
        assertEquals(MAX + 2, attempts.count("a"))
        assertEquals(1, attempts.count("b"))
    }

    @Test
    fun `starts the count of a forgotten client again`() {
        useUp("a")
        useUp("b")

        attempts.forget("a")

        useUp("a")
        assertFalse(attempts.allow("a"))
        assertFalse(attempts.allow("b"))
    }

    @Test
    fun `forgets the oldest client beyond the number kept`() {
        useUp("oldest")
        useUp("next")

        repeat(ClientAttempts.MAX_CLIENTS - 1) { attempts.allow("other $it") }

        assertFalse(attempts.allow("next"))
        assertTrue(attempts.allow("oldest"))
    }

    private fun useUp(client: String) = repeat(MAX) { assertTrue(attempts.allow(client)) }

    private fun at(elapsed: Duration): Clock = Clock.fixed(start + elapsed, ZoneOffset.UTC)

    private companion object {
        const val MAX = 3
        val PERIOD: Duration = Duration.ofMinutes(10)
    }
}
