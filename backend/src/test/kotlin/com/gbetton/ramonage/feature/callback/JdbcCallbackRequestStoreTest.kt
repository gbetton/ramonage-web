package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.feature.services.ServiceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.sql.ResultSet

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcCallbackRequestStoreTest(
    @Autowired private val store: JdbcCallbackRequestStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Test
    fun `keeps every request, even repeated, with the time it was sent`() {
        store.insert(REQUEST)
        store.insert(REQUEST)

        val stored =
            jdbcClient
                .sql(
                    """
                    SELECT services, last_name, first_name, phone, town, sent_at > now() - INTERVAL '1 minute' AS recent
                    FROM callback_request
                    """.trimIndent(),
                ).query { rs, _ ->
                    assertTrue(rs.getBoolean("recent"))
                    CallbackRequest(
                        services = servicesOf(rs),
                        lastName = rs.getString("last_name"),
                        firstName = rs.getString("first_name"),
                        phone = rs.getString("phone"),
                        town = rs.getString("town"),
                    )
                }.list()
        assertEquals(listOf(REQUEST, REQUEST), stored)
    }

    @Test
    fun `refuses a request without a service`() {
        assertThrows<DataIntegrityViolationException> { store.insert(REQUEST.copy(services = emptySet())) }
    }

    @Suppress("UNCHECKED_CAST") // A TEXT[] column is read as an array of strings.
    private fun servicesOf(row: ResultSet): Set<ServiceKind> =
        (row.getArray("services").array as Array<String>).mapTo(mutableSetOf(), ServiceKind::of)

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
