package com.gbetton.ramonage.feature.phone

import com.gbetton.ramonage.feature.admin.AdminDirectory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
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
class JdbcPhoneStoreTest(
    @Autowired private val phones: PhoneStore,
    @Autowired private val admins: AdminDirectory,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @BeforeEach
    fun forgetPhones() {
        jdbcClient.sql("DELETE FROM admin_phone").update()
    }

    /** The administrator of each phone. */
    private fun registered(): Map<String, String> =
        jdbcClient
            .sql("SELECT installation_id, admin_email FROM admin_phone")
            .query { rs, _ -> rs.getString("installation_id") to rs.getString("admin_email") }
            .list()
            .toMap()

    @Test
    fun `keeps a phone once, for the last administrator who registered it`() {
        phones.register("phone-1", "admin@example.com")
        phones.register("phone-1", "admin@example.com")
        phones.register("phone-2", "admin@example.com")
        assertEquals(mapOf("phone-1" to "admin@example.com", "phone-2" to "admin@example.com"), registered())

        phones.register("phone-1", "alex@example.com")
        assertEquals(mapOf("phone-1" to "alex@example.com", "phone-2" to "admin@example.com"), registered())
    }

    @Test
    fun `removes a phone for its own administrator only`() {
        phones.register("phone-1", "admin@example.com")

        phones.remove("phone-1", "alex@example.com")
        assertEquals(setOf("phone-1"), registered().keys)

        phones.remove("phone-1", "admin@example.com")
        phones.remove("phone-1", "admin@example.com")
        assertEquals(emptySet<String>(), registered().keys)
    }

    @Test
    fun `removes the phones of an administrator with their access`() {
        admins.add("alex@example.com", name = null, addedBy = "admin@example.com")
        phones.register("phone-1", "alex@example.com")
        phones.register("phone-2", "admin@example.com")

        admins.remove("alex@example.com", removedBy = "admin@example.com")

        assertEquals(setOf("phone-2"), registered().keys)
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
