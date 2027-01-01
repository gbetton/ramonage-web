package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceFields
import com.gbetton.ramonage.feature.absence.AbsenceSlot
import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** With the default working hours: from 8 h to 12 h, and from 13 h to 18 h. */
class FreeDaysTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val tuesday = monday.plusDays(1)
    private val near = UUID.randomUUID()
    private val far = UUID.randomUUID()

    /** At 10 h 10 on Monday: the slots of the morning before 10 h 30 are gone by. */
    private val now = monday.atTime(10, 10)

    private fun at(
        time: String,
        durationMinutes: Int,
        customerId: UUID = far,
        date: LocalDate = tuesday,
    ): TakenSlot {
        val start = LocalTime.parse(time).minutes()
        return TakenSlot(customerId, date, start..<start + durationMinutes)
    }

    private fun absence(
        date: LocalDate,
        slot: AbsenceSlot? = null,
    ) = AbsenceFields(date, slot, text = "Formation")

    private fun day(
        vararg taken: TakenSlot,
        date: LocalDate = tuesday,
        absences: List<AbsenceFields> = emptyList(),
        changed: TakenSlot? = null,
        durationMinutes: Int = 30,
    ): FreeDay {
        val agenda = Agenda(now, InMemoryWorkingHoursStore().hours, taken.toList(), absences, changed)
        return FreeDays(agenda, durationMinutes).on(date)
    }

    private fun List<FreeSlot>.times() = map { it.time.toString() }

    private fun FreeDay.suggested() = slots.filter { it.suggested }.times()

    private fun FreeDay.availabilities() = listOf(morning.availability, afternoon.availability)

    @Test
    fun `gives every half hour of the working hours, without the break`() {
        val day = day()

        assertEquals(
            listOf("08:00", "08:30", "09:00", "09:30"),
            day.morning.slots
                .times()
                .take(4),
        )
        assertEquals(
            "11:30",
            day.morning.slots
                .times()
                .last(),
        )
        assertEquals(
            "13:00",
            day.afternoon.slots
                .times()
                .first(),
        )
        assertEquals(
            "17:30",
            day.afternoon.slots
                .times()
                .last(),
        )
        assertEquals(8 + 10, day.slots.size)
        assertEquals(day.slots.times(), day.suggested())
        assertTrue(day.slots.all { it.beside.isEmpty() })
    }

    @Test
    fun `leaves out the appointments of the day, and only those`() {
        val day = day(at("09:00", 90), at("08:00", 60, date = monday))

        assertEquals(listOf("08:00", "08:30", "10:30", "11:00", "11:30"), day.morning.slots.times())
        assertEquals(10, day.afternoon.slots.size)
    }

    @Test
    fun `tells which half-days are free, have appointments, or are full`() {
        val (free, busy, full) = PeriodAvailability.entries

        assertEquals(listOf(free, free), day().availabilities())
        assertEquals(listOf(busy, free), day(at("09:00", 60)).availabilities())
        // Over the break, it takes from both; outside the working hours, from none.
        assertEquals(listOf(busy, busy), day(at("11:30", 120)).availabilities())
        assertEquals(listOf(free, free), day(at("12:00", 60), at("19:00", 60)).availabilities())
        assertEquals(listOf(full, free), day(at("08:00", 240)).availabilities())
        val fullDay = day(at("08:00", 240), at("13:00", 180), at("16:00", 120))
        assertEquals(listOf(full, full), fullDay.availabilities())
        assertTrue(fullDay.slots.isEmpty())
    }

    @Test
    fun `suggests nothing gone by, from the next half hour of today`() {
        val day = day(date = monday)

        assertEquals("08:00", day.slots.times().first())
        assertEquals("10:30", day.suggested().first())
        assertTrue(day(date = monday.minusDays(1)).suggested().isEmpty())
    }

    @Test
    fun `suggests nothing on a Sunday`() {
        val sunday = day(date = LocalDate.of(2026, 12, 20))

        assertEquals(18, sunday.slots.size)
        assertTrue(sunday.suggested().isEmpty())
    }

    @Test
    fun `suggests nothing on a public holiday, which can still be booked`() {
        val christmas = day(date = LocalDate.of(2026, 12, 25))

        assertEquals(18, christmas.slots.size)
        assertTrue(christmas.suggested().isEmpty())
    }

    @Test
    fun `tells which slots fall in an absence, and does not suggest them`() {
        val morning = AbsenceSlot(LocalTime.of(8, 0), LocalTime.of(11, 0))
        val partly = day(absences = listOf(absence(tuesday, morning), absence(monday)))

        assertEquals("11:00", partly.suggested().first())
        assertEquals(6, partly.slots.count { it.absence?.text == "Formation" })
        assertTrue(day(absences = listOf(absence(tuesday))).slots.all { it.absence != null && !it.suggested })
    }

    @Test
    fun `tells which days are not worked, a Sunday, a public holiday or an absence of the whole day`() {
        val christmas = LocalDate.of(2026, 12, 25)

        assertTrue(day().worked)
        assertFalse(day(date = LocalDate.of(2026, 12, 20)).worked)
        assertFalse(day(date = christmas).worked)
        assertFalse(day(absences = listOf(absence(tuesday))).worked)
        // Even without any free slot left.
        assertFalse(day(at("08:00", 600, date = christmas), date = christmas).worked)
    }

    @Test
    fun `keeps as worked a day gone by, full, or with absences of a few hours only`() {
        val morning = AbsenceSlot(LocalTime.of(8, 0), LocalTime.of(12, 0))
        val afternoon = AbsenceSlot(LocalTime.of(13, 0), LocalTime.of(18, 0))

        assertTrue(day(date = monday.minusDays(3)).worked)
        assertTrue(day(at("08:00", 600)).worked)
        assertTrue(day(absences = listOf(absence(tuesday, morning), absence(tuesday, afternoon))).worked)
        assertTrue(day(absences = listOf(absence(monday))).worked)
    }

    @Test
    fun `leaves the slot of the appointment being changed free, without suggesting it`() {
        val day = day(changed = at("10:30", 60))

        assertEquals(18, day.slots.size)
        assertEquals(listOf("08:00", "08:30", "09:00", "09:30", "10:00", "11:30"), day.suggested().take(6))
        assertEquals(18, day(changed = at("10:30", 60, date = monday)).suggested().size)
    }

    @Test
    fun `gives the customers of the nearest appointment on each side, in the same half-day`() {
        val other = UUID.randomUUID()
        val day = day(at("08:30", 30, other), at("10:00", 60, near), at("17:30", 30))

        assertEquals(
            listOf(
                "08:00" to listOf(other),
                "09:00" to listOf(other, near),
                "09:30" to listOf(other, near),
                "11:00" to listOf(near),
                "11:30" to listOf(near),
            ),
            day.morning.slots.map { it.time.toString() to it.beside },
        )
        assertEquals(
            setOf(listOf(far)),
            day.afternoon.slots
                .map { it.beside }
                .toSet(),
        )
        // The same customer on both sides is given once.
        assertEquals(listOf(near), day(at("09:00", 30, near), at("10:00", 30, near)).morning.slots[2].beside)
    }

    @Test
    fun `gives only the starts where the whole duration fits`() {
        val both = day(at("10:30", 30), durationMinutes = 120)

        assertEquals(listOf("08:00", "08:30"), both.morning.slots.times())
        assertEquals(
            listOf("13:00", "16:00"),
            listOf(
                both.afternoon.slots
                    .times()
                    .first(),
                both.suggested().last(),
            ),
        )
        // Longer than any half-day: nothing, though the day is free.
        val tooLong = day(durationMinutes = 330)
        assertTrue(tooLong.slots.isEmpty())
        assertEquals(PeriodAvailability.FREE, tooLong.morning.availability)
    }

    @Test
    fun `does not suggest a long appointment that would run into an absence`() {
        val late = AbsenceSlot(LocalTime.of(10, 0), LocalTime.of(12, 0))
        val day = day(absences = listOf(absence(tuesday, late)), durationMinutes = 60)

        assertEquals(listOf("08:00", "08:30", "09:00", "13:00"), day.suggested().take(4))
    }
}
