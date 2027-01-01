package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.fullName
import com.gbetton.ramonage.feature.history.FORGOTTEN_NAME
import com.gbetton.ramonage.feature.sample.SampleCustomers
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import java.time.Duration
import java.util.UUID

/** Sends a customer change to the Google Contacts of the connected account, and keeps what became of it. */
@Component
class ContactSync(
    private val tokens: GoogleAccessTokens,
    private val people: PeopleApi,
    private val links: GoogleContactLinks,
    private val history: ContactSyncHistory,
) {
    /** Sends the change, keeps it in the history, and returns why it failed, or null. */
    fun send(change: CustomerChanged): SyncFailureReason? = sent(change)

    /**
     * Deletes the contact of a customer deleted by [by], keeps it in the history with the change [changeId], and
     * returns why it failed, or null.
     */
    fun sendDeletion(
        customerId: UUID,
        by: String,
        changeId: Long?,
    ): SyncFailureReason? {
        val failure = attempt(customerId) { token -> delete(token, customerId) }
        history.add(SentChange(customerId, FORGOTTEN_NAME, SyncAction.DELETE, by, changeId), failure)
        return failure
    }

    /**
     * Deletes the contact of a customer deleted while Google could not be reached, in the name of whoever deleted it,
     * as the history last tells, and returns why it failed, or null.
     */
    fun deleteContactOf(customerId: UUID): SyncFailureReason? = deletedAgain(customerId)

    private fun sent(change: CustomerChanged): SyncFailureReason? {
        val customer = change.customer
        val action =
            when (change.change) {
                CustomerChanged.Change.CREATED -> SyncAction.CREATE

                CustomerChanged.Change.UPDATED -> SyncAction.UPDATE

                // Queued whole by the version of the back end before this one, while it was being replaced.
                CustomerChanged.Change.DELETED -> return sendDeletion(customer.id, change.by, change.changeId)
            }
        val failure = attempt(customer.id) { token -> save(token, customer) }
        history.add(SentChange(customer.id, customer.fields.fullName(), action, change.by, change.changeId), failure)
        return failure
    }

    private fun deletedAgain(customerId: UUID): SyncFailureReason? {
        val failure = attempt(customerId) { token -> delete(token, customerId) }
        // Without a trace in the history, gone after its retention, only the log tells the deletion.
        history
            .last(customerId)
            ?.let {
                history.add(
                    SentChange(customerId, FORGOTTEN_NAME, SyncAction.DELETE, it.doneBy, it.changeId),
                    failure,
                )
            }
        return failure
    }

    private fun attempt(
        customerId: UUID,
        work: (token: String) -> Unit,
    ): SyncFailureReason? =
        try {
            work(tokens.current())
            null
        } catch (error: SyncFailure) {
            // A refused token may be one the account withdrew: the next change asks for a new one.
            if (error.reason == SyncFailureReason.ACCESS_REVOKED) tokens.forget()
            // Only the kind of the cause: its message may hold the request, and so the customer's details.
            log.warn(
                "Customer {} not sent to Google Contacts: {} ({})",
                customerId,
                error.reason.value,
                error.cause?.javaClass?.simpleName,
            )
            error.reason
        }

    private fun save(
        token: String,
        customer: StoredCustomer,
    ) {
        val fields = customer.fields
        // Its contact, if it was sent before and still exists; else a contact with the same e-mail or phone, which
        // is updated rather than duplicated, unless it is the contact of another customer, such as someone of the
        // same household; else a new one.
        val resourceName =
            links.find(customer.id)?.let { people.update(token, it, fields) }
                ?: existing(token, customer)?.let { people.update(token, it, fields) }
                ?: people.create(token, fields)
        links.save(customer.id, resourceName)
    }

    private fun existing(
        token: String,
        customer: StoredCustomer,
    ): String? {
        val fields = customer.fields
        // Google asks for an empty search first, which brings its search up to date.
        people.search(token, "")
        val email = fields.email
        val phone = FrenchPhone.digits(fields.phone)
        return listOfNotNull(email, phone).firstNotNullOfOrNull { query ->
            people
                .search(token, query)
                .firstOrNull { contact ->
                    val same =
                        contact.emails.any { it.equals(email, ignoreCase = true) } ||
                            contact.phones.any { phone != null && FrenchPhone.digits(it) == phone }
                    same && links.customerOf(contact.resourceName).let { it == null || it == customer.id }
                }?.resourceName
        }
    }

    private fun delete(
        token: String,
        customerId: UUID,
    ) {
        // A customer never sent has no contact to delete.
        links.find(customerId)?.let { people.delete(token, it) }
        links.delete(customerId)
    }

    private companion object {
        val log = LoggerFactory.getLogger(ContactSync::class.java)
    }
}

