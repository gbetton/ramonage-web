package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.CustomerLocationStore
import com.gbetton.ramonage.feature.location.Distances
import com.gbetton.ramonage.feature.location.Route
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/**
 * The road from each appointment to the next one of its day, for the agenda. Measured once, then kept with the
 * appointment; measured again only once the next appointment or one of the two addresses has changed.
 */
@Component
class TravelsToNext(
    private val legs: AppointmentLegs,
    private val locations: CustomerLocationStore,
    private val distances: Distances,
) {
    /**
     * The road from each appointment that starts in the period, at most a month long, to the next one of its day:
     * none for the last one of the day, nor when an address is not located or the routing service did not answer.
     */
    fun between(
        from: Instant,
        to: Instant,
    ): List<Pair<UUID, Route>> {
        checkPeriod(from, to)
        val all = legs.between(from, to)
        val located = locations.locationsOf(all.flatMap { listOf(it.customerId, it.nextCustomerId) }.toSet())
        val ways =
            all.mapNotNull { leg ->
                val start = located[leg.customerId]
                val end = located[leg.nextCustomerId]
                if (start == null || end == null) null else Way(leg, start, end)
            }
        val stale = ways.filter { it.kept == null }
        val measured =
            stale
                .zip(distances.between(stale.map { it.start to it.end }))
                .mapNotNull { (way, route) -> route?.let { way.save(it) } }
                .toMap()
        return ways.mapNotNull { way ->
            val id = way.leg.appointmentId
            (way.kept ?: measured[id])?.let { id to it }
        }
    }

    /** Keeps the road with the appointment. */
    private fun Way.save(route: Route): Pair<UUID, Route> {
        legs.save(leg.appointmentId, MeasuredRoad(start, end, route))
        return leg.appointmentId to route
    }

    /** The places of a leg's two customers now. */
    private class Way(
        val leg: AppointmentLeg,
        val start: Coordinates,
        val end: Coordinates,
    ) {
        /** The road kept with the appointment, if it was measured between the same places. */
        val kept: Route? = leg.measured?.takeIf { it.from == start && it.to == end }?.route
    }
}
