package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.location.RoadLimit

/** What the longest road is counted in: kilometers, or minutes of driving. */
enum class NearnessTravel { DISTANCE, TIME }

/** The longest road from a customer to the appointment before or after a slot, for the slot to be offered to them. */
data class CustomerNearness(
    val travel: NearnessTravel,
    /** In kilometers or minutes, as [travel] says. */
    val maximum: Int,
) {
    val limit: RoadLimit get() =
        when (travel) {
            NearnessTravel.DISTANCE -> RoadLimit.Meters(maximum * METERS_PER_KILOMETER)
            NearnessTravel.TIME -> RoadLimit.Seconds(maximum * SECONDS_PER_MINUTE)
        }

    private companion object {
        const val METERS_PER_KILOMETER = 1000
        const val SECONDS_PER_MINUTE = 60
    }
}

/** Where the nearness is kept, for the whole instance: there is always one, set at the creation of the database. */
interface CustomerNearnessStore {
    fun find(): CustomerNearness

    /** Replaces the nearness, on behalf of the administrator [by]. */
    fun save(
        nearness: CustomerNearness,
        by: String,
    )
}
