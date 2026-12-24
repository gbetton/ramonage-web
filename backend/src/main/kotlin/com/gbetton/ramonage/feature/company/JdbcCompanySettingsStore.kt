package com.gbetton.ramonage.feature.company

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcCompanySettingsStore(
    private val jdbcClient: JdbcClient,
) : CompanySettingsStore {
    override fun find(): CompanySettings =
        jdbcClient
            .sql("SELECT phone FROM company_settings")
            .query { rs, _ -> CompanySettings(phone = rs.getString("phone")) }
            .single()

    override fun save(
        settings: CompanySettings,
        by: String,
    ) {
        jdbcClient
            .sql("UPDATE company_settings SET phone = :phone, updated_by = :by, updated_at = now()")
            .param("phone", settings.phone)
            .param("by", by)
            .update()
    }
}
