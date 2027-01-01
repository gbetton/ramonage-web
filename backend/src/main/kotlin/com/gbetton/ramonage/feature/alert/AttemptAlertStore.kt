package com.gbetton.ramonage.feature.alert

import com.gbetton.ramonage.feature.auth.AttemptsRepeated
import com.gbetton.ramonage.feature.auth.LimitedAttempt
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** An email that waits, to an administrator about repeated attempts. */
data class QueuedAlert(
    val id: Long,
    val repeated: AttemptsRepeated,
    val attemptedAt: Instant,
    /** In lower case. */
    val adminEmail: String,
)

/** The alerts of the last day, and the emails about them that wait. */
interface AttemptAlertStore {
    /**
     * Adds an alert, with an email to each of [adminEmails]; false when it was already told of in the last day, by
     * another instance of the back end too, or when there were already [maxADay] alerts.
     */
    fun add(
        repeated: AttemptsRepeated,
        adminEmails: List<String>,
        maxADay: Int,
    ): Boolean

    /** Every email that waits, the oldest first. */
    fun waiting(): List<QueuedAlert>

    /** Counts one more failed attempt to send [alert], and returns how many it had; 0 once it is gone. */
    fun failed(alert: QueuedAlert): Int

    /** Takes the email off the queue: the alert stays, not to be told of again. */
    fun remove(alert: QueuedAlert)

    /** Deletes the alerts of more than a day, with their IP addresses. */
    fun deleteOld()
}

@Repository
class JdbcAttemptAlertStore(
    private val jdbcClient: JdbcClient,
) : AttemptAlertStore {
    @Transactional
    override fun add(
        repeated: AttemptsRepeated,
        adminEmails: List<String>,
        maxADay: Int,
    ): Boolean {
        // One at a time: another instance of the back end may tell of the same client.
        jdbcClient.sql("SELECT pg_advisory_xact_lock(hashtext('attempt-alert'))").query().singleRow()
        // A little less than the day that RepeatedAttempts waits for, so that its next alert is never one too early.
        val id =
            jdbcClient
                .sql(
                    """
                    WITH recent AS (
                        SELECT attempt, client FROM attempt_alert WHERE attempted_at > now() - INTERVAL '23 hours'
                    )
                    INSERT INTO attempt_alert (attempt, client, customer_id)
                    SELECT :attempt, :client, (SELECT id FROM customer WHERE id = CAST(:customerId AS UUID))
                    WHERE NOT EXISTS (SELECT 1 FROM recent WHERE attempt = :attempt AND client = :client)
                        AND (SELECT count(*) FROM recent) < :maxADay
                    RETURNING id
                    """.trimIndent(),
                ).param("attempt", repeated.attempt.value)
                .param("client", repeated.client)
                .param("customerId", repeated.customerId?.toString())
                .param("maxADay", maxADay)
                .query(Long::class.java)
                .optional()
                .orElse(null) ?: return false
        adminEmails.forEach {
            jdbcClient
                .sql("INSERT INTO attempt_alert_email (alert_id, admin_email) VALUES (:id, :email)")
                .param("id", id)
                .param("email", it)
                .update()
        }
        return true
    }

    override fun waiting(): List<QueuedAlert> =
        jdbcClient
            .sql(
                """
                SELECT a.id, a.attempt, a.client, a.customer_id, a.attempted_at, e.admin_email
                FROM attempt_alert_email e JOIN attempt_alert a ON a.id = e.alert_id
                ORDER BY a.id, e.admin_email
                """.trimIndent(),
            ).query { rs, _ ->
                val attempt = rs.getString("attempt")
                QueuedAlert(
                    id = rs.getLong("id"),
                    repeated =
                        AttemptsRepeated(
                            LimitedAttempt.entries.single { it.value == attempt },
                            rs.getString("client"),
                            rs.getObject("customer_id", UUID::class.java),
                        ),
                    attemptedAt = rs.getTimestamp("attempted_at").toInstant(),
                    adminEmail = rs.getString("admin_email"),
                )
            }.list()

    override fun failed(alert: QueuedAlert): Int =
        jdbcClient
            .sql(
                """
                UPDATE attempt_alert_email SET attempts = attempts + 1
                WHERE alert_id = :id AND admin_email = :email RETURNING attempts
                """.trimIndent(),
            ).param("id", alert.id)
            .param("email", alert.adminEmail)
            .query(Int::class.java)
            .optional()
            .orElse(0)

    override fun remove(alert: QueuedAlert) {
        jdbcClient
            .sql("DELETE FROM attempt_alert_email WHERE alert_id = :id AND admin_email = :email")
            .param("id", alert.id)
            .param("email", alert.adminEmail)
            .update()
    }

    override fun deleteOld() {
        jdbcClient.sql("DELETE FROM attempt_alert WHERE attempted_at < now() - INTERVAL '1 day'").update()
    }
}
