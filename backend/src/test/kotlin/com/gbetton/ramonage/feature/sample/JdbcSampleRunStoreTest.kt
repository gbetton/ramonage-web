package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.anotherPhone
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.location.Coordinates
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcSampleRunStoreTest(
    @Autowired private val runs: JdbcSampleRunStore,
    @Autowired private val targets: JdbcSampleTargets,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val request =
        SampleRequest(20, 30, withAppointments = true, days = 60, SampleCallbackCount(toHandle = 5, handled = 10))

    @AfterEach
    fun empty() {
        jdbcClient.sql("DELETE FROM sample_data_run").update()
        jdbcClient.sql("DELETE FROM customer").update()
    }

    @Test
    fun `keeps the generations, runs the oldest first and counts what they add`() {
        val first = runs.add(request, "admin@example.com")
        val second = runs.add(request.copy(customerCount = 0), "secretariat@example.com")

        assertEquals(listOf(second.id, first.id), runs.latest(10).map { it.id })
        assertEquals(SampleRunState.PENDING, first.state)
        assertEquals(request, first.request)

        assertEquals(first.id, runs.start()?.id)
        runs.added(first.id, SampleAdded(customers = 1))
        runs.added(first.id, SampleAdded(customers = 1, appointments = 2, callbackRequests = 3))
        runs.finish(first.id, null)
        val done = runs.latest(10).single { it.id == first.id }
        assertEquals(SampleRunState.DONE, done.state)
        assertEquals(SampleAdded(customers = 2, appointments = 2, callbackRequests = 3), done.added)
        assertEquals(2, runs.customersAdded())

        assertEquals(second.id, runs.start()?.id)
        assertNull(runs.start())
        assertEquals(1, runs.interruptRunning())
        val interrupted = runs.latest(10).single { it.id == second.id }
        assertEquals(SampleRunState.FAILED, interrupted.state)
        assertEquals(SampleRunFailure.INTERRUPTED, interrupted.failure)
    }

    @Test
    fun `reads the customers without an upcoming appointment, and the times taken`() {
        val now = Instant.parse("2026-12-16T09:00:00Z")
        val located = customer("1 Rue A 74000 Ville")
        val booked = customer("2 Rue B 74000 Ville")
        jdbcClient
            .sql(
                """
                INSERT INTO customer_location (customer_id, address, latitude, longitude)
                VALUES (:id, 'x', 45.9, 6.1)
                """.trimIndent(),
            ).param("id", located)
            .update()
        appointment(located, Instant.parse("2026-12-10T09:00:00Z"))
        appointment(booked, Instant.parse("2026-12-18T09:00:00Z"))

        assertEquals(listOf(SampleTarget(located, Coordinates(45.9, 6.1))), targets.withoutUpcoming(now))
        assertEquals(setOf("1 Rue A 74000 Ville", "2 Rue B 74000 Ville"), targets.addresses())
        assertEquals(
            listOf(TakenTime(Instant.parse("2026-12-18T09:00:00Z"), Instant.parse("2026-12-18T10:00:00Z"))),
            targets.takenBetween(now, Instant.parse("2026-12-31T00:00:00Z")),
        )
    }

    private fun customer(address: String): UUID =
        customers.insert(camilleFields.copy(address = address, phone = anotherPhone()), by = "admin@example.com").id

    private fun appointment(
        customerId: UUID,
        start: Instant,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO appointment (id, customer_id, starts_at, duration_minutes, created_by, updated_by)
                VALUES (:id, :customerId, :start, 60, 'admin@example.com', 'admin@example.com')
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .param("customerId", customerId)
            .param("start", OffsetDateTime.ofInstant(start, ZoneOffset.UTC))
            .update()
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
