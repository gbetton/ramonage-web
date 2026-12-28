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
    fun `starts empty, then keeps how to reach the company and who changed it, until it is removed`() {
        assertEquals(CompanySettings(phone = null, email = null), store.find())

        store.save(
            CompanySettings(phone = "06 39 98 12 34", email = "contact@example.com"),
            by = "secretariat@example.com",
        )

        assertEquals(CompanySettings(phone = "06 39 98 12 34", email = "contact@example.com"), store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM company_settings").query(String::class.java).single(),
        )

        store.save(CompanySettings(phone = null, email = null), by = "admin@example.com")

        assertEquals(CompanySettings(phone = null, email = null), store.find())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
