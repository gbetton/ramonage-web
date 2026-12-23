package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.customer.JdbcCustomerStore
import com.gbetton.ramonage.feature.customer.camilleFields
import com.gbetton.ramonage.feature.location.Coordinates
import com.gbetton.ramonage.feature.location.JdbcCustomerLocationStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@RecordApplicationEvents
class JdbcSampleDataStoreTest(
    @Autowired private val store: JdbcSampleDataStore,
    @Autowired private val samples: JdbcSampleCustomers,
    @Autowired private val customers: JdbcCustomerStore,
    @Autowired private val locations: JdbcCustomerLocationStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Autowired
    private lateinit var events: ApplicationEvents

    private val sample = SamplePeople.customers(sampleAddresses()).take(2)
    private val start = Instant.parse("2026-12-10T08:00:00Z")
    private val appointments =
        listOf(
            SampleAppointment(SamplePeople.customerId(90), sample[0].id, start, 60),
            SampleAppointment(SamplePeople.customerId(91), sample[1].id, start.plusSeconds(7200), 30),
        )

    @BeforeEach
    fun noCustomers() {
        jdbcClient.sql("DELETE FROM customer").update()
        jdbcClient.sql("DELETE FROM sample_customer").update()
    }

    @Test
    fun `adds the customers, located and marked as samples, with their appointments, once`() {
        val real = customers.insert(camilleFields, by = "admin@example.com").id

        store.replace(sample, appointments, by = "admin@example.com")
        store.replace(sample, appointments, by = "admin@example.com")

        assertEquals(2, store.count())
        assertEquals(sample.map { it.id }.toSet(), samples.ids())
        assertEquals(3, customers.findAll().size)
        assertEquals(
            mapOf(sample[0].id to sample[0].address.coordinates),
            locations.locationsOf(listOf(sample[0].id, real)),
        )
        assertEquals(2, appointmentCount())
        assertEquals(
            List(2) { SampleDataAdded(appointments, "admin@example.com") },
            events.stream(SampleDataAdded::class.java).toList(),
        )
    }

    @Test
    fun `tells the times taken by the other customers, and replaces the samples only, with their appointments`() {
        val real = customers.insert(camilleFields, by = "admin@example.com").id
        jdbcClient
            .sql(
                """
                INSERT INTO appointment (id, customer_id, starts_at, duration_minutes, created_by, updated_by)
                VALUES (gen_random_uuid(), :id, :startsAt, 30, 'admin@example.com', 'admin@example.com')
                """.trimIndent(),
            ).param("id", real)
            .param("startsAt", OffsetDateTime.ofInstant(start.plusSeconds(3600), ZoneOffset.UTC))
            .update()
        store.replace(sample, appointments, by = "admin@example.com")

        assertEquals(
            listOf(TakenTime(start.plusSeconds(3600), start.plusSeconds(5400))),
            store.takenBetween(start.minusSeconds(60), start.plusSeconds(7200)),
        )
        store.replace(emptyList(), emptyList(), by = "admin@example.com")

        assertEquals(0, store.count())
        assertEquals(listOf(real), customers.findAll().map { it.id })
        assertEquals(1, appointmentCount())
        assertEquals(emptyMap<Any, Coordinates>(), locations.locationsOf(sample.map { it.id }))
    }

    @Test
    fun `still knows a sample customer deleted, without counting it`() {
        val real = customers.insert(camilleFields, by = "admin@example.com").id
        store.replace(sample, appointments, by = "admin@example.com")

        customers.delete(sample[0].id)

        assertEquals(1, store.count())
        assertEquals(sample.map { it.id }.toSet(), samples.ids())
        assertTrue(samples.isSample(sample[0].id))
        assertFalse(samples.isSample(real))
    }

    private fun appointmentCount() = jdbcClient.sql("SELECT count(*) FROM appointment").query(Int::class.java).single()

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
