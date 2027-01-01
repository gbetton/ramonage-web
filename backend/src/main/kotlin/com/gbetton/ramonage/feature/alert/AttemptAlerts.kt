package com.gbetton.ramonage.feature.alert

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.auth.AttemptsRepeated
import com.gbetton.ramonage.feature.auth.ClientAttempts
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.email.EmailSender
import com.gbetton.ramonage.feature.email.failureOf
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * Emails the administrators about a client that goes on far beyond a limit, in the background. An email that could not
 * be sent is tried again, for its administrator only, up to [MAX_ATTEMPTS] times in all, then given up. The log tells
 * neither the client nor the administrator.
 */
@Component
class AttemptAlerts(
    private val queue: AttemptAlertStore,
    private val admins: AdminDirectory,
    private val email: AttemptAlertEmail,
    private val sender: EmailSender,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.ATTEMPT_ALERTS

    /**
     * The answers of the queue in the day. Each is about another alert, or says that there are too many: after
     * [MAX_A_DAY] of them, an attack from many addresses makes no more queries.
     */
    internal val answers = ClientAttempts(MAX_A_DAY, Duration.ofDays(1))

    @EventListener
    fun onAttemptsRepeated(repeated: AttemptsRepeated) {
        if (answers.reached(ALL_CLIENTS)) return
        val added = queue.add(repeated, admins.list().map { it.email }, MAX_A_DAY)
        // Only now: a database that is down gives no answer, and the alert is tried again.
        answers.count(ALL_CLIENTS)
        if (added) {
            dispatcher.dispatch(work)
        } else {
            log.warn("No alert: already told of today, or too many of them")
        }
    }

    /**
     * Sends all that waits: one that fails does not hold back the others. Throws when some are left, so that the work
     * runs again later, like the emails to the customers.
     */
    override fun run() {
        val left = queue.waiting().count { !settle(it) }
        if (left > 0) throw AlertsLeftException(left)
    }

    /** Sends the email, and takes it off the queue once sent or given up; returns false when it still waits. */
    private fun settle(alert: QueuedAlert): Boolean {
        // Checked again: an administrator removed meanwhile is told nothing.
        val failure = sender.failureOf { if (admins.isAdmin(alert.adminEmail)) email.write(alert) else null }
        if (failure != null) {
            val attempts = queue.failed(alert)
            if (attempts < MAX_ATTEMPTS) {
                log.warn("Alert {} not sent, attempt {}: {}", alert.id, attempts, failure)
                return false
            }
            log.error("Alert {} given up after {} attempts: {}", alert.id, attempts, failure)
        }
        queue.remove(alert)
        return true
    }

    internal companion object {
        /** An attack from many addresses must not use up what Gmail lets the app send to the customers. */
        const val MAX_A_DAY = 20

        /** The one key of the answers: they are counted together. */
        const val ALL_CLIENTS = "all"

        // About 40 minutes with the delays of Cloud Tasks, between 10 s and 10 minutes.
        private const val MAX_ATTEMPTS = 10
        private val log = LoggerFactory.getLogger(AttemptAlerts::class.java)
    }
}

/** Some alerts could not be sent for now: they wait for the next run. */
class AlertsLeftException(
    count: Int,
) : RuntimeException("$count alerts could not be sent: they wait")
