package com.gbetton.ramonage.feature.planning

/** Planning settings kept in memory for each administrator, from the defaults, for the controller tests. */
class InMemoryPlanningSettingsStore : PlanningSettingsStore {
    private val settings = mutableMapOf<String, PlanningSettings>()

    override fun find(email: String) = settings[email] ?: PlanningSettings.DEFAULT

    override fun save(
        email: String,
        settings: PlanningSettings,
    ) {
        this.settings[email] = settings
    }
}
