package com.gbetton.ramonage.feature.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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
class JdbcGoogleAccountStoreTest(
    @Autowired private val store: JdbcGoogleAccountStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    @BeforeEach
    fun forgetTheAccount() {
        jdbcClient.sql("DELETE FROM google_contacts_account").update()
    }

    @Test
    fun `keeps the connected account`() {
        store.save("ramonage@example.com", "1//refresh-token", by = "admin@example.com")

        val account = store.find()
        assertEquals("ramonage@example.com", account?.email)
        assertEquals("1//refresh-token", account?.refreshToken)
        assertEquals("admin@example.com", account?.connectedBy)
    }

    @Test
    fun `tells an account connected before it was asked for every permission, until it connects again`() {
        store.save("ramonage@example.com", "1//refresh-token", by = "admin@example.com")
        jdbcClient
            .sql(
                "UPDATE google_contacts_account " +
                    "SET calendar_granted = DEFAULT, email_granted = DEFAULT, drive_granted = DEFAULT",
            ).update()
        assertEquals(false, store.find()?.calendarGranted)
        assertEquals(false, store.find()?.emailGranted)
        assertEquals(false, store.find()?.driveGranted)

        store.save("ramonage@example.com", "1//refresh-token", by = "admin@example.com")

        assertEquals(true, store.find()?.calendarGranted)
        assertEquals(true, store.find()?.emailGranted)
        assertEquals(true, store.find()?.driveGranted)
    }

    @Test
    fun `keeps the refresh token encrypted`() {
        store.save("ramonage@example.com", "1//refresh-token", by = "admin@example.com")

        val stored =
            jdbcClient
                .sql(
                    "SELECT refresh_token FROM google_contacts_account",
                ).query(String::class.java)
                .single()
        assertFalse(stored.contains("refresh"))
    }

    @Test
    fun `keeps one account, the last connected`() {
        store.save("ramonage@example.com", "1//first", by = "admin@example.com")
        store.save("ramonage@example.com", "1//second", by = "secretariat@example.com")

        assertEquals("1//second", store.find()?.refreshToken)
        assertEquals("secretariat@example.com", store.find()?.connectedBy)
        assertEquals(1, jdbcClient.sql("SELECT count(*) FROM google_contacts_account").query(Int::class.java).single())
    }

    @Test
    fun `forgets the account`() {
        val account = store.save("ramonage@example.com", "1//refresh-token", by = "admin@example.com")

        store.delete(account)

        assertNull(store.find())
    }

    @Test
    fun `keeps a connection made after the account to forget`() {
        val old = store.save("ramonage@example.com", "1//old", by = "admin@example.com")
        store.save("ramonage@example.com", "1//new", by = "admin@example.com")

        store.delete(old)

        assertEquals("1//new", store.find()?.refreshToken)
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
