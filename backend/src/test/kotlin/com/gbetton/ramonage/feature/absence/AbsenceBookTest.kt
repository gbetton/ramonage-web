package com.gbetton.ramonage.feature.absence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

class AbsenceBookTest {
    private val book = AbsenceBook(InMemoryAbsenceStore())
    private val day = LocalDate.of(2026, 12, 10)

    @Test
    fun `keeps a whole day without times`() {
        assertNull(book.validate(AbsenceInput(day, start = null, end = null, text = "Congés")).slot)
    }

    @Test
    fun `keeps a slot of the day`() {
        val fields = book.validate(AbsenceInput(day, "10:30", "11:30", "Formation"))

        assertEquals(AbsenceSlot(LocalTime.of(10, 30), LocalTime.of(11, 30)), fields.slot)
        assertEquals("Formation", fields.text)
    }

    @Test
    fun `trims the text, and drops it when empty`() {
        assertEquals("Formation", book.validate(AbsenceInput(day, null, null, "  Formation ")).text)
        assertNull(book.validate(AbsenceInput(day, null, null, "   ")).text)
    }

    @Test
    fun `refuses a slot with only a start or an end`() {
        assertThrows<InvalidAbsenceException> { book.validate(AbsenceInput(day, "10:30", null, null)) }
        assertThrows<InvalidAbsenceException> { book.validate(AbsenceInput(day, null, "11:30", null)) }
    }

    @Test
    fun `refuses a slot that does not end after it starts`() {
        assertThrows<InvalidAbsenceException> { book.validate(AbsenceInput(day, "11:30", "11:30", null)) }
        assertThrows<InvalidAbsenceException> { book.validate(AbsenceInput(day, "12:00", "11:30", null)) }
    }

    @Test
    fun `refuses a time outside the half hours of the working hours`() {
        listOf("10:15", "05:30", "22:30", "24:00", "9:30").forEach { time ->
            assertThrows<InvalidAbsenceException>(time) { book.validate(AbsenceInput(day, time, "23:00", null)) }
        }
    }

    @Test
    fun `refuses a text too long`() {
        book.validate(AbsenceInput(day, null, null, "a".repeat(200)))
        assertThrows<InvalidAbsenceException> { book.validate(AbsenceInput(day, null, null, "a".repeat(201))) }
    }

    @Test
    fun `refuses a period that does not end after it starts`() {
        assertThrows<InvalidAbsenceException> { book.between(day, day) }
    }

    @Test
    fun `tells an unknown absence`() {
        assertThrows<UnknownAbsenceException> {
            book.update(UUID.randomUUID(), AbsenceInput(day, null, null, null), "admin@example.com")
        }
        assertThrows<UnknownAbsenceException> { book.delete(UUID.randomUUID()) }
    }
}
