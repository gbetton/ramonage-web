package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.absence.AbsenceStore
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentConflictException
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.workinghours.WorkingHoursStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

/**
 * Adds the appointments of a generation, as if typed: in the working hours, around the appointments and the absences
 * already there.
 */
@Component
class SampleAppointments(
    private val appointments: AppointmentBook,
    private val workingHours: WorkingHoursStore,
    private val absences: AbsenceStore,
    private val targets: SampleTargets,
    private val runs: SampleRunStore,
) {
    /** The customers without an appointment after [now], each time the one nearest the last, from the [departure]. */
    fun missing(
        departure: Coordinates,
        now: Instant,
    ): List<SampleTarget> = nearestFirst(departure, targets.withoutUpcoming(now))

    /**
     * One appointment for each of the [visited] customers, in their order, from the day after [today] to the last day
     * of [run], as long as there is free time.
     */
    fun add(
        run: SampleRun,
        visited: List<SampleTarget>,
        today: LocalDate,
        random: Random,
    ) {
        val firstDay = today.plusDays(1)
        val lastDay = today.plusDays(run.request.days.toLong())
        val from = firstDay.atStartOfDay(FRANCE).toInstant()
        val to = lastDay.plusDays(1).atStartOfDay(FRANCE).toInstant()
        val dayAbsences = absences.findBetween(firstDay, lastDay.plusDays(1))
        val frame =
            VisitFrame(
                firstDay = firstDay,
                lastDay = lastDay,
                hours = workingHours.find(),
                zone = FRANCE,
                taken =
                    targets.takenBetween(from, to) +
                        dayAbsences.mapNotNull { absence ->
                            absence.fields.slot?.let { slot ->
                                TakenTime(
                                    absence.fields.date
                                        .atTime(slot.start)
                                        .atZone(FRANCE)
                                        .toInstant(),
                                    absence.fields.date
                                        .atTime(slot.end)
                                        .atZone(FRANCE)
                                        .toInstant(),
                                )
                            }
                        },
                closedDays = dayAbsences.filter { it.fields.slot == null }.map { it.fields.date }.toSet(),
            )
        SampleVisits.plan(visited.size, frame, random).zip(visited).forEach { (visit, target) ->
            try {
                appointments.create(
                    AppointmentInput(target.customerId, visit.start, visit.durationMinutes, notes = null),
                    run.requestedBy,
                )
                runs.added(run.id, SampleAdded(appointments = 1))
            } catch (
                // An administrator took the slot meanwhile: that customer goes without.
                @Suppress("SwallowedException") error: AppointmentConflictException,
            ) {
                log.info("Sample appointment skipped: its slot was taken meanwhile")
            }
        }
    }

    private companion object {
        /** Each time the customer nearest the last one, from the [departure]; those not located last. */
        fun nearestFirst(
            departure: Coordinates,
            customers: List<SampleTarget>,
        ): List<SampleTarget> {
            val left = customers.filter { it.coordinates != null }.toMutableList()
            val order = mutableListOf<SampleTarget>()
            var here = departure
            while (left.isNotEmpty()) {
                val next = left.minBy { SampleGeography.kilometersBetween(here, checkNotNull(it.coordinates)) }
                left.remove(next)
                order += next
                here = checkNotNull(next.coordinates)
            }
            return order + customers.filter { it.coordinates == null }
        }

        val log = LoggerFactory.getLogger(SampleAppointments::class.java)
    }
}
