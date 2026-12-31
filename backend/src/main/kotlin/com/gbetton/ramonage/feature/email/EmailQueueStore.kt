package com.gbetton.ramonage.feature.email

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

/** An email to send. */
data class QueuedEmail(
    val id: Long,
    val kind: String,
    val customerId: UUID,
    /** The change of the history that it tells, if any. */
    val changeId: Long? = null,
)

/** The emails that wait to be sent. */
interface EmailQueueStore {
    fun add(
        kind: String,
        customerId: UUID,
        changeId: Long?,
    )

    /** Every email that waits, the oldest first. */
    fun waiting(): List<QueuedEmail>

    /** Counts one more failed attempt to send [id], and returns how many it had; 0 once it is gone. */
    fun failed(id: Long): Int

    fun remove(id: Long)
}

@Repository
class JdbcEmailQueueStore(
    private val jdbcClient: JdbcClient,
) : EmailQueueStore {
    override fun add(
        kind: String,
        customerId: UUID,
        changeId: Long?,
    ) {
        jdbcClient
            .sql("INSERT INTO email_queue (kind, customer_id, change_id) VALUES (:kind, :customerId, :changeId)")
            .param("kind", kind)
            .param("customerId", customerId)
            .param("changeId", changeId)
            .update()
    }

    override fun waiting(): List<QueuedEmail> =
        jdbcClient
            .sql("SELECT id, kind, customer_id, change_id FROM email_queue ORDER BY id")
            .query { rs, _ ->
                QueuedEmail(
                    id = rs.getLong("id"),
                    kind = rs.getString("kind"),
                    customerId = rs.getObject("customer_id", UUID::class.java),
                    changeId = rs.getObject("change_id") as Long?,
                )
            }.list()

    override fun failed(id: Long): Int =
        jdbcClient
            .sql("UPDATE email_queue SET attempts = attempts + 1 WHERE id = :id RETURNING attempts")
            .param("id", id)
            .query(Int::class.java)
            .optional()
            .orElse(0)

    override fun remove(id: Long) {
        jdbcClient.sql("DELETE FROM email_queue WHERE id = :id").param("id", id).update()
    }
}
