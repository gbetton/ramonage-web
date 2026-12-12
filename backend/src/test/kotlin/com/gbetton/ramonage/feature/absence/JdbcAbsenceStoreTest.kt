package com.gbetton.ramonage.feature.absence

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

// Skipped on machines without Docker; CI always runs it.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class JdbcAbsenceStoreTest(
    @Autowired private val store: JdbcAbsenceStore,
    @Autowired private val jdbcClient: JdbcClient,
) {
    private val training =
        AbsenceFields(LocalDate.of(2026, 12, 10), AbsenceSlot(LocalTime.of(10, 30), LocalTime.of(11, 30)), "Formation")
    private val wholeDay = AbsenceFields(LocalDate.of(2026, 12, 10), null, "Congés")

    @AfterEach
    fun deleteTheAbsences() {
        jdbcClient.sql("DELETE FROM absence").update()
    }

    @Test
    fun `adds an absence and who added it`() {
        val stored = store.insert(training, by = "admin@example.com")

        assertEquals(training, stored.fields)
        assertEquals(listOf(stored), store.findBetween(LocalDate.of(2026, 12, 1), null))
        assertEquals(
            "admin@example.com",
            jdbcClient.sql("SELECT created_by FROM absence").query(String::class.java).single(),
        )
    }

    @Test
    fun `lists the absences of a period, the whole days first`() {
        val slot = store.insert(training, "admin@example.com")
        val day = store.insert(wholeDay, "admin@example.com")
        store.insert(training.copy(date = LocalDate.of(2027, 1, 4)), "admin@example.com")
        store.insert(training.copy(date = LocalDate.of(2026, 11, 30)), "admin@example.com")

        assertEquals(
            listOf(day.id, slot.id),
            store.findBetween(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)).map { it.id },
        )
        assertEquals(3, store.findBetween(LocalDate.of(2026, 12, 1), null).size)
    }

    @Test
    fun `changes an absence and who changed it`() {
        val stored = store.insert(training, "admin@example.com")

        val changed = store.update(stored.id, wholeDay, "secretariat@example.com")

        assertEquals(wholeDay, changed?.fields)
        assertEquals(
            "secretariat@example.com",
            jdbcClient.sql("SELECT updated_by FROM absence").query(String::class.java).single(),
        )
        assertNull(store.update(UUID.randomUUID(), wholeDay, "admin@example.com"))
    }

    @Test
    fun `deletes an absence`() {
        val stored = store.insert(training, "admin@example.com")

        assertTrue(store.delete(stored.id))
        assertFalse(store.delete(stored.id))
        assertEquals(emptyList<StoredAbsence>(), store.findBetween(LocalDate.of(2026, 1, 1), null))
    }

    @Test
    fun `refuses a slot that does not end after it starts`() {
        assertThrows<DataIntegrityViolationException> {
            store.insert(
                training.copy(slot = AbsenceSlot(LocalTime.of(11, 30), LocalTime.of(10, 30))),
                "admin@example.com",
            )
        }
    }

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:18")
    }
}
