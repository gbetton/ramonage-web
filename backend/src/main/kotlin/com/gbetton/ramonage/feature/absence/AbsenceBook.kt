package com.gbetton.ramonage.feature.absence

import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** The details of an absence, as typed: the start and the end both given, or neither for a whole day. */
data class AbsenceInput(
    val date: LocalDate,
    val start: String?,
    val end: String?,
    val text: String?,
)

/** Manages the absences of the instance: checks their details before storing them. */
@Component
class AbsenceBook(
    private val store: AbsenceStore,
) {
    fun between(
        from: LocalDate,
        to: LocalDate?,
    ): List<StoredAbsence> {
        if (to != null && !from.isBefore(to)) throw InvalidAbsenceException("period")
        return store.findBetween(from, to)
    }

    /** Adds an absence, on behalf of the signed-in administrator [by]. */
    fun create(
        input: AbsenceInput,
        by: String,
    ): StoredAbsence = store.insert(validate(input), by)

    /** Replaces the details of an absence, on behalf of the signed-in administrator [by]. */
    fun update(
        id: UUID,
        input: AbsenceInput,
        by: String,
    ): StoredAbsence = store.update(id, validate(input), by) ?: throw UnknownAbsenceException(id)

    fun delete(id: UUID) {
        if (!store.delete(id)) throw UnknownAbsenceException(id)
    }

    /**
     * Trims the text and drops it when empty. A slot has a start and an end, on the hour or the half hour, as the
     * working hours, and ends after it starts.
     */
    fun validate(input: AbsenceInput): AbsenceFields {
        val text = input.text?.trim()?.takeIf { it.isNotEmpty() }
        if ((text?.length ?: 0) > MAX_TEXT_LENGTH) throw InvalidAbsenceException("text")
        return AbsenceFields(input.date, slotOf(input.start, input.end), text)
    }

    /** The slot from [start] to [end], or null for a whole day, when neither is given. */
    private fun slotOf(
        start: String?,
        end: String?,
    ): AbsenceSlot? {
        if (start == null && end == null) return null
        val slot =
            if (start != null && end != null) AbsenceSlot(parseTime(start), parseTime(end)) else null
        if (slot == null || !slot.start.isBefore(slot.end)) throw InvalidAbsenceException("slot")
        return slot
    }

    private fun parseTime(text: String): LocalTime =
        if (TIME.matches(text)) LocalTime.parse(text) else throw InvalidAbsenceException("time")

    private companion object {
        const val MAX_TEXT_LENGTH = 200

        // The times of the working hours: on the hour or the half hour, from 06:00 to 22:00.
        val TIME = Regex("(0[6-9]|1[0-9]|2[01]):[03]0|22:00")
    }
}

class InvalidAbsenceException(
    fields: String,
) : RuntimeException("Not valid: $fields")

class UnknownAbsenceException(
    id: UUID,
) : RuntimeException("There is no absence $id")
