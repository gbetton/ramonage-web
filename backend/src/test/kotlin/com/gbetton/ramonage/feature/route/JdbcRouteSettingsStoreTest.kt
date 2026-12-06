package com.gbetton.ramonage.feature.route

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

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcRouteSettingsStoreTest(
    @Autowired private val store: JdbcRouteSettingsStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val home = Departure("20 Rue de la Paix 74000 Annecy", Coordinates(45.8992, 6.1294))

    @AfterEach
    fun noSettings() {
        jdbcClient.sql("DELETE FROM admin_route_settings").update()
    }

    @Test
    fun `has no departure until the administrator enters one`() {
        assertNull(store.find("admin@example.com"))
    }

    @Test
    fun `keeps the departure of each administrator, located or not, and forgets it`() {
        store.save("secretariat@example.com", home)
        store.save("admin@example.com", Departure("Lieu-dit inconnu 74000 Annecy", null))

        assertEquals(home, store.find("secretariat@example.com"))
        assertEquals(Departure("Lieu-dit inconnu 74000 Annecy", null), store.find("admin@example.com"))

        store.save("admin@example.com", home)
        assertEquals(home, store.find("admin@example.com"))
        store.save("admin@example.com", null)
        assertNull(store.find("admin@example.com"))
        assertEquals(home, store.find("secretariat@example.com"))
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
