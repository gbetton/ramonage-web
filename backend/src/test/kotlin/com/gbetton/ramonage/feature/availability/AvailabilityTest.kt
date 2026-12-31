package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceFields
import com.gbetton.ramonage.feature.absence.InMemoryAbsenceStore
import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
import com.gbetton.ramonage.feature.appointment.AppointmentFields
import com.gbetton.ramonage.feature.appointment.InMemoryAppointmentStore
import com.gbetton.ramonage.feature.appointment.camilleCustomer
import com.gbetton.ramonage.feature.location.Distances
import com.gbetton.ramonage.feature.location.RoadLimit
import com.gbetton.ramonage.feature.workinghours.InMemoryWorkingHoursStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class AvailabilityTest {
    private val absences = InMemoryAbsenceStore()
    private val appointments = InMemoryAppointmentStore(camilleCustomer, paul)
    private val nearness = InMemoryCustomerNearnessStore()
    private val distances = mockk<Distances>()
    private val availability =
        Availability(
            InMemoryWorkingHoursStore(),
            absences,
            appointments,
            CustomerNearnessSettings(nearness),
            distances,
        )

    /** The customer who asks for an appointment. */
    private val asking = UUID.randomUUID()

    /** Every other customer is near, but these. */
    private fun far(vararg customers: AppointmentCustomer) {
        val ids = customers.map { it.id }
        every { distances.beyond(asking, any(), any()) } answers
            { secondArg<List<UUID>>().filter { it in ids }.toSet() }
    }

    private fun OfferedMonth.startsOn(date: LocalDate) =
        days
            .single { it.date == date }
            .slots
            .map {
                it.startsAt
                    .atZone(ZoneId.of("Europe/Paris"))
                    .toLocalTime()
                    .toString()
            }

    private fun now(instant: String) {
        availability.clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)
    }

    private fun book(
        startsAt: String,
        durationMinutes: Int = 60,
        customer: AppointmentCustomer = camilleCustomer,
    ) = appointments.insert(
        AppointmentFields(customer.id, Instant.parse(startsAt), durationMinutes, null),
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
        // Thursday 26 November, 23 h 30 in Paris.
        now("2026-11-26T22:30:00Z")
        far()
        val friday = LocalDate.of(2026, 11, 27)
        book("2026-11-27T10:00:00Z")
        absences.insert(AbsenceFields(friday.plusDays(1), slot = null, text = "Formation"), by = "admin@example.com")

        val month = availability.offeredTo(asking, durationMinutes = 180, YearMonth.of(2026, 11))

        assertEquals(friday, month.firstDay)
        assertEquals(LocalDate.of(2027, 2, 26), month.lastDay)
        assertEquals(listOf(27, 28, 29, 30), month.days.map { it.date.dayOfMonth })
        // From 8 h to 11 h, before the appointment of 11 h; then from 13 h, the last one at 15 h.
        assertEquals(listOf("08:00", "13:00", "13:30", "14:00", "14:30", "15:00"), month.startsOn(friday))
        val first =
            month.days
                .first()
                .slots
                .first()
        assertEquals(OfferedSlot(Instant.parse("2026-11-27T07:00:00Z"), 180), first)
        // The absence, then the Sunday.
        assertEquals(listOf(0, 0, 8), month.days.drop(1).map { it.slots.size })

        val last = availability.offeredTo(asking, 180, YearMonth.of(2027, 2))
        assertEquals(LocalDate.of(2027, 2, 26), last.days.last().date)
        assertTrue(availability.offeredTo(asking, 180, YearMonth.of(2027, 3)).days.isEmpty())
    }

    @Test
    fun `offers a slot next to a near appointment, or in a half-day without any`() {
        now("2026-12-01T08:00:00Z")
        val thursday = LocalDate.of(2026, 12, 10)
        // Camille from 9 h to 10 h, far, then Paul from 11 h to 12 h, near; nobody in the afternoon.
        book("2026-12-10T08:00:00Z")
        book("2026-12-10T10:00:00Z", customer = paul)
        far(camilleCustomer)

        val starts = availability.offeredTo(asking, 60, YearMonth.of(2026, 12)).startsOn(thursday)

        // Not 8 h, before Camille only; 10 h is between the two.
        assertEquals("10:00", starts.first())
        assertEquals("13:00", starts[1])

        far(camilleCustomer, paul)
        assertEquals("13:00", availability.offeredTo(asking, 60, YearMonth.of(2026, 12)).startsOn(thursday).first())
    }

    @Test
    fun `asks for the roads of the month only, up to the maximum set, but not to the customer's own appointments`() {
        now("2026-12-01T08:00:00Z")
        nearness.nearness = CustomerNearness(NearnessTravel.TIME, maximum = 20)
        book("2026-12-10T08:00:00Z", customer = paul)
        book("2026-12-11T08:00:00Z")
        book("2027-01-14T08:00:00Z")
        every { distances.beyond(any(), any(), any()) } answers { secondArg<List<UUID>>().toSet() }

        val starts =
            availability
                .offeredTo(camilleCustomer.id, 60, YearMonth.of(2026, 12))
                .startsOn(LocalDate.of(2026, 12, 11))

        assertEquals("08:00", starts.first())
        verify(exactly = 1) { distances.beyond(any(), any(), any()) }
        verify { distances.beyond(camilleCustomer.id, listOf(paul.id), RoadLimit.Seconds(1200)) }
    }

    @Test
    fun `starts with the first month that has a slot, or the very first when none has`() {
        // Tuesday 29 December: an absence each day left of the month.
        now("2026-12-29T08:00:00Z")
        far()
        listOf(30, 31).forEach { day ->
            absences.insert(AbsenceFields(LocalDate.of(2026, 12, day), slot = null, text = null), by = "admin")
        }
        assertEquals(
            LocalDate.of(2027, 1, 1),
            availability
                .offeredTo(asking, 60, month = null)
                .days
                .first()
                .date,
        )

        // Longer than a half-day.
        val none = availability.offeredTo(asking, 480, month = null)
        assertEquals(listOf(30, 31), none.days.map { it.date.dayOfMonth })
        assertTrue(none.days.all { it.slots.isEmpty() })
    }

    @Test
    fun `accepts in a request only the slots offered to the customer`() {
        now("2026-12-01T08:00:00Z")
        book("2026-12-10T08:00:00Z")
        val beforeCamille = Instant.parse("2026-12-10T07:00:00Z")
        val afternoon = Instant.parse("2026-12-10T13:00:00Z")
        val nextDay = Instant.parse("2026-12-11T07:00:00Z")

        far()
        assertTrue(availability.areOfferedTo(asking, 60, listOf(nextDay, beforeCamille, afternoon)))
        far(camilleCustomer)
        assertTrue(availability.areOfferedTo(asking, 60, listOf(nextDay, afternoon)))
        assertFalse(availability.areOfferedTo(asking, 60, listOf(nextDay, beforeCamille)))
        // Today, then after the 3 months.
        assertFalse(availability.areOfferedTo(asking, 60, listOf(Instant.parse("2026-12-01T13:00:00Z"))))
        assertFalse(availability.areOfferedTo(asking, 60, listOf(Instant.parse("2027-03-02T13:00:00Z"))))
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

    private companion object {
        val paul =
            AppointmentCustomer(
                UUID.randomUUID(),
                "Paul",
                "Martin",
                "06 39 98 00 02",
                "3 Rue du Lac 74600 Seynod",
                hasEmail = false,
            )
    }
}
