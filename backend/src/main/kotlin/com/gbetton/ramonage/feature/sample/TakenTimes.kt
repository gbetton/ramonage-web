package com.gbetton.ramonage.feature.sample

import org.springframework.jdbc.core.simple.JdbcClient
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * The times taken by the appointments from [from] to [to], of the customers that [condition] keeps (an SQL condition
 * on the appointment's `customer_id`, starting with AND), or of all customers.
 */
internal fun JdbcClient.takenTimes(
    from: Instant,
    to: Instant,
    condition: String = "",
): List<TakenTime> =
    sql(
        """
        SELECT starts_at, starts_at + duration_minutes * INTERVAL '1 minute' AS ends_at FROM appointment
        WHERE starts_at < :to AND starts_at + duration_minutes * INTERVAL '1 minute' > :from $condition
        """.trimIndent(),
    ).param("from", from.atUtc())
        .param("to", to.atUtc())
        .query { rs, _ ->
            TakenTime(
                rs.getObject("starts_at", OffsetDateTime::class.java).toInstant(),
                rs.getObject("ends_at", OffsetDateTime::class.java).toInstant(),
            )
        }.list()

/** The database's TIMESTAMPTZ value of this instant. */
internal fun Instant.atUtc(): OffsetDateTime = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)
