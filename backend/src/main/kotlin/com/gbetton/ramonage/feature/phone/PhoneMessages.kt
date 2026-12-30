package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.admin.AdminDirectory
import com.gbetton.ramonage.feature.appointmentrequest.AppointmentRequested
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.callback.CallbackRequested
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Tells the phones of the administrators about each new request, in the background: who sends the request never waits
 * for Firebase. A message that could not be sent is tried again, for its phone only, up to [MAX_ATTEMPTS] times in all,
 * then given up. One whose answer from Firebase was lost may be sent twice, rather than never. The log never tells the
 * identifier of a phone.
 */
@Component
class PhoneMessages(
    private val queue: PhoneMessageStore,
    private val phones: PhoneStore,
    private val admins: AdminDirectory,
    private val sender: PhoneMessageSender,
    private val dispatcher: BackgroundDispatcher,
    private val events: ApplicationEventPublisher,
) : BackgroundWorker {
    override val work = BackgroundWork.PHONE_MESSAGES

    /** Messages were added to the queue. */
    private data object PhoneMessagesQueued

    // In the transaction of the request, so that a request that is not kept is not told of.
    @EventListener(CallbackRequested::class)
    fun onCallbackRequested() = add(RequestKind.CALLBACK)

    @EventListener(AppointmentRequested::class)
    fun onAppointmentRequested() = add(RequestKind.APPOINTMENT)

    private fun add(kind: RequestKind) {
        if (queue.addForEachPhone(kind) > 0) events.publishEvent(PhoneMessagesQueued)
    }

    // Once the request is committed, so that the work finds the messages.
    @TransactionalEventListener(PhoneMessagesQueued::class, fallbackExecution = true)
    fun send() {
        dispatcher.dispatch(work)
    }

    /** Sends at each start what was left waiting. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        dispatcher.dispatch(work)
    }

    /**
     * Sends all that waits: a phone that fails does not hold back the others. Throws when some are left, so that the
     * work runs again later, Cloud Tasks trying again with its own delays, or locally at the next request or start.
     */
    override fun run() {
        // Also checked here: the primary administrator changes with the configuration, without a removal.
        val (allowed, refused) = queue.waiting().partition { admins.isAdmin(it.adminEmail) }
        refused.forEach { phones.removeAllOf(it.adminEmail) }
        val left = allowed.count { !settle(it) }
        if (left > 0) throw PhoneMessagesLeftException(left)
    }

    /** Sends the message, and takes it off the queue once sent or given up; returns false when it still waits. */
    private fun settle(message: QueuedPhoneMessage): Boolean {
        val failure = failureOf(message)
        if (failure != null) {
            val attempts = queue.failed(message.id)
            if (attempts < MAX_ATTEMPTS) {
                log.warn("Phone message {} not sent, attempt {}: {}", message.id, attempts, failure)
                return false
            }
            log.error("Phone message {} given up after {} attempts: {}", message.id, attempts, failure)
        }
        queue.remove(message.id)
        return true
    }

    /** Sends the message, and returns why it could not, in a form that can be logged; null once done. */
    private fun failureOf(message: QueuedPhoneMessage): String? =
        try {
            sender.send(message.installationId, message.kind)
            null
        } catch (
            // Only says that the phone is gone: its other messages go with it.
            @Suppress("SwallowedException") gone: UnknownPhoneException,
        ) {
            phones.forget(message.installationId)
            log.info("Phone removed: Firebase no longer knows it")
            null
        } catch (failure: PhoneMessageException) {
            failure.reason
        } catch (
            // Anything else, such as no token for the service account. Its message is not logged, to be safe.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            error.javaClass.simpleName
        }

    private companion object {
        // About 40 minutes with the delays of Cloud Tasks, between 10 s and 10 minutes.
        const val MAX_ATTEMPTS = 10
        val log = LoggerFactory.getLogger(PhoneMessages::class.java)
    }
}

/** Some messages could not be sent for now: they wait for the next run. */
class PhoneMessagesLeftException(
    count: Int,
) : RuntimeException("$count phone messages could not be sent: they wait")
