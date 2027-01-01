package com.gbetton.ramonage.feature.retention

import com.gbetton.ramonage.common.Author
import com.gbetton.ramonage.feature.appointment.AppointmentBook
import com.gbetton.ramonage.feature.appointment.AppointmentInput
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundRuns
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.customer.CustomerBook
import com.gbetton.ramonage.feature.customer.CustomerInput
import com.gbetton.ramonage.feature.history.ChangeAction
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.ChangeSubject
import com.ninjasquad.springmockk.MockkBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class InactiveCustomerCleaningTest(
    @Autowired private val deletion: InactiveCustomerDeletion,
    @Autowired private val customers: CustomerBook,
    @Autowired private val appointments: AppointmentBook,
    @Autowired private val history: ChangeLog,
    @Autowired private val jdbcClient: JdbcClient,
    @Autowired private val runs: BackgroundRuns,
) {
    // Nothing runs in the background meanwhile: the tests do the daily work themselves.
    @Suppress("UnusedPrivateProperty")
    @MockkBean(relaxed = true)
    private lateinit var dispatcher: BackgroundDispatcher

    /** At a time when an appointment can start. */
    private val today = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.DAYS).plusHours(9)

    /** A day past the period, and a day before its end. */
    private val tooOld = today.minusYears(3).minusDays(1)
    private val recentEnough = today.minusYears(3).plusDays(1)

    private var added = 0

    @BeforeEach
    fun forgetCustomers() {
        jdbcClient.sql("TRUNCATE customer, change_log CASCADE").update()
    }

    private fun customer(
        createdAt: OffsetDateTime,
        appointmentAt: OffsetDateTime? = null,
        signedInAt: OffsetDateTime? = null,
    ): UUID {
        val phone = "06 39 98 00 ${(10 + added++)}"
        val input = CustomerInput(null, "Durand", phone, null, "Annecy", null, emptySet(), false, emptySet())
        val id = customers.create(input, ADMIN).id
        jdbcClient
            .sql("UPDATE customer SET created_at = :at WHERE id = :id")
            .param("at", createdAt)
            .param("id", id)
            .update()
        // One hour after the other, as two appointments cannot overlap.
        if (appointmentAt != null) plan(id, appointmentAt.plusHours(added.toLong()))
        if (signedInAt != null) {
            jdbcClient
                .sql("INSERT INTO customer_account (customer_id, last_sign_in_at) VALUES (:id, :at)")
                .param("id", id)
                .param("at", signedInAt)
                .update()
        }
        return id
    }

    private fun plan(
        customer: UUID,
        at: OffsetDateTime,
    ) = appointments.create(AppointmentInput(customer, at.toInstant(), 60, null), ADMIN.email)

    private fun left(): Set<UUID> = customers.list().map { it.id }.toSet()

    @Test
    fun `deletes the customers without an appointment or a sign-in for 3 years`() {
        customer(createdAt = tooOld)
        customer(createdAt = tooOld, appointmentAt = tooOld)
        customer(createdAt = tooOld, signedInAt = tooOld)
        customer(createdAt = tooOld, appointmentAt = tooOld, signedInAt = tooOld)
        val kept =
            setOf(
                customer(createdAt = recentEnough),
                customer(createdAt = tooOld, appointmentAt = recentEnough),
                customer(createdAt = tooOld, signedInAt = recentEnough),
                // The latest counts.
                customer(createdAt = tooOld, appointmentAt = recentEnough, signedInAt = tooOld),
                customer(createdAt = tooOld, appointmentAt = tooOld, signedInAt = recentEnough),
            )

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertEquals(kept, left())
    }

    @Test
    fun `keeps a customer added lately whose only appointment is an old one, or whose account was never used`() {
        val moved = customer(createdAt = recentEnough, appointmentAt = tooOld)
        val neverSignedIn = customer(createdAt = recentEnough)
        jdbcClient
            .sql("INSERT INTO customer_account (customer_id) VALUES (:id)")
            .param("id", neverSignedIn)
            .update()

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertEquals(setOf(moved, neverSignedIn), left())
    }

    @Test
    fun `never deletes a customer with an appointment planned`() {
        val id = customer(createdAt = tooOld, appointmentAt = tooOld, signedInAt = tooOld)
        plan(id, today.plusDays(7))

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        assertEquals(setOf(id), left())
    }

    @Test
    fun `keeps a customer who is active again since they were found, and skips one who is gone`() {
        val active = customer(createdAt = tooOld, appointmentAt = recentEnough)

        assertFalse(deletion.delete(active))
        assertFalse(deletion.delete(UUID.randomUUID()))

        assertEquals(setOf(active), left())
    }

    @Test
    fun `tells in the history that the app deleted the customer, without their name`() {
        val id = customer(createdAt = tooOld, appointmentAt = tooOld)

        assertTrue(runs.runAlone(BackgroundWork.DAILY))

        val deletions = history.latest(20).map { it.change }.filter { it.action == ChangeAction.DELETE }
        assertEquals(
            listOf(ChangeSubject.CUSTOMER to "automatic", ChangeSubject.APPOINTMENT to "automatic"),
            deletions.map { it.subject to it.by },
        )
        assertEquals(setOf(id to ""), deletions.map { it.customerId to it.customerName }.toSet())
    }

    private companion object {
        val ADMIN = Author.Admin("admin@example.com")

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
