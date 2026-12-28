package com.gbetton.ramonage.feature.company

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcCompanySettingsStore(
    private val jdbcClient: JdbcClient,
) : CompanySettingsStore {
    override fun find(): CompanySettings =
        jdbcClient
            .sql("SELECT phone, email FROM company_settings")
            .query { rs, _ -> CompanySettings(phone = rs.getString("phone"), email = rs.getString("email")) }
            .single()

    override fun save(
        settings: CompanySettings,
        by: String,
    ) {
        jdbcClient
            .sql("UPDATE company_settings SET phone = :phone, email = :email, updated_by = :by, updated_at = now()")
            .param("phone", settings.phone)
            .param("email", settings.email)
            .param("by", by)
            .update()
    }
}
