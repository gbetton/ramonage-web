package com.gbetton.ramonage.feature.location

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** The roads between customers, from the locations of their addresses. */
@Component
class Distances(
    private val locations: CustomerLocationStore,
    private val routes: RoadRoutes,
    private val pace: RequestPace,
) {
    // The roads measured or being measured, between two places: an address rarely moves, nor does the road to it. A
    // road being measured is waited for rather than asked again; one the service did not give is forgotten.
    private val roads = ConcurrentHashMap<Pair<Coordinates, Coordinates>, Road>()

    // The roads the service did not give, and when: not asked again for a while, so that a road with no route or a
    // service down neither slows down every display nor sends the same requests over and over.
    private val failures = ConcurrentHashMap<Pair<Coordinates, Coordinates>, Instant>()

    // Replaced by the tests, to move the time.
    internal var clock: Clock = Clock.systemUTC()

    /** A road measured or being measured, and the turn of its request to the routing service. */
    private class Road(
        val route: CompletableFuture<Route?>,
        val ticket: RequestPace.Ticket,
    )

    /**
     * The road from the customer to each of the [others], in their order: null when one of the two addresses is not
     * located, or the routing service did not answer. The roads are asked at the same time, at the pace the
     * routing service accepts: the fewer the [others], the sooner.
     */
    fun from(
        customerId: UUID,
        others: List<UUID>,
    ): List<Pair<UUID, Route?>> {
        val located = locations.locationsOf(others + customerId)
        val start = located[customerId] ?: return others.map { it to null }
        return Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            others
                .map { other ->
                    other to
                        executor.submit<Route?> { located[other]?.let { road(start, it, others.size) } }
                }.map { (other, route) -> other to route.get() }
        }
    }

    /**
     * The [others] beyond the [limit] from the customer, as the crow flies: their road need not be measured.
     * None when the customer is not located; an other not located is not among them.
     */
    fun farAsTheCrowFlies(
        customerId: UUID,
        others: List<UUID>,
        limit: RoadLimit,
    ): Set<UUID> {
        val located = locations.locationsOf(others + customerId)
        val start = located[customerId] ?: return emptySet()
        return others.filterTo(mutableSetOf()) { other ->
            located[other]?.let { limit.isBeyond(start.kilometersTo(it)) } == true
        }
    }

    /**
     * The [others] known to be beyond the [limit] from the customer: as the crow flies, or else by the road. In doubt,
     * when an address is not located or the routing service does not answer, an other is not among them.
     */
    fun beyond(
        customerId: UUID,
        others: List<UUID>,
        limit: RoadLimit,
    ): Set<UUID> {
        if (others.isEmpty()) return emptySet()
        val far = farAsTheCrowFlies(customerId, others, limit)
        val farByRoad =
            from(customerId, others.filterNot { it in far })
                .filter { (_, route) -> route != null && limit.isBeyond(route) }
                .map { (other, _) -> other }
        return far + farByRoad
    }

    /**
     * The road of each of the [ways], from the first place to the second, in their order: null when the routing
     * service did not answer. Asked at the same time, at the pace the routing service accepts.
     */
    fun between(ways: List<Pair<Coordinates, Coordinates>>): List<Route?> =
        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            ways
                .map { (from, to) -> executor.submit<Route?> { road(from, to, ways.size) } }
                .map { it.get() }
        }

    private fun road(
        from: Coordinates,
        to: Coordinates,
        batch: Int,
    ): Route? =
        when {
            from == to -> Route(meters = 0.0, seconds = 0.0)
            failedLately(from to to) -> null
            else -> shared(from to to, batch)
        }

    /** The road measured, being measured, or measured now for the first time, in a batch of [batch] roads. */
    private fun shared(
        key: Pair<Coordinates, Coordinates>,
        batch: Int,
    ): Route? {
        val mine = Road(CompletableFuture(), RequestPace.Ticket(batch))
        val theirs = roads.putIfAbsent(key, mine)
        if (theirs != null) {
            // Asked for by a smaller batch too: measured as soon as that batch would measure it.
            pace.hurry(theirs.ticket, batch)
            return theirs.route.get()
        }
        var route: Route? = null
        try {
            route = measure(key.first, key.second, mine.ticket)
            if (route == null) {
                failed(key)
            }
        } finally {
            // Even after an unexpected failure, so that those waiting for the road never wait forever.
            if (route == null || roads.size > MAX_ROADS) {
                roads.remove(key)
            }
            mine.route.complete(route)
        }
        return route
    }

    /** Whether the service did not give the road less than [FAILURE_MEMORY] ago. */
    private fun failedLately(key: Pair<Coordinates, Coordinates>): Boolean {
        val failedAt = failures[key] ?: return false
        val lately = clock.instant() < failedAt + FAILURE_MEMORY
        if (!lately) {
            failures.remove(key, failedAt)
        }
        return lately
    }

    /**
     * Remembers that the service did not give the road, forgetting the failures old enough to be asked again; at most
     * [MAX_ROADS] failures, the next ones being asked again at once.
     */
    private fun failed(key: Pair<Coordinates, Coordinates>) {
        val now = clock.instant()
        if (failures.size >= MAX_ROADS) {
            failures.values.removeIf { now >= it + FAILURE_MEMORY }
        }
        if (failures.size < MAX_ROADS) {
            failures[key] = now
        }
    }

    /** The road, asked again when the routing service refused it for too many requests. */
    private fun measure(
        from: Coordinates,
        to: Coordinates,
        ticket: RequestPace.Ticket,
    ): Route? {
        var attempt = 1
        while (true) {
            pace.await(ticket)
            val failure =
                try {
                    return routes.between(from, to)
                } catch (error: RouteServiceException) {
                    error
                }
            if (failure.cause !is HttpClientErrorException.TooManyRequests || attempt == MAX_ATTEMPTS) {
                // Only the kind of failure: the message of the cause holds the URL, and so where customers live.
                log.warn("No road measured: {}", failure.cause?.javaClass?.simpleName)
                return null
            }
            attempt++
        }
    }

    private companion object {
        // Enough for the roads between a few hundred customers; the next ones are not kept.
        const val MAX_ROADS = 10_000

        // The first request, and two more when the routing service refuses it for too many requests.
        const val MAX_ATTEMPTS = 3

        // Long enough for the agenda and the appointment form to stay fast while the service is down; short enough
        // for a road to come back soon after.
        val FAILURE_MEMORY: Duration = Duration.ofMinutes(10)
        val log = LoggerFactory.getLogger(Distances::class.java)
    }
}
