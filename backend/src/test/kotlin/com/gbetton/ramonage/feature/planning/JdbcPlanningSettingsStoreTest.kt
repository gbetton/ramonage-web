package com.gbetton.ramonage.feature.planning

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
class JdbcPlanningSettingsStoreTest(
    @Autowired private val store: JdbcPlanningSettingsStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @AfterEach
    fun restoreTheDefaults() {
        store.save(PlanningSettings(Travel.DISTANCE), by = "admin@example.com")
    }

    @Test
    fun `starts with the distance`() {
        assertEquals(PlanningSettings(Travel.DISTANCE), store.find())
    }

    @Test
    fun `saves the planning settings and who changed them`() {
        store.save(PlanningSettings(Travel.TIME), by = "secretariat@example.com")

        assertEquals(PlanningSettings(Travel.TIME), store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM planning_settings").query(String::class.java).single(),
        )
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
