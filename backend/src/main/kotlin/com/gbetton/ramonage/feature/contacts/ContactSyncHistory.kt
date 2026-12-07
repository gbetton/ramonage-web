package com.gbetton.ramonage.feature.contacts

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** What was asked of Google Contacts for a customer, as stored and exposed by the API. */
enum class SyncAction(
    val value: String,
) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
}

/** A customer change sent to Google Contacts, and what became of it. */
data class SyncOperation(
    val id: Long,
    val customerId: UUID,
    val customerName: String,
    val action: SyncAction,
    /** Null when the change reached Google Contacts. */
    val failure: SyncFailureReason?,
    val doneBy: String,
    val doneAt: Instant,
)

/** The history of the customer changes sent to Google Contacts. */
interface ContactSyncHistory {
    /** Keeps an operation, and forgets those older than [RETENTION]. */
    fun add(
        customerId: UUID,
        customerName: String,
        action: SyncAction,
        failure: SyncFailureReason?,
        by: String,
    )

    /** The [limit] latest operations, the latest first. */
    fun latest(limit: Int): List<SyncOperation>

    /** The latest operation for the customer, or null if there is none. */
    fun last(customerId: UUID): SyncOperation?

    /** When a change last reached Google Contacts, or null if none did. */
    fun lastSuccess(): Instant?

    /** The customers whose latest change since [since] failed, the latest first. */
    fun failingCustomers(since: Instant): List<String>

    companion object {
        /** How long an operation is kept: it holds the name of a customer, who may have been deleted since. */
        val RETENTION: Duration = Duration.ofDays(90)
    }
}

@Repository
class JdbcContactSyncHistory(
    private val jdbcClient: JdbcClient,
) : ContactSyncHistory {
    override fun add(
        customerId: UUID,
        customerName: String,
        action: SyncAction,
        failure: SyncFailureReason?,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO contact_sync (customer_id, customer_name, action, failure, done_by)
                VALUES (:customerId, :customerName, :action, :failure, :by)
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("customerName", customerName)
            .param("action", action.value)
            .param("failure", failure?.value)
            .param("by", by)
            .update()
        jdbcClient
            .sql("DELETE FROM contact_sync WHERE done_at < now() - :retention * interval '1 day'")
            .param("retention", ContactSyncHistory.RETENTION.toDays())
            .update()
    }

    override fun latest(limit: Int): List<SyncOperation> =
        jdbcClient
            .sql(
                """
                SELECT id, customer_id, customer_name, action, failure, done_by, done_at FROM contact_sync
                ORDER BY done_at DESC, id DESC LIMIT :limit
                """.trimIndent(),
            ).param("limit", limit)
            .query { rs, _ -> rs.toOperation() }
            .list()

    override fun last(customerId: UUID): SyncOperation? =
        jdbcClient
            .sql(
                """
                SELECT id, customer_id, customer_name, action, failure, done_by, done_at FROM contact_sync
                WHERE customer_id = :customerId ORDER BY done_at DESC, id DESC LIMIT 1
                """.trimIndent(),
            ).param("customerId", customerId)
            .query { rs, _ -> rs.toOperation() }
            .optional()
            .orElse(null)

    override fun lastSuccess(): Instant? =
        jdbcClient
            .sql("SELECT max(done_at) AS done_at FROM contact_sync WHERE failure IS NULL")
            .query { rs, _ -> rs.getObject("done_at", OffsetDateTime::class.java)?.toInstant() }
            .list()
            .firstOrNull()

    override fun failingCustomers(since: Instant): List<String> =
        jdbcClient
            .sql(
                """
                SELECT customer_name FROM (
                    SELECT DISTINCT ON (customer_id) customer_name, failure, done_at, id FROM contact_sync
                    WHERE done_at >= :since ORDER BY customer_id, done_at DESC, id DESC
                ) AS latest
                WHERE failure IS NOT NULL ORDER BY done_at DESC, id DESC
                """.trimIndent(),
            ).param("since", OffsetDateTime.ofInstant(since, ZoneOffset.UTC))
            .query { rs, _ -> rs.getString("customer_name") }
            .list()

    private fun ResultSet.toOperation() =
        SyncOperation(
            id = getLong("id"),
            customerId = getObject("customer_id", UUID::class.java),
            customerName = getString("customer_name"),
            action = SyncAction.entries.single { it.value == getString("action") },
            failure = getString("failure")?.let { stored -> SyncFailureReason.entries.single { it.value == stored } },
            doneBy = getString("done_by"),
            doneAt = getObject("done_at", OffsetDateTime::class.java).toInstant(),
        )
}
