package com.gbetton.ramonage.feature.background

import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the work in the back end itself, one thread per kind of work: locally, where the back end keeps running
 * between requests. A run asked for while another waits to start is the same run, as each does all that waits.
 */
class LocalDispatcher(
    private val runs: BackgroundRuns,
) : BackgroundDispatcher {
    private val lanes = BackgroundWork.entries.associateWith { Lane(it) }

    override fun dispatch(work: BackgroundWork) {
        checkNotNull(lanes[work]).dispatch()
    }

    /** Lets the runs already asked for finish before the back end stops; what is left runs at the next start. */
    @PreDestroy
    fun stop() {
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
                    // Another back end on the same database does it: rare, locally.
                    if (!runs.runAlone(work)) log.info("Background work {} already running", work.path)
                } catch (
                    // Anything, such as the database being down: logged, and the next run does what is left.
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    log.error("Background work {} not done", work.path, error)
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_SECONDS = 30L
        val log = LoggerFactory.getLogger(LocalDispatcher::class.java)
    }
}
