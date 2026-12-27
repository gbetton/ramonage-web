package com.gbetton.ramonage.feature.background

import com.ninjasquad.springmockk.MockkBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class PostgresBackgroundRunsTest(
    @Autowired private val dataSource: DataSource,
) {
    // Nothing of the back end runs meanwhile, which would take the same locks. Only there to replace the bean: the
    // test never calls it.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    /** Waits in its run until [release] lets it go, when asked to. */
    private class WaitingWorker(
        override val work: BackgroundWork,
        private val failing: Boolean = false,
    ) : BackgroundWorker {
        val runs = AtomicInteger()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)

        override fun run() {
            runs.incrementAndGet()
            started.countDown()
            release.await(5, TimeUnit.SECONDS)
            check(!failing) { "Google refused it" }
        }
    }

    private fun runsOf(vararg workers: BackgroundWorker): PostgresBackgroundRuns {
        val beans = StaticListableBeanFactory()
        workers.forEachIndexed { index, worker -> beans.addBean("worker$index", worker) }
        return PostgresBackgroundRuns(dataSource, beans.getBeanProvider(BackgroundWorker::class.java))
    }

    @Test
    fun `never runs a kind of work twice at once, even from two back ends`() {
        val worker = WaitingWorker(BackgroundWork.CONTACT_SYNC)
        // Two back ends: two of them on the same database.
        val first = runsOf(worker)
        val second = runsOf(worker)

        val running = CompletableFuture.supplyAsync { first.runAlone(BackgroundWork.CONTACT_SYNC) }
        assertTrue(worker.started.await(5, TimeUnit.SECONDS))
        assertFalse(second.runAlone(BackgroundWork.CONTACT_SYNC))
        worker.release.countDown()

        assertTrue(running.get(5, TimeUnit.SECONDS))
        assertTrue(second.runAlone(BackgroundWork.CONTACT_SYNC))
        assertEquals(2, worker.runs.get())
    }

    @Test
    fun `runs another kind of work meanwhile`() {
        val contacts = WaitingWorker(BackgroundWork.CONTACT_SYNC)
        val addresses = WaitingWorker(BackgroundWork.ADDRESS_LOCATION).apply { release.countDown() }
        val runs = runsOf(contacts, addresses)

        val running = CompletableFuture.supplyAsync { runs.runAlone(BackgroundWork.CONTACT_SYNC) }
        assertTrue(contacts.started.await(5, TimeUnit.SECONDS))
        assertTrue(runs.runAlone(BackgroundWork.ADDRESS_LOCATION))
        contacts.release.countDown()

        assertTrue(running.get(5, TimeUnit.SECONDS))
        assertEquals(1, addresses.runs.get())
    }

    @Test
    fun `lets the work run again after a failed run`() {
        val worker = WaitingWorker(BackgroundWork.ADDRESS_LOCATION, failing = true).apply { release.countDown() }
        val runs = runsOf(worker)

        assertThrows(IllegalStateException::class.java) { runs.runAlone(BackgroundWork.ADDRESS_LOCATION) }
        assertThrows(IllegalStateException::class.java) { runs.runAlone(BackgroundWork.ADDRESS_LOCATION) }
        assertEquals(2, worker.runs.get())
    }

    @Test
    fun `runs the other workers of a work after one fails, then tells the failures`() {
        val failing = List(2) { WaitingWorker(BackgroundWork.DAILY, failing = true).apply { release.countDown() } }
        val working = WaitingWorker(BackgroundWork.DAILY).apply { release.countDown() }
        val runs = runsOf(failing[0], working, failing[1])

        val failure = assertThrows(IllegalStateException::class.java) { runs.runAlone(BackgroundWork.DAILY) }

        assertEquals(1, failure.suppressed.size)
        assertEquals(listOf(1, 1, 1), (failing + working).map { it.runs.get() })
    }

    @Test
    fun `stops at once when interrupted`() {
        val interrupted =
            object : BackgroundWorker {
                override val work = BackgroundWork.DAILY

                override fun run() = throw InterruptedException()
            }
        val next = WaitingWorker(BackgroundWork.DAILY).apply { release.countDown() }

        assertThrows(InterruptedException::class.java) {
            runsOf(interrupted, next).runAlone(BackgroundWork.DAILY)
        }

        assertEquals(0, next.runs.get())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
