package com.gbetton.ramonage.feature.services

/** A [ServiceDurationStore] in memory, for tests without a database: it starts with those of the migration. */
class InMemoryServiceDurationStore : ServiceDurationStore {
    var durations = ServiceDurations(chimneySweeping = 60, roofCleaning = 120)
    var updatedBy: String? = null

    override fun find(): ServiceDurations = durations

    override fun save(
        durations: ServiceDurations,
        by: String,
    ) {
        this.durations = durations
        updatedBy = by
    }
}
