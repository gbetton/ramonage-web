package com.gbetton.ramonage.feature.workinghours

import java.time.LocalTime

/** A period of work, in the time of France: from [start] to [end]. */
data class WorkPeriod(
    val start: LocalTime,
    val end: LocalTime,
)

/** The working hours of the instance: the time between the [morning] and the [afternoon] is the break. */
data class WorkingHours(
    val morning: WorkPeriod,
    val afternoon: WorkPeriod,
)

/** Where the working hours are kept: there are always some, set at the creation of the database. */
interface WorkingHoursStore {
    fun find(): WorkingHours

    /** Replaces the working hours, on behalf of the administrator [by]. */
    fun save(
        hours: WorkingHours,
        by: String,
    )
}
