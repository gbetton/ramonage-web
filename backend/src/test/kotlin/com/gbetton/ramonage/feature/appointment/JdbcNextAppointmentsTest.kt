package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.camilleFields
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcNextAppointmentsTest(
    @Autowired private val nextAppointments: JdbcNextAppointments,
    @Autowired private val appointments: JdbcAppointmentStore,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val monday: Instant = Instant.parse("2026-12-07T08:30:00Z")

    private fun customer(lastName: String): UUID =
        customers.insert(camilleFields.copy(lastName = lastName), by = "admin@example.com").id

    private fun visit(
        customerId: UUID,
        startsAt: Instant,
    ) = appointments.insert(AppointmentFields(customerId, startsAt, 60, null), by = "admin@example.com")

    @Test
    fun `finds the next appointment of each customer that has one`() {
        jdbcClient.sql("DELETE FROM customer").update()
        val durand = customer("Durand")
        visit(durand, monday.minusSeconds(3600))
        val durandNext = visit(durand, monday)
        visit(durand, monday.plus(Duration.ofDays(7)))
        val martin = customer("Martin")
        val martinNext = visit(martin, monday.plus(Duration.ofDays(1)))
        // Only a past appointment: left out.
        visit(customer("Petit"), monday.minus(Duration.ofDays(7)))

        assertEquals(
            mapOf(
                durand to AppointmentDate(durandNext.id, monday),
                martin to AppointmentDate(martinNext.id, martinNext.fields.startsAt),
            ),
            nextAppointments.from(monday),
        )
    }

    @Test
    fun `finds the next appointment of the customers asked alone`() {
        jdbcClient.sql("DELETE FROM customer").update()
        val durand = customer("Durand")
        visit(durand, monday.minusSeconds(3600))
        val durandNext = visit(durand, monday)
        visit(durand, monday.plus(Duration.ofDays(7)))
        // Not asked: left out, whatever its appointments.
        visit(customer("Martin"), monday.plus(Duration.ofDays(1)))
        // Only a past appointment: left out.
        val petit = customer("Petit")
        visit(petit, monday.minus(Duration.ofDays(7)))

        assertEquals(
            mapOf(durand to AppointmentDate(durandNext.id, monday)),
            nextAppointments.of(listOf(durand, petit), monday),
        )
        assertEquals(emptyMap<UUID, AppointmentDate>(), nextAppointments.of(emptyList(), monday))
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
