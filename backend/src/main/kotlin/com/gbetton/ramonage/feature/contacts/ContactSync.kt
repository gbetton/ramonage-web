package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.common.FrenchPhone
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.fullName
import com.gbetton.ramonage.feature.sample.SampleCustomers
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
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
     * Deletes the contact of a customer deleted while Google could not be reached, in the name of whoever deleted it,
     * as the history last tells, and returns why it failed, or null.
     */
    fun deleteContactOf(customerId: UUID): SyncFailureReason? = deletedAgain(customerId)

    private fun sent(change: CustomerChanged): SyncFailureReason? {
        val customer = change.customer
        val failure =
            attempt(customer.id) { token ->
                when (change.change) {
                    CustomerChanged.Change.DELETED -> delete(token, customer.id)
                    else -> save(token, customer)
                }
            }
        history.add(
            SentChange(customer.id, customer.fields.fullName(), change.change.action(), change.by, change.changeId),
            failure,
        )
        return failure
    }

    private fun deletedAgain(customerId: UUID): SyncFailureReason? {
        val failure = attempt(customerId) { token -> delete(token, customerId) }
        // Without a trace in the history, gone after its retention, only the log tells the deletion.
        history
            .last(customerId)
            ?.let {
                history.add(
                    SentChange(customerId, it.customerName, SyncAction.DELETE, it.doneBy, it.changeId),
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
            log.warn("Customer {} not sent to Google Contacts: {}", customerId, error.reason.value)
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

    private fun CustomerChanged.Change.action() =
        when (this) {
            CustomerChanged.Change.CREATED -> SyncAction.CREATE
            CustomerChanged.Change.UPDATED -> SyncAction.UPDATE
            CustomerChanged.Change.DELETED -> SyncAction.DELETE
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
    fun catchUp(by: String) {
        val all = customers.list()
        val linked = links.all()
        val sampleIds = samples.ids()
        val unlinked = all.filter { it.id !in linked && it.id !in sampleIds }
        log.info("Sending {} customers to Google Contacts", unlinked.size)
        oneAtATime(
            deletions(all) + unlinked.map { { sync.send(CustomerChanged(it, CustomerChanged.Change.CREATED, by)) } },
        )
    }

    /** Deletes again the contacts of the customers deleted while Google could not be reached. */
    fun deleteOrphans() {
        oneAtATime(deletions(customers.list()))
    }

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
    private fun oneAtATime(tasks: List<() -> SyncFailureReason?>) {
        for (task in tasks) {
            if (task() in UNREACHABLE) break
            pause(PAUSE)
        }
    }

    private companion object {
        // About 80 requests a minute at most: a customer takes up to four, searches included.
        val PAUSE: Duration = Duration.ofSeconds(3)

        // Failures that every next customer would meet too.
        val UNREACHABLE = setOf(SyncFailureReason.NOT_CONNECTED, SyncFailureReason.ACCESS_REVOKED)
        val log = LoggerFactory.getLogger(ContactCatchUp::class.java)
    }
}

/**
 * Sends each customer change to Google Contacts in the background, once it is stored: saving a customer never waits
 * for Google. The changes wait in the database, in the same transaction as the customer, and go one at a time, in
 * order, so that a contact is created before it is changed or deleted. The changes of the sample customers of a local
 * test instance are not sent.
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

    // In the transaction of the change, so that a change rolled back never reaches Google.
    @EventListener
    fun queue(change: CustomerChanged) {
        if (!samples.isSample(change.customer.id)) queue.addChange(change)
    }

    /** Catches up on what did not reach the contacts once the account is connected, after the changes queued. */
    @EventListener
    fun queue(connected: GoogleContactsConnected) {
        queue.addCatchUp(connected.by)
    }

    // Once the change is committed, so that the work finds it.
    @TransactionalEventListener(fallbackExecution = true)
    fun send(change: CustomerChanged) {
        if (!samples.isSample(change.customer.id)) dispatcher.dispatch(work)
    }

    @TransactionalEventListener(GoogleContactsConnected::class, fallbackExecution = true)
    fun sendOnceConnected() {
        dispatcher.dispatch(work)
    }

    /**
     * Deletes again the contacts of the customers deleted while Google could not be reached, at each start, and sends
     * what was left waiting.
     */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        queue.addDeleteOrphans()
        dispatcher.dispatch(work)
    }

    /** Sends all that waits, in order. */
    override fun run() {
        while (true) {
            val next = queue.next() ?: return
            try {
                when (next) {
                    is QueuedSync.Change -> {
                        sync.send(next.change)
                    }

                    is QueuedSync.CatchUp -> {
                        catchUp.catchUp(next.by)
                    }

                    is QueuedSync.DeleteOrphans -> {
                        catchUp.deleteOrphans()
                    }

                    // Dropped, so that the others still go.
                    is QueuedSync.Unreadable -> {
                        log.error(
                            "Unreadable entry {} of the contact sync queue dropped",
                            next.id,
                        )
                    }
                }
            } catch (
                // Anything else, such as a customer Google cannot take: logged, and the next ones still go. When the
                // database is down, removing it fails too: the work stops, and runs again later.
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                log.error("{} not sent to Google Contacts", next.describe(), error)
            }
            queue.remove(next.id)
        }
    }

    private fun QueuedSync.describe() =
        when (this) {
            is QueuedSync.Change -> "Customer ${change.customer.id}"
            is QueuedSync.CatchUp -> "Customers without a contact"
            is QueuedSync.DeleteOrphans -> "Contacts of deleted customers"
            is QueuedSync.Unreadable -> "Entry $id"
        }

    private companion object {
        val log = LoggerFactory.getLogger(ContactSyncQueue::class.java)
    }
}
