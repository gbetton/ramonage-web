package com.gbetton.ramonage.feature.planning

/** How the road to the other appointments of the day is shown. */
enum class Travel { DISTANCE, TIME }

/** How the appointments are planned. */
data class PlanningSettings(
    val travel: Travel,
)

/** Where the planning settings are kept: always there, with defaults until an administrator changes them. */
interface PlanningSettingsStore {
    fun find(): PlanningSettings

    fun save(
        settings: PlanningSettings,
        by: String,
    )
}
