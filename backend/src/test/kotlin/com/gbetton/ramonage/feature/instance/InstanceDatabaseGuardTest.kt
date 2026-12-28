package com.gbetton.ramonage.feature.instance

import com.gbetton.ramonage.RamonageApplication
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.web.server.context.WebServerInitializedEvent
import org.springframework.context.ApplicationListener
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class InstanceDatabaseGuardTest(
    @Autowired private val jdbcClient: JdbcClient,
) {
    @Test
    fun `the database remembers the instance it was started with`() {
        // The application context started as the test instance.
        assertEquals("test", jdbcClient.sql("SELECT id FROM instance").query(String::class.java).single())
    }

    @Test
    fun `an application of the other instance refuses the database`() {
        val production = InstanceProperties(InstanceId.PRODUCTION, "admin@example.com")

        val error = assertThrows<IllegalStateException> { InstanceDatabaseGuard(jdbcClient, production).verify() }

        assertEquals(
            "This database belongs to the test instance, but this application serves the production instance: " +
                "check SPRING_PROFILES_ACTIVE and SPRING_DATASOURCE_URL.",
            error.message,
        )
    }

    @Test
    fun `an application of the same instance accepts the database`() {
        val test = InstanceProperties(InstanceId.TEST, "admin@example.com")

        InstanceDatabaseGuard(jdbcClient, test).verify()
    }

    @Test
    fun `an application of the other instance stops before serving any request`() {
        var webServerStarted = false

        assertThrows<IllegalStateException> {
            SpringApplicationBuilder(RamonageApplication::class.java)
                .profiles("production")
                .properties(
                    "server.port=0",
                    "spring.docker.compose.enabled=false",
                    "spring.datasource.url=${postgres.jdbcUrl}",
                    "spring.datasource.username=${postgres.username}",
                    "spring.datasource.password=${postgres.password}",
                ).listeners(ApplicationListener<WebServerInitializedEvent> { webServerStarted = true })
                // Required in production, which would stop before the check of the database without it.
                .run("--ramonage.email.send=true", "--ramonage.email.site-url=https://ramonage.example.com")
                .close()
        }
        assertFalse(webServerStarted)
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
