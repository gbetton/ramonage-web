package com.gbetton.ramonage.feature.location

import java.util.UUID

/** A point on the map, in degrees (WGS 84). */
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
)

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
