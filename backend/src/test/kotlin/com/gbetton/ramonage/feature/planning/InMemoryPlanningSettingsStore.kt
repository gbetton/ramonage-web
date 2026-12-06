package com.gbetton.ramonage.feature.planning

/** Planning settings kept in memory, from the defaults of the migration, for the controller tests. */
class InMemoryPlanningSettingsStore : PlanningSettingsStore {
    private var settings = PlanningSettings(Travel.DISTANCE)

    override fun find() = settings

    override fun save(
        settings: PlanningSettings,
        by: String,
    ) {
        this.settings = settings
    }
}
