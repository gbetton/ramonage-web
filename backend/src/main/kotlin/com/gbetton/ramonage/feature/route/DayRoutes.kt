package com.gbetton.ramonage.feature.route

import com.gbetton.ramonage.feature.appointment.AppointmentStore
import com.gbetton.ramonage.feature.appointment.StoredAppointment
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.CustomerLocationStore
import com.gbetton.ramonage.feature.location.RequestPace
import com.gbetton.ramonage.feature.location.RoadChoice
import com.gbetton.ramonage.feature.location.RoadLine
import com.gbetton.ramonage.feature.location.RoadRoutes
import com.gbetton.ramonage.feature.location.RouteServiceException
import com.gbetton.ramonage.feature.planning.PlanningSettingsStore
import com.gbetton.ramonage.feature.planning.Travel
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant

/** An appointment of the day, and where its customer lives: null while the address is not located. */
data class RouteStop(
    val appointment: StoredAppointment,
    val location: Coordinates?,
)

/** The route of a day: its departure, null when there is none, its stops in order, and the road, when known. */
data class DayRoute(
    val departure: Departure?,
    val stops: List<RouteStop>,
    val road: RoadLine?,
)

/** The routes of the days, from the departure of an administrator to the customers of the day, and back. */
@Component
class DayRoutes(
    private val settings: RouteSettingsStore,
    private val appointments: AppointmentStore,
    private val locations: CustomerLocationStore,
    private val routes: RoadRoutes,
    private val pace: RequestPace,
    private val planning: PlanningSettingsStore,
) {
    // The roads measured between two places: a day seen again, or changed in part, asks only the roads it lacks.
    private val roads = RoadCache(MAX_POINTS)

    /**
     * The route of the administrator [email] for the appointments that start from [from] to [to], a day at most;
     * without its road when [withRoad] is false, the routing service then not called.
     */
    fun of(
        email: String,
        from: Instant,
        to: Instant,
        withRoad: Boolean = true,
    ): DayRoute {
        if (!from.isBefore(to) || Duration.between(from, to) > MAX_DAY) {
            throw InvalidDayException()
        }
        val departure = settings.find(email)
        val day = appointments.findBetween(from, to)
        val located = locations.locationsOf(day.map { it.customer.id }.distinct())
        val stops = day.map { RouteStop(it, located[it.customer.id]) }
        if (!withRoad) return DayRoute(departure, stops, null)
        val start = departure?.location
        val places = stops.mapNotNull { it.location }
        // The shortest road when the administrator reads distances, the fastest when they read driving times.
        val choice = if (planning.find(email).travel == Travel.DISTANCE) RoadChoice.SHORTEST else RoadChoice.FASTEST
        val road = if (start == null || places.isEmpty()) null else road(listOf(start) + places + start, choice)
        return DayRoute(departure, stops, road)
    }

    /** The road through the [points], each part the best between its two places; null when one is missing. */
    private fun road(
        points: List<Coordinates>,
        choice: RoadChoice,
    ): RoadLine? {
        val parts = points.zipWithNext().map { (from, to) -> part(from, to, choice, points.size - 1) ?: return null }
        return RoadLine(
            meters = parts.sumOf { it.meters },
            seconds = parts.sumOf { it.seconds },
            // Each part starts where the previous one ends: that point once.
            line = parts.first().line + parts.drop(1).flatMap { it.line.drop(1) },
        )
    }

    private fun part(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
        count: Int,
    ): RoadLine? {
        if (from == to) return RoadLine(0.0, 0.0, listOf(from))
        return roads.get(from, to, choice) ?: measure(from, to, choice, count)?.also { roads.put(from, to, choice, it) }
    }

    private fun measure(
        from: Coordinates,
        to: Coordinates,
        choice: RoadChoice,
        count: Int,
    ): RoadLine? =
        try {
            // A few roads, before the bigger batches of roads of the appointment form.
            pace.await(RequestPace.Ticket(count))
            routes.line(from, to, choice)
        } catch (error: RouteServiceException) {
            // Only the kind of failure: the message of the cause holds the URL, and so where customers live.
            log.warn("No day road measured: {}", error.cause?.javaClass?.simpleName)
            null
        }

    private companion object {
        // A day, or 25 hours when the clocks go back.
        val MAX_DAY: Duration = Duration.ofHours(25)

        // About 10 MB: the roads of the days looked at by a few administrators; older ones are measured again.
        const val MAX_POINTS = 300_000
        val log = LoggerFactory.getLogger(DayRoutes::class.java)
    }
}

/** The period is not a day. */
class InvalidDayException : RuntimeException("The period is not a day")
