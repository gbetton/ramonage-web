package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.feature.location.Coordinates
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

/** A customer to give an appointment to, and where it lives when known. */
data class SampleTarget(
    val customerId: UUID,
    val coordinates: Coordinates?,
    /** The group of neighbors of a customer just added, if any. */
    val group: Int? = null,
)

/** What a generation reads of the customers and appointments already there. */
interface SampleTargets {
    /** The addresses of the customers, so that no new one lives at the same address. */
    fun addresses(): Set<String>

    /** The customers without an appointment after [now], with where they live when it is known. */
    fun withoutUpcoming(now: Instant): List<SampleTarget>

    /** The times taken by the appointments from [from] to [to]. */
    fun takenBetween(
        from: Instant,
        to: Instant,
    ): List<TakenTime>
}

@Repository
class JdbcSampleTargets(
    private val jdbcClient: JdbcClient,
) : SampleTargets {
    override fun addresses(): Set<String> =
        jdbcClient
            .sql("SELECT address FROM customer")
            .query(String::class.java)
            .list()
            .filterNotNull()
            .toSet()

    override fun withoutUpcoming(now: Instant): List<SampleTarget> =
        jdbcClient
            .sql(
                """
                SELECT customer.id, customer_location.latitude, customer_location.longitude FROM customer
                LEFT JOIN customer_location ON customer_location.customer_id = customer.id
                WHERE NOT EXISTS (SELECT 1 FROM appointment WHERE customer_id = customer.id AND starts_at > :now)
                ORDER BY customer.id
                """.trimIndent(),
            ).param("now", now.atUtc())
            .query { rs, _ ->
                // A null column reads as 0: wasNull tells it apart, right after each read.
                val latitude = rs.getDouble("latitude").takeUnless { rs.wasNull() }
                val longitude = rs.getDouble("longitude").takeUnless { rs.wasNull() }
                SampleTarget(
                    customerId = rs.getObject("id", UUID::class.java),
                    coordinates = if (latitude == null || longitude == null) null else Coordinates(latitude, longitude),
                )
            }.list()

    override fun takenBetween(
        from: Instant,
        to: Instant,
    ): List<TakenTime> = jdbcClient.takenTimes(from, to)
}
