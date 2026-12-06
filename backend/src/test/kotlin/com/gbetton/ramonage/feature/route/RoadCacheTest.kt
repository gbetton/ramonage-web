package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.RoadChoice
import com.gbetton.ramonage.feature.location.RoadLine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RoadCacheTest {
    private val a = Coordinates(45.9, 6.1)
    private val b = Coordinates(45.87, 5.94)
    private val c = Coordinates(45.88, 6.32)

    private fun road(points: Int) = RoadLine(1_000.0 * points, 60.0 * points, List(points) { Coordinates(45.9, 6.0) })

    @Test
    fun `keeps each road by its places and its choice`() {
        val cache = RoadCache(maxPoints = 100)
        cache.put(a, b, RoadChoice.SHORTEST, road(2))

        assertEquals(road(2), cache.get(a, b, RoadChoice.SHORTEST))
        assertNull(cache.get(a, b, RoadChoice.FASTEST))
        assertNull(cache.get(b, a, RoadChoice.SHORTEST))
    }

    @Test
    fun `lets the roads used the longest ago go, past its points`() {
        val cache = RoadCache(maxPoints = 10)
        cache.put(a, b, RoadChoice.SHORTEST, road(4))
        cache.put(b, c, RoadChoice.SHORTEST, road(4))
        cache.get(a, b, RoadChoice.SHORTEST)

        cache.put(c, a, RoadChoice.SHORTEST, road(4))

        assertEquals(road(4), cache.get(a, b, RoadChoice.SHORTEST))
        assertNull(cache.get(b, c, RoadChoice.SHORTEST))
        assertEquals(road(4), cache.get(c, a, RoadChoice.SHORTEST))
    }

    @Test
    fun `counts a road measured again once`() {
        val cache = RoadCache(maxPoints = 10)
        cache.put(a, b, RoadChoice.SHORTEST, road(4))
        cache.put(a, b, RoadChoice.SHORTEST, road(5))
        cache.put(b, c, RoadChoice.SHORTEST, road(5))

        assertEquals(road(5), cache.get(a, b, RoadChoice.SHORTEST))
        assertEquals(road(5), cache.get(b, c, RoadChoice.SHORTEST))
    }
}
