package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerChanged
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

/** Something that waits to reach Google Contacts. */
sealed interface QueuedSync {
    val id: Long

    /** A customer change. */
    data class Change(
        override val id: Long,
        val change: CustomerChanged,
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

    /** Adds a sending of the customers without a contact, on behalf of [by], unless one already waits. */
    fun addCatchUp(by: String)

    /** Adds a deletion of the contacts of deleted customers, unless one already waits. */
    fun addDeleteOrphans()

    /** The first that waits, or null when nothing does. */
    fun next(): QueuedSync?

    /** Counts one more failed attempt to send [id], and returns how many it had. */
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
            .sql("SELECT id, kind, change, done_by FROM contact_sync_queue ORDER BY id LIMIT 1")
            .query { rs, _ ->
                val id = rs.getLong("id")
                when (rs.getString("kind")) {
                    "change" -> change(id, rs.getString("change"))
                    "catch-up" -> QueuedSync.CatchUp(id, rs.getString("done_by"))
                    "delete-orphans" -> QueuedSync.DeleteOrphans(id)
                    else -> QueuedSync.Unreadable(id)
                }
            }.optional()
            .orElse(null)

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
            .single()

    override fun remove(id: Long) {
        jdbcClient.sql("DELETE FROM contact_sync_queue WHERE id = :id").param("id", id).update()
    }
}
