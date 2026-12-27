package com.gbetton.ramonage.feature.opening

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcSiteOpeningStore(
    private val jdbcClient: JdbcClient,
) : SiteOpeningStore {
    override fun find(): SiteOpening =
        jdbcClient
            .sql("SELECT public_site, customer_account FROM site_opening")
            .query { rs, _ ->
                SiteOpening(
                    publicSite = rs.getBoolean("public_site"),
                    customerAccount = rs.getBoolean("customer_account"),
                )
            }.single()

    override fun save(
        opening: SiteOpening,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE site_opening
                SET public_site = :publicSite, customer_account = :customerAccount, updated_by = :by, updated_at = now()
                """,
            ).param("publicSite", opening.publicSite)
            .param("customerAccount", opening.customerAccount)
            .param("by", by)
            .update()
    }
}
