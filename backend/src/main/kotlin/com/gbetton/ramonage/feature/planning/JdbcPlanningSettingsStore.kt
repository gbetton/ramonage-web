package com.gbetton.ramonage.feature.planning

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcPlanningSettingsStore(
    private val jdbcClient: JdbcClient,
) : PlanningSettingsStore {
    override fun find(email: String): PlanningSettings =
        jdbcClient
            .sql("SELECT travel FROM admin_planning_settings WHERE email = :email")
            .param("email", email)
            .query { rs, _ -> PlanningSettings(Travel.valueOf(rs.getString("travel").uppercase())) }
            .optional()
            .orElse(PlanningSettings.DEFAULT)

    override fun save(
        email: String,
        settings: PlanningSettings,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO admin_planning_settings (email, travel) VALUES (:email, :travel)
                ON CONFLICT (email) DO UPDATE SET travel = EXCLUDED.travel, updated_at = now()
                """.trimIndent(),
            ).param("email", email)
            .param("travel", settings.travel.name.lowercase())
            .update()
    }
}
