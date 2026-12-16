package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.location.Coordinates
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Where to look for the address of a sample customer, and the group of neighbors it belongs to, if any. */
data class TargetPoint(
    val coordinates: Coordinates,
    val group: Int?,
)

/** A real address found near a target point. */
data class FoundAddress(
    val label: String,
    val coordinates: Coordinates,
    val group: Int?,
)

/**
 * How many sample customers there are and how far from the departure they live: the bounds below scale with the
 * distance, set for 60 km.
 */
data class SampleArea(
    val customerCount: Int,
    val maxKilometers: Double,
) {
    private val scale = maxKilometers / LOCAL_KILOMETERS

    /** One customer in ten starts a group: 60 % of them live in groups. */
    val groupCount = customerCount / CUSTOMERS_PER_GROUP
    val minGroupKilometers = MIN_GROUP_KILOMETERS * scale
    val maxGroupKilometers = MAX_GROUP_KILOMETERS * scale
    val minScatteredKilometers = MIN_SCATTERED_KILOMETERS * scale
    val maxScatteredKilometers = MAX_SCATTERED_KILOMETERS * scale

    /** Never so small that no house fits, nor so large that the neighbors are far apart. */
    val groupRadiusKilometers = (GROUP_RADIUS_KILOMETERS * scale).coerceIn(MIN_GROUP_RADIUS, GROUP_RADIUS_KILOMETERS)
    val minNeighborKilometers = minOf(MIN_NEIGHBOR_KILOMETERS, groupRadiusKilometers / NEIGHBOR_PART)

    companion object {
        /** The sample data of a local test instance. */
        val LOCAL = SampleArea(customerCount = 100, maxKilometers = 60.0)

        private const val LOCAL_KILOMETERS = 60.0
        private const val CUSTOMERS_PER_GROUP = 10
        private const val MIN_GROUP_KILOMETERS = 5.0
        private const val MAX_GROUP_KILOMETERS = 50.0
        private const val MIN_SCATTERED_KILOMETERS = 2.0
        private const val MAX_SCATTERED_KILOMETERS = 57.0
        private const val GROUP_RADIUS_KILOMETERS = 4.0
        private const val MIN_GROUP_RADIUS = 0.5
        private const val MIN_NEIGHBOR_KILOMETERS = 0.3
        private const val NEIGHBOR_PART = 4
    }
}

/**
 * Where the sample customers live, around the departure, in an [SampleArea]: the first ones in groups of 6 close
 * neighbors, around the address of the first of each group, and the others scattered, all within the distance. For
 * the local sample data: 60 customers in 10 groups between 5 and 50 km away, and 40 scattered, all within 60 km.
 */
object SampleGeography {
    const val GROUP_SIZE = 6

    private const val KILOMETERS_PER_DEGREE = 111.32
    private const val EARTH_RADIUS_KILOMETERS = 6371.0

    /** The group of the customer [index], or null for a scattered one. */
    fun groupOf(
        index: Int,
        area: SampleArea = SampleArea.LOCAL,
    ): Int? = (index / GROUP_SIZE).takeIf { it < area.groupCount }

    /**
     * A point to look for a customer: near the [center] of its group, the address of its first customer; for that
     * first customer, at a group's distance from the departure; and anywhere in the area without a group.
     */
    fun target(
        departure: Coordinates,
        group: Int?,
        center: Coordinates?,
        random: Random,
        area: SampleArea = SampleArea.LOCAL,
    ): TargetPoint {
        val point =
            when {
                center != null -> {
                    pointAt(
                        center,
                        random.between(area.minNeighborKilometers, area.groupRadiusKilometers),
                        random.bearing(),
                    )
                }

                group != null -> {
                    pointAt(
                        departure,
                        random.between(area.minGroupKilometers, area.maxGroupKilometers),
                        random.bearing(),
                    )
                }

                else -> {
                    // The square root spreads the points evenly over the disc, rather than crowding its center.
                    val ratio = sqrt(random.nextDouble())
                    pointAt(
                        departure,
                        area.minScatteredKilometers +
                            ratio * (area.maxScatteredKilometers - area.minScatteredKilometers),
                        random.bearing(),
                    )
                }
            }
        return TargetPoint(point, group)
    }

    /** Whether an address fits: within the area, and close to the [center] of its group, if any. */
    fun fits(
        address: FoundAddress,
        departure: Coordinates,
        center: Coordinates?,
        area: SampleArea = SampleArea.LOCAL,
    ): Boolean =
        kilometersBetween(address.coordinates, departure) <= area.maxKilometers &&
            (center == null || kilometersBetween(address.coordinates, center) <= 2 * area.groupRadiusKilometers)

    /** The distance as the crow flies, in kilometers. */
    fun kilometersBetween(
        a: Coordinates,
        b: Coordinates,
    ): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h =
            sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KILOMETERS * asin(sqrt(h))
    }

    /** The point [kilometers] away from [from] towards [bearing], in radians: close enough over 100 km. */
    private fun pointAt(
        from: Coordinates,
        kilometers: Double,
        bearing: Double,
    ): Coordinates {
        val latitude = from.latitude + kilometers * cos(bearing) / KILOMETERS_PER_DEGREE
        val longitude =
            from.longitude + kilometers * sin(bearing) / (KILOMETERS_PER_DEGREE * cos(Math.toRadians(from.latitude)))
        return Coordinates(latitude, longitude)
    }

    private fun Random.between(
        from: Double,
        to: Double,
    ) = from + nextDouble() * (to - from)

    private fun Random.bearing() = nextDouble() * 2 * Math.PI
}
