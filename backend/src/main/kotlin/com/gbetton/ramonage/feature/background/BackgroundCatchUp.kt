package com.gbetton.ramonage.feature.background

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.web.server.context.WebServerApplicationContext
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component

/** Has everything that waits in the database done, whatever was left by a failure or by a back end that stopped. */
@Component
class BackgroundCatchUp(
    private val workers: ObjectProvider<BackgroundWorker>,
    private val dispatcher: BackgroundDispatcher,
) {
    /**
     * A worker that fails to prepare does not stop the others: throws its failure once all the work is asked for, or
     * that of the dispatcher when it could not take all the work.
     */
    fun askForAll() {
        val waiting = workers.orderedStream().filter { it.work.caughtUp }.toList()
        val preparations: List<() -> Unit> = waiting.map { it::beforeCatchUp }
        runAll(preparations + listOf { dispatcher.dispatchAll(waiting.map { it.work }.distinct()) })
    }
}

/**
 * Catches up at each start, before the web server opens its port: Cloud Run then takes the back end for started, and
 * leaves it almost no CPU between the requests, too little to reach Cloud Tasks in time.
 */
@Component
class CatchUpAtStart(
    private val catchUp: BackgroundCatchUp,
) : SmartLifecycle {
    @Volatile
    private var started = false

    override fun start() {
        try {
            catchUp.askForAll()
        } catch (interruption: InterruptedException) {
            // The back end is being stopped: it does not go on with its start.
            throw interruption
        } catch (
            // Anything, such as a query that fails: the app must start all the same, and the next catch-up tries again.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            log.error("Catch-up of the background work not complete", error)
        }
        started = true
    }

    override fun stop() {
        started = false
    }

    override fun isRunning() = started

    /** The lowest phase starts first. */
    override fun getPhase() = WebServerApplicationContext.START_STOP_LIFECYCLE_PHASE - 1

    /** Not paused with a context of the tests, which would catch up again each time it is used again. */
    override fun isPauseable() = false

    private companion object {
        val log = LoggerFactory.getLogger(CatchUpAtStart::class.java)
    }
}
