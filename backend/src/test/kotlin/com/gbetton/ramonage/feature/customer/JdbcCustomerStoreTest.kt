package com.gbetton.ramonage.feature.customer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCustomerStoreTest(
    @Autowired private val store: JdbcCustomerStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private fun customer(
        firstName: String?,
        lastName: String,
    ) = CustomerFields(
        firstName = firstName,
        lastName = lastName,
        phone = "06 12 34 56 78",
        email = null,
        address = "12 Rue des Lilas 74000 Annecy",
        notes = null,
    )

    @BeforeEach
    fun emptyTheTable() {
        jdbcClient.sql("DELETE FROM customer").update()
    }

    @Test
    @Transactional // Keeps SET LOCAL and EXPLAIN on the same connection, and rolls the setting back.
    fun `reads the list in the order of an index, without sorting`() {
        // The table is too small for the planner to prefer an index: forbid the full scan to see whether one fits.
        jdbcClient.sql("SET LOCAL enable_seqscan = off").update()
        val plan =
            jdbcClient
                .sql("EXPLAIN ${JdbcCustomerStore.FIND_ALL}")
                .query(String::class.java)
                .list()
                .joinToString("\n")

        assertTrue(plan.contains("Index Scan using customer_list_order"), plan)
        assertFalse(plan.contains("Sort"), plan)
    }

    @Test
    fun `keeps every field`() {
        val fields =
            CustomerFields(
                firstName = "Camille",
                lastName = "Durand",
                phone = "+33 6 12 34 56 78",
                email = "camille.durand@example.com",
                address = "12 Rue des Lilas 74000 Annecy",
                notes = "Accès par le portail arrière.",
            )

        val stored = store.insert(fields, by = "admin@example.com")

        assertEquals(fields, stored.fields)
        assertEquals(listOf(stored), store.findAll())
    }

    @Test
    fun `sorts the customers by name, ignoring the case`() {
        store.insert(customer("Paul", "lefèvre"), by = "admin@example.com")
        store.insert(customer("Élise", "Martin"), by = "admin@example.com")
        store.insert(customer("Camille", "Durand"), by = "admin@example.com")
        store.insert(customer("Alex", "Durand"), by = "admin@example.com")

        assertEquals(
            listOf("Alex Durand", "Camille Durand", "Paul lefèvre", "Élise Martin"),
            store.findAll().map { "${it.fields.firstName} ${it.fields.lastName}" },
        )
    }

    @Test
    fun `changes the details of a customer and remembers when`() {
        val stored = store.insert(customer("Camille", "Durand"), by = "admin@example.com")

        val updated = store.update(stored.id, customer(null, "Durand-Martin"), by = "secretariat@example.com")

        assertEquals("Durand-Martin", updated?.fields?.lastName)
        assertNull(updated?.fields?.firstName)
        assertEquals(stored.createdAt, updated?.createdAt)
        assertTrue(updated!!.updatedAt >= stored.updatedAt)
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM customer").query(String::class.java).single(),
        )
        assertNull(store.update(UUID.randomUUID(), customer("Camille", "Durand"), by = "admin@example.com"))
    }

    @Test
    fun `deletes a customer`() {
        val stored = store.insert(customer("Camille", "Durand"), by = "admin@example.com")

        assertEquals(stored, store.delete(stored.id))
        assertNull(store.delete(stored.id))
        assertTrue(store.findAll().isEmpty())
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
