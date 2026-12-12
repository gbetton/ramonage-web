package com.gbetton.ramonage.feature.absence

import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** A time slot of a day, which ends after it starts. */
data class AbsenceSlot(
    val start: LocalTime,
    val end: LocalTime,
)

/** The details of an absence, valid and in their stored form: a whole day when [slot] is null. */
data class AbsenceFields(
    val date: LocalDate,
    val slot: AbsenceSlot?,
    val text: String?,
)

data class StoredAbsence(
    val id: UUID,
    val fields: AbsenceFields,
)

/** Where the absences are kept. */
interface AbsenceStore {
    /**
     * The absences from [from], included, to [to], excluded, or every one from [from] on when [to] is null; sorted by
     * day, then by start, whole days first.
     */
    fun findBetween(
        from: LocalDate,
        to: LocalDate?,
    ): List<StoredAbsence>

    fun insert(
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence

    /** Replaces the details of the absence, and returns it, or null if it is not there. */
    fun update(
        id: UUID,
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence?

    /** Removes the absence, and tells whether it was there. */
    fun delete(id: UUID): Boolean
}
