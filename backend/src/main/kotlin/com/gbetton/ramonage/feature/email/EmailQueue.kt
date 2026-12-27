package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.contacts.SyncFailure
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

/**
 * Sends the emails to the customers in the background: what causes one never waits for Google. An email that could not
 * be sent is tried again, up to [MAX_ATTEMPTS] times in all, then given up. One whose answer from Google was lost may
 * be sent twice, rather than never. The log never tells the address nor the text.
 */
@Component
class EmailQueue(
    private val queue: EmailQueueStore,
    private val sender: EmailSender,
    private val dispatcher: BackgroundDispatcher,
    private val events: ApplicationEventPublisher,
    // Looked for at each run: a feature that writes emails may itself need this queue.
    private val writers: ObjectProvider<EmailWriter>,
) : BackgroundWorker {
    override val work = BackgroundWork.EMAILS

    /** An email was added to the queue. */
    private data object EmailQueued

    /**
     * Has the email of the [EmailWriter] of this [kind] sent to the customer: in the transaction of what causes it, so
     * that a change rolled back sends none.
     */
    fun add(
        kind: String,
        customerId: UUID,
    ) {
        queue.add(kind, customerId)
        events.publishEvent(EmailQueued)
    }

    // Once the change is committed, so that the work finds the email.
    @TransactionalEventListener(EmailQueued::class, fallbackExecution = true)
    fun send() {
        dispatcher.dispatch(work)
    }

    /** Sends at each start what was left waiting. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        dispatcher.dispatch(work)
    }

    /**
     * Sends all that waits: one that fails does not hold back the others. Throws when some are left, so that the work
     * runs again later, Cloud Tasks trying again with its own delays, or locally at the next email or start.
     */
    override fun run() {
        val left = queue.waiting().count { !settle(it) }
        if (left > 0) throw EmailsLeftException(left)
    }

    /** Sends the email, and takes it off the queue once sent or given up; returns false when it still waits. */
    private fun settle(email: QueuedEmail): Boolean {
        val failure = failureOf(email)
        if (failure != null) {
            val attempts = queue.failed(email.id)
            if (attempts < MAX_ATTEMPTS) {
                log.warn("Email {} ({}) not sent, attempt {}: {}", email.id, email.kind, attempts, failure)
                return false
            }
            log.error("Email {} ({}) given up after {} attempts: {}", email.id, email.kind, attempts, failure)
        }
        queue.remove(email.id)
        return true
    }

    /** Sends the email, and returns why it could not, in a form that can be logged; null once done. */
    private fun failureOf(email: QueuedEmail): String? =
        try {
            writers.first { it.kind == email.kind }.write(email.customerId)?.let(sender::send)
            null
        } catch (failure: SyncFailure) {
            failure.reason.value
        } catch (
            // Anything else, such as a kind that nobody writes any more. Its message may hold the address.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            error.javaClass.simpleName
        }

    private companion object {
        // About 40 minutes with the delays of Cloud Tasks, between 10 s and 10 minutes.
        const val MAX_ATTEMPTS = 10
        val log = LoggerFactory.getLogger(EmailQueue::class.java)
    }
}

/** Some emails could not be sent for now: they wait for the next run. */
class EmailsLeftException(
    count: Int,
) : RuntimeException("$count emails could not be sent: they wait")
