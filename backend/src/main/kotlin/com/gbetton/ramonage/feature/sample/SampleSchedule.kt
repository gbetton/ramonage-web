package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.workinghours.WorkPeriod
import com.gbetton.ramonage.feature.workinghours.WorkingHours
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random

/** The time zone of the agenda, in which the sample appointments are planned. */
internal val FRANCE: ZoneId = ZoneId.of("Europe/Paris")

/** An appointment of a sample customer. */
data class SampleAppointment(
    val id: UUID,
    val customerId: UUID,
    val startsAt: Instant,
    val durationMinutes: Int,
)

/** A time already taken by another appointment, which the sample appointments leave free. */
data class TakenTime(
    val start: Instant,
    val end: Instant,
)

/** Around which day, in which hours and around which appointments already there the sample ones are planned. */
data class ScheduleFrame(
    val today: LocalDate,
    val hours: WorkingHours,
    val zone: ZoneId,
    val taken: List<TakenTime>,
)

/**
 * The appointments of the sample customers, from 5 weeks before today to 7 weeks after it, in the working hours: every
 * customer has at least one, and the neighbors of a group come one after the other, on the same half-days, between
 * scattered customers. Sundays, one day in five and some half-days stay empty, one half-day in seven is full, the
 * others partly taken, with appointments of varied durations; the first customers also had a visit a year ago.
 */
object SampleSchedule {
    private const val FIRST_DAY = -35L
    private const val LAST_DAY = 49L
    private const val EMPTY_DAY_EVERY = 5
    private const val EMPTY_DAY_OFFSET = 2
    private const val FULL_PERIOD_EVERY = 7
    private const val EMPTY_PERIOD_CHANCES = 10
    private const val EMPTY_PERIOD_IN = 2
    private const val MAX_VISITS_PER_PERIOD = 3
    private const val MIN_DURATION = 30
    private const val SCATTERED_PER_GROUP = 4
    private const val YEAR_AGO_DAYS = 364L
    private const val YEAR_AGO_VISITS = 30
    private const val YEAR_AGO_DURATION = 60
    private const val YEAR_AGO_HOUR = 9
    private const val SECONDS_PER_MINUTE = 60L

    // In minutes: the durations of the appointments, the hour the most common, and the gaps between them.
    @Suppress("MagicNumber")
    private val DURATIONS = listOf(30, 45, 60, 60, 90, 120)

    @Suppress("MagicNumber")
    private val GAPS = listOf(0, 0, 30, 60)

    /** The appointments of the [customers], planned in the [frame]. */
    fun appointments(
        customers: List<SampleCustomer>,
        frame: ScheduleFrame,
        random: Random,
    ): List<SampleAppointment> {
        val tour = tourOrder(customers)
        val days =
            (FIRST_DAY..LAST_DAY)
                .map { frame.today.plusDays(it) }
                .filter { it.dayOfWeek != DayOfWeek.SUNDAY }
                .filterIndexed { index, _ -> index % EMPTY_DAY_EVERY != EMPTY_DAY_OFFSET }
        val slots =
            days.flatMapIndexed { dayIndex, day ->
                listOf(frame.hours.morning, frame.hours.afternoon).flatMapIndexed { periodIndex, period ->
                    val free = FreeTime(day, period, frame)
                    when {
                        (dayIndex * 2 + periodIndex) % FULL_PERIOD_EVERY == 0 -> free.slots(Int.MAX_VALUE, true, random)
                        random.nextInt(EMPTY_PERIOD_CHANCES) < EMPTY_PERIOD_IN -> emptyList()
                        else -> free.slots(1 + random.nextInt(MAX_VISITS_PER_PERIOD), false, random)
                    }
                }
            }
        // The customers in the order of the tour, again from the first once all have one.
        val appointments =
            slots.mapIndexed { index, (start, duration) ->
                SampleAppointment(appointmentId(index), tour[index % tour.size].id, start, duration)
            }
        return appointments + yearAgo(customers, frame, appointments.size)
    }

    private fun appointmentId(index: Int): UUID =
        UUID.nameUUIDFromBytes("ramonage-sample-appointment-$index".toByteArray())

    /** The customers in the order of the visits: a group of neighbors, then some scattered customers, and so on. */
    private fun tourOrder(customers: List<SampleCustomer>): List<SampleCustomer> {
        val groups = customers.filter { it.address.group != null }.groupBy { it.address.group }.values
        val scattered = ArrayDeque(customers.filter { it.address.group == null })
        return groups.flatMap { group ->
            group + List(minOf(SCATTERED_PER_GROUP, scattered.size)) { scattered.removeFirst() }
        } + scattered
    }

    /** A visit about a year ago for the first customers, on days in a row, so that their history is not empty. */
    private fun yearAgo(
        customers: List<SampleCustomer>,
        frame: ScheduleFrame,
        firstIndex: Int,
    ): List<SampleAppointment> =
        generateSequence(frame.today.minusDays(YEAR_AGO_DAYS)) { it.plusDays(1) }
            .filter { it.dayOfWeek != DayOfWeek.SUNDAY }
            .map { it.atTime(LocalTime.of(YEAR_AGO_HOUR, 0)).atZone(frame.zone).toInstant() }
            .filter { start -> frame.taken.none { it.overlaps(start, start.plusMinutes(YEAR_AGO_DURATION)) } }
            .take(minOf(YEAR_AGO_VISITS, customers.size))
            .mapIndexed { index, start ->
                SampleAppointment(appointmentId(firstIndex + index), customers[index].id, start, YEAR_AGO_DURATION)
            }.toList()

    /** The free time of a half-day, taken from its start, around the times already taken. */
    private class FreeTime(
        day: LocalDate,
        period: WorkPeriod,
        private val frame: ScheduleFrame,
    ) {
        private var start = day.atTime(period.start).atZone(frame.zone).toInstant()
        private val end = day.atTime(period.end).atZone(frame.zone).toInstant()

        /**
         * At most [count] appointments, each a start and a duration; when [fill], one after the other until the end,
         * the last taking all the time left, so that none is free, and otherwise with gaps between them.
         */
        fun slots(
            count: Int,
            fill: Boolean,
            random: Random,
        ): List<Pair<Instant, Int>> =
            generateSequence { next(DURATIONS.random(random), fill)?.also { if (!fill) skip(GAPS.random(random)) } }
                .take(count)
                .toList()

        private fun next(
            minutes: Int,
            fill: Boolean,
        ): Pair<Instant, Int>? {
            var slot: Pair<Instant, Int>? = null
            while (slot == null) {
                val left = Duration.between(start, end).toMinutes().toInt()
                val duration = if (fill && left in MIN_DURATION until minutes) left else minutes
                if (left < duration) break
                val clash = frame.taken.firstOrNull { it.overlaps(start, start.plusMinutes(duration)) }
                if (clash == null) {
                    slot = start to duration
                    start = start.plusMinutes(duration)
                } else {
                    start = clash.end
                }
            }
            return slot
        }

        private fun skip(minutes: Int) {
            start = start.plusMinutes(minutes)
        }
    }

    private fun Instant.plusMinutes(minutes: Int) = plusSeconds(minutes * SECONDS_PER_MINUTE)

    private fun TakenTime.overlaps(
        from: Instant,
        to: Instant,
    ) = start < to && end > from
}
