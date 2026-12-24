package com.gbetton.ramonage.feature.opening

import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Keeps the opening for [KEPT_FOR], as every visitor's request needs it: a robot that calls in a loop does not make a
 * query each time. Each instance of the back end keeps its own: a change made on another one is seen once it ends.
 */
@Component
class SiteOpeningMemory(
    private val store: SiteOpeningStore,
) {
    internal var clock: Clock = Clock.systemUTC()

    private var kept: Kept? = null

    // Synchronized, so that the requests that come together read the database once, and so that a read in progress
    // during a change is forgotten too.
    @Synchronized
    fun find(): SiteOpening {
        val now = clock.instant()
        val current = kept?.takeIf { now.isBefore(it.end) } ?: Kept(store.find(), end = now + KEPT_FOR)
        kept = current
        return current.opening
    }

    /** To call once a change is saved, so that it applies at once on this instance of the back end. */
    @Synchronized
    fun forget() {
        kept = null
    }

    private class Kept(
        val opening: SiteOpening,
        val end: Instant,
    )

    internal companion object {
        val KEPT_FOR: Duration = Duration.ofSeconds(10)
    }
}
