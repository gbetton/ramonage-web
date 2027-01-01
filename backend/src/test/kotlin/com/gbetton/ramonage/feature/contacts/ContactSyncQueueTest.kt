package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.sample.InMemorySampleCustomers
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.util.UUID

class ContactSyncQueueTest {
    private val sync = mockk<ContactSync>()
    private val catchUp = mockk<ContactCatchUp>()
    private val samples = InMemorySampleCustomers()
    private val store = InMemoryContactSyncQueueStore()
    private val dispatched = mutableListOf<BackgroundWork>()
    private val pauses = mutableListOf<Duration>()
    private val queue =
        ContactSyncQueue(sync, catchUp, samples, store) { dispatched += it }.also {
            it.pause = { pause -> pauses += pause }
        }

    private fun change(
        lastName: String,
        kind: CustomerChanged.Change = CustomerChanged.Change.CREATED,
    ) = CustomerChanged(
        StoredCustomer(
            UUID.randomUUID(),
            camilleFields.copy(lastName = lastName),
            Instant.now(),
            Instant.now(),
        ),
        kind,
        "admin@example.com",
    )

    /** As the events reach the queue: in the transaction, then once it is committed. */
    private fun publish(change: CustomerChanged) {
        queue.queue(change)
        queue.send(change)
    }

    @Test
    fun `sends the changes in order, even after one that failed, and keeps none`() {
        val (first, second, third) = listOf("Durand", "Lefèvre", "Martin").map(::change)
        every { sync.send(first) } returns null
        every { sync.send(second) } throws IllegalStateException("Google refused it")
        every { sync.send(third) } returns null

        listOf(first, second, third).forEach(::publish)
        queue.run()

        verifyOrder {
            sync.send(first)
            sync.send(second)
            sync.send(third)
        }
        assertNull(store.next())
        assertEquals(List(3) { BackgroundWork.CONTACT_SYNC }, dispatched)
    }

    @Test
    fun `waits a few seconds between two changes sent, but not before the first`() {
        val changes = listOf("Durand", "Lefèvre", "Martin").map(::change)
        changes.forEach { every { sync.send(it) } returns null }

        changes.forEach(::publish)
        queue.run()

        assertEquals(List(2) { Duration.ofSeconds(3) }, pauses)
    }

    @Test
    fun `keeps a change Google cannot take for now, and the next ones, for the next run`() {
        val (first, second) = listOf("Durand", "Lefèvre").map(::change)
        every { sync.send(first) } returns SyncFailureReason.GOOGLE_UNAVAILABLE andThen null
        every { sync.send(second) } returns null
        listOf(first, second).forEach(::publish)

        assertThrows<GoogleUnavailableException> { queue.run() }
        verify(exactly = 0) { sync.send(second) }
        queue.run()

        verifyOrder {
            sync.send(first)
            sync.send(first)
            sync.send(second)
        }
        assertNull(store.next())
    }

    @Test
    fun `drops a change Google refused, and sends the next ones`() {
        val (first, second) = listOf("Durand", "Lefèvre").map(::change)
        every { sync.send(first) } returns SyncFailureReason.GOOGLE_REFUSED
        every { sync.send(second) } returns null
        listOf(first, second).forEach(::publish)

        queue.run()

        verify(exactly = 1) { sync.send(first) }
        verify { sync.send(second) }
        assertNull(store.next())
    }

    @Test
    fun `sends the deletion of a customer in place of their changes that wait`() {
        val (created, other) = listOf("Durand", "Lefèvre").map(::change)
        val id = created.customer.id
        every { sync.send(other) } returns null
        every { sync.sendDeletion(id, "admin@example.com", 7) } returns SyncFailureReason.GOOGLE_UNAVAILABLE andThen
            null

        listOf(created, other).forEach(::publish)
        publish(created.copy(change = CustomerChanged.Change.DELETED, changeId = 7))
        assertThrows<GoogleUnavailableException> { queue.run() }
        queue.run()

        verify(exactly = 0) { sync.send(created) }
        verify(exactly = 2) { sync.sendDeletion(id, "admin@example.com", 7) }
        assertNull(store.next())
    }

    @Test
    fun `never sends the changes of a sample customer`() {
        val (sample, real) = listOf("Exemple", "Durand").map(::change)
        val deleted = change("Exemple", CustomerChanged.Change.DELETED)
        samples.ids += listOf(sample.customer.id, deleted.customer.id)
        every { sync.send(real) } returns null

        listOf(sample, deleted, real).forEach(::publish)
        queue.run()

        verify(exactly = 0) { sync.send(sample) }
        verify(exactly = 0) { sync.sendDeletion(any(), any(), any()) }
        verify { sync.send(real) }
        assertEquals(listOf(BackgroundWork.CONTACT_SYNC), dispatched)
    }

