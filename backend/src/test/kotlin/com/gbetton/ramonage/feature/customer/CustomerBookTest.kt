package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.history.Change
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.gbetton.ramonage.feature.history.ChangedField
import com.gbetton.ramonage.feature.history.FORGOTTEN_NAME
import com.gbetton.ramonage.feature.history.InMemoryChangeLog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CustomerBookTest {
    private val changes = mutableListOf<CustomerChanged>()
    private val history = InMemoryChangeLog()
    private val store = InMemoryCustomerStore()
    private val appointments = noAppointments()

    // The customers still stored when each deletion is announced.
    private val storedAtDeleting = mutableListOf<List<StoredCustomer>>()
    private val conflicts = CustomerConflicts(store, appointments)
    private val customers =
        CustomerBook(store, conflicts, history) {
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
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        assertEquals(camilleFields, stored.fields)
        assertEquals(listOf(stored), customers.list())
    }

    @Test
    fun `drops the empty optional fields`() {
        val stored =
            customers.create(
                camille.copy(firstName = "  ", email = "", notes = null),
                by = Author.Admin("admin@example.com"),
            )

        assertEquals(null, stored.fields.firstName)
        assertEquals(null, stored.fields.email)
        assertEquals(null, stored.fields.notes)
    }

    @Test
    fun `keeps the international form of the phone`() {
        assertEquals(
            "+33 6 12 34 56 78",
            customers.create(camille.copy(phone = "+33 6 12 34 56 78"), Author.Admin("admin@example.com")).fields.phone,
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
            assertThrows<InvalidCustomerException>(
                input.toString(),
            ) { customers.create(input, Author.Admin("admin@example.com")) }
        }
        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `keeps a customer without any insert or heating system`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        val updated =
            customers.update(
                stored.id,
                camille.copy(inserts = emptySet(), heatingSystems = emptySet()),
                Author.Admin("admin@example.com"),
            )

        assertEquals(emptySet<Insert>(), updated.fields.inserts)
        assertEquals(emptySet<HeatingSystem>(), updated.fields.heatingSystems)
    }

    @Test
    fun `changes the details of a customer`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        val updated =
            customers.update(
                stored.id,
                camille.copy(phone = "04 50 11 22 33", notes = ""),
                Author.Admin("admin@example.com"),
            )

        assertEquals("04 50 11 22 33", updated.fields.phone)
        assertEquals(null, updated.fields.notes)
        assertEquals(listOf(updated), customers.list())
    }

    @Test
    fun `refuses the phone of another customer, in either form, and tells no change`() {
        val holder = customers.create(camille, by = Author.Admin("admin@example.com"))
        val another = camille.copy(phone = "06 98 76 54 32", email = null)
        val paul = customers.create(another, by = Author.Admin("admin@example.com"))
        changes.clear()

        for (phone in listOf("06 12 34 56 78", "+33 6 12 34 56 78")) {
            listOf<() -> Unit>(
                { customers.create(another.copy(phone = phone), by = Author.Admin("admin@example.com")) },
                { customers.update(paul.id, another.copy(phone = phone), by = Author.Admin("admin@example.com")) },
                { customers.updateContactDetails(paul.id, phone, another.address, Author.Customer) },
            ).forEach { save ->
                val refused = assertThrows<CustomerPhoneUsedException> { save() }
                assertEquals(holder.id, refused.holder.id)
                assertFalse(refused.message.orEmpty().contains("Durand"))
            }
        }

        assertEquals("06 98 76 54 32", customers.find(paul.id).fields.phone)
        assertEquals(2, customers.list().size)
        assertTrue(changes.isEmpty())
    }

    @Test
    fun `lets a customer keep their phone, or write it in its other form`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        customers.update(stored.id, camille.copy(notes = "Portail."), by = Author.Admin("admin@example.com"))
        val updated =
            customers.updateContactDetails(stored.id, "+33 6 12 34 56 78", camille.address, Author.Customer)

        assertEquals("+33 6 12 34 56 78", updated.fields.phone)
    }

    @Test
    fun `refuses the e-mail of another customer, and tells no change`() {
        customers.create(camille, by = Author.Admin("admin@example.com"))
        val another = camille.copy(phone = anotherPhone())
        val paul = customers.create(another.copy(email = "paul@example.com"), by = Author.Admin("admin@example.com"))
        changes.clear()

        assertThrows<CustomerEmailUsedException> {
            customers.create(camille.copy(phone = anotherPhone()), by = Author.Admin("admin@example.com"))
        }
        assertThrows<CustomerEmailUsedException> {
            customers.update(
                paul.id,
                another,
                by = Author.Admin("admin@example.com"),
            )
        }

        assertEquals("paul@example.com", customers.find(paul.id).fields.email)
        assertEquals(2, customers.list().size)
        assertTrue(changes.isEmpty())
    }

    @Test
    fun `keeps several customers without an e-mail`() {
        val first = customers.create(camille.copy(email = null), by = Author.Admin("admin@example.com"))
        customers.create(camille.copy(email = " ", phone = anotherPhone()), by = Author.Admin("admin@example.com"))

        customers.update(
            first.id,
            camille.copy(email = null, notes = "Portail."),
            by = Author.Admin("admin@example.com"),
        )

        assertEquals(listOf(null, null), customers.list().map { it.fields.email })
    }

    @Test
    fun `changes the rest of a customer whose e-mail was already shared, and lets them take a free one`() {
        // Stored without the check, as before the rule.
        store.insert(camilleFields, by = "admin@example.com")
        val shared =
            store.insert(
                camilleFields.copy(firstName = "Hugo", phone = anotherPhone()),
                by = "admin@example.com",
            )

        val updated =
            customers.update(
                shared.id,
                camille.copy(phone = "04 50 11 22 33"),
                by = Author.Admin("admin@example.com"),
            )
        assertEquals("04 50 11 22 33", updated.fields.phone)
        assertEquals("camille.durand@example.com", updated.fields.email)

        customers.update(
            shared.id,
            camille.copy(phone = "04 50 11 22 33", email = "hugo@example.com"),
            by = Author.Admin("admin@example.com"),
        )
        // Given up: it is the other customer's alone from now on.
        assertThrows<CustomerEmailUsedException> {
            customers.update(
                shared.id,
                camille.copy(phone = "04 50 11 22 33"),
                by = Author.Admin("admin@example.com"),
            )
        }
    }

    @Test
    fun `changes how to reach a customer, on their own behalf, and nothing else`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        val updated =
            customers.updateContactDetails(
                stored.id,
                phone = " 04 50 11 22 33 ",
                address = " 3 Avenue de Genève 74000 Annecy ",
                by = Author.Customer,
            )

        val expected = camilleFields.copy(phone = "04 50 11 22 33", address = "3 Avenue de Genève 74000 Annecy")
        assertEquals(expected, updated.fields)
        assertEquals(CustomerChanged(updated, CustomerChanged.Change.UPDATED, "customer", changeId = 2), changes.last())
        assertEquals(
            Change(
                ChangeSubject.CUSTOMER,
                stored.id,
                stored.id,
                "Camille Durand",
                ChangeAction.UPDATE,
                setOf(ChangedField.PHONE, ChangedField.ADDRESS),
                by = "customer",
            ),
            history.changes.last(),
        )
    }

    @Test
    fun `keeps the address while an appointment is planned, whoever changes it, and tells no change`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))
        val end = Instant.parse("2027-01-14T09:00:00Z")
        appointments.plan(stored.id, end)
        conflicts.clock = Clock.fixed(end.minusSeconds(1), ZoneOffset.UTC)
        changes.clear()

        listOf<() -> Unit>(
            { customers.update(stored.id, camille.copy(address = "Thônes"), Author.Admin("admin@example.com")) },
            { customers.updateContactDetails(stored.id, camille.phone, "Thônes", Author.Customer) },
        ).forEach { move -> assertThrows<CustomerAppointmentPlannedException> { move() } }

        assertEquals(stored, customers.find(stored.id))
        assertTrue(changes.isEmpty())

        // Once it is over.
        conflicts.clock = Clock.fixed(end, ZoneOffset.UTC)
        val moved = customers.updateContactDetails(stored.id, camille.phone, "Thônes", Author.Customer)
        assertEquals("Thônes", moved.fields.address)
    }

    @Test
    fun `changes the rest of a customer whose appointment is planned`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))
        appointments.plan(stored.id, Instant.MAX)

        customers.update(stored.id, camille.copy(notes = "Portail."), Author.Admin("admin@example.com"))
        customers.updateInstallation(stored.id, emptySet(), false, emptySet(), Author.Customer)
        val updated =
            customers.updateContactDetails(stored.id, "04 50 11 22 33", " ${camilleFields.address} ", Author.Customer)

        val expected =
            camilleFields.copy(
                phone = "04 50 11 22 33",
                notes = "Portail.",
                inserts = emptySet(),
                fluePipe = false,
                heatingSystems = emptySet(),
            )
        assertEquals(expected, updated.fields)
    }

    @Test
    fun `changes what a customer heats with, on their own behalf, and nothing else`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        val updated =
            customers.updateInstallation(
                stored.id,
                inserts = setOf(Insert.GAS, Insert.OIL),
                fluePipe = true,
                heatingSystems = emptySet(),
                by = Author.Customer,
            )

        assertEquals(
            camilleFields.copy(inserts = setOf(Insert.GAS, Insert.OIL), heatingSystems = emptySet()),
            updated.fields,
        )
        assertEquals("customer", changes.last().by)
        assertEquals(
            setOf(ChangedField.INSERTS, ChangedField.HEATING_SYSTEMS),
            history.changes.last().changedFields,
        )
    }

    @Test
    fun `refuses contact details that are missing or not valid`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        listOf("" to "Annecy", "0450112233" to "Annecy", "04 50 11 22 33" to " ", "04 50 11 22 33" to "a".repeat(301))
            .forEach { (phone, address) ->
                assertThrows<InvalidCustomerException>("$phone, $address") {
                    customers.updateContactDetails(stored.id, phone, address, Author.Customer)
                }
            }
        assertEquals(stored, customers.find(stored.id))
    }

    @Test
    fun `tells no change when the contact details stay the same`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))
        changes.clear()

        customers.updateContactDetails(stored.id, camille.phone, camille.address, Author.Customer)

        assertTrue(changes.isEmpty())
        assertEquals(1, history.changes.size)
    }

    @Test
    fun `changes how to reach a customer whose e-mail was stored before its rules`() {
        val stored = store.insert(camilleFields.copy(email = "Camille@Example"), by = "admin@example.com")

        val updated = customers.updateContactDetails(stored.id, "04 50 11 22 33", "Annecy", Author.Customer)

        assertEquals("Camille@Example", updated.fields.email)
    }

    @Test
    fun `deletes a customer`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))

        customers.delete(stored.id, by = Author.Admin("admin@example.com"))

        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `lets a customer delete their account only once no appointment is planned`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))
        val end = Instant.parse("2027-01-14T09:00:00Z")
        appointments.plan(stored.id, end)
        conflicts.clock = Clock.fixed(end.minusSeconds(1), ZoneOffset.UTC)
        changes.clear()

        // Nor does the end of the retention period.
        listOf(Author.Customer, Author.Automatic).forEach { author ->
            assertThrows<CustomerAppointmentPlannedException> { customers.delete(stored.id, author) }
        }

        assertEquals(listOf(stored), customers.list())
        assertTrue(changes.isEmpty() && storedAtDeleting.isEmpty())

        // Once it is over.
        conflicts.clock = Clock.fixed(end, ZoneOffset.UTC)
        customers.delete(stored.id, Author.Customer)
        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `lets an administrator delete a customer whose appointment is planned`() {
        val stored = customers.create(camille, by = Author.Admin("admin@example.com"))
        appointments.plan(stored.id, Instant.MAX)

        customers.delete(stored.id, by = Author.Admin("admin@example.com"))

        assertTrue(customers.list().isEmpty())
    }

    @Test
    fun `tells each change, with the customer and who made it`() {
        val created = customers.create(camille, by = Author.Admin("admin@example.com"))
        val updated =
            customers.update(
                created.id,
                camille.copy(phone = "04 50 11 22 33"),
                by = Author.Admin("secretariat@example.com"),
            )
        customers.delete(created.id, by = Author.Admin("admin@example.com"))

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
        val created = customers.create(camille, by = Author.Admin("admin@example.com"))

        customers.delete(created.id, by = Author.Admin("secretariat@example.com"))

        assertEquals(listOf(listOf(created)), storedAtDeleting)
    }

    @Test
    fun `keeps each change in the history, with the fields an update changed, and no name once deleted`() {
        val created = customers.create(camille, by = Author.Admin("admin@example.com"))
        customers.update(
            created.id,
            camille.copy(phone = "04 50 11 22 33", address = "3 Avenue de Genève 74000 Annecy", fluePipe = false),
            by = Author.Admin("secretariat@example.com"),
        )
        customers.delete(created.id, by = Author.Admin("admin@example.com"))

        fun change(
            action: ChangeAction,
            by: String,
            changedFields: Set<ChangedField> = emptySet(),
        ) = Change(ChangeSubject.CUSTOMER, created.id, created.id, FORGOTTEN_NAME, action, changedFields, by = by)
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
                by = Author.Admin("admin@example.com"),
            )
        }
        assertThrows<UnknownCustomerException> {
            customers.delete(
                UUID.randomUUID(),
                by = Author.Admin("admin@example.com"),
            )
        }

        assertTrue(changes.isEmpty())
    }

    @Test
    fun `tells when there is no such customer`() {
        assertThrows<UnknownCustomerException> {
            customers.updateContactDetails(UUID.randomUUID(), "04 50 11 22 33", "Annecy", Author.Customer)
        }
        assertThrows<UnknownCustomerException> {
            customers.updateInstallation(UUID.randomUUID(), emptySet(), false, emptySet(), Author.Customer)
        }
        assertThrows<UnknownCustomerException> {
            customers.update(UUID.randomUUID(), camille, Author.Admin("admin@example.com"))
        }
        assertThrows<UnknownCustomerException> {
            customers.delete(
                UUID.randomUUID(),
                by = Author.Admin("admin@example.com"),
            )
        }
    }
}
