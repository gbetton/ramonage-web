package com.gbetton.ramonage.feature.availability

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate

class PublicHolidaysTest {
    @Test
    fun `finds the 11 public holidays of a year`() {
        val first = LocalDate.of(2027, 1, 1)
        val holidays = first.datesUntil(first.plusYears(1)).filter { it.isPublicHoliday() }.map { it.toString() }

        assertEquals(
            listOf(
                "2027-01-01",
                "2027-03-29",
                "2027-05-01",
                "2027-05-06",
                "2027-05-08",
                "2027-05-17",
                "2027-07-14",
                "2027-08-15",
                "2027-11-01",
                "2027-11-11",
                "2027-12-25",
            ),
            holidays.toList(),
        )
    }

    @Test
    fun `finds Easter Sunday, from the earliest to the latest`() {
        val expected =
            listOf("1818-03-22", "2000-04-23", "2024-03-31", "2025-04-20", "2026-04-05", "2028-04-16", "2038-04-25")

        assertEquals(expected, expected.map { easterSunday(it.take(4).toInt()).toString() })
    }
}
