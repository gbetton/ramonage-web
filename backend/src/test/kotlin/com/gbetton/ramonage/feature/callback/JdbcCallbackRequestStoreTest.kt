package com.gbetton.ramonage.feature.callback

import org.junit.jupiter.api.Assertions.assertEquals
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
class JdbcCallbackRequestStoreTest(
    @Autowired private val store: JdbcCallbackRequestStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Test
    fun `keeps every request, even repeated, with the time it was sent`() {
        val request =
            CallbackRequest(lastName = "Durand", firstName = "Camille", phone = "06 39 98 45 67", town = "Annecy")

        store.insert(request)
        store.insert(request)

        val stored =
            jdbcClient
                .sql(
                    """
                    SELECT last_name, first_name, phone, town, sent_at > now() - INTERVAL '1 minute' AS recent
                    FROM callback_request
                    """.trimIndent(),
                ).query { rs, _ ->
                    assertTrue(rs.getBoolean("recent"))
                    CallbackRequest(
                        lastName = rs.getString("last_name"),
                        firstName = rs.getString("first_name"),
                        phone = rs.getString("phone"),
                        town = rs.getString("town"),
                    )
                }.list()
        assertEquals(listOf(request, request), stored)
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
