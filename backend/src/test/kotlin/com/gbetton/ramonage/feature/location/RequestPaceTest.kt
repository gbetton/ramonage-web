package com.gbetton.ramonage.feature.location

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RequestPaceTest {
    private val pace = RequestPace(Duration.ofMillis(INTERVAL))

    @AfterEach
    fun stop() = pace.close()

    @Test
    fun `lets one request go every interval`() {
        val times = Collections.synchronizedList(mutableListOf<Long>())

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            repeat(4) {
                executor.submit {
                    pace.await(RequestPace.Ticket(4))
                    times += System.nanoTime()
                }
            }
        }

        val gaps = times.sorted().zipWithNext { first, next -> Duration.ofNanos(next - first).toMillis() }
        assertTrue(gaps.all { it >= INTERVAL - MARGIN }, "gaps of $gaps ms")
    }

    @Test
    fun `lets the requests of the smallest batch go first`() {
        val big = RequestPace.Ticket(10)
        val small = RequestPace.Ticket(1)

        assertEquals(listOf(small, big), turns(big, small))
    }

    @Test
    fun `moves a request up to the turn of a smaller batch`() {
        val big = RequestPace.Ticket(10)
        val medium = RequestPace.Ticket(5)

        assertEquals(listOf(big, medium), turns(big, medium) { pace.hurry(big, 1) })
    }

    @Test
    fun `never moves a request down`() {
        val small = RequestPace.Ticket(1)
        val medium = RequestPace.Ticket(5)

        assertEquals(listOf(small, medium), turns(small, medium) { pace.hurry(small, 10) })
    }

    @Test
    fun `lets the requests waiting go once stopped, and the next ones at once`() {
        val slow = RequestPace(Duration.ofSeconds(10))
        slow.await(RequestPace.Ticket(1))

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val waiting = executor.submit { slow.await(RequestPace.Ticket(1)) }
            Thread.sleep(MARGIN)
            slow.close()
            waiting.get(1, TimeUnit.SECONDS)
        }
        slow.await(RequestPace.Ticket(1))
    }

    /** The order in which the [tickets] get their turn, all waiting while the pace waits after a first request. */
    private fun turns(
        vararg tickets: RequestPace.Ticket,
        meanwhile: () -> Unit = {},
    ): List<RequestPace.Ticket> {
        val order = Collections.synchronizedList(mutableListOf<RequestPace.Ticket>())
        pace.await(RequestPace.Ticket(1))
        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            tickets.forEach { ticket ->
                executor.submit {
                    pace.await(ticket)
                    order += ticket
                }
                Thread.sleep(MARGIN)
            }
            meanwhile()
        }
        return order
    }

    private companion object {
        const val INTERVAL = 300L
        const val MARGIN = 20L
    }
}
