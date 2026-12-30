package com.gbetton.ramonage.feature.availability

import com.gbetton.ramonage.feature.absence.AbsenceStore
import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.workinghours.WorkingHoursStore
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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

/** Works out the free slots of the agenda, for everyone who offers them. */
@Component
class Availability(
    private val hours: WorkingHoursStore,
    private val absences: AbsenceStore,
    private val appointments: AppointmentStore,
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
     * Every day that a customer can ask for, from tomorrow to [OFFERED_MONTHS] months ahead, with the slots of an
     * appointment of [durationMinutes] on it, if any. Only times: nothing of what takes the others.
     */
    fun offered(durationMinutes: Int): List<OfferedDay> {
        val today = clock.instant().atZone(FRANCE).toLocalDate()
        return freeDays(today.plusDays(1), today.plusMonths(OFFERED_MONTHS).plusDays(1), durationMinutes, except = null)
            .map { day ->
                val slots =
                    day.slots.filter { it.suggested }.map {
                        val start = day.date.atTime(it.time).atZone(FRANCE)
                        OfferedSlot(start.toInstant(), durationMinutes)
                    }
                OfferedDay(day.date, slots)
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
