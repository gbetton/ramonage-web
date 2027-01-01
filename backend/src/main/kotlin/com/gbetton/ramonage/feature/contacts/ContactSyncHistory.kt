package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.history.ChangeLog
import com.gbetton.ramonage.feature.history.FORGOTTEN_NAME
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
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
    /** The change of the history that was sent, or null for a customer sent without one. */
    val changeId: Long?,
)

/** A customer change to keep in the history once sent to Google Contacts. */
data class SentChange(
    val customerId: UUID,
    /** The name of the customer at the time of the change; [FORGOTTEN_NAME] for a deletion. */
    val customerName: String,
    val action: SyncAction,
    /** The administrator who made the change. */
    val by: String,
    /** The change of the history that was sent, or null for a customer sent without one. */
    val changeId: Long? = null,
)

/** The history of the customer changes sent to Google Contacts. */
interface ContactSyncHistory {
    /**
     * Keeps what became of a change: in place of the customer's latest operation when it is a failure of the same
     * change, sent again, so that each attempt does not add one. Without the name of a customer deleted meanwhile.
     */
    fun add(
        change: SentChange,
        failure: SyncFailureReason?,
    )

    /** Forgets the operations older than [ChangeLog.RETENTION], like the changes they are shown with. */
    fun forgetOld()

    /** The latest operation for the customer, or null if there is none. */
    fun last(customerId: UUID): SyncOperation?

    /** When a change last reached Google Contacts, or null if none did. */
    fun lastSuccess(): Instant?
}

@Repository
class JdbcContactSyncHistory(
    private val jdbcClient: JdbcClient,
    private val customers: CustomerStore,
) : ContactSyncHistory {
    @Transactional
    override fun add(
        change: SentChange,
        failure: SyncFailureReason?,
    ) {
        val customerName =
            if (customers.findToChange(change.customerId) ==
                null
            ) {
                FORGOTTEN_NAME
            } else {
                change.customerName
            }
        val replaced =
            jdbcClient
                .sql(
                    """
                    UPDATE contact_sync
                    SET customer_name = :customerName, failure = :failure, done_by = :by, done_at = now()
                    WHERE id = (
                        SELECT id FROM contact_sync WHERE customer_id = :customerId
                        ORDER BY done_at DESC, id DESC LIMIT 1
                    )
                    AND failure IS NOT NULL AND action = :action AND change_id IS NOT DISTINCT FROM CAST(:changeId AS BIGINT)
                    """.trimIndent(),
                ).param("customerId", change.customerId)
                .param("customerName", customerName)
                .param("action", change.action.value)
                .param("failure", failure?.value)
                .param("by", change.by)
                .param("changeId", change.changeId)
                .update()
        if (replaced == 0) insert(change, customerName, failure)
    }

    override fun forgetOld() {
        jdbcClient
            .sql("DELETE FROM contact_sync WHERE done_at < now() - :retention * interval '1 day'")
            .param("retention", ChangeLog.RETENTION.toDays())
            .update()
    }

    private fun insert(
        change: SentChange,
        customerName: String,
        failure: SyncFailureReason?,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO contact_sync (customer_id, customer_name, action, failure, done_by, change_id)
                VALUES (:customerId, :customerName, :action, :failure, :by, :changeId)
                """.trimIndent(),
            ).param("customerId", change.customerId)
            .param("customerName", customerName)
            .param("action", change.action.value)
            .param("failure", failure?.value)
            .param("by", change.by)
            .param("changeId", change.changeId)
            .update()
    }

    override fun last(customerId: UUID): SyncOperation? =
        jdbcClient
            .sql(
                """
                SELECT id, customer_id, customer_name, action, failure, done_by, done_at, change_id FROM contact_sync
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

    private fun ResultSet.toOperation() =
        SyncOperation(
            id = getLong("id"),
            customerId = getObject("customer_id", UUID::class.java),
            customerName = getString("customer_name"),
            action = SyncAction.entries.single { it.value == getString("action") },
            failure = getString("failure")?.let { stored -> SyncFailureReason.entries.single { it.value == stored } },
            doneBy = getString("done_by"),
            doneAt = getObject("done_at", OffsetDateTime::class.java).toInstant(),
            changeId = getLong("change_id").takeUnless { wasNull() },
        )
}
