package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerChanged
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.sql.ResultSet
import java.util.UUID

/** Something that waits to reach Google Contacts. */
sealed interface QueuedSync {
    val id: Long

    /** A customer created or changed. */
    data class Change(
        override val id: Long,
        val change: CustomerChanged,
    ) : QueuedSync

    /** A customer deleted by [by], known by their identifier alone. */
    data class Deletion(
        override val id: Long,
        val customerId: UUID,
        val by: String,
        /** The change of the history that is sent. */
        val changeId: Long?,
    ) : QueuedSync

    /** The customers without a contact, once the account is connected by [by]. */
    data class CatchUp(
        override val id: Long,
        val by: String,
    ) : QueuedSync

    /** The contacts of the customers deleted while Google could not be reached. */
    data class DeleteOrphans(
        override val id: Long,
    ) : QueuedSync

    /** Something that cannot be read any more, such as a change kept by an older version of the back end. */
    data class Unreadable(
        override val id: Long,
    ) : QueuedSync
}

/** What waits to reach Google Contacts, in the order it came. */
interface ContactSyncQueueStore {
    fun addChange(change: CustomerChanged)

    /**
     * Adds the deletion of a customer by [by], in place of their changes that still wait, which hold their details:
     * there is nothing else to send about them.
     */
    fun addDeletion(
        customerId: UUID,
        by: String,
        changeId: Long?,
    )

    /** Adds a sending of the customers without a contact, on behalf of [by], unless one already waits. */
    fun addCatchUp(by: String)

    /** Adds a deletion of the contacts of deleted customers, unless one already waits. */
    fun addDeleteOrphans()

    /** The first that waits, or null when nothing does. */
    fun next(): QueuedSync?

    /** Counts one more failed attempt to send [id], and returns how many it had; 0 once a deletion took its place. */
    fun failed(id: Long): Int

    fun remove(id: Long)
}

@Repository
class JdbcContactSyncQueueStore(
    private val jdbcClient: JdbcClient,
    private val json: JsonMapper,
) : ContactSyncQueueStore {
    override fun addChange(change: CustomerChanged) {
        jdbcClient
            .sql("INSERT INTO contact_sync_queue (kind, change) VALUES ('change', CAST(:change AS JSONB))")
            .param("change", json.writeValueAsString(change))
            .update()
    }

    @Transactional
    override fun addDeletion(
        customerId: UUID,
        by: String,
        changeId: Long?,
    ) {
        jdbcClient
            .sql("DELETE FROM contact_sync_queue WHERE kind = 'change' AND change -> 'customer' ->> 'id' = :id")
            .param("id", customerId.toString())
            .update()
        jdbcClient
            .sql(
                """
                INSERT INTO contact_sync_queue (kind, customer_id, done_by, change_id)
                VALUES ('deletion', :customerId, :by, CAST(:changeId AS BIGINT))
                """,
            ).param("customerId", customerId)
            .param("by", by)
            .param("changeId", changeId)
            .update()
    }

    override fun addCatchUp(by: String) {
        jdbcClient
            .sql(
                """
                INSERT INTO contact_sync_queue (kind, done_by)
                SELECT 'catch-up', :by WHERE NOT EXISTS (SELECT 1 FROM contact_sync_queue WHERE kind = 'catch-up')
                """,
            ).param("by", by)
            .update()
    }

    override fun addDeleteOrphans() {
        jdbcClient
            .sql(
                """
                INSERT INTO contact_sync_queue (kind)
                SELECT 'delete-orphans' WHERE NOT EXISTS (SELECT 1 FROM contact_sync_queue WHERE kind = 'delete-orphans')
                """,
            ).update()
    }

    override fun next(): QueuedSync? =
        jdbcClient
            .sql("SELECT * FROM contact_sync_queue ORDER BY id LIMIT 1")
            .query { rs, _ ->
                val id = rs.getLong("id")
                when (rs.getString("kind")) {
                    "change" -> change(id, rs.getString("change"))
                    "deletion" -> rs.toDeletion(id)
                    "catch-up" -> QueuedSync.CatchUp(id, rs.getString("done_by"))
                    "delete-orphans" -> QueuedSync.DeleteOrphans(id)
                    else -> QueuedSync.Unreadable(id)
                }
            }.optional()
            .orElse(null)

    private fun ResultSet.toDeletion(id: Long) =
        QueuedSync.Deletion(
            id = id,
            customerId = getObject("customer_id", UUID::class.java),
            by = getString("done_by"),
            changeId = getLong("change_id").takeUnless { wasNull() },
        )

    private fun change(
        id: Long,
        change: String,
    ): QueuedSync =
        // Its error would hold the customer: only the fact is kept.
        @Suppress("SwallowedException")
        try {
            QueuedSync.Change(id, json.readValue<CustomerChanged>(change))
        } catch (error: JacksonException) {
            QueuedSync.Unreadable(id)
        }

    override fun failed(id: Long): Int =
        jdbcClient
            .sql("UPDATE contact_sync_queue SET attempts = attempts + 1 WHERE id = :id RETURNING attempts")
            .param("id", id)
            .query(Int::class.java)
            .optional()
            .orElse(0)

    override fun remove(id: Long) {
        jdbcClient.sql("DELETE FROM contact_sync_queue WHERE id = :id").param("id", id).update()
    }
}