/**
 * Catches up on what did not reach the contacts: the contacts of the customers deleted while Google could not be
 * reached, and the customers that have no contact yet, such as those added before the account was connected. The
 * sample customers of a local test instance are never sent.
 */
@Component
class ContactCatchUp(
    private val sync: ContactSync,
    private val links: GoogleContactLinks,
    private val customers: CustomerBook,
    private val samples: SampleCustomers,
) {
    /** Waits between two customers sent at once. */
    internal var pause: (Duration) -> Unit = Thread::sleep

    /** Deletes the contacts of deleted customers, then sends those without a contact, on behalf of [by]. */
    fun catchUp(by: String): SendingPass {
        val all = customers.list()
        val linked = links.all()
        val sampleIds = samples.ids()
        val unlinked = all.filter { it.id !in linked && it.id !in sampleIds }
        log.info("Sending {} customers to Google Contacts", unlinked.size)
        return oneAtATime(
            deletions(all) + unlinked.map { { sync.send(CustomerChanged(it, CustomerChanged.Change.CREATED, by)) } },
        )
    }

    /** Deletes again the contacts of the customers deleted while Google could not be reached. */
    fun deleteOrphans(): SendingPass = oneAtATime(deletions(customers.list()))

    private fun deletions(all: List<StoredCustomer>): List<() -> SyncFailureReason?> {
        val known = all.mapTo(mutableSetOf()) { it.id }
        return links
            .all()
            .keys
            .filter { it !in known }
            .map { id -> { sync.deleteContactOf(id) } }
    }

    /**
     * Runs one task after the other, with a pause between them to stay within the requests Google accepts per
     * minute. Stops when the account cannot be reached any more: the others go at the next connection or start.
     */
    private fun oneAtATime(tasks: List<() -> SyncFailureReason?>): SendingPass {
        var sent = 0
        tasks.forEachIndexed { index, task ->
            if (index > 0) pause(SEND_PAUSE)
            val failure = task()
            if (failure in UNREACHABLE) return SendingPass(sent, failure)
            if (failure == null) sent++
        }
        return SendingPass(sent, null)
    }

    private companion object {
        // Failures that every next customer would meet too, such as Google refusing for too many requests.
        val UNREACHABLE =
            setOf(
                SyncFailureReason.NOT_CONNECTED,
                SyncFailureReason.ACCESS_REVOKED,
                SyncFailureReason.GOOGLE_UNAVAILABLE,
            )
        val log = LoggerFactory.getLogger(ContactCatchUp::class.java)
    }
}

/**
 * Sends each customer change to Google Contacts in the background, once it is stored: saving a customer never waits
 * for Google. The changes wait in the database, in the same transaction as the customer, and go one at a time, in
 * order, so that a contact is created before it is changed or deleted, with a pause between two: many changes at once,
 * such as sample customers generated, stay within the requests Google accepts. A change Google refuses for too many
 * requests, or cannot take for now, waits for the next run, [MAX_ATTEMPTS] times at most. A deletion waits as the
 * identifier of the customer alone, and their changes before it are dropped. The changes of the sample customers of a
 * local test instance are not sent.
 */
