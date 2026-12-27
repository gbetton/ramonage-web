package com.gbetton.ramonage.feature.background

import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the work in the back end itself, one thread per kind of work: locally, where the back end keeps running
 * between requests. A run asked for while another waits to start is the same run, as each does all that waits.
 * While another back end on the same database does the work, such as the previous one that finishes its run before it
 * stops, tries again every [retryDelay]: that one may stop before the end, and nothing else would do what is left.
 */
class LocalDispatcher(
    private val runs: BackgroundRuns,
    private val retryDelay: Duration = RETRY_DELAY,
) : BackgroundDispatcher {
    private val stopping = CountDownLatch(1)
    private val lanes = BackgroundWork.entries.associateWith { Lane(it) }

    override fun dispatch(work: BackgroundWork) {
        checkNotNull(lanes[work]).dispatch()
    }

    /** Does the daily work at each start: nothing asks for it every day here. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        dispatch(BackgroundWork.DAILY)
    }

    /**
     * Lets the runs already asked for finish before the back end stops, except those that wait for another back end;
     * what is left runs at the next start.
     */
    @PreDestroy
    fun stop() {
        stopping.countDown()
        lanes.values.forEach { it.executor.shutdown() }
        lanes.values.forEach { it.executor.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
    }

    private inner class Lane(
        private val work: BackgroundWork,
    ) {
        val executor: ExecutorService =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().name(work.path).factory())
        private val waiting = AtomicBoolean(false)

        fun dispatch() {
            if (!waiting.compareAndSet(false, true)) return
            executor.execute {
                // Before the run: what is added during it needs a run of its own.
                waiting.set(false)
                try {
                    runOnceFree()
                } catch (
                    // Anything, such as the database being down: logged, and the next run does what is left.
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    log.error("Background work {} not done", work.path, error)
                }
            }
        }

        private fun runOnceFree() {
            if (runs.runAlone(work)) return
            log.info("Background work {} already running in another back end: waiting for it", work.path)
            do {
                if (stopping.await(retryDelay.toMillis(), TimeUnit.MILLISECONDS)) return
            } while (!runs.runAlone(work))
        }
    }

    private companion object {
        const val STOP_TIMEOUT_SECONDS = 30L
        val RETRY_DELAY: Duration = Duration.ofSeconds(2)
        val log = LoggerFactory.getLogger(LocalDispatcher::class.java)
    }
}
