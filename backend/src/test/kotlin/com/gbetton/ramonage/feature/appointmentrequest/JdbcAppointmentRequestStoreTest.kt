package com.gbetton.ramonage.feature.appointmentrequest

import com.gbetton.ramonage.feature.appointment.AppointmentCustomer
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
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcAppointmentRequestStoreTest(
    @Autowired private val store: JdbcAppointmentRequestStore,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val first = Instant.parse("2027-01-14T08:00:00Z")
    private val request =
        AppointmentRequest(ServiceKind.entries.toSet(), listOf(first, first.minusSeconds(3600)), MESSAGE)
    private lateinit var customerId: UUID

    private fun count(table: String) = jdbcClient.sql("SELECT count(*) FROM $table").query(Int::class.java).single()

    private fun answer(state: RequestState) {
        jdbcClient.sql("UPDATE appointment_request SET state = :state").param("state", state.value).update()
    }

    @BeforeEach
    fun oneCustomer() {
        jdbcClient.sql("DELETE FROM customer").update()
        customerId = customers.insert(camilleFields, by = "admin@example.com").id
    }

    /** Another customer, with a phone number of their own and no e-mail. */
    private fun insertAnother(lastName: String): UUID =
        customers
            .insert(camilleFields.copy(lastName = lastName, phone = anotherPhone(), email = null), by = "a@b.fr")
            .id

    @Test
    fun `keeps a request, its slots in order of preference and its message, without any appointment`() {
        assertNull(store.findLatest(customerId))

        assertTrue(store.insert(customerId, request))

        assertEquals(StoredAppointmentRequest(request, RequestState.WAITING), store.findLatest(customerId))
        assertEquals(0, count("appointment"))
    }

    @Test
    fun `adds no second waiting request, but a new one once answered`() {
        store.insert(customerId, request)
        val other = AppointmentRequest(setOf(ServiceKind.ROOF_CLEANING), listOf(first.plusSeconds(3600)))

        assertFalse(store.insert(customerId, other))
        assertEquals(request, store.findLatest(customerId)?.request)

        answer(RequestState.REFUSED)
        assertEquals(RequestState.REFUSED, store.findLatest(customerId)?.state)
        assertTrue(store.insert(customerId, other))
        assertEquals(StoredAppointmentRequest(other, RequestState.WAITING), store.findLatest(customerId))
    }

    @Test
    fun `finds all the requests of the customer only, whatever became of them, the last one first`() {
        val other = AppointmentRequest(setOf(ServiceKind.ROOF_CLEANING), listOf(first.plusSeconds(3600)))
        val sentAt = Instant.parse("2026-12-01T10:00:00Z")
        store.insert(customerId, request)
        answer(RequestState.REFUSED)
        jdbcClient
            .sql("UPDATE appointment_request SET sent_at = :sentAt")
            .param("sentAt", sentAt.atOffset(ZoneOffset.UTC))
            .update()
        store.insert(customerId, other)
        store.insert(insertAnother("Martin"), request)

        val sent = store.findByCustomer(customerId)

        assertEquals(
            listOf(
                StoredAppointmentRequest(other, RequestState.WAITING),
                StoredAppointmentRequest(request, RequestState.REFUSED),
            ),
            sent.map { it.stored },
        )
        assertEquals(sentAt, sent.last().sentAt)
    }

    @Test
    fun `cancels the waiting request of the customer only, never an answered one`() {
        val martin = insertAnother("Martin")
        store.insert(customerId, request)
        answer(RequestState.REFUSED)
        store.insert(martin, request)

        assertFalse(store.cancel(customerId))
        assertEquals(RequestState.REFUSED, store.findLatest(customerId)?.state)

        store.insert(customerId, request)
        assertTrue(store.cancel(customerId))
        assertEquals(RequestState.CANCELLED, store.findLatest(customerId)?.state)
        assertEquals(RequestState.WAITING, store.findLatest(martin)?.state)
        assertTrue(store.insert(customerId, request))
    }

    @Test
    fun `lets several customers ask for the same slot, and deletes a request with its customer`() {
        val martin = insertAnother("Martin")
        assertTrue(store.insert(customerId, request))
        assertTrue(store.insert(martin, request))

        customers.delete(customerId)

        assertEquals(listOf(1, 2), listOf(count("appointment_request"), count("appointment_request_slot")))
    }

    @Test
    fun `finds the waiting requests only, the oldest first, with their customers`() {
        val martin = insertAnother("Martin")
        val answered = insertAnother("Petit")
        store.insert(answered, request)
        answer(RequestState.REFUSED)
        store.insert(customerId, request)
        store.insert(martin, request.copy(message = null))
        jdbcClient
            .sql("UPDATE appointment_request SET sent_at = '2020-01-01T00:00:00Z' WHERE customer_id = :martin")
            .param("martin", martin)
            .update()

        val waiting = store.findWaiting()

        val camille =
            camilleFields.run {
                AppointmentCustomer(customerId, firstName, lastName, checkNotNull(phone), address, hasEmail = true)
            }
        val martinPhone = checkNotNull(customers.find(martin)).fields.phone
        assertEquals(
            listOf(camille.copy(id = martin, lastName = "Martin", phone = martinPhone, hasEmail = false), camille),
            waiting.map { it.customer },
        )
        assertEquals(listOf(request.copy(message = null), request), waiting.map { it.request })
        assertEquals(Instant.parse("2020-01-01T00:00:00Z"), waiting.first().sentAt)
        assertEquals(2, store.countWaiting())
    }

    companion object {
        /** As long as the notes of an appointment. */
        private val MESSAGE = "é".repeat(2000)

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
