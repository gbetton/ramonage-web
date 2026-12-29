package com.gbetton.ramonage.feature.services

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcServiceDurationStore(
    private val jdbcClient: JdbcClient,
) : ServiceDurationStore {
    override fun find(): ServiceDurations =
        jdbcClient
            .sql("SELECT chimney_sweeping_minutes, roof_cleaning_minutes FROM service_duration")
            .query { rs, _ ->
                ServiceDurations(
                    chimneySweeping = rs.getInt("chimney_sweeping_minutes"),
                    roofCleaning = rs.getInt("roof_cleaning_minutes"),
                )
            }.single()

    override fun save(
        durations: ServiceDurations,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE service_duration
                SET chimney_sweeping_minutes = :chimneySweeping, roof_cleaning_minutes = :roofCleaning,
                    updated_by = :by, updated_at = now()
                """.trimIndent(),
            ).param("chimneySweeping", durations.chimneySweeping)
            .param("roofCleaning", durations.roofCleaning)
            .param("by", by)
            .update()
    }
}
