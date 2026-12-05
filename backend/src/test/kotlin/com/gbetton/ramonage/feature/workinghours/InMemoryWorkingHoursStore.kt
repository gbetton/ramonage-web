package com.gbetton.ramonage.feature.workinghours

import java.time.LocalTime

/** A [WorkingHoursStore] in memory, for tests without a database: it starts with the hours of the migration. */
class InMemoryWorkingHoursStore : WorkingHoursStore {
    var hours =
        WorkingHours(
            morning = WorkPeriod(LocalTime.of(8, 0), LocalTime.of(12, 0)),
            afternoon = WorkPeriod(LocalTime.of(13, 0), LocalTime.of(18, 0)),
        )
    var updatedBy: String? = null

    override fun find(): WorkingHours = hours

    override fun save(
        hours: WorkingHours,
        by: String,
    ) {
        this.hours = hours
        updatedBy = by
    }
}
