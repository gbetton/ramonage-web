package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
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
import java.time.Instant

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCallbackRequestStoreTest(
    @Autowired private val store: JdbcCallbackRequestStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @BeforeEach
    fun forgetRequests() {
        jdbcClient.sql("DELETE FROM callback_request").update()
    }

    @Test
    fun `keeps every request, even repeated, with the time it was sent`() {
        val before = Instant.now().minusSeconds(60)
        store.insert(REQUEST)
        store.insert(REQUEST)

        val stored = store.findAll()
        assertEquals(listOf(REQUEST, REQUEST), stored.map { it.request })
        assertEquals(2, stored.distinctBy { it.id }.size)
        assertTrue(stored.all { it.sentAt > before })
    }

    @Test
    fun `lists the oldest request first`() {
        listOf("Second" to 1, "First" to 2, "Third" to 0).forEach { (name, daysAgo) ->
            store.insert(REQUEST.copy(lastName = name))
            jdbcClient
                .sql(
                    """
                    UPDATE callback_request SET sent_at = now() - make_interval(days => :days)
                    WHERE last_name = :name
                    """.trimIndent(),
                ).param("days", daysAgo)
                .param("name", name)
                .update()
        }

        assertEquals(listOf("First", "Second", "Third"), store.findAll().map { it.request.lastName })
    }

    @Test
    fun `refuses a request without a service`() {
        assertThrows<DataIntegrityViolationException> { store.insert(REQUEST.copy(services = emptySet())) }
    }

    companion object {
        val REQUEST =
            CallbackRequest(
                services = setOf(ServiceKind.CHIMNEY_SWEEPING, ServiceKind.ROOF_CLEANING),
                lastName = "Durand",
                firstName = "Camille",
                phone = "06 39 98 45 67",
                town = "Annecy",
            )

        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
