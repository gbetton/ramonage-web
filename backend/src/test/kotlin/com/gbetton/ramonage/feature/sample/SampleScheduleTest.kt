package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

class SampleScheduleTest {
    private val france = ZoneId.of("Europe/Paris")
    private val wednesday = LocalDate.of(2026, 12, 9)
    private val hours = InMemoryWorkingHoursStore().hours
    private val customers = SamplePeople.customers(sampleAddresses())

    // A real appointment already there, on the Thursday morning.
    private val taken =
        TakenTime(
            LocalDate
                .of(2026, 12, 10)
                .atTime(8, 0)
                .atZone(france)
                .toInstant(),
            LocalDate
                .of(2026, 12, 10)
                .atTime(12, 0)
                .atZone(france)
                .toInstant(),
        )

    private fun plan(seed: Int = 7): List<SampleAppointment> =
        SampleSchedule.appointments(customers, ScheduleFrame(wednesday, hours, france, listOf(taken)), Random(seed))

    private val appointments: List<SampleAppointment> = plan()

    private fun SampleAppointment.end(): Instant = startsAt.plus(Duration.ofMinutes(durationMinutes.toLong()))

    private fun SampleAppointment.day() = startsAt.atZone(france).toLocalDate()

    @Test
    fun `gives every customer an appointment, past or future, and the same plan for the same generator`() {
        assertEquals(customers.map { it.id }.toSet(), appointments.map { it.customerId }.toSet())
        assertTrue(appointments.any { it.day() < wednesday.minusWeeks(4) })
        assertTrue(appointments.any { it.day() > wednesday.plusWeeks(6) })
        assertEquals(appointments, plan())
        assertEquals(appointments.size, appointments.map { it.id }.toSet().size)
    }

    @Test
    fun `keeps to the working hours, never on Sundays, and never over another appointment`() {
        appointments.forEach { appointment ->
            val start = appointment.startsAt.atZone(france).toLocalTime()
            val end = appointment.end().atZone(france).toLocalTime()
            assertTrue(appointment.day().dayOfWeek != DayOfWeek.SUNDAY)
            assertTrue(
                (start >= hours.morning.start && end <= hours.morning.end) ||
                    (start >= hours.afternoon.start && end <= hours.afternoon.end),
                "$start-$end",
            )
            assertTrue(!(appointment.startsAt < taken.end && appointment.end() > taken.start))
        }
        val sorted = appointments.sortedBy { it.startsAt }
        sorted.zipWithNext().forEach { (a, b) -> assertTrue(a.end() <= b.startsAt, "${a.startsAt} ${b.startsAt}") }
    }

    @Test
    fun `leaves days and half-days empty, fills some half-days, and varies the durations`() {
        val byHalfDay =
            appointments
                .filter { it.day() in wednesday.minusWeeks(5)..wednesday.plusWeeks(7) }
                .groupBy { it.day() to (it.startsAt.atZone(france).toLocalTime() < LocalTime.NOON) }
        val workingDays =
            (0L..70L).map { wednesday.minusWeeks(4).plusDays(it) }.filter { it.dayOfWeek != DayOfWeek.SUNDAY }
        assertTrue(workingDays.count { day -> byHalfDay.keys.none { it.first == day } } >= 10)
        val fullMorning = byHalfDay.filterKeys { it.second }.values.any { it.sumOf { a -> a.durationMinutes } == 240 }
        assertTrue(fullMorning)
        assertTrue(byHalfDay.values.any { it.sumOf { a -> a.durationMinutes } < 120 })
        assertTrue(appointments.map { it.durationMinutes }.containsAll(listOf(30, 45, 60, 90, 120)))
        assertTrue(appointments.all { it.durationMinutes >= 30 })
    }

    @Test
    fun `visits the neighbors of a group one after the other, between scattered customers`() {
        val firstVisits = appointments.take(10).map { id -> customers.first { it.id == id.customerId }.address.group }

        assertEquals(listOf(0, 0, 0, 0, 0, 0, null, null, null, null), firstVisits)
    }

    @Test
    fun `gives the first 30 customers a visit a year ago`() {
        val yearAgo = appointments.filter { it.day() < wednesday.minusMonths(6) }

        assertEquals(30, yearAgo.size)
        assertEquals(customers.take(30).map { it.id }, yearAgo.map { it.customerId })
    }
}
