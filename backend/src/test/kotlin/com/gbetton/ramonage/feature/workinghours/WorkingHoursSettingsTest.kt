package com.gbetton.ramonage.feature.workinghours

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalTime

class WorkingHoursSettingsTest {
    private val store = InMemoryWorkingHoursStore()
    private val settings = WorkingHoursSettings(store)

    private fun hours(
        morningStart: String,
        morningEnd: String,
        afternoonStart: String,
        afternoonEnd: String,
    ) = WorkingHours(
        morning = WorkPeriod(LocalTime.parse(morningStart), LocalTime.parse(morningEnd)),
        afternoon = WorkPeriod(LocalTime.parse(afternoonStart), LocalTime.parse(afternoonEnd)),
    )

    @Test
    fun `gives 8 to 12 and 13 to 18 until they are changed`() {
        assertEquals(hours("08:00", "12:00", "13:00", "18:00"), settings.get())
    }

    @Test
    fun `changes the working hours, on behalf of an administrator`() {
        val changed = hours("07:30", "12:00", "12:00", "22:00")

        assertEquals(changed, settings.change(changed, by = "admin@example.com"))

        assertEquals(changed, settings.get())
        assertEquals("admin@example.com", store.updatedBy)
    }

    @ParameterizedTest(name = "{0}-{1}, {2}-{3}: {4}")
    @CsvSource(
        "05:30, 12:00, 13:00, 18:00, time",
        "08:00, 12:00, 13:00, 22:30, time",
        "08:15, 12:00, 13:00, 18:00, time",
        "12:00, 12:00, 13:00, 18:00, period",
        "08:00, 12:00, 18:00, 13:00, period",
        "08:00, 13:30, 13:00, 18:00, overlap",
    )
    fun `refuses invalid working hours`(
        morningStart: String,
        morningEnd: String,
        afternoonStart: String,
        afternoonEnd: String,
        reason: String,
    ) {
        val error =
            assertThrows<InvalidWorkingHoursException> {
                settings.change(hours(morningStart, morningEnd, afternoonStart, afternoonEnd), by = "admin@example.com")
            }

        assertEquals(reason, error.message)
        assertEquals(hours("08:00", "12:00", "13:00", "18:00"), settings.get())
    }

    @Test
    fun `reads the times of the API`() {
        assertEquals(LocalTime.of(13, 30), WorkingHoursSettings.parseTime("13:30"))
        for (text in listOf("8:00", "08:15", "08:00:00", "24:00", "")) {
            assertThrows<InvalidWorkingHoursException>(text) { WorkingHoursSettings.parseTime(text) }
        }
    }
}
