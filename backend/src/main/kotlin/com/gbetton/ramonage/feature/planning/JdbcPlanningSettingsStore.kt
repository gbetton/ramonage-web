package com.gbetton.ramonage.feature.planning

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcPlanningSettingsStore(
    private val jdbcClient: JdbcClient,
) : PlanningSettingsStore {
    override fun find(): PlanningSettings =
        jdbcClient
            .sql("SELECT travel FROM planning_settings")
            .query { rs, _ -> PlanningSettings(Travel.valueOf(rs.getString("travel").uppercase())) }
            .single()

    override fun save(
        settings: PlanningSettings,
        by: String,
    ) {
        jdbcClient
            .sql("UPDATE planning_settings SET travel = :travel, updated_by = :by, updated_at = now()")
            .param("travel", settings.travel.name.lowercase())
            .param("by", by)
            .update()
    }
}
