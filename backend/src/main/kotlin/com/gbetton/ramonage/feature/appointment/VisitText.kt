package com.gbetton.ramonage.feature.appointment

import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** When a visit is, as the emails to the customers write it, in the time of France. */
object VisitText {
    private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM uuuu", Locale.FRENCH)
    private val HOUR = DateTimeFormatter.ofPattern("H 'h'")
    private val HOUR_AND_MINUTES = DateTimeFormatter.ofPattern("H 'h' mm")

    /** "mardi 19 janvier" */
    fun day(instant: Instant): String = DAY.format(instant.atZone(FRANCE))

    /** "mardi 19 janvier 2027" */
    fun date(instant: Instant): String = DATE.format(instant.atZone(FRANCE))

    /** "10 h", "10 h 30" */
    fun time(instant: Instant): String {
        val time = instant.atZone(FRANCE)
        return (if (time.minute == 0) HOUR else HOUR_AND_MINUTES).format(time)
    }
}
