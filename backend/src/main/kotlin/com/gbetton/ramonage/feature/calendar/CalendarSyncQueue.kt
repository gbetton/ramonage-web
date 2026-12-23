package com.gbetton.ramonage.feature.calendar

import com.gbetton.ramonage.feature.appointment.AppointmentChanged
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.contacts.GoogleAccountStore
import com.gbetton.ramonage.feature.contacts.GoogleContactsConnected
import com.gbetton.ramonage.feature.contacts.SyncFailureReason
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.sample.SampleDataAdded
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import java.time.Clock
import java.time.Duration
import java.util.UUID

/**
 * Sends each appointment change to Google Calendar in the background, once it is stored, like the customers to Google
 * Contacts: saving an appointment never waits for Google. A change of a customer sends its upcoming appointments again,
 * which show its name, phone and address. An appointment Google cannot take for now waits for the next run,
 * [MAX_ATTEMPTS] times at most; what is still missing goes at the next connection of the account or start.
 */
@Component
class CalendarSyncQueue(
    private val sync: CalendarSync,
    private val queue: CalendarSyncQueueStore,
    private val accounts: GoogleAccountStore,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.CALENDAR_SYNC

    /** Waits between two appointments sent. */
    internal var pause: (Duration) -> Unit = Thread::sleep

    // Replaced by the tests, to fix the time.
    internal var clock: Clock = Clock.systemUTC()

    // In the transaction of the change, so that a change rolled back never reaches Google.
    @EventListener
    fun queue(change: AppointmentChanged) {
        queue.add(change.appointmentId, change.changeId, change.by)
    }

    @EventListener
    fun queue(change: CustomerChanged) {
        if (change.change != CustomerChanged.Change.UPDATED) return
        queue.addUpcomingOf(change.customer.id, clock.instant(), change.by)
    }

    /**
     * Queues the upcoming sample appointments of a local test instance, stored without a change for each, and those
     * they replace, to delete their events. Unlike the sample customers, never sent to the contacts, they go to the
     * calendar, which then shows the same appointments as the app.
     */
    @EventListener
    fun queue(added: SampleDataAdded) {
        val now = clock.instant()
        // Also those that have an event already: the same id may come back at another time.
        added.appointments
            .filter { !it.startsAt.isBefore(now) }
            .forEach { queue.add(it.id, changeId = null, added.by) }
        queue.addMissing(now, added.by)
    }

    /** Sends again an appointment that failed, on behalf of the administrator [by]. */
    fun retry(
        appointmentId: UUID,
        by: String,
    ) {
        queue.add(appointmentId, changeId = null, by)
        dispatcher.dispatch(work)
    }

    /** Sends the upcoming appointments once the account is connected, and what could not be sent before. */
    @EventListener
    fun onConnected(connected: GoogleContactsConnected) {
        queue.addMissing(clock.instant(), connected.by)
        dispatcher.dispatch(work)
    }

    /** Sends at each start what was left waiting, and what Google could not take before. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        accounts.find()?.takeIf { it.calendarGranted }?.let { queue.addMissing(clock.instant(), it.connectedBy) }
        dispatcher.dispatch(work)
    }

    // Once the change is committed, so that the work finds it.
    @TransactionalEventListener(
        AppointmentChanged::class,
        CustomerChanged::class,
        SampleDataAdded::class,
        fallbackExecution = true,
    )
    fun send() {
        dispatcher.dispatch(work)
    }

    /**
     * Sends all that waits, in order, with a pause between two. Throws when Google cannot take one for now: it waits,
     * and the work runs again later, Cloud Tasks trying again with its own delays, or locally at the next change or
     * start.
     */
    override fun run() {
        var first = true
        while (true) {
            val next = queue.next() ?: return
            if (!first) pause(SEND_PAUSE)
            first = false
            val failure = sync.send(next)
            if (failure == SyncFailureReason.GOOGLE_UNAVAILABLE) {
                if (queue.failed(next.id) < MAX_ATTEMPTS) throw CalendarUnavailableException()
                log.error("Appointment {} given up after {} attempts", next.appointmentId, MAX_ATTEMPTS)
            }
            queue.remove(next.id)
        }
    }

    private companion object {
        // About 40 minutes with the delays of Cloud Tasks, between 10 s and 10 minutes.
        const val MAX_ATTEMPTS = 10

        // An appointment takes up to three requests: well within the 600 a minute that Google accepts for an account.
        val SEND_PAUSE: Duration = Duration.ofSeconds(1)
        val log = LoggerFactory.getLogger(CalendarSyncQueue::class.java)
    }
}

/** Google could not take an appointment for now: it waits for the next run. */
class CalendarUnavailableException : RuntimeException("Google Calendar unavailable: the appointment waits")
