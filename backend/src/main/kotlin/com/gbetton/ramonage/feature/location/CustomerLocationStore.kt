package com.gbetton.ramonage.feature.location

import java.util.UUID
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on the map, in degrees (WGS 84). */
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
) {
    /** The distance to [other] as the crow flies, in kilometers: no road between them is shorter. */
    fun kilometersTo(other: Coordinates): Double {
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val h =
            sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KILOMETERS * asin(sqrt(h))
    }

    private companion object {
        const val EARTH_RADIUS_KILOMETERS = 6371.0
    }
}

/** The address of a customer, to locate. */
data class AddressToLocate(
    val customerId: UUID,
    val address: String,
)

/** Where the locations of the customers' addresses are kept. */
interface CustomerLocationStore {
    /** At most [limit] customers whose address has no location yet, or had another address when located. */
    fun findToLocate(limit: Int): List<AddressToLocate>

    /**
     * Keeps where the [address] of the customer is, or that the service could not find it, with null [coordinates];
     * nothing if the customer was deleted meanwhile.
     */
    fun save(
        customerId: UUID,
        address: String,
        coordinates: Coordinates?,
    )

    /** The location of each of the customers whose current address was found; the others are left out. */
    fun locationsOf(customerIds: Collection<UUID>): Map<UUID, Coordinates>
}
