package com.gbetton.ramonage.feature.workinghours

import org.springframework.stereotype.Component
import java.time.LocalTime

/** The working hours are not valid. */
class InvalidWorkingHoursException(
    message: String,
) : RuntimeException(message)

/** The earliest start and the latest end of the working hours: 06:00 and 22:00. */
private const val EARLIEST_HOUR = 6
private const val LATEST_HOUR = 22

/** The times are on the hour or the half hour, like the slots of the appointments. */
private const val SLOT_MINUTES = 30

private val TIME = Regex("""([01][0-9]|2[0-3]):[03]0""")

private fun LocalTime.isWorkTime() =
    this in LocalTime.of(EARLIEST_HOUR, 0)..LocalTime.of(LATEST_HOUR, 0) &&
        minute % SLOT_MINUTES == 0 &&
        second == 0 &&
        nano == 0

/** Why the working hours are not valid, or null if they are. */
private fun WorkingHours.invalidity(): String? {
    val periods = listOf(morning, afternoon)
    return when {
        periods.any { !it.start.isWorkTime() || !it.end.isWorkTime() } -> "time"
        periods.any { it.start >= it.end } -> "period"
        morning.end > afternoon.start -> "overlap"
        else -> null
    }
}

/** Gives and changes the working hours of the instance. */
@Component
class WorkingHoursSettings(
    private val store: WorkingHoursStore,
) {
    fun get(): WorkingHours = store.find()

    /** Replaces the working hours, on behalf of the signed-in administrator [by], if they are valid. */
    fun change(
        hours: WorkingHours,
        by: String,
    ): WorkingHours {
        hours.invalidity()?.let { throw InvalidWorkingHoursException(it) }
        store.save(hours, by)
        return hours
    }

    companion object {
        /** Reads a time of the API, "08:30", or throws [InvalidWorkingHoursException]. */
        fun parseTime(text: String): LocalTime =
            if (TIME.matches(text)) LocalTime.parse(text) else throw InvalidWorkingHoursException("time")
    }
}
