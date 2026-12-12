package com.gbetton.ramonage.feature.absence

import java.time.LocalDate
import java.util.UUID

/** Keeps the absences in memory, sorted as the database sorts them. */
class InMemoryAbsenceStore : AbsenceStore {
    private val absences = linkedMapOf<UUID, AbsenceFields>()

    override fun findBetween(
        from: LocalDate,
        to: LocalDate?,
    ): List<StoredAbsence> =
        absences
            .filter { (_, fields) -> !fields.date.isBefore(from) && (to == null || fields.date.isBefore(to)) }
            .map { (id, fields) -> StoredAbsence(id, fields) }
            .sortedWith(compareBy({ it.fields.date }, { it.fields.slot?.start }, { it.fields.slot?.end }))

    override fun insert(
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence {
        val id = UUID.randomUUID()
        absences[id] = fields
        return StoredAbsence(id, fields)
    }

    override fun update(
        id: UUID,
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence? {
        if (id !in absences) return null
        absences[id] = fields
        return StoredAbsence(id, fields)
    }

    override fun delete(id: UUID): Boolean = absences.remove(id) != null
}
