package com.gbetton.ramonage.feature.location

import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.PriorityBlockingQueue

/**
 * Spaces the requests to the routing service, which refuses more than a few each second from one address: one
 * request every [interval], for every request of the back end. The requests of the smallest batch go first, so the
 * few roads of a day are not kept waiting behind the many roads of a month.
 */
@Component
class RequestPace(
    private val interval: Duration,
) : AutoCloseable {
    constructor() : this(Duration.ofSeconds(1).dividedBy(REQUESTS_PER_SECOND))

    /** The turn of a request, among the requests of a batch of [batch] requests. */
    class Ticket(
        internal var batch: Int,
    ) : Comparable<Ticket> {
        internal var order = 0L
        internal var granted = CountDownLatch(1)

        override fun compareTo(other: Ticket) = compareValuesBy(this, other, Ticket::batch, Ticket::order)
    }

    private val lock = Any()
    private val waiting = PriorityBlockingQueue<Ticket>()
    private var count = 0L
    private var stopped = false
    private val dispatcher = Thread.ofVirtual().name("route-request-pace").start(::dispatch)

    /** Waits for the turn of the [ticket], again for each request it is used for; never once the pace is stopped. */
    fun await(ticket: Ticket) {
        val granted =
            synchronized(lock) {
                ticket.order = count++
                ticket.granted = CountDownLatch(if (stopped) 0 else 1)
                if (!stopped) waiting.put(ticket)
                ticket.granted
            }
        granted.await()
    }

    /** Moves the [ticket] up to the turn of a batch of [batch] requests, when that batch is smaller. */
    fun hurry(
        ticket: Ticket,
        batch: Int,
    ) = synchronized(lock) {
        if (batch < ticket.batch) {
            // Out of the queue while its place changes: the queue only orders what it is given.
            val queued = waiting.remove(ticket)
            ticket.batch = batch
            if (queued) {
                waiting.put(ticket)
            }
        }
    }

    private fun dispatch() {
        try {
            while (true) {
                waiting.take().granted.countDown()
                Thread.sleep(interval)
            }
        } catch (_: InterruptedException) {
            // Stopped with the application: the requests waiting go, rather than keep the back end from stopping.
            synchronized(lock) {
                stopped = true
                generateSequence { waiting.poll() }.forEach { it.granted.countDown() }
            }
        }
    }

    override fun close() = dispatcher.interrupt()

    private companion object {
        // The IGN Géoplateforme accepts 5 requests a second from one address: one less leaves some margin.
        const val REQUESTS_PER_SECOND = 4L
    }
}
