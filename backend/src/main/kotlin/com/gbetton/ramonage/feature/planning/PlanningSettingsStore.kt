package com.gbetton.ramonage.feature.planning

/** How the road to the other appointments of the day is shown. */
enum class Travel { DISTANCE, TIME }

/** How an administrator plans the appointments. */
data class PlanningSettings(
    val travel: Travel,
) {
    companion object {
        /** Until the administrator changes them. */
        val DEFAULT = PlanningSettings(Travel.DISTANCE)
    }
}

/** Where the planning settings of each administrator are kept, with the defaults until they change them. */
interface PlanningSettingsStore {
    /** The settings of the administrator with this address, in lower case. */
    fun find(email: String): PlanningSettings

    fun save(
        email: String,
        settings: PlanningSettings,
    )
}
