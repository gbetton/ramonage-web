package com.gbetton.ramonage.feature.services

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcServiceDurationStoreTest(
    @Autowired private val store: JdbcServiceDurationStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val defaults = ServiceDurations(chimneySweeping = 60, roofCleaning = 120)

    @AfterEach
    fun restoreTheDefaults() {
        store.save(defaults, by = "admin@example.com")
    }

    @Test
    fun `starts with the durations of the migration, an appointment for both lasting their sum`() {
        assertEquals(defaults, store.find())
        assertEquals(60, defaults.of(setOf(ServiceKind.CHIMNEY_SWEEPING)))
        assertEquals(120, defaults.of(setOf(ServiceKind.ROOF_CLEANING)))
        assertEquals(180, defaults.of(ServiceKind.entries.toSet()))
    }

    @Test
    fun `saves the durations and who changed them`() {
        val changed = ServiceDurations(chimneySweeping = 90, roofCleaning = 150)

        store.save(changed, by = "secretariat@example.com")

        assertEquals(changed, store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM service_duration").query(String::class.java).single(),
        )
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
