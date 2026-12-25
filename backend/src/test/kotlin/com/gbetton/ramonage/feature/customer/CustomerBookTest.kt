package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import com.gbetton.ramonage.feature.history.InMemoryChangeLog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

class CustomerBookTest {
    private val changes = mutableListOf<CustomerChanged>()
    private val history = InMemoryChangeLog()
    private val store = InMemoryCustomerStore()

    // The customers still stored when each deletion is announced.
    private val storedAtDeleting = mutableListOf<List<StoredCustomer>>()
    private val customers =
        CustomerBook(store, history) {
            when (it) {
                is CustomerChanged -> changes += it
                is CustomerDeleting -> storedAtDeleting += store.findAll()
            }
        }

    private val camille =
        CustomerInput(
            firstName = " Camille ",
            lastName = " Durand ",
            phone = " 06 12 34 56 78 ",
            email = " camille.durand@example.com ",
            address = " 12 Rue des Lilas 74000 Annecy ",
            notes = " Chien dans le jardin. ",
            inserts = setOf(Insert.WOOD),
            fluePipe = true,
            heatingSystems = setOf(HeatingSystem.WOOD_STOVE, HeatingSystem.INSERT),
        )

    @Test
    fun `trims the details before storing them`() {
        val stored = customers.create(camille, by = "admin@example.com")

        assertEquals(camilleFields, stored.fields)
        assertEquals(listOf(stored), customers.list())
    }

    @Test
    fun `drops the empty optional fields`() {
        val stored =
            customers.create(camille.copy(firstName = "  ", email = "", notes = null), by = "admin@example.com")

        assertEquals(null, stored.fields.firstName)
        assertEquals(null, stored.fields.email)
        assertEquals(null, stored.fields.notes)
    }

    @Test
    fun `keeps the international form of the phone`() {
        assertEquals(
            "+33 6 12 34 56 78",
            customers.create(camille.copy(phone = "+33 6 12 34 56 78"), "admin@example.com").fields.phone,
        )
    }

    @Test
    fun `refuses missing or invalid details`() {
        listOf(
            camille.copy(lastName = "  "),
            camille.copy(phone = "06 12 34 56"),
            camille.copy(phone = "0612345678"),
            camille.copy(phone = "06.12.34.56.78"),
            camille.copy(phone = "+33612345678"),
            camille.copy(email = "camille.durand"),
            camille.copy(email = "Camille.Durand@example.com"),
            camille.copy(address = " "),
            camille.copy(firstName = "a".repeat(101)),
            camille.copy(lastName = "a".repeat(101)),
            camille.copy(address = "a".repeat(301)),
            camille.copy(notes = "a".repeat(2001)),
        ).forEach { input ->
            assertThrows<InvalidCustomerException>(input.toString()) { customers.create(input, "admin@example.com") }
        }
        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `keeps a customer without any insert or heating system`() {
        val stored = customers.create(camille, by = "admin@example.com")

        val updated =
            customers.update(
                stored.id,
                camille.copy(inserts = emptySet(), heatingSystems = emptySet()),
                "admin@example.com",
            )

        assertEquals(emptySet<Insert>(), updated.fields.inserts)
        assertEquals(emptySet<HeatingSystem>(), updated.fields.heatingSystems)
    }

    @Test
    fun `changes the details of a customer`() {
        val stored = customers.create(camille, by = "admin@example.com")

        val updated =
            customers.update(
                stored.id,
                camille.copy(phone = "04 50 11 22 33", notes = ""),
                "admin@example.com",
            )

        assertEquals("04 50 11 22 33", updated.fields.phone)
        assertEquals(null, updated.fields.notes)
        assertEquals(listOf(updated), customers.list())
    }

    @Test
    fun `deletes a customer`() {
        val stored = customers.create(camille, by = "admin@example.com")

        customers.delete(stored.id, by = "admin@example.com")

        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `tells each change, with the customer and who made it`() {
        val created = customers.create(camille, by = "admin@example.com")
        val updated =
            customers.update(
                created.id,
                camille.copy(phone = "04 50 11 22 33"),
                by = "secretariat@example.com",
            )
        customers.delete(created.id, by = "admin@example.com")

        assertEquals(
            listOf(
                CustomerChanged(created, CustomerChanged.Change.CREATED, "admin@example.com", changeId = 1),
                CustomerChanged(updated, CustomerChanged.Change.UPDATED, "secretariat@example.com", changeId = 2),
                CustomerChanged(updated, CustomerChanged.Change.DELETED, "admin@example.com", changeId = 3),
            ),
            changes,
        )
    }

    @Test
    fun `announces a deletion before it, for the records that go with the customer`() {
        val created = customers.create(camille, by = "admin@example.com")

        customers.delete(created.id, by = "secretariat@example.com")

        assertEquals(listOf(listOf(created)), storedAtDeleting)
    }

    @Test
    fun `keeps each change in the history, with the fields an update changed`() {
        val created = customers.create(camille, by = "admin@example.com")
        customers.update(
            created.id,
            camille.copy(phone = "04 50 11 22 33", address = "3 Avenue de Genève 74000 Annecy", fluePipe = false),
            by = "secretariat@example.com",
        )
        customers.delete(created.id, by = "admin@example.com")

        fun change(
            action: ChangeAction,
            by: String,
            changedFields: Set<ChangedField> = emptySet(),
        ) = Change(ChangeSubject.CUSTOMER, created.id, "Camille Durand", action, changedFields, by = by)
        assertEquals(
            listOf(
                change(ChangeAction.CREATE, "admin@example.com"),
                change(
                    ChangeAction.UPDATE,
                    "secretariat@example.com",
                    setOf(ChangedField.PHONE, ChangedField.ADDRESS, ChangedField.FLUE_PIPE),
                ),
                change(ChangeAction.DELETE, "admin@example.com"),
            ),
            history.changes,
        )
    }

    @Test
    fun `tells no change that did not happen`() {
        assertThrows<InvalidCustomerException> {
            customers.create(
                camille.copy(lastName = " "),
                by = "admin@example.com",
            )
        }
        assertThrows<UnknownCustomerException> { customers.delete(UUID.randomUUID(), by = "admin@example.com") }

        assertTrue(changes.isEmpty())
    }

    @Test
    fun `tells when there is no such customer`() {
        assertThrows<UnknownCustomerException> { customers.update(UUID.randomUUID(), camille, "admin@example.com") }
        assertThrows<UnknownCustomerException> { customers.delete(UUID.randomUUID(), by = "admin@example.com") }
    }
}
