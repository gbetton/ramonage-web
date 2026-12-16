package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.workinghours.WorkPeriod
import com.gbetton.ramonage.feature.workinghours.WorkingHours
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

class SampleVisitsTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val hours =
        WorkingHours(
            WorkPeriod(LocalTime.of(8, 0), LocalTime.of(12, 0)),
            WorkPeriod(LocalTime.of(13, 0), LocalTime.of(18, 0)),
        )

    // Wednesday 16 to Tuesday 29 December 2026: 12 days besides the two Sundays, 24 half-days.
    private val frame =
        VisitFrame(
            firstDay = LocalDate.of(2026, 12, 16),
            lastDay = LocalDate.of(2026, 12, 29),
            hours = hours,
            zone = zone,
            taken = emptyList(),
            closedDays = emptySet(),
        )

    private fun Visit.day() = start.atZone(zone).toLocalDate()

    private fun Visit.isInHours(): Boolean {
        val from = start.atZone(zone).toLocalTime()
        val to = from.plusMinutes(durationMinutes.toLong())
        return listOf(hours.morning, hours.afternoon).any { from >= it.start && to <= it.end }
    }

    @Test
    fun `spreads a few visits over the period, one a half-day, in the working hours`() {
        val visits = SampleVisits.plan(6, frame, Random(1))

        assertEquals(6, visits.size)
        assertEquals(visits.sortedBy { it.start }, visits)
        assertTrue(visits.all { it.isInHours() })
        assertTrue(visits.map { it.day() }.distinct().size >= 5)
        assertTrue(visits.first().day() < LocalDate.of(2026, 12, 18))
        assertTrue(visits.last().day() > LocalDate.of(2026, 12, 24))
    }

    @Test
    fun `puts several visits a half-day when there are many, on the half hour, without overlap`() {
        val visits = SampleVisits.plan(60, frame, Random(2))

        assertEquals(60, visits.size)
        assertTrue(visits.all { it.isInHours() && it.start.epochSecond % 1800 == 0L && it.durationMinutes % 30 == 0 })
        visits.zipWithNext().forEach { (a, b) ->
            assertTrue(!a.start.plusSeconds(a.durationMinutes * 60L).isAfter(b.start))
        }
    }

    @Test
    fun `leaves Sundays, closed days and taken times free`() {
        val closed = LocalDate.of(2026, 12, 17)
        val takenStart =
            LocalDate
                .of(2026, 12, 16)
                .atTime(8, 0)
                .atZone(zone)
                .toInstant()
        val taken = TakenTime(takenStart, takenStart.plus(Duration.ofHours(4)))

        val visits = SampleVisits.plan(200, frame.copy(taken = listOf(taken), closedDays = setOf(closed)), Random(3))

        assertTrue(visits.none { it.day().dayOfWeek == DayOfWeek.SUNDAY })
        assertTrue(visits.none { it.day() == closed })
        assertTrue(visits.none { it.start < taken.end && it.start.plusSeconds(it.durationMinutes * 60L) > taken.start })
    }

    @Test
    fun `plans fewer when the period is full, and none without a working day`() {
        val oneSunday = frame.copy(firstDay = LocalDate.of(2026, 12, 20), lastDay = LocalDate.of(2026, 12, 20))
        assertEquals(emptyList<Visit>(), SampleVisits.plan(3, oneSunday, Random(4)))

        val oneDay = frame.copy(firstDay = LocalDate.of(2026, 12, 16), lastDay = LocalDate.of(2026, 12, 16))
        val visits = SampleVisits.plan(100, oneDay, Random(5))
        assertTrue(visits.size in 4..18)
        assertTrue(visits.all { it.isInHours() })
    }
}
