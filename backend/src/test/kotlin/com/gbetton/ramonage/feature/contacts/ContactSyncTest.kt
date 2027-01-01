package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerChanged
import com.gbetton.ramonage.feature.customer.CustomerChanged.Change
import com.gbetton.ramonage.feature.customer.CustomerFields
import com.gbetton.ramonage.feature.customer.HeatingSystem
import com.gbetton.ramonage.feature.customer.StoredCustomer
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.sample.InMemorySampleCustomers
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class ContactSyncTest {
    private val tokens = mockk<GoogleAccessTokens>(relaxed = true)
    private val people = mockk<PeopleApi>()
    private val links = InMemoryGoogleContactLinks()
    private val history = InMemoryContactSyncHistory()
    private val customers = mockk<CustomerBook>()
    private val pauses = mutableListOf<Duration>()
    private val sync = ContactSync(tokens, people, links, history)
    private val samples = InMemorySampleCustomers()
    private val catchUp = ContactCatchUp(sync, links, customers, samples).apply { pause = { pauses += it } }

    private val camille =
        StoredCustomer(
            id = UUID.randomUUID(),
            fields = camilleFields.copy(notes = null),
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
        )

    @BeforeEach
    fun connect() {
        every { tokens.current() } returns "ya29.access"
        every { people.search(any(), any()) } returns emptyList()
    }

    private fun send(
        change: Change,
        customer: StoredCustomer = camille,
    ) = sync.send(CustomerChanged(customer, change, "admin@example.com", changeId = 7))

    private fun last() = history.operations.last()

    @Test
    fun `creates the contact of a new customer, and keeps the link`() {
        every { people.create("ya29.access", camille.fields) } returns "people/c1"

        send(Change.CREATED)

        assertEquals("people/c1", links.find(camille.id))
        assertEquals(SyncAction.CREATE, last().action)
        assertNull(last().failure)
        assertEquals("Camille Durand", last().customerName)
        assertEquals("admin@example.com", last().doneBy)
        assertEquals(7L, last().changeId)
    }

    @Test
    fun `updates the linked contact`() {
        links.save(camille.id, "people/c1")
        every { people.update("ya29.access", "people/c1", camille.fields) } returns "people/c1"

        send(Change.UPDATED)

        verify(exactly = 0) { people.create(any(), any()) }
        assertEquals(SyncAction.UPDATE, last().action)
        assertNull(last().failure)
    }

    @Test
    fun `creates the contact again when it was deleted in Google Contacts`() {
        links.save(camille.id, "people/c1")
        every { people.update(any(), "people/c1", any()) } returns null
        every { people.create(any(), any()) } returns "people/c2"

        send(Change.UPDATED)

        assertEquals("people/c2", links.find(camille.id))
    }

    @Test
    fun `updates a contact with the same e-mail rather than duplicating it`() {
        every { people.search(any(), "camille.durand@example.com") } returns
            listOf(FoundContact("people/c9", listOf("Camille.Durand@example.com"), emptyList()))
        every { people.update(any(), "people/c9", any()) } returns "people/c9"

        send(Change.CREATED)

        verify { people.search(any(), "") }
        verify(exactly = 0) { people.create(any(), any()) }
        assertEquals("people/c9", links.find(camille.id))
    }

    @Test
    fun `updates a contact with the same phone, however it is written`() {
        every { people.search(any(), "0612345678") } returns
            listOf(
                FoundContact("people/c8", emptyList(), listOf("+33650000000")),
                FoundContact("people/c9", emptyList(), listOf("+33612345678")),
            )
        every { people.update(any(), "people/c9", any()) } returns "people/c9"

        send(Change.CREATED, camille.copy(fields = camille.fields.copy(email = null)))

        assertEquals("people/c9", links.find(camille.id))
    }

    @Test
    fun `never takes the contact of another customer with the same phone`() {
        val dominique = camille.copy(id = UUID.randomUUID(), fields = camille.fields.copy(firstName = "Dominique"))
        links.save(camille.id, "people/c1")
        every { people.search(any(), "0612345678") } returns
            listOf(FoundContact("people/c1", emptyList(), listOf("06 12 34 56 78")))
        every { people.create(any(), dominique.fields) } returns "people/c2"

        send(Change.CREATED, dominique)

        verify(exactly = 0) { people.update(any(), "people/c1", any()) }
        assertEquals("people/c1", links.find(camille.id))
        assertEquals("people/c2", links.find(dominique.id))
    }

    @Test
    fun `sends the customers that have no contact yet, one at a time`() {
        val (jules, paul) = listOf("Petit", "Lefèvre").map { camille.withName(it) }
        links.save(camille.id, "people/c1")
        every { customers.list() } returns listOf(camille, jules, paul)
        every { people.create(any(), any()) } returnsMany listOf("people/c2", "people/c3")

        assertEquals(SendingPass(2, null), catchUp.catchUp("admin@example.com"))

        verify(exactly = 0) { people.update(any(), "people/c1", any()) }
        assertEquals("people/c2", links.find(jules.id))
        assertEquals("people/c3", links.find(paul.id))
        assertEquals(listOf("Camille Petit", "Camille Lefèvre"), history.operations.map { it.customerName })
        assertEquals(listOf(SyncAction.CREATE, SyncAction.CREATE), history.operations.map { it.action })
        // Sent without a change of the history.
        assertEquals(listOf(null, null), history.operations.map { it.changeId })
        // Between the two, not after the last.
        assertEquals(listOf(Duration.ofSeconds(3)), pauses)
    }

    @Test
    fun `never sends the sample customers of a local test instance`() {
        val sample = camille.withName("Exemple")
        samples.ids += sample.id
        every { customers.list() } returns listOf(camille, sample)
        every { people.create(any(), any()) } returns "people/c1"

        catchUp.catchUp("admin@example.com")

        assertEquals("people/c1", links.find(camille.id))
        assertNull(links.find(sample.id))
        assertEquals(listOf("Camille Durand"), history.operations.map { it.customerName })
    }

    @Test
    fun `goes on after a customer Google refused, and stops once the account is gone`() {
        val (jules, paul, marc) = listOf("Petit", "Lefèvre", "Girard").map { camille.withName(it) }
        every { customers.list() } returns listOf(jules, paul, marc)
        every { people.create(any(), jules.fields) } throws SyncFailure(SyncFailureReason.GOOGLE_REFUSED)
        every { people.create(any(), paul.fields) } throws SyncFailure(SyncFailureReason.ACCESS_REVOKED)

        catchUp.catchUp("admin@example.com")

        assertEquals(
            listOf(SyncFailureReason.GOOGLE_REFUSED, SyncFailureReason.ACCESS_REVOKED),
            history.operations.map { it.failure },
        )
        verify(exactly = 0) { people.create(any(), marc.fields) }
    }

    @Test
    fun `stops while Google cannot be reached, and says so`() {
        val (jules, paul) = listOf("Petit", "Lefèvre").map { camille.withName(it) }
        every { customers.list() } returns listOf(jules, paul)
        every { people.create(any(), jules.fields) } throws SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE)

        assertEquals(SendingPass(0, SyncFailureReason.GOOGLE_UNAVAILABLE), catchUp.catchUp("admin@example.com"))

        verify(exactly = 0) { people.create(any(), paul.fields) }
        assertNull(links.find(jules.id))
    }

    @Test
    fun `deletes again the contact of a customer deleted while Google could not be reached`() {
        links.save(camille.id, "people/c1")
        every { people.delete(any(), "people/c1") } throws SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE)
        send(Change.DELETED)
        assertEquals("people/c1", links.find(camille.id))

        every { people.delete(any(), "people/c1") } returns Unit
        every { customers.list() } returns emptyList()
        catchUp.catchUp("secretariat@example.com")

        assertNull(links.find(camille.id))
        assertEquals(SyncAction.DELETE, last().action)
        assertNull(last().failure)
        assertEquals("", last().customerName)
        assertEquals("admin@example.com", last().doneBy)
        // Shown with the deletion it ends.
        assertEquals(7L, last().changeId)
    }

    @Test
    fun `deletes again at start only the contacts of deleted customers`() {
        val paul = camille.withName("Lefèvre")
        links.save(camille.id, "people/c1")
        every { customers.list() } returns listOf(paul)
        every { people.delete(any(), "people/c1") } returns Unit

        catchUp.deleteOrphans()

        assertNull(links.find(camille.id))
        verify(exactly = 0) { people.create(any(), any()) }
        // Without a trace left in the history, the deletion is only logged.
        assertEquals(emptyList<SyncOperation>(), history.operations)
    }

    private fun StoredCustomer.withName(lastName: String) =
        copy(id = UUID.randomUUID(), fields = fields.copy(lastName = lastName, email = null, phone = "06 00 00 00 00"))

    @Test
    fun `deletes the linked contact`() {
        links.save(camille.id, "people/c1")
        every { people.delete("ya29.access", "people/c1") } returns Unit

        sync.sendDeletion(camille.id, "admin@example.com", changeId = 7)

        assertNull(links.find(camille.id))
        assertEquals(SyncAction.DELETE, last().action)
        assertEquals("", last().customerName)
        assertEquals(7L, last().changeId)
        assertNull(last().failure)
    }

    @Test
    fun `deletes nothing for a customer never sent`() {
        send(Change.DELETED)

        verify(exactly = 0) { people.delete(any(), any()) }
        assertNull(last().failure)
    }

    @Test
    fun `keeps why the change did not reach Google Contacts`() {
        every { tokens.current() } throws SyncFailure(SyncFailureReason.NOT_CONNECTED)

        send(Change.CREATED)

        assertEquals(SyncFailureReason.NOT_CONNECTED, last().failure)
        assertNull(links.find(camille.id))
    }

    @Test
    fun `forgets the access token that Google refused`() {
        every { people.create(any(), any()) } throws SyncFailure(SyncFailureReason.ACCESS_REVOKED)

        send(Change.CREATED)

        verify { tokens.forget() }
        assertEquals(SyncFailureReason.ACCESS_REVOKED, last().failure)
    }

    @Test
    fun `names a customer without first name by the last name`() {
        every { people.create(any(), any()) } returns "people/c1"

        send(Change.CREATED, camille.copy(fields = camille.fields.copy(firstName = null)))

        assertEquals("Durand", last().customerName)
    }
}
