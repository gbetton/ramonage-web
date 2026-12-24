package com.gbetton.ramonage.feature.company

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
class JdbcCompanySettingsStoreTest(
    @Autowired private val store: JdbcCompanySettingsStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Test
    fun `starts empty, then keeps the phone and who changed it, until it is removed`() {
        assertEquals(CompanySettings(phone = null), store.find())

        store.save(CompanySettings(phone = "06 39 98 12 34"), by = "secretariat@example.com")

        assertEquals(CompanySettings(phone = "06 39 98 12 34"), store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM company_settings").query(String::class.java).single(),
        )

        store.save(CompanySettings(phone = null), by = "admin@example.com")

        assertEquals(CompanySettings(phone = null), store.find())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
