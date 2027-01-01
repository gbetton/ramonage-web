package com.gbetton.ramonage.feature.auth

import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Counts the attempts of each client at something, at most [max] in the [period] that its first one started. Kept in
 * memory: each instance of the back end counts on its own, and a robot neither writes to the database nor keeps it
 * awake.
 */
class ClientAttempts(
    private val max: Int,
    private val period: Duration,
) {
    internal var clock: Clock = Clock.systemUTC()

    /** The periods in progress, the oldest first: a client is put back at the end when a new one starts. */
    private val periods = LinkedHashMap<String, Period>()

    /** Counts an attempt of [client]; false beyond the limit. */
    fun allow(client: String): Boolean = count(client) <= max

    /** Counts an attempt of [client], and returns how many it made in the period, those beyond the limit included. */
    @Synchronized
    fun count(client: String): Int {
        val now = clock.instant()
        forgetEndedPeriods(now)
        val current = periods[client] ?: start(client, now)
        return ++current.attempts
    }

    /** Whether [client] already made all the attempts of the period; counts none. */
    @Synchronized
    fun reached(client: String): Boolean {
        forgetEndedPeriods(clock.instant())
        return (periods[client]?.attempts ?: 0) >= max
    }

    /** Starts the count of [client] again, as if it had not tried yet. */
    @Synchronized
    fun forget(client: String) {
        periods.remove(client)
    }

    private fun forgetEndedPeriods(now: Instant) {
        val oldestFirst = periods.values.iterator()
        while (oldestFirst.hasNext() && !now.isBefore(oldestFirst.next().end)) {
            oldestFirst.remove()
        }
    }

    private fun start(
        client: String,
        now: Instant,
    ): Period {
        if (periods.size >= MAX_CLIENTS) {
            periods.pollFirstEntry()
        }
        return Period(end = now + period).also { periods[client] = it }
    }

    private class Period(
        val end: Instant,
        var attempts: Int = 0,
    )

    internal companion object {
        /** Bounds the memory used, whatever the number of addresses that call. */
        const val MAX_CLIENTS = 10_000
    }
}
