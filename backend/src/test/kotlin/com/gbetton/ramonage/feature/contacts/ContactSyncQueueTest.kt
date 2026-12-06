package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.HeatingSystem
import com.gbetton.ramonage.feature.customer.Insert
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.sample.InMemorySampleCustomers
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ContactSyncQueueTest {
    private val sync = mockk<ContactSync>()
    private val executor = Executors.newSingleThreadExecutor()
    private val catchUp = mockk<ContactCatchUp>()
    private val samples = InMemorySampleCustomers()
    private val queue = ContactSyncQueue(sync, catchUp, samples, executor)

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

    @Test
    fun `sends the changes in order, even after one that failed`() {
        val (first, second, third) = listOf("Durand", "Lefèvre", "Martin").map(::change)
        every { sync.send(first) } returns null
        every { sync.send(second) } throws IllegalStateException("database down")
        every { sync.send(third) } returns null

        listOf(first, second, third).forEach(queue::on)
        queue.stop()

        assertTrue(executor.awaitTermination(1, TimeUnit.SECONDS))
        verifyOrder {
            sync.send(first)
            sync.send(second)
            sync.send(third)
        }
    }

    @Test
    fun `never sends the changes of a sample customer`() {
        val (sample, real) = listOf("Exemple", "Durand").map(::change)
        val deleted = change("Exemple", CustomerChanged.Change.DELETED)
        samples.ids += listOf(sample.customer.id, deleted.customer.id)
        every { sync.send(real) } returns null

        listOf(sample, deleted, real).forEach(queue::on)
        queue.stop()

        assertTrue(executor.awaitTermination(1, TimeUnit.SECONDS))
        verify(exactly = 0) { sync.send(sample) }
        verify(exactly = 0) { sync.send(deleted) }
        verify { sync.send(real) }
    }

    @Test
    fun `sends the customers without a contact once the account is connected, after the changes queued`() {
        val change = change("Durand")
        every { sync.send(change) } returns null
        justRun { catchUp.catchUp("admin@example.com") }

        queue.on(change)
        queue.on(GoogleContactsConnected("admin@example.com"))
        queue.stop()

        assertTrue(executor.awaitTermination(1, TimeUnit.SECONDS))
        verifyOrder {
            sync.send(change)
            catchUp.catchUp("admin@example.com")
        }
    }

    @Test
    fun `deletes again the contacts of deleted customers at start`() {
        justRun { catchUp.deleteOrphans() }

        queue.onStart()
        queue.stop()

        assertTrue(executor.awaitTermination(1, TimeUnit.SECONDS))
        verify { catchUp.deleteOrphans() }
    }
}
