package com.gbetton.ramonage.feature.workinghours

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
import java.time.LocalTime

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcWorkingHoursStoreTest(
    @Autowired private val store: JdbcWorkingHoursStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val defaults =
        WorkingHours(
            morning = WorkPeriod(LocalTime.of(8, 0), LocalTime.of(12, 0)),
            afternoon = WorkPeriod(LocalTime.of(13, 0), LocalTime.of(18, 0)),
        )

    @AfterEach
    fun restoreTheDefaults() {
        store.save(defaults, by = "admin@example.com")
    }

    @Test
    fun `starts with the hours of the migration`() {
        assertEquals(defaults, store.find())
    }

    @Test
    fun `saves the working hours and who changed them`() {
        val changed =
            WorkingHours(
                morning = WorkPeriod(LocalTime.of(7, 30), LocalTime.of(11, 30)),
                afternoon = WorkPeriod(LocalTime.of(13, 30), LocalTime.of(19, 0)),
            )

        store.save(changed, by = "secretariat@example.com")

        assertEquals(changed, store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM working_hours").query(String::class.java).single(),
        )
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
