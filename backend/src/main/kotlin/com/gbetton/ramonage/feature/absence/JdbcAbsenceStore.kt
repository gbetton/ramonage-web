package com.gbetton.ramonage.feature.absence

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Repository
class JdbcAbsenceStore(
    private val jdbcClient: JdbcClient,
) : AbsenceStore {
    override fun findBetween(
        from: LocalDate,
        to: LocalDate?,
    ): List<StoredAbsence> =
        jdbcClient
            .sql(
                """
                $SELECT WHERE day >= :from AND (CAST(:to AS DATE) IS NULL OR day < :to)
                ORDER BY day, start_time NULLS FIRST, end_time, id
                """.trimIndent(),
            ).param("from", from)
            .param("to", to)
            .query { rs, _ -> rs.toStoredAbsence() }
            .list()

    override fun insert(
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence {
        val id = UUID.randomUUID()
        jdbcClient
            .sql(
                """
                INSERT INTO absence (id, day, start_time, end_time, text, created_by, updated_by)
                VALUES (:id, :day, :start, :end, :text, :by, :by)
                """.trimIndent(),
            ).param("id", id)
            .fields(fields)
            .param("by", by)
            .update()
        return checkNotNull(find(id))
    }

    override fun update(
        id: UUID,
        fields: AbsenceFields,
        by: String,
    ): StoredAbsence? {
        val updated =
            jdbcClient
                .sql(
                    """
                    UPDATE absence SET day = :day, start_time = :start, end_time = :end, text = :text,
                        updated_by = :by, updated_at = now()
                    WHERE id = :id
                    """.trimIndent(),
                ).param("id", id)
                .fields(fields)
                .param("by", by)
                .update()
        return if (updated == 0) null else find(id)
    }

    override fun delete(id: UUID): Boolean =
        jdbcClient.sql("DELETE FROM absence WHERE id = :id").param("id", id).update() > 0

    private fun find(id: UUID): StoredAbsence? =
        jdbcClient
            .sql("$SELECT WHERE id = :id")
            .param("id", id)
            .query { rs, _ -> rs.toStoredAbsence() }
            .optional()
            .orElse(null)
}

private const val SELECT = "SELECT id, day, start_time, end_time, text FROM absence"

private fun ResultSet.toStoredAbsence(): StoredAbsence {
    val start = getObject("start_time", LocalTime::class.java)
    val end = getObject("end_time", LocalTime::class.java)
    return StoredAbsence(
        id = getObject("id", UUID::class.java),
        fields =
            AbsenceFields(
                date = getObject("day", LocalDate::class.java),
                slot = if (start != null && end != null) AbsenceSlot(start, end) else null,
                text = getString("text"),
            ),
    )
}

private fun JdbcClient.StatementSpec.fields(fields: AbsenceFields) =
    param("day", fields.date)
        .param("start", fields.slot?.start)
        .param("end", fields.slot?.end)
        .param("text", fields.text)
