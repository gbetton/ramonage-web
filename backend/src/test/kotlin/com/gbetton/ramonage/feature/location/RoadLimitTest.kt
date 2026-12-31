package com.gbetton.ramonage.feature.location

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoadLimitTest {
    @Test
    fun `measures the straight line in kilometers`() {
        assertEquals(15.7, annecy.kilometersTo(thones), 0.2)
    }

    @Test
    fun `puts beyond a road in meters only a straight line longer than it`() {
        assertTrue(RoadLimit.Meters(15_000).isBeyond(15.1))
        assertFalse(RoadLimit.Meters(15_000).isBeyond(15.0))
    }

    @Test
    fun `puts beyond a drive in seconds a straight line longer than it at 70 km per hour`() {
        // 35 km at 70 km/h: half an hour.
        assertTrue(RoadLimit.Seconds(1800).isBeyond(35.1))
        assertFalse(RoadLimit.Seconds(1800).isBeyond(35.0))
    }

    @Test
    fun `compares a measured road by its length or by its time`() {
        val road = Route(meters = 10_000.0, seconds = 1200.0)

        assertFalse(RoadLimit.Meters(10_000).isBeyond(road))
        assertTrue(RoadLimit.Meters(9_999).isBeyond(road))
        assertFalse(RoadLimit.Seconds(1200).isBeyond(road))
        assertTrue(RoadLimit.Seconds(1199).isBeyond(road))
    }
}
