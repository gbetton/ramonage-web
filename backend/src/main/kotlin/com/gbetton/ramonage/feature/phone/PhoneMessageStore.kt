package com.gbetton.ramonage.feature.phone

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** The kinds of request that the phones are told of. */
enum class RequestKind(
    /** As the Android app receives it: never changed once used. */
    val value: String,
) {
    CALLBACK("callback-request"),
    APPOINTMENT("appointment-request"),
}

/** A message to send to a phone. */
data class QueuedPhoneMessage(
    val id: Long,
    val kind: RequestKind,
    val installationId: String,
    /** The administrator whose phone it is, in lower case. */
    val adminEmail: String,
)

/** The messages that wait to be sent to the phones. */
interface PhoneMessageStore {
    /** Adds a message for each phone registered, and returns how many there are. */
    fun addForEachPhone(kind: RequestKind): Int

    /** Every message that waits, the oldest first. */
    fun waiting(): List<QueuedPhoneMessage>

    /** Counts one more failed attempt to send [id], and returns how many it had; 0 once it is gone. */
    fun failed(id: Long): Int

    fun remove(id: Long)
}

@Repository
class JdbcPhoneMessageStore(
    private val jdbcClient: JdbcClient,
) : PhoneMessageStore {
    override fun addForEachPhone(kind: RequestKind): Int =
        jdbcClient
            .sql(
                """
                INSERT INTO phone_message_queue (kind, installation_id)
                SELECT :kind, installation_id FROM admin_phone
                """.trimIndent(),
            ).param("kind", kind.value)
            .update()

    override fun waiting(): List<QueuedPhoneMessage> =
        jdbcClient
            .sql(
                """
                SELECT m.id, m.kind, m.installation_id, p.admin_email
                FROM phone_message_queue m JOIN admin_phone p USING (installation_id)
                ORDER BY m.id
                """.trimIndent(),
            ).query { rs, _ ->
                val kind = rs.getString("kind")
                QueuedPhoneMessage(
                    id = rs.getLong("id"),
                    kind = RequestKind.entries.single { it.value == kind },
                    installationId = rs.getString("installation_id"),
                    adminEmail = rs.getString("admin_email"),
                )
            }.list()

    override fun failed(id: Long): Int =
        jdbcClient
            .sql("UPDATE phone_message_queue SET attempts = attempts + 1 WHERE id = :id RETURNING attempts")
            .param("id", id)
            .query(Int::class.java)
            .optional()
            .orElse(0)

    override fun remove(id: Long) {
        jdbcClient.sql("DELETE FROM phone_message_queue WHERE id = :id").param("id", id).update()
    }
}
