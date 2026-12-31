package com.gbetton.ramonage.feature.availability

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
class JdbcCustomerNearnessStoreTest(
    @Autowired private val store: JdbcCustomerNearnessStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val default = CustomerNearness(NearnessTravel.DISTANCE, maximum = 10)

    @AfterEach
    fun restoreTheDefault() {
        store.save(default, by = "admin@example.com")
    }

    @Test
    fun `starts with 10 km, then keeps the nearness saved and who changed it`() {
        assertEquals(default, store.find())
        val changed = CustomerNearness(NearnessTravel.TIME, maximum = 20)

        store.save(changed, by = "secretariat@example.com")

        assertEquals(changed, store.find())
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM customer_nearness").query(String::class.java).single(),
        )
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
