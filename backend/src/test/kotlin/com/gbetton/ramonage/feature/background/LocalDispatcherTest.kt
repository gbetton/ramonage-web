package com.gbetton.ramonage.feature.background

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LocalDispatcherTest {
    /** Counts its runs; the first waits until [release] lets it go. */
    private class CountingWorker(
        override val work: BackgroundWork,
        private val failing: Boolean = false,
    ) : BackgroundWorker {
        val runs = AtomicInteger()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = Semaphore(0)

        override fun run() {
            started.countDown()
            release.await(1, TimeUnit.SECONDS)
            runs.incrementAndGet()
            finished.release()
            check(!failing) { "database down" }
        }
    }

    private fun dispatcherOf(vararg workers: BackgroundWorker) =
        LocalDispatcher { work ->
            workers.filter { it.work == work }.forEach { it.run() }
            true
        }

    @Test
    fun `runs only the workers of the work asked for`() {
        val contacts = CountingWorker(BackgroundWork.CONTACT_SYNC).apply { release.countDown() }
        val addresses = CountingWorker(BackgroundWork.ADDRESS_LOCATION).apply { release.countDown() }
        val dispatcher = dispatcherOf(contacts, addresses)

        dispatcher.dispatch(BackgroundWork.CONTACT_SYNC)
        dispatcher.stop()

        assertEquals(1, contacts.runs.get())
        assertEquals(0, addresses.runs.get())
    }

    @Test
    fun `runs once for the requests that come while a run waits to start, and again for those during a run`() {
        val worker = CountingWorker(BackgroundWork.CONTACT_SYNC)
        val dispatcher = dispatcherOf(worker)

        dispatcher.dispatch(BackgroundWork.CONTACT_SYNC)
        assertTrue(worker.started.await(1, TimeUnit.SECONDS))
        // During the first run: one more run, however many requests.
        repeat(3) { dispatcher.dispatch(BackgroundWork.CONTACT_SYNC) }
        worker.release.countDown()
        dispatcher.stop()

        assertEquals(2, worker.runs.get())
    }

    @Test
    fun `runs again after a failure`() {
        val worker = CountingWorker(BackgroundWork.ADDRESS_LOCATION, failing = true).apply { release.countDown() }
        val dispatcher = dispatcherOf(worker)

        dispatcher.dispatch(BackgroundWork.ADDRESS_LOCATION)
        assertTrue(worker.finished.tryAcquire(1, TimeUnit.SECONDS))
        dispatcher.dispatch(BackgroundWork.ADDRESS_LOCATION)
        dispatcher.stop()

        assertEquals(2, worker.runs.get())
    }
}
