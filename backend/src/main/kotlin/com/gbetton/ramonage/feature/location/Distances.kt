package com.gbetton.ramonage.feature.location

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/** The roads between customers, from the locations of their addresses. */
@Component
class Distances(
    private val locations: CustomerLocationStore,
    private val routes: RoadRoutes,
) {
    // The roads measured or being measured, between two places: an address rarely moves, nor does the road to it. A
    // road being measured is waited for rather than asked again; one the service did not give is forgotten.
    private val roads = ConcurrentHashMap<Pair<Coordinates, Coordinates>, CompletableFuture<Route?>>()

    // The routing service limits the requests of each address: a few at a time, for every request of the back end.
    private val permits = Semaphore(MAX_REQUESTS_AT_ONCE)

    /**
     * The road from the customer to each of the [others], in their order: null when one of the two addresses is not
     * located, or the routing service did not answer. The roads are asked at the same time.
     */
    fun from(
        customerId: UUID,
        others: List<UUID>,
    ): List<Pair<UUID, Route?>> {
        val located = locations.locationsOf(others + customerId)
        val start = located[customerId] ?: return others.map { it to null }
        return Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            others
                .map { other -> other to executor.submit<Route?> { located[other]?.let { road(start, it) } } }
                .map { (other, route) -> other to route.get() }
        }
    }

    private fun road(
        from: Coordinates,
        to: Coordinates,
    ): Route? = if (from == to) Route(meters = 0.0, seconds = 0.0) else shared(from to to)

    /** The road measured, being measured, or measured now for the first time. */
    private fun shared(key: Pair<Coordinates, Coordinates>): Route? {
        val mine = CompletableFuture<Route?>()
        val theirs = roads.putIfAbsent(key, mine)
        if (theirs != null) {
            return theirs.get()
        }
        var route: Route? = null
        try {
            route = measure(key.first, key.second)
        } finally {
            // Even after an unexpected failure, so that those waiting for the road never wait forever.
            if (route == null || roads.size > MAX_ROADS) {
                roads.remove(key)
            }
            mine.complete(route)
        }
        return route
    }

    private fun measure(
        from: Coordinates,
        to: Coordinates,
    ): Route? =
        try {
            permits.acquire()
            try {
                routes.between(from, to)
            } finally {
                permits.release()
            }
        } catch (error: RouteServiceException) {
            // Only the kind of failure: the message of the cause holds the URL, and so where customers live.
            log.warn("No road measured: {}", error.cause?.javaClass?.simpleName)
            null
        }

    private companion object {
        // Enough for the roads between a few hundred customers; the next ones are not kept.
        const val MAX_ROADS = 10_000
        const val MAX_REQUESTS_AT_ONCE = 4
        val log = LoggerFactory.getLogger(Distances::class.java)
    }
}
