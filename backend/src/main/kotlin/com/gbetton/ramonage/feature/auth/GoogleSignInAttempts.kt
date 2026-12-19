package com.gbetton.ramonage.feature.auth

import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Counts the sign-ins that exchange a code with Google, per client, so that nobody can have Google limit the OAuth
 * client of the instance with made-up codes. Kept in memory: each instance of the back end counts on its own, and a
 * robot neither writes to the database nor keeps it awake.
 */
@Component
class GoogleSignInAttempts {
    internal var clock: Clock = Clock.systemUTC()

    /** The periods in progress, the oldest first: a client is put back at the end when a new one starts. */
    private val periods = LinkedHashMap<String, Period>()

    /** Counts an attempt of [client]; false beyond [MAX_ATTEMPTS] in the [PERIOD] that its first attempt started. */
    @Synchronized
    fun allow(client: String): Boolean {
        val now = clock.instant()
        forgetEndedPeriods(now)
        val period = periods[client] ?: start(client, now)
        if (period.attempts >= MAX_ATTEMPTS) {
            return false
        }
        period.attempts++
        return true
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
        return Period(end = now + PERIOD).also { periods[client] = it }
    }

    private class Period(
        val end: Instant,
        var attempts: Int = 0,
    )

    companion object {
        /** Enough for several administrators behind the same address. */
        const val MAX_ATTEMPTS = 20

        /** The sign-in screen of the front end tells to wait this long. */
        val PERIOD: Duration = Duration.ofMinutes(10)

        /** Bounds the memory used, whatever the number of addresses that call. */
        internal const val MAX_CLIENTS = 10_000
    }
}
