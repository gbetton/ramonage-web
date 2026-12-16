package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.workinghours.WorkPeriod
import com.gbetton.ramonage.feature.workinghours.WorkingHours
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** The days and hours in which the appointments of a generation are planned, around the times already taken. */
data class VisitFrame(
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val hours: WorkingHours,
    val zone: ZoneId,
    val taken: List<TakenTime>,
    /** The days nobody is available, such as whole-day absences. */
    val closedDays: Set<LocalDate>,
)

/** A planned appointment: when it starts, and how long it lasts. */
data class Visit(
    val start: Instant,
    val durationMinutes: Int,
)

/**
 * The appointments of a generation, one per customer, spread over the half-days of the frame in the working hours:
 * one every few half-days when there are few, several a half-day when there are many. Sundays and closed days stay
 * empty; the appointments last from 30 minutes to 2 hours, on the half hour, like those typed in the agenda.
 */
object SampleVisits {
    // In minutes, multiples of the 30-minute slots of the agenda: the hour the most common.
    @Suppress("MagicNumber")
    private val DURATIONS = listOf(30, 60, 60, 90, 120)

    // In minutes, the pause after a visit: most often none, else half an hour.
    @Suppress("MagicNumber")
    private val GAPS = listOf(0, 0, 30)

    private const val SECONDS_PER_MINUTE = 60L

    /** At most [count] visits, in the order of time, fewer only when the frame is full. */
    fun plan(
        count: Int,
        frame: VisitFrame,
        random: Random,
    ): List<Visit> {
        val periods = periodsOf(frame)
        if (count <= 0 || periods.isEmpty()) return emptyList()
        val taken = frame.taken.toMutableList()
        val visits = mutableListOf<Visit>()
        // The first pass spreads them; the second fills what is left, when the first found too little free time.
        val spread =
            if (count <= periods.size) {
                List(count) { periods[it * periods.size / count] to 1 }
            } else {
                periods.map { it to (count + periods.size - 1) / periods.size }
            }
        for ((period, quota) in spread) {
            visits += period.free(taken).slots(minOf(quota, count - visits.size), random)
        }
        for (period in periods) {
            if (visits.size >= count) break
            visits += period.free(taken).slots(count - visits.size, random)
        }
        return visits.sortedBy { it.start }
    }

    private fun periodsOf(frame: VisitFrame): List<Period> =
        generateSequence(frame.firstDay) { it.plusDays(1) }
            .takeWhile { !it.isAfter(frame.lastDay) }
            .filter { it.dayOfWeek != DayOfWeek.SUNDAY && it !in frame.closedDays }
            .flatMap { day -> listOf(frame.hours.morning, frame.hours.afternoon).map { Period(day, it, frame.zone) } }
            .toList()

    private class Period(
        val day: LocalDate,
        val hours: WorkPeriod,
        val zone: ZoneId,
    ) {
        fun free(taken: MutableList<TakenTime>) = FreeTime(this, taken)
    }

    /** The free time of a half-day, taken from its start; each visit planned is added to [taken]. */
    private class FreeTime(
        period: Period,
        private val taken: MutableList<TakenTime>,
    ) {
        private var start =
            period.day
                .atTime(period.hours.start)
                .atZone(period.zone)
                .toInstant()
        private val end =
            period.day
                .atTime(period.hours.end)
                .atZone(period.zone)
                .toInstant()

        fun slots(
            count: Int,
            random: Random,
        ): List<Visit> =
            generateSequence { next(DURATIONS.random(random))?.also { skip(GAPS.random(random)) } }
                .take(count)
                .toList()

        private fun next(minutes: Int): Visit? {
            while (Duration.between(start, end).toMinutes() >= minutes) {
                val visitEnd = start.plusMinutes(minutes)
                val clash = taken.firstOrNull { it.start < visitEnd && it.end > start }
                if (clash == null) {
                    val visit = Visit(start, minutes)
                    taken += TakenTime(start, visitEnd)
                    start = visitEnd
                    return visit
                }
                start = maxOf(start, clash.end).roundedUp()
            }
            return null
        }

        private fun skip(minutes: Int) {
            start = start.plusMinutes(minutes)
        }

        /** On the next half hour, as the agenda's slots: an appointment typed elsewhere may end at any time. */
        private fun Instant.roundedUp(): Instant {
            val slot = Duration.ofMinutes(SLOT_MINUTES).seconds
            val past = epochSecond % slot
            return if (past == 0L && nano == 0) this else Instant.ofEpochSecond(epochSecond - past + slot)
        }

        private fun Instant.plusMinutes(minutes: Int) = plusSeconds(minutes * SECONDS_PER_MINUTE)
    }

    private const val SLOT_MINUTES = 30L
}
