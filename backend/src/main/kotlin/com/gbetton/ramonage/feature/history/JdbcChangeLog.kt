package com.gbetton.ramonage.feature.history

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcChangeLog(
    private val jdbcClient: JdbcClient,
) : ChangeLog {
    override fun add(change: Change): Long {
        val id =
            jdbcClient
                .sql(
                    """
                    INSERT INTO change_log (subject, record_id, customer_name, action, changed_fields, starts_at,
                        duration_minutes, previous_starts_at, previous_duration_minutes, done_by)
                    VALUES (:subject, :recordId, :customerName, :action, :changedFields, :startsAt, :durationMinutes,
                        :previousStartsAt, :previousDurationMinutes, :by)
                    RETURNING id
                    """.trimIndent(),
                ).param("subject", change.subject.value)
                .param("recordId", change.recordId)
                .param("customerName", change.customerName)
                .param("action", change.action.value)
                // In the order of the enum, so that the same fields are always stored the same way.
                .param(
                    "changedFields",
                    change.changedFields
                        .sorted()
                        .map { it.value }
                        .toTypedArray(),
                ).param("startsAt", change.time?.startsAt?.atUtc())
                .param("durationMinutes", change.time?.durationMinutes)
                .param("previousStartsAt", change.previousTime?.startsAt?.atUtc())
                .param("previousDurationMinutes", change.previousTime?.durationMinutes)
                .param("by", change.by)
                .query(Long::class.java)
                .single()
        jdbcClient
            .sql("DELETE FROM change_log WHERE done_at < now() - :retention * interval '1 day'")
            .param("retention", ChangeLog.RETENTION.toDays())
            .update()
        return id
    }

    /**
     * The changes, each with the latest synchronization that sent it, and the synchronizations sent without a change,
     * merged by date.
     */
    override fun latest(limit: Int): List<HistoryEntry> =
        jdbcClient
            .sql(
                """
                (SELECT 'change-' || c.id AS key, c.subject, c.record_id, c.customer_name, c.action, c.changed_fields,
                    c.starts_at, c.duration_minutes, c.previous_starts_at, c.previous_duration_minutes,
                    s.id IS NOT NULL AS synced, s.failure, c.done_by, c.done_at, c.id
                FROM change_log c
                LEFT JOIN LATERAL (
                    SELECT id, failure FROM contact_sync WHERE change_id = c.id ORDER BY done_at DESC, id DESC LIMIT 1
                ) s ON true
                ORDER BY c.done_at DESC, c.id DESC LIMIT :limit)
                UNION ALL
                (SELECT 'sync-' || id, 'customer', customer_id, customer_name, action, '{}'::TEXT[],
                    NULL::TIMESTAMPTZ, NULL::INTEGER, NULL::TIMESTAMPTZ, NULL::INTEGER,
                    true, failure, done_by, done_at, id
                FROM contact_sync WHERE change_id IS NULL
                ORDER BY done_at DESC, id DESC LIMIT :limit)
                ORDER BY done_at DESC, id DESC LIMIT :limit
                """.trimIndent(),
            ).param("limit", limit)
            .query { rs, _ -> rs.toEntry() }
            .list()

    private fun ResultSet.toEntry() =
        HistoryEntry(
            id = getString("key"),
            change =
                Change(
                    subject = ChangeSubject.entries.single { it.value == getString("subject") },
                    recordId = getObject("record_id", UUID::class.java),
                    customerName = getString("customer_name"),
                    action = ChangeAction.entries.single { it.value == getString("action") },
                    changedFields =
                        values("changed_fields").mapTo(sortedSetOf()) { stored ->
                            ChangedField.entries.single { it.value == stored }
                        },
                    time = time("starts_at", "duration_minutes"),
                    previousTime = time("previous_starts_at", "previous_duration_minutes"),
                    by = getString("done_by"),
                ),
            doneAt = getObject("done_at", OffsetDateTime::class.java).toInstant(),
            sync =
                when {
                    !getBoolean("synced") -> null
                    getString("failure") == null -> SyncResult.SUCCEEDED
                    else -> SyncResult.FAILED
                },
        )

    private fun ResultSet.time(
        startsAt: String,
        durationMinutes: String,
    ): AppointmentTime? =
        getObject(startsAt, OffsetDateTime::class.java)?.let {
            AppointmentTime(it.toInstant(), getInt(durationMinutes))
        }

    @Suppress("UNCHECKED_CAST") // A TEXT[] column is read as an array of strings.
    private fun ResultSet.values(column: String): List<String> = (getArray(column).array as Array<String>).toList()

    private fun Instant.atUtc() = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)
}
