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
 * Where the sample customers live, around the departure: the first 60 in 10 groups of 6 close neighbors, between 5 and
 * 50 km from it, around the address of the first of each group, and the others scattered, all within 60 km.
 */
object SampleGeography {
    const val CUSTOMER_COUNT = 100
    const val MAX_KILOMETERS = 60.0
    const val GROUP_COUNT = 10
    const val GROUP_SIZE = 6
    const val GROUP_RADIUS_KILOMETERS = 4.0

    private const val MIN_GROUP_KILOMETERS = 5.0
    private const val MAX_GROUP_KILOMETERS = 50.0
    private const val MIN_SCATTERED_KILOMETERS = 2.0
    private const val MAX_SCATTERED_KILOMETERS = 57.0
    private const val MIN_NEIGHBOR_KILOMETERS = 0.3
    private const val KILOMETERS_PER_DEGREE = 111.32
    private const val EARTH_RADIUS_KILOMETERS = 6371.0

    /** The group of the customer [index], or null for a scattered one. */
    fun groupOf(index: Int): Int? = (index / GROUP_SIZE).takeIf { it < GROUP_COUNT }

    /**
     * A point to look for a customer: near the [center] of its group, the address of its first customer; for that
     * first customer, between 5 and 50 km from the departure; and anywhere within 57 km without a group.
     */
    fun target(
        departure: Coordinates,
        group: Int?,
        center: Coordinates?,
        random: Random,
    ): TargetPoint {
        val point =
            when {
                center != null -> {
                    pointAt(center, random.between(MIN_NEIGHBOR_KILOMETERS, GROUP_RADIUS_KILOMETERS), random.bearing())
                }

                group != null -> {
                    pointAt(departure, random.between(MIN_GROUP_KILOMETERS, MAX_GROUP_KILOMETERS), random.bearing())
                }

                else -> {
                    // The square root spreads the points evenly over the disc, rather than crowding its center.
                    val ratio = sqrt(random.nextDouble())
                    pointAt(
                        departure,
                        MIN_SCATTERED_KILOMETERS + ratio * (MAX_SCATTERED_KILOMETERS - MIN_SCATTERED_KILOMETERS),
                        random.bearing(),
                    )
                }
            }
        return TargetPoint(point, group)
    }

    /** Whether an address fits: within 60 km of the departure, and close to the [center] of its group, if any. */
    fun fits(
        address: FoundAddress,
        departure: Coordinates,
        center: Coordinates?,
    ): Boolean =
        kilometersBetween(address.coordinates, departure) <= MAX_KILOMETERS &&
            (center == null || kilometersBetween(address.coordinates, center) <= 2 * GROUP_RADIUS_KILOMETERS)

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

    /** The point [kilometers] away from [from] towards [bearing], in radians: close enough over 60 km. */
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
