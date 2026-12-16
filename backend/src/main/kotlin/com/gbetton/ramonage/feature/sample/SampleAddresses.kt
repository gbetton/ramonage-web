package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.address.AddressServiceException
import com.gbetton.ramonage.feature.location.Coordinates
import org.springframework.stereotype.Component
import kotlin.random.Random

/** Finds the real addresses of sample customers around a departure, as [SampleGeography] places them. */
@Component
class SampleAddresses(
    private val reverse: ReverseGeocoder,
) {
    /**
     * A real address for each customer of the [area], all different and none of the [taken] labels, or null when too
     * few are found; throws [AddressServiceException] when the service fails.
     */
    fun find(
        departure: Coordinates,
        area: SampleArea,
        random: Random,
        taken: Set<String> = emptySet(),
    ): List<FoundAddress>? {
        val found = mutableListOf<FoundAddress>()
        val centers = mutableMapOf<Int, Coordinates>()
        for (index in 0 until area.customerCount) {
            val group = SampleGeography.groupOf(index, area)
            val center = group?.let { centers[it] }
            val address =
                generateSequence { SampleGeography.target(departure, group, center, random, area) }
                    .take(ATTEMPTS)
                    .mapNotNull { target -> reverse.addressNear(target.coordinates) }
                    .map { (label, coordinates) -> FoundAddress(label, coordinates, group) }
                    .firstOrNull { candidate ->
                        SampleGeography.fits(candidate, departure, center, area) &&
                            candidate.label !in taken &&
                            found.none { it.label == candidate.label }
                    } ?: return null
            found += address
            if (group != null && center == null) centers[group] = address.coordinates
        }
        return found
    }

    private companion object {
        // Points tried for each customer: the service finds a house only a hundred meters or so around a point, and
        // most points fall in fields, woods, lakes, mountains or abroad; 3 or so are enough, on average.
        const val ATTEMPTS = 50
    }
}