    @Test
    fun `sends the customers without a contact once the account is connected, after the changes queued`() {
        val change = change("Durand")
        every { sync.send(change) } returns null
        every { catchUp.catchUp("admin@example.com") } returns SendingPass(0, null)

        publish(change)
        queue.onConnected(GoogleContactsConnected("admin@example.com"))
        queue.run()

        verifyOrder {
            sync.send(change)
            catchUp.catchUp("admin@example.com")
        }
    }

    @Test
    fun `gives up a change Google is never able to take after ten attempts, and sends the next ones`() {
        val (first, second) = listOf("Durand", "Lefèvre").map(::change)
        every { sync.send(first) } returns SyncFailureReason.GOOGLE_UNAVAILABLE
        every { sync.send(second) } returns null
        listOf(first, second).forEach(::publish)

        repeat(9) { assertThrows<GoogleUnavailableException> { queue.run() } }
        verify(exactly = 0) { sync.send(second) }
        queue.run()

        verify(exactly = 10) { sync.send(first) }
        verify { sync.send(second) }
        assertNull(store.next())
    }

    @Test
    fun `keeps the sending of the customers without a contact while Google cannot be reached, for the next run`() {
        every { catchUp.catchUp("admin@example.com") } returns
            SendingPass(0, SyncFailureReason.GOOGLE_UNAVAILABLE) andThen SendingPass(0, null)

        queue.onConnected(GoogleContactsConnected("admin@example.com"))
        assertThrows<GoogleUnavailableException> { queue.run() }
        queue.run()

        verify(exactly = 2) { catchUp.catchUp("admin@example.com") }
        assertNull(store.next())
    }

    @Test
    fun `never gives up the sending of the customers without a contact while it goes on`() {
        // Stopped by Google twelve times, each time after sending some.
        every { catchUp.catchUp("admin@example.com") } returnsMany
            List(12) { SendingPass(5, SyncFailureReason.GOOGLE_UNAVAILABLE) } + SendingPass(5, null)

        queue.onConnected(GoogleContactsConnected("admin@example.com"))
        repeat(12) { assertThrows<GoogleUnavailableException> { queue.run() } }
        queue.run()

        verify(exactly = 13) { catchUp.catchUp("admin@example.com") }
        assertNull(store.next())
    }

    @Test
    fun `deletes again the contacts of deleted customers at start, once however many starts`() {
        every { catchUp.deleteOrphans() } returns SendingPass(0, null)

        queue.beforeCatchUp()
        queue.beforeCatchUp()
        queue.run()

        verify(exactly = 1) { catchUp.deleteOrphans() }
    }

    @Test
    fun `drops what it cannot read any more, and sends the rest`() {
        val change = change("Durand")
        every { sync.send(change) } returns null
        store.addUnreadable()
        publish(change)

        queue.run()

        verify { sync.send(change) }
        assertNull(store.next())
    }

    @Test
    fun `keeps what waits when the database fails, for the next run`() {
        val change = change("Durand")
        every { sync.send(change) } returns null
        publish(change)
        store.failRemoval = true

        assertThrows<IllegalStateException> { queue.run() }
        store.failRemoval = false
        queue.run()

        verify(exactly = 2) { sync.send(change) }
        assertNull(store.next())
    }
}

/** What waits to reach Google Contacts, in memory. */
class InMemoryContactSyncQueueStore : ContactSyncQueueStore {
    private val waiting = mutableListOf<QueuedSync>()
    private var nextId = 1L

    /** Makes the removal fail, as when the database is down. */
    var failRemoval = false

    override fun addChange(change: CustomerChanged) {
        waiting += QueuedSync.Change(nextId++, change)
    }

    override fun addDeletion(
        customerId: UUID,
        by: String,
        changeId: Long?,
    ) {
        waiting.removeIf { it is QueuedSync.Change && it.change.customer.id == customerId }
        waiting += QueuedSync.Deletion(nextId++, customerId, by, changeId)
    }

    override fun addCatchUp(by: String) {
        if (waiting.none { it is QueuedSync.CatchUp }) waiting += QueuedSync.CatchUp(nextId++, by)
    }

    override fun addDeleteOrphans() {
        if (waiting.none { it is QueuedSync.DeleteOrphans }) waiting += QueuedSync.DeleteOrphans(nextId++)
    }

    /** Adds what the database cannot read back. */
    fun addUnreadable() {
        waiting += QueuedSync.Unreadable(nextId++)
    }

    override fun next(): QueuedSync? = waiting.firstOrNull()

    private val attempts = mutableMapOf<Long, Int>()

    override fun failed(id: Long): Int = attempts.merge(id, 1, Int::plus)!!

    override fun remove(id: Long) {
        check(!failRemoval) { "database down" }
        waiting.removeIf { it.id == id }
    }
}
