package com.gbetton.ramonage.feature.admin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcAdminStoreTest(
    @Autowired private val store: JdbcAdminStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @BeforeEach
    fun emptyTheTable() {
        jdbcClient.sql("DELETE FROM admin").update()
    }

    @Test
    fun `keeps the administrators in the order they were added`() {
        store.insert("secretariat@example.com", "Secrétariat", addedBy = "admin@example.com")
        store.insert("alex@example.com", null, addedBy = "admin@example.com")

        val admins = store.findAll()

        assertEquals(listOf("secretariat@example.com", "alex@example.com"), admins.map { it.email })
        assertEquals("Secrétariat", admins[0].name)
        assertNull(admins[1].name)
        assertEquals("admin@example.com", admins[0].addedBy)
        assertTrue(store.exists("secretariat@example.com"))
        assertFalse(store.exists("guest@example.com"))
    }

    @Test
    fun `does not add the same address twice`() {
        val first = store.insert("secretariat@example.com", "Secrétariat", addedBy = "admin@example.com")

        assertEquals("secretariat@example.com", first?.email)
        assertNull(store.insert("secretariat@example.com", "Autre", addedBy = "admin@example.com"))
        assertEquals("Secrétariat", store.findAll().single().name)
    }

    @Test
    fun `changes the name of an administrator`() {
        store.insert("secretariat@example.com", "Secrétariat", addedBy = "admin@example.com")

        assertEquals("Accueil", store.updateName("secretariat@example.com", "Accueil")?.name)
        assertEquals("Accueil", store.findAll().single().name)
        assertNull(store.updateName("secretariat@example.com", null)?.name)
        assertNull(store.findAll().single().name)
        assertNull(store.updateName("guest@example.com", "Invité"))
    }

    @Test
    fun `removes an administrator`() {
        store.insert("secretariat@example.com", null, addedBy = "admin@example.com")

        assertTrue(store.delete("secretariat@example.com"))
        assertFalse(store.delete("secretariat@example.com"))
        assertFalse(store.exists("secretariat@example.com"))
    }

    @Test
    fun `refuses an address in upper case`() {
        assertThrows<DataIntegrityViolationException> {
            store.insert("Secretariat@example.com", null, addedBy = "admin@example.com")
        }
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
