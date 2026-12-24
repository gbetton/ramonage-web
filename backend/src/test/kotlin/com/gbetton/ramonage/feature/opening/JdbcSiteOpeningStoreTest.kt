package com.gbetton.ramonage.feature.opening

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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
class JdbcSiteOpeningStoreTest(
    @Autowired private val store: JdbcSiteOpeningStore,
    @Autowired private val publicSite: StoredPublicSite,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Test
    fun `starts closed, then keeps the opening and who changed it, until it is closed again`() {
        assertFalse(publicSite.isOpen())

        store.save(SiteOpening(publicSite = true), by = "admin@example.com")

        assertTrue(publicSite.isOpen())
        assertEquals(
            "admin@example.com",
            jdbcClient.sql("SELECT updated_by FROM site_opening").query(String::class.java).single(),
        )

        store.save(SiteOpening(publicSite = false), by = "admin@example.com")

        assertFalse(publicSite.isOpen())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
