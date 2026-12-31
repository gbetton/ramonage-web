package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcAppointmentStoreTest(
    @Autowired private val store: JdbcAppointmentStore,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val monday: Instant = Instant.parse("2026-12-07T08:30:00Z")
    private lateinit var customerId: UUID

    private fun visit(startsAt: Instant = monday) = AppointmentFields(customerId, startsAt, 60, "Prévoir l'échelle.")

    @BeforeEach
    fun oneCustomer() {
        jdbcClient.sql("DELETE FROM customer").update()
        customerId = customers.insert(camilleFields.copy(firstName = null), by = "admin@example.com").id
    }

    @Test
    fun `keeps every field, with the customer`() {
        val stored = store.insert(visit(), by = "admin@example.com")

        assertEquals(visit(), stored.fields)
        assertEquals(
            AppointmentCustomer(
                customerId,
                null,
                "Durand",
                "06 12 34 56 78",
                "12 Rue des Lilas 74000 Annecy",
                hasEmail = true,
            ),
            stored.customer,
        )
    }

    @Test
    fun `tells whether the customer has an email address, even of an appointment deleted`() {
        val withEmail = store.insert(visit(), by = "admin@example.com")
        assertEquals(true, withEmail.customer.hasEmail)

        jdbcClient.sql("UPDATE customer SET email = NULL").update()

        assertEquals(false, store.find(withEmail.id)?.customer?.hasEmail)
        assertEquals(false, store.delete(withEmail.id)?.customer?.hasEmail)
    }

    @Test
    fun `keeps the services, those of an appointment recorded without any being chimney sweeping`() {
        val both = visit().copy(services = ServiceKind.entries.toSet())
        val stored = store.insert(both, by = "admin@example.com")
        assertEquals(both, stored.fields)
        val roof = both.copy(services = setOf(ServiceKind.ROOF_CLEANING))
        assertEquals(roof, store.update(stored.id, roof, by = "admin@example.com")?.fields)

        // As the version of the back end deployed before this column writes it.
        jdbcClient
            .sql(
                """
                INSERT INTO appointment (id, customer_id, starts_at, duration_minutes, created_by, updated_by)
                VALUES (gen_random_uuid(), :customerId, '2030-01-07T08:00:00Z', 60, 'a@b.fr', 'a@b.fr')
                """.trimIndent(),
            ).param("customerId", customerId)
            .update()
        assertEquals(
            setOf(ServiceKind.CHIMNEY_SWEEPING),
            store
                .findByCustomer(customerId)
                .first()
                .fields.services,
        )
    }

    @Test
    fun `finds the appointments that start in the period, sorted by start`() {
        val nextWeek = monday.plus(Duration.ofDays(7))
        val later = store.insert(visit(monday.plus(Duration.ofHours(2))), by = "admin@example.com")
        val first = store.insert(visit(), by = "admin@example.com")
        store.insert(visit(nextWeek), by = "admin@example.com")
        store.insert(visit(monday.minusSeconds(1)), by = "admin@example.com")

        assertEquals(listOf(first, later), store.findBetween(monday, nextWeek))
    }

    @Test
    fun `tells whether another appointment overlaps a period`() {
        val stored = store.insert(visit(), by = "admin@example.com")
        val end = monday.plusSeconds(3600)

        assertTrue(store.overlaps(monday.minusSeconds(1800), monday.plusSeconds(60), except = null))
        assertTrue(store.overlaps(monday.plusSeconds(1800), end.plusSeconds(1800), except = null))
        assertFalse(store.overlaps(monday.minusSeconds(3600), monday, except = null))
        assertFalse(store.overlaps(end, end.plusSeconds(3600), except = null))
        assertFalse(store.overlaps(monday, end, except = stored.id))
    }

    @Test
    @Transactional // The lock holds until the end of a transaction, and needs one.
    fun `locks the appointments for changes`() {
        store.lockForChanges()

        val mode =
            jdbcClient
                .sql("SELECT mode FROM pg_locks WHERE relation = 'appointment'::regclass AND pid = pg_backend_pid()")
                .query(String::class.java)
                .list()
        assertTrue(mode.contains("ShareRowExclusiveLock"), mode.toString())
    }

    @Test
    fun `finds the appointments of a customer, the most recent first`() {
        val past = store.insert(visit(monday.minus(Duration.ofDays(30))), by = "admin@example.com")
        val upcoming = store.insert(visit(monday.plus(Duration.ofDays(7))), by = "admin@example.com")
        val today = store.insert(visit(), by = "admin@example.com")
        val otherId =
            customers
                .insert(
                    camilleFields.copy(lastName = "Martin", phone = anotherPhone()),
                    by = "admin@example.com",
                ).id
        store.insert(visit(monday.plus(Duration.ofDays(1))).copy(customerId = otherId), by = "admin@example.com")

        assertEquals(listOf(upcoming, today, past), store.findByCustomer(customerId))
        assertEquals(emptyList<StoredAppointment>(), store.findByCustomer(UUID.randomUUID()))
    }

    @Test
    fun `finds the next, the most recent and the planned appointment of a customer`() {
        val before = store.insert(visit(monday.minus(Duration.ofDays(7))), by = "admin@example.com")
        val last = store.insert(visit(monday.minusSeconds(3600)), by = "admin@example.com")
        val next = store.insert(visit(monday), by = "admin@example.com")
        store.insert(visit(monday.plus(Duration.ofDays(7))), by = "admin@example.com")

        fun StoredAppointment.date() = AppointmentDate(id, fields.startsAt)
        assertEquals(
            AppointmentDates(next = next.date(), last = last.date(), planned = next.date()),
            store.datesOf(customerId, at = last.fields.endsAt),
        )
        // In progress until its very end.
        assertEquals(
            AppointmentDates(next = next.date(), last = last.date(), planned = last.date()),
            store.datesOf(customerId, at = last.fields.endsAt.minusSeconds(1)),
        )
        assertEquals(
            AppointmentDates(next = before.date(), last = null, planned = before.date()),
            store.datesOf(customerId, at = before.fields.startsAt),
        )
        assertEquals(AppointmentDates(null, null, null), store.datesOf(UUID.randomUUID(), at = monday))
    }

    @Test
    fun `finds an appointment`() {
        val stored = store.insert(visit(), by = "admin@example.com")

        assertEquals(stored, store.find(stored.id))
        assertNull(store.find(UUID.randomUUID()))
    }

    @Test
    fun `tells whether a customer exists`() {
        assertTrue(store.customerExists(customerId))
        assertFalse(store.customerExists(UUID.randomUUID()))
    }

    @Test
    fun `changes an appointment, and tells when there is none`() {
        val stored = store.insert(visit(), by = "admin@example.com")
        val changed = visit().copy(durationMinutes = 90, notes = null)

        assertEquals(changed, store.update(stored.id, changed, by = "other@example.com")?.fields)
        assertNull(store.update(UUID.randomUUID(), changed, by = "other@example.com"))
    }

    @Test
    fun `deletes an appointment, and its customer's appointments with the customer`() {
        val stored = store.insert(visit(), by = "admin@example.com")
        store.insert(visit(monday.plusSeconds(60)), by = "admin@example.com")

        assertEquals(stored, store.delete(stored.id))
        assertNull(store.delete(stored.id))
        customers.delete(customerId)
        assertTrue(store.findBetween(monday, monday.plus(Duration.ofDays(1))).isEmpty())
    }

    @Test
    fun `refuses an appointment of no customer`() {
        assertThrows<DataIntegrityViolationException> {
            store.insert(visit().copy(customerId = UUID.randomUUID()), by = "admin@example.com")
        }
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
