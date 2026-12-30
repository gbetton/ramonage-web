package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceFields
import com.gbetton.ramonage.feature.absence.InMemoryAbsenceStore
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.InMemoryAppointmentStore
import com.gbetton.ramonage.feature.appointment.camilleCustomer
import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class AvailabilityTest {
    private val absences = InMemoryAbsenceStore()
    private val appointments = InMemoryAppointmentStore(camilleCustomer)
    private val availability = Availability(InMemoryWorkingHoursStore(), absences, appointments)

    private fun now(instant: String) {
        availability.clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)
    }

    private fun book(
        startsAt: String,
        durationMinutes: Int = 60,
    ) = appointments.insert(
        AppointmentFields(camilleCustomer.id, Instant.parse(startsAt), durationMinutes, null),
        by = "admin@example.com",
    )

    private fun FreeDay.times() = slots.filter { it.suggested }.map { it.time.toString() }

    @Test
    fun `follows the time in France on each side of a clock change`() {
        now("2028-03-01T08:00:00Z")
        // From 9 h to 10 h in Paris, on Saturday in winter time, then on Monday in summer time.
        book("2028-03-25T08:00:00Z")
        book("2028-03-27T07:00:00Z")

        val days = availability.between(LocalDate.of(2028, 3, 25), LocalDate.of(2028, 3, 28), 30, except = null)

        assertEquals(listOf(25, 26, 27), days.map { it.date.dayOfMonth })
        assertEquals(listOf("08:00", "08:30", "10:00"), days.first().times().take(3))
        assertTrue(days[1].times().isEmpty())
        assertEquals(listOf("08:00", "08:30", "10:00"), days.last().times().take(3))
    }

    @Test
    fun `takes the day and the hour of now in France`() {
        // Wednesday 9 December in UTC, but already Thursday in Paris; then 9 h 30 there.
        val thursday = LocalDate.of(2026, 12, 10)
        now("2026-12-09T23:30:00Z")
        assertTrue(
            availability
                .between(thursday.minusDays(1), thursday, 30, null)
                .single()
                .times()
                .isEmpty(),
        )
        now("2026-12-10T08:30:00Z")
        assertEquals(
            "09:30",
            availability
                .between(thursday, thursday.plusDays(1), 30, null)
                .single()
                .times()
                .first(),
        )
    }

    @Test
    fun `leaves out the appointments and the absences, but not the appointment being changed`() {
        now("2026-12-01T08:00:00Z")
        val thursday = LocalDate.of(2026, 12, 10)
        val stored = book("2026-12-10T07:00:00Z")
        absences.insert(AbsenceFields(thursday.plusDays(1), slot = null, text = null), by = "admin@example.com")

        fun days(except: Boolean) =
            availability.between(thursday, thursday.plusDays(2), 30, stored.id.takeIf { except })

        assertEquals(listOf(16, 18), days(except = false).map { it.slots.size })
        assertEquals(listOf(18, 18), days(except = true).map { it.slots.size })
        assertEquals(listOf("09:00", null), days(except = true).map { it.times().firstOrNull() })
    }

    @Test
    fun `offers the customers the days from tomorrow to 3 months ahead, with only what can be suggested`() {
        // Thursday 26 November, 23 h 30 in Paris: summer time comes back on 28 March, after the last day.
        now("2026-11-26T22:30:00Z")
        val friday = LocalDate.of(2026, 11, 27)
        book("2026-11-27T10:00:00Z")
        absences.insert(AbsenceFields(friday.plusDays(1), slot = null, text = "Formation"), by = "admin@example.com")

        val days = availability.offered(durationMinutes = 180)

        assertEquals(friday, days.first().date)
        assertEquals(LocalDate.of(2027, 2, 26), days.last().date)
        // From 8 h to 11 h, before the appointment of 11 h; then from 13 h, the last one at 15 h.
        assertEquals(
            listOf("07:00", "12:00", "12:30", "13:00", "13:30", "14:00").map { Instant.parse("2026-11-27T$it:00Z") },
            days.first().slots.map { it.startsAt },
        )
        assertEquals(
            Instant.parse("2026-11-27T10:00:00Z"),
            days
                .first()
                .slots
                .first()
                .endsAt,
        )
        // The absence, then the Sunday.
        assertTrue(days[1].slots.isEmpty())
        assertTrue(days[2].slots.isEmpty())
        assertEquals(8, days[3].slots.size)
    }

    @Test
    fun `refuses a period that is empty or longer than 31 days, and a duration out of the half hours`() {
        val first = LocalDate.of(2026, 12, 1)

        assertEquals(31, availability.between(first, first.plusDays(31), 30, null).size)
        assertThrows<InvalidFreeSlotsException> { availability.between(first, first, 30, null) }
        assertThrows<InvalidFreeSlotsException> { availability.between(first, first.plusDays(32), 30, null) }
        listOf(45, 0, -30).forEach { minutes ->
            assertThrows<InvalidFreeSlotsException> { availability.between(first, first.plusDays(1), minutes, null) }
        }
    }
}
