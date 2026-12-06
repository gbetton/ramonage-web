package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.RoadChoice
import com.gbetton.ramonage.feature.location.RoadLine

/**
 * The roads measured between two places, holding [maxPoints] points of their lines at most: past that, the roads used
 * the longest ago go first.
 */
internal class RoadCache(
    private val maxPoints: Int,
) {
    private data class Key(
        val from: Coordinates,
        val to: Coordinates,
        val choice: RoadChoice,
    )

    // In the order of use, the oldest first.
    private val roads = LinkedHashMap<Key, RoadLine>(INITIAL_CAPACITY, LOAD_FACTOR, true)
    private var points = 0

    @Synchronized
    fun get(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
    ): RoadLine? = roads[Key(from, to, choice)]

    @Synchronized
    fun put(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
        road: RoadLine,
    ) {
        roads.put(Key(from, to, choice), road)?.let { points -= it.line.size }
        points += road.line.size
        val oldest = roads.values.iterator()
        while (points > maxPoints && oldest.hasNext()) {
            points -= oldest.next().line.size
            oldest.remove()
        }
    }

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
    }
}
