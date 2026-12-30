package com.gbetton.ramonage.feature.appointment

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.Route
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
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
class JdbcAppointmentLegsTest(
    @Autowired private val legs: JdbcAppointmentLegs,
    @Autowired private val appointments: JdbcAppointmentStore,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    // Monday 7 December 2026, 0 h 00 in Paris.
    private val monday: Instant = Instant.parse("2026-12-06T23:00:00Z")
    private val week: Instant = monday.plus(Duration.ofDays(7))

    private val durand by lazy { customer("Durand") }
    private val martin by lazy { customer("Martin") }
    private val petit by lazy { customer("Petit") }

    @BeforeEach
    fun empty() {
        jdbcClient.sql("DELETE FROM customer").update()
    }

    private fun customer(lastName: String): UUID =
        customers.insert(camilleFields.copy(lastName = lastName, phone = anotherPhone()), by = "admin@example.com").id

    private fun visit(
        customerId: UUID,
        hoursAfterMonday: Double,
    ): UUID =
        appointments
            .insert(
                AppointmentFields(customerId, monday.plusSeconds((hoursAfterMonday * 3600).toLong()), 30, null),
                by = "admin@example.com",
            ).id

    @Test
    fun `leads each appointment to the next one of its day in Paris, but the last`() {
        val nine = visit(durand, 9.0)
        val ten = visit(martin, 10.0)
        visit(petit, 11.0)
        // 0 h 30 on Tuesday in Paris, but still Monday in UTC: the first of Tuesday.
        val tuesday = visit(durand, 24.5)
        visit(martin, 25.0)

        assertEquals(
            listOf(
                AppointmentLeg(nine, durand, martin, null),
                AppointmentLeg(ten, martin, petit, null),
                AppointmentLeg(tuesday, durand, martin, null),
            ),
            legs.between(monday, week),
        )
    }

    @Test
    fun `leads only to the appointments of the period`() {
        val nine = visit(durand, 9.0)
        visit(martin, 10.0)
        visit(petit, 11.0)

        assertEquals(
            listOf(AppointmentLeg(nine, durand, martin, null)),
            legs.between(monday, monday.plus(Duration.ofHours(11))),
        )
    }

    @Test
    fun `keeps the road measured with the appointment`() {
        val nine = visit(durand, 9.0)
        visit(martin, 10.0)
        val road = MeasuredRoad(Coordinates(45.9, 6.12), Coordinates(45.86, 6.07), Route(9362.5, 1724.9))

        legs.save(nine, road)

        assertEquals(listOf(AppointmentLeg(nine, durand, martin, road)), legs.between(monday, week))
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
