package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceFields
import com.gbetton.ramonage.feature.workinghours.WorkPeriod
import com.gbetton.ramonage.feature.workinghours.WorkingHours
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** A morning or an afternoon: free, with appointments but still some free time, or without any free half hour. */
enum class PeriodAvailability { FREE, BUSY, FULL }

/** A time when an appointment can start, and last as long as asked for. */
data class FreeSlot(
    val time: LocalTime,
    /** The customers of the previous and the next appointment of the half-day, without the missing ones. */
    val beside: List<UUID>,
    /** The absence it falls in, if any: it can still be booked by an administrator. */
    val absence: AbsenceFields?,
    /** Whether to suggest it: not gone by, nor on a closed day, in an absence, or where the changed one already is. */
    val suggested: Boolean,
)

data class FreePeriod(
    val availability: PeriodAvailability,
    val slots: List<FreeSlot>,
)

data class FreeDay(
    val date: LocalDate,
    /** Whether the day is worked: not closed, and without an absence of the whole day. It can still be booked. */
    val worked: Boolean,
    val morning: FreePeriod,
    val afternoon: FreePeriod,
) {
    val slots: List<FreeSlot> get() = morning.slots + afternoon.slots
}

/** An appointment, in the time of France: it ends the day it starts. */
data class TakenSlot(
    val customerId: UUID,
    val date: LocalDate,
    val minutes: IntRange,
)

/** What the free slots are worked out from, in the time of France. */
data class Agenda(
    val now: LocalDateTime,
    val hours: WorkingHours,
    val taken: List<TakenSlot>,
    val absences: List<AbsenceFields>,
    /** Where the appointment being changed is, if any: it takes nothing, but is not suggested again. */
    val changed: TakenSlot? = null,
)

/**
 * The rules of the free slots: every half hour of the morning and of the afternoon, when the whole duration fits before
 * the end of the half-day and before the next appointment.
 */
class FreeDays(
    private val agenda: Agenda,
    private val durationMinutes: Int,
) {
    private val taken = agenda.taken.groupBy { it.date }
    private val absences = agenda.absences.groupBy { it.date }

    fun on(date: LocalDate): FreeDay =
        FreeDay(
            date,
            worked = !date.isClosed() && absences[date].orEmpty().none { it.slot == null },
            morning = periodOf(date, agenda.hours.morning),
            afternoon = periodOf(date, agenda.hours.afternoon),
        )

    private fun periodOf(
        date: LocalDate,
        period: WorkPeriod,
    ): FreePeriod {
        val minutes = period.start.minutes()..<period.end.minutes()
        val appointments =
            taken[date].orEmpty().filter { it.minutes.overlaps(minutes) }.sortedBy { it.minutes.first }
        val halfHours = minutes.step(SLOT_MINUTES).map { it..<it + SLOT_MINUTES }
        val busy = halfHours.count { half -> appointments.any { it.minutes.overlaps(half) } }
        val slots =
            minutes
                .step(SLOT_MINUTES)
                .map { it..<it + durationMinutes }
                .filter { slot -> slot.last <= minutes.last && appointments.none { it.minutes.overlaps(slot) } }
                .map { slot -> slotOf(date, slot, appointments) }
        return FreePeriod(
            when (busy) {
                0 -> PeriodAvailability.FREE
                halfHours.size -> PeriodAvailability.FULL
                else -> PeriodAvailability.BUSY
            },
            slots,
        )
    }

    private fun slotOf(
        date: LocalDate,
        slot: IntRange,
        appointments: List<TakenSlot>,
    ): FreeSlot {
        val time = LocalTime.ofSecondOfDay(slot.first * SECONDS_PER_MINUTE)
        // The whole days come first, as the store sorts them.
        val absence = absences[date].orEmpty().find { it.minutes()?.overlaps(slot) ?: true }
        val changed = agenda.changed
        val overChanged = changed != null && changed.date == date && changed.minutes.overlaps(slot)
        return FreeSlot(
            time = time,
            beside =
                listOfNotNull(
                    appointments.lastOrNull { it.minutes.last < slot.first },
                    appointments.firstOrNull { it.minutes.first > slot.last },
                ).map { it.customerId }.distinct(),
            absence = absence,
            suggested =
                !date.isClosed() && !date.atTime(time).isBefore(agenda.now) && absence == null && !overChanged,
        )
    }

    private companion object {
        const val SLOT_MINUTES = 30
        const val SECONDS_PER_MINUTE = 60L
    }
}

private const val MINUTES_PER_HOUR = 60

/** Whether nothing is suggested on the day: a Sunday or a public holiday. */
private fun LocalDate.isClosed(): Boolean = dayOfWeek == DayOfWeek.SUNDAY || isPublicHoliday()

/** The minutes since midnight. */
internal fun LocalTime.minutes(): Int = hour * MINUTES_PER_HOUR + minute

/** The minutes of the day that the absence covers, or null for the whole day. */
private fun AbsenceFields.minutes(): IntRange? = slot?.let { it.start.minutes()..<it.end.minutes() }

private fun IntRange.overlaps(other: IntRange): Boolean = first <= other.last && last >= other.first
