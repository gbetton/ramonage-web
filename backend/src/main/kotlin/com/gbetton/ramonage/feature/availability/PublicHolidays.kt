// The numbers here are dates and those of a published algorithm: a name for each would tell nothing more.
@file:Suppress("MagicNumber")

package com.gbetton.ramonage.feature.availability

import java.time.LocalDate
import java.time.Month
import java.time.MonthDay

/** The public holidays that fall on the same day each year. */
private val FIXED_HOLIDAYS =
    setOf(
        MonthDay.of(Month.JANUARY, 1),
        MonthDay.of(Month.MAY, 1),
        MonthDay.of(Month.MAY, 8),
        MonthDay.of(Month.JULY, 14),
        MonthDay.of(Month.AUGUST, 15),
        MonthDay.of(Month.NOVEMBER, 1),
        MonthDay.of(Month.NOVEMBER, 11),
        MonthDay.of(Month.DECEMBER, 25),
    )

/** Easter Monday, Ascension Day and Whit Monday, in days after Easter Sunday. */
private val DAYS_AFTER_EASTER = listOf(1L, 39L, 50L)

/** Whether the day is one of the 11 public holidays of metropolitan France, without the two of Alsace and Moselle. */
internal fun LocalDate.isPublicHoliday(): Boolean {
    val easter = easterSunday(year)
    return MonthDay.from(this) in FIXED_HOLIDAYS || DAYS_AFTER_EASTER.any { easter.plusDays(it) == this }
}

/** Easter Sunday in the Gregorian calendar, by the Meeus/Jones/Butcher algorithm. */
internal fun easterSunday(year: Int): LocalDate {
    val century = year / 100
    val yearOfCentury = year % 100
    val golden = year % 19
    val epact = (19 * golden + century - century / 4 - (century - (century + 8) / 25 + 1) / 3 + 15) % 30
    val weekday = (32 + 2 * (century % 4) + 2 * (yearOfCentury / 4) - epact - yearOfCentury % 4) % 7
    val correction = (golden + 11 * epact + 22 * weekday) / 451
    val monthAndDay = epact + weekday - 7 * correction + 114
    return LocalDate.of(year, monthAndDay / 31, monthAndDay % 31 + 1)
}
