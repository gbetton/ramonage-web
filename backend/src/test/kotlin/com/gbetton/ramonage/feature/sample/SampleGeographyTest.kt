package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.location.Coordinates
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SampleGeographyTest {
    private val random = Random(1)
    private val center = Coordinates(45.95, 6.3)

    @Test
    fun `puts the first 60 customers in 10 groups of 6, and scatters the others`() {
        assertEquals(0, SampleGeography.groupOf(0))
        assertEquals(0, SampleGeography.groupOf(5))
        assertEquals(9, SampleGeography.groupOf(59))
        assertNull(SampleGeography.groupOf(60))
        assertNull(SampleGeography.groupOf(99))
    }

    @Test
    fun `looks for the first of a group between 5 and 50 km away, and the others close to it`() {
        repeat(100) {
            val first = SampleGeography.target(departure, 3, null, random)
            assertEquals(3, first.group)
            assertTrue(SampleGeography.kilometersBetween(departure, first.coordinates) in 4.9..50.1)
            val neighbor = SampleGeography.target(departure, 3, center, random)
            assertTrue(SampleGeography.kilometersBetween(center, neighbor.coordinates) in 0.29..4.01)
        }
    }

    @Test
    fun `scatters the others within 57 km`() {
        repeat(200) {
            val target = SampleGeography.target(departure, null, null, random)
            assertNull(target.group)
            assertTrue(SampleGeography.kilometersBetween(departure, target.coordinates) in 1.9..57.5)
        }
    }

    @Test
    fun `keeps only the addresses within 60 km, close to the center of their group`() {
        val near = FoundAddress("1 Rue de l'Exemple", Coordinates(45.96, 6.3), 0)
        val farFromGroup = FoundAddress("2 Rue de l'Exemple", Coordinates(45.5, 6.3), 0)
        val tooFar =
            FoundAddress("3 Rue de l'Exemple", Coordinates(departure.latitude + 0.6, departure.longitude), null)

        assertTrue(SampleGeography.fits(near, departure, center))
        assertFalse(SampleGeography.fits(farFromGroup, departure, center))
        assertTrue(SampleGeography.fits(farFromGroup, departure, null))
        assertFalse(SampleGeography.fits(tooFar, departure, null))
    }

    @Test
    fun `measures as the crow flies`() {
        val lyon = Coordinates(45.764, 4.8357)
        val paris = Coordinates(48.8566, 2.3522)

        assertEquals(392.0, SampleGeography.kilometersBetween(paris, lyon), 2.0)
    }
}
