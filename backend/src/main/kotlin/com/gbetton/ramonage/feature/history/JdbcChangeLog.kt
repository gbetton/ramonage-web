package com.gbetton.ramonage.feature.history

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcChangeLog(
    private val jdbcClient: JdbcClient,
) : ChangeLog {
    override fun add(change: Change): Long =
        jdbcClient
            .sql(
                """
                INSERT INTO change_log (subject, record_id, customer_id, customer_name, action, changed_fields,
                    starts_at, duration_minutes, previous_starts_at, previous_duration_minutes, done_by)
                VALUES (:subject, :recordId, :customerId, :customerName, :action, :changedFields, :startsAt,
                    :durationMinutes, :previousStartsAt, :previousDurationMinutes, :by)
                RETURNING id
                """.trimIndent(),
            ).param("subject", change.subject.value)
            .param("recordId", change.recordId)
            .param("customerId", change.customerId)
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

    override fun find(id: Long): Change? =
        jdbcClient
            .sql(
                """
                SELECT subject, record_id, customer_id, customer_name, action, changed_fields, starts_at,
                    duration_minutes, previous_starts_at, previous_duration_minutes, done_by
                FROM change_log WHERE id = :id
                """.trimIndent(),
            ).param("id", id)
            .query { rs, _ -> rs.toChange() }
            .optional()
            .orElse(null)

    @Transactional
    override fun forgetNameOf(customerId: UUID) {
        listOf("change_log", "contact_sync", "calendar_sync").forEach { table ->
            jdbcClient
                .sql(
                    "UPDATE $table SET customer_name = :forgotten " +
                        "WHERE customer_id = :id AND customer_name <> :forgotten",
                ).param("forgotten", FORGOTTEN_NAME)
                .param("id", customerId)
                .update()
        }
    }

    override fun forgetOld() {
        jdbcClient
            .sql("DELETE FROM change_log WHERE done_at < now() - :retention * interval '1 day'")
            .param("retention", ChangeLog.RETENTION.toDays())
            .update()
    }

    /**
     * The changes, each with the latest synchronization that sent it, and the synchronizations sent without a change,
     * merged by date, then filtered.
     */
    override fun latest(
        limit: Int,
        filter: HistoryFilter,
    ): List<HistoryEntry> {
        val conditions = mutableListOf<String>()
        val params = mutableMapOf<String, Any>("limit" to limit)

        fun where(
            condition: String,
            vararg values: Pair<String, Any>,
        ) {
            conditions += condition
            params += values
        }
        filter.from?.let { where("e.done_at >= :from", "from" to it.atUtc()) }
        filter.until?.let { where("e.done_at < :until", "until" to it.atUtc()) }
        filter.subject?.let { where("e.subject = :subject", "subject" to it.value) }
        filter.customer?.let { where("e.customer_name ILIKE :customer", "customer" to it.containing()) }
        if (filter.customerDeleted) {
            where("e.customer_name = :forgotten AND e.customer_id IS NOT NULL", "forgotten" to FORGOTTEN_NAME)
        }
        filter.by?.let { where("e.done_by ILIKE :by", "by" to it.containing()) }
        filter.action?.let { where(it.condition()) }
        filter.sync?.let { where(it.condition()) }
        val whereClause = if (conditions.isEmpty()) "" else "WHERE " + conditions.joinToString(" AND ")

        // Each part filtered and cut on its own, so that it reads only its latest lines from its index.
        fun latestOf(part: String) =
            "(SELECT * FROM ($part) e $whereClause ORDER BY e.done_at DESC, e.id DESC LIMIT :limit)"
        return jdbcClient
            .sql(
                "SELECT * FROM (${latestOf(CHANGES)} UNION ALL ${latestOf(SYNCS_WITHOUT_CHANGE)} " +
                    "UNION ALL ${latestOf(CALENDAR_FAILURES_WITHOUT_CHANGE)}) e " +
                    "ORDER BY e.done_at DESC, e.id DESC LIMIT :limit",
            ).params(params)
            .query { rs, _ -> rs.toEntry() }
            .list()
    }

    override fun suggestions(): HistorySuggestions =
        HistorySuggestions(
            customers = distinct("customer_name"),
            customersDeleted = latest(1, HistoryFilter(customerDeleted = true)).isNotEmpty(),
            admins = distinct("done_by"),
        )

    /** The values of [column] in the changes and the synchronizations, sorted, without the names forgotten. */
    private fun distinct(column: String): List<String> =
        jdbcClient
            .sql(
                "SELECT $column FROM change_log UNION SELECT $column FROM contact_sync UNION " +
                    "SELECT $column FROM calendar_sync WHERE change_id IS NULL ORDER BY 1",
            ).query { rs, _ -> rs.getString(1) }
            .list()
            .filter { it != FORGOTTEN_NAME }

    private fun ResultSet.toEntry() =
        HistoryEntry(
            id = getString("key"),
            change = toChange(),
            doneAt = getObject("done_at", OffsetDateTime::class.java).toInstant(),
            sync =
                when {
                    !getBoolean("synced") -> null
                    getString("failure") == null -> SyncResult.SUCCEEDED
                    else -> SyncResult.FAILED
                },
            retrying = getBoolean("retrying"),
        )

    private fun Instant.atUtc() = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)

    private fun ActionFilter.condition() =
        when (this) {
            ActionFilter.CREATE -> "e.action = 'create'"
            ActionFilter.DELETE -> "e.action = 'delete'"
            ActionFilter.MOVE -> "e.action = 'update' AND $MOVED"
            ActionFilter.UPDATE -> "e.action = 'update' AND NOT $MOVED"
        }

    private companion object {
        // An update that changed the start of an appointment, which the history shows as a move.
        const val MOVED = "(e.subject = 'appointment' AND 'startsAt' = ANY (e.changed_fields))"

        // The changes, each with the latest synchronization that sent it.
        const val CHANGES =
            """
            SELECT 'change-' || c.id AS key, c.subject, c.record_id, c.customer_id, c.customer_name, c.action,
                c.changed_fields, c.starts_at, c.duration_minutes, c.previous_starts_at, c.previous_duration_minutes,
                s.id IS NOT NULL OR g.id IS NOT NULL AS synced, coalesce(s.failure, g.failure) AS failure,
                g.failure IS NOT NULL AND EXISTS (
                    SELECT 1 FROM calendar_sync_queue WHERE appointment_id = g.appointment_id
                ) AS retrying,
                c.done_by, c.done_at, c.id
            FROM change_log c
            LEFT JOIN LATERAL (
                SELECT id, failure FROM contact_sync WHERE change_id = c.id ORDER BY done_at DESC, id DESC LIMIT 1
            ) s ON true
            LEFT JOIN calendar_sync g ON g.change_id = c.id
            """

        // The customers sent to Google Contacts without a change, in the same columns.
        const val SYNCS_WITHOUT_CHANGE =
            """
            SELECT 'sync-' || id AS key, 'customer' AS subject, customer_id AS record_id, customer_id, customer_name,
                action, '{}'::TEXT[] AS changed_fields,
                NULL::TIMESTAMPTZ AS starts_at, NULL::INTEGER AS duration_minutes,
                NULL::TIMESTAMPTZ AS previous_starts_at, NULL::INTEGER AS previous_duration_minutes,
                true AS synced, failure, false AS retrying, done_by, done_at, id
            FROM contact_sync WHERE change_id IS NULL
            """

        // The appointments that could not be sent to Google Calendar without a change, in the same columns: those sent
        // well have nothing to tell.
        const val CALENDAR_FAILURES_WITHOUT_CHANGE =
            """
            SELECT 'calendar-' || g.id AS key, 'appointment' AS subject, g.appointment_id AS record_id,
                g.customer_id, g.customer_name, 'create' AS action, '{}'::TEXT[] AS changed_fields,
                g.starts_at, g.duration_minutes,
                NULL::TIMESTAMPTZ AS previous_starts_at, NULL::INTEGER AS previous_duration_minutes,
                true AS synced, g.failure,
                EXISTS (SELECT 1 FROM calendar_sync_queue WHERE appointment_id = g.appointment_id) AS retrying,
                g.done_by, g.done_at, g.id
            FROM calendar_sync g WHERE g.change_id IS NULL AND g.failure IS NOT NULL
            """
    }
}

private fun SyncFilter.condition() =
    when (this) {
        SyncFilter.SUCCEEDED -> "e.synced AND e.failure IS NULL"
        SyncFilter.FAILED -> "e.failure IS NOT NULL"
        SyncFilter.NONE -> "NOT e.synced"
    }

/** A pattern matching the texts that contain this one, whatever its own `%` and `_`. */
private fun String.containing() = "%" + replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

private fun ResultSet.toChange() =
    Change(
        subject = ChangeSubject.entries.single { it.value == getString("subject") },
        recordId = getObject("record_id", UUID::class.java),
        customerId = getObject("customer_id", UUID::class.java),
        customerName = getString("customer_name"),
        action = ChangeAction.entries.single { it.value == getString("action") },
        changedFields =
            values("changed_fields").mapTo(sortedSetOf()) { stored ->
                ChangedField.entries.single { it.value == stored }
            },
        time = time("starts_at", "duration_minutes"),
        previousTime = time("previous_starts_at", "previous_duration_minutes"),
        by = getString("done_by"),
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