@Component
class ContactSyncQueue(
    private val sync: ContactSync,
    private val catchUp: ContactCatchUp,
    private val samples: SampleCustomers,
    private val queue: ContactSyncQueueStore,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.CONTACT_SYNC

    /** Waits between two things sent. */
    internal var pause: (Duration) -> Unit = Thread::sleep

    // In the transaction of the change, so that a change rolled back never reaches Google.
    @EventListener
    fun queue(change: CustomerChanged) {
        val customerId = change.customer.id
        when {
            samples.isSample(customerId) -> Unit
            change.change == CustomerChanged.Change.DELETED -> queue.addDeletion(customerId, change.by, change.changeId)
            else -> queue.addChange(change)
        }
    }

    /**
     * Catches up on what did not reach the contacts once the account is connected, after the changes queued. In one
     * listener: the connection has no transaction, and two listeners would run in no set order, so that the work could
     * run before the catch-up waits, and miss it.
     */
    @EventListener
    fun onConnected(connected: GoogleContactsConnected) {
        queue.addCatchUp(connected.by)
        dispatcher.dispatch(work)
    }

    // Once the change is committed, so that the work finds it.
    @TransactionalEventListener(fallbackExecution = true)
    fun send(change: CustomerChanged) {
        if (!samples.isSample(change.customer.id)) dispatcher.dispatch(work)
    }

    /** Also deletes again the contacts of the customers deleted while Google could not be reached. */
    override fun beforeCatchUp() = queue.addDeleteOrphans()

    /**
     * Sends all that waits, in order, with a pause between two. Throws when Google refuses a change for too many
     * requests or cannot take it for now: the change waits, and the work runs again later, Cloud Tasks trying again
     * with its own delays, or locally at the next change or start.
     */
    override fun run() {
        var first = true
        while (true) {
            val next = queue.next() ?: return
            if (!first) pause(SEND_PAUSE)
            first = false
            val pass = sent(next)
            if (pass.failure == SyncFailureReason.GOOGLE_UNAVAILABLE && !givenUp(next, pass)) {
                throw GoogleUnavailableException()
            }
            // When the database is down, this fails too: the work stops, and runs again later.
            queue.remove(next.id)
        }
    }

    /**
     * Counts one more failed attempt of [next], unless its [pass] sent some, such as a catch-up that goes on where it
     * stopped; and tells whether it was the last: then it is dropped, so that one Google never takes does not hold
     * back the others.
     */
    private fun givenUp(
        next: QueuedSync,
        pass: SendingPass,
    ): Boolean =
        (pass.sent == 0 && queue.failed(next.id) >= MAX_ATTEMPTS).also { last ->
            if (last) {
                log.error(
                    "{} not sent to Google Contacts after {} attempts: dropped",
                    next.describe(),
                    MAX_ATTEMPTS,
                )
            }
        }

    /** Sends one thing that waits, and returns what reached Google, and why it stopped. */
    private fun sent(next: QueuedSync): SendingPass =
        try {
            when (next) {
                is QueuedSync.Change -> {
                    sync.send(next.change).let { SendingPass(if (it == null) 1 else 0, it) }
                }

                is QueuedSync.Deletion -> {
                    sync
                        .sendDeletion(next.customerId, next.by, next.changeId)
                        .let { SendingPass(if (it == null) 1 else 0, it) }
                }

                is QueuedSync.CatchUp -> {
                    catchUp.catchUp(next.by)
                }

                is QueuedSync.DeleteOrphans -> {
                    catchUp.deleteOrphans()
                }

                // Dropped, so that the others still go.
                is QueuedSync.Unreadable -> {
                    log.error("Unreadable entry {} of the contact sync queue dropped", next.id)
                    SendingPass(0, null)
                }
            }
        } catch (
            // Anything else, such as a customer Google cannot take: logged, and the next ones still go.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            log.error("{} not sent to Google Contacts", next.describe(), error)
            SendingPass(0, null)
        }

    private fun QueuedSync.describe() =
        when (this) {
            is QueuedSync.Change -> "Customer ${change.customer.id}"
            is QueuedSync.Deletion -> "Deleted customer $customerId"
            is QueuedSync.CatchUp -> "Customers without a contact"
            is QueuedSync.DeleteOrphans -> "Contacts of deleted customers"
            is QueuedSync.Unreadable -> "Entry $id"
        }

    private companion object {
        // About 40 minutes with the delays of Cloud Tasks, between 10 s and 10 minutes.
        const val MAX_ATTEMPTS = 10
        val log = LoggerFactory.getLogger(ContactSyncQueue::class.java)
    }
}

// About 80 requests a minute at most, within what Google accepts: a customer takes up to four, searches included.
private const val SEND_PAUSE_SECONDS = 3L
internal val SEND_PAUSE: Duration = Duration.ofSeconds(SEND_PAUSE_SECONDS)

/** What a sending did: how many reached Google Contacts, and why it stopped before the end, or null. */
data class SendingPass(
    val sent: Int,
    val failure: SyncFailureReason?,
)

/** Google refused a change for too many requests, or could not take it for now: it waits for the next run. */
class GoogleUnavailableException : RuntimeException("Google Contacts unavailable: the change waits for the next run")
