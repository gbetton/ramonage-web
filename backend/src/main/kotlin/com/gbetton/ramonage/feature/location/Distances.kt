package com.gbetton.ramonage.feature.location

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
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

    private fun road(
        from: Coordinates,
        to: Coordinates,
        batch: Int,
    ): Route? = if (from == to) Route(meters = 0.0, seconds = 0.0) else shared(from to to, batch)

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
        } finally {
            // Even after an unexpected failure, so that those waiting for the road never wait forever.
            if (route == null || roads.size > MAX_ROADS) {
                roads.remove(key)
            }
            mine.route.complete(route)
        }
        return route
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
        val log = LoggerFactory.getLogger(Distances::class.java)
    }
}
