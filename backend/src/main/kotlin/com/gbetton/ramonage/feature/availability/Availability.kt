package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceStore
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.location.Distances
import com.gbetton.ramonage.feature.workinghours.WorkingHoursStore
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** A time for an appointment, as long as it lasts. */
data class OfferedSlot(
    val startsAt: Instant,
    val endsAt: Instant,
) {
    constructor(startsAt: Instant, durationMinutes: Int) :
        this(startsAt, startsAt.plus(Duration.ofMinutes(durationMinutes.toLong())))
}

/** A day that a customer can ask for, with the slots offered on it, if any. */
data class OfferedDay(
    val date: LocalDate,
    val slots: List<OfferedSlot>,
)

/** The days of a month that a customer can ask for, among those from [firstDay] to [lastDay]. */
data class OfferedMonth(
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val days: List<OfferedDay>,
)

/** Works out the free slots of the agenda, for everyone who offers them. */
@Component
class Availability(
    private val hours: WorkingHoursStore,
    private val absences: AbsenceStore,
    private val appointments: AppointmentStore,
    private val nearness: CustomerNearnessSettings,
    private val distances: Distances,
) {
    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    /**
     * Every day from [from], included, to [to], excluded, at most [MAX_DAYS] of them, with the times when an
     * appointment of [durationMinutes] can start; the one being changed, [except], does not take its own slot.
     */
    fun between(
        from: LocalDate,
        to: LocalDate,
        durationMinutes: Int,
        except: UUID?,
    ): List<FreeDay> {
        val valid =
            from.isBefore(to) && ChronoUnit.DAYS.between(from, to) <= MAX_DAYS &&
                durationMinutes > 0 && durationMinutes % SLOT_MINUTES == 0
        if (!valid) throw InvalidFreeSlotsException()
        return freeDays(from, to, durationMinutes, except)
    }

    /**
     * The days of the [month] that the customer can ask for, with the slots of an appointment of [durationMinutes] on
     * each, if any: those near another appointment, or in a morning or an afternoon without any. Without a [month],
     * the first one with a slot, or the very first when there is none. Only times: nothing of what takes the others.
     */
    fun offeredTo(
        customerId: UUID,
        durationMinutes: Int,
        month: YearMonth?,
    ): OfferedMonth {
        val period = offeredPeriod()

        fun daysOf(month: YearMonth): List<OfferedDay> {
            val from = maxOf(month.atDay(1), period.start)
            val to = minOf(month.atEndOfMonth(), period.endInclusive)
            return if (from > to) emptyList() else offeredDays(customerId, durationMinutes, from, to)
        }
        val days =
            if (month != null) {
                daysOf(month)
            } else {
                val first = YearMonth.from(period.start)
                // One month after the other: the roads of the next ones are not waited for.
                generateSequence(first) { it.plusMonths(1) }
                    .takeWhile { it <= YearMonth.from(period.endInclusive) }
                    .map(::daysOf)
                    .firstOrNull { days -> days.any { it.slots.isNotEmpty() } }
                    ?: daysOf(first)
            }
        return OfferedMonth(period.start, period.endInclusive, days)
    }

    /** Whether an appointment of [durationMinutes] is offered to the customer at each of the [starts]. */
    fun areOfferedTo(
        customerId: UUID,
        durationMinutes: Int,
        starts: List<Instant>,
    ): Boolean {
        val period = offeredPeriod()
        return starts.groupBy { it.atZone(FRANCE).toLocalDate() }.all { (date, startsOfDay) ->
            date in period &&
                offeredDays(customerId, durationMinutes, date, date)
                    .flatMap { it.slots }
                    .map { it.startsAt }
                    .containsAll(startsOfDay)
        }
    }

    /** From tomorrow to [OFFERED_MONTHS] months ahead. */
    private fun offeredPeriod(): ClosedRange<LocalDate> {
        val today = clock.instant().atZone(FRANCE).toLocalDate()
        return today.plusDays(1)..today.plusMonths(OFFERED_MONTHS)
    }

    /** The days from [from] to [to], both included, with the slots offered to the customer. */
    private fun offeredDays(
        customerId: UUID,
        durationMinutes: Int,
        from: LocalDate,
        to: LocalDate,
    ): List<OfferedDay> {
        val days = freeDays(from, to.plusDays(1), durationMinutes, except = null)
        val besideSlots =
            days
                .flatMap { listOf(it.morning, it.afternoon) }
                .filter { it.availability != PeriodAvailability.FREE }
                .flatMap { it.slots }
                .filter { it.suggested }
                .flatMap { it.beside }
                .distinct()
        val far = distances.beyond(customerId, besideSlots - customerId, nearness.get().limit)

        fun FreePeriod.offered() =
            slots.filter { slot ->
                slot.suggested && (availability == PeriodAvailability.FREE || slot.beside.any { it !in far })
            }
        return days.map { day ->
            OfferedDay(
                day.date,
                (day.morning.offered() + day.afternoon.offered()).map {
                    OfferedSlot(
                        day.date
                            .atTime(it.time)
                            .atZone(FRANCE)
                            .toInstant(),
                        durationMinutes,
                    )
                },
            )
        }
    }

    private fun freeDays(
        from: LocalDate,
        to: LocalDate,
        durationMinutes: Int,
        except: UUID?,
    ): List<FreeDay> {
        val (changed, others) =
            appointments
                .findBetween(from.atStartOfDay(FRANCE).toInstant(), to.atStartOfDay(FRANCE).toInstant())
                .partition { it.id == except }
        val agenda =
            Agenda(
                now = clock.instant().atZone(FRANCE).toLocalDateTime(),
                hours = hours.find(),
                taken = others.map { it.taken() },
                absences = absences.findBetween(from, to).map { it.fields },
                changed = changed.firstOrNull()?.taken(),
            )
        val days = FreeDays(agenda, durationMinutes)
        return from.datesUntil(to).map(days::on).toList()
    }

    private companion object {
        const val MAX_DAYS = 31
        const val SLOT_MINUTES = 30
        const val OFFERED_MONTHS = 3L

        /** The time zone of the visits, which decides what a day is. */
        val FRANCE: ZoneId = ZoneId.of("Europe/Paris")

        fun StoredAppointment.taken(): TakenSlot {
            val start = fields.startsAt.atZone(FRANCE)
            val minutes = start.toLocalTime().minutes()
            return TakenSlot(customer.id, start.toLocalDate(), minutes..<minutes + fields.durationMinutes)
        }
    }
}

/** The period is empty or too long, or the duration is not one of slots of 30 minutes. */
class InvalidFreeSlotsException : RuntimeException("The period or the duration is not valid")
