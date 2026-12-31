package com.gbetton.ramonage.feature.availability

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcCustomerNearnessStore(
    private val jdbcClient: JdbcClient,
) : CustomerNearnessStore {
    override fun find(): CustomerNearness =
        jdbcClient
            .sql("SELECT travel, maximum FROM customer_nearness")
            .query { rs, _ ->
                CustomerNearness(NearnessTravel.valueOf(rs.getString("travel").uppercase()), rs.getInt("maximum"))
            }.single()

    override fun save(
        nearness: CustomerNearness,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE customer_nearness
                SET travel = :travel, maximum = :maximum, updated_by = :by, updated_at = now()
                """.trimIndent(),
            ).param("travel", nearness.travel.name.lowercase())
            .param("maximum", nearness.maximum)
            .param("by", by)
            .update()
    }
}
