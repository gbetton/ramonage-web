package com.gbetton.ramonage.feature.appointment

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** The next appointment of every customer at once, for the list of the customers. */
interface NextAppointments {
    /** For each customer with one, the first appointment that starts from [at] on, by customer. */
    fun from(at: Instant): Map<UUID, AppointmentDate>
}

@Repository
class JdbcNextAppointments(
    private val jdbcClient: JdbcClient,
) : NextAppointments {
    override fun from(at: Instant): Map<UUID, AppointmentDate> =
        jdbcClient
            .sql(
                """
                SELECT DISTINCT ON (customer_id) customer_id, id, starts_at FROM appointment
                WHERE starts_at >= :at ORDER BY customer_id, starts_at, id
                """.trimIndent(),
            ).param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
            .query { rs, _ ->
                rs.getObject("customer_id", UUID::class.java) to
                    AppointmentDate(
                        rs.getObject("id", UUID::class.java),
                        rs.getObject("starts_at", OffsetDateTime::class.java).toInstant(),
                    )
            }.list()
            .toMap()
}
