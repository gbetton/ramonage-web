package com.gbetton.ramonage.feature.contacts

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

/** Keeps the connected account in the database, with its refresh token encrypted by the key of the configuration. */
@Repository
class JdbcGoogleAccountStore(
    private val jdbcClient: JdbcClient,
    properties: GoogleContactsProperties,
) : GoogleAccountStore {
    private val cipher = TokenCipher(properties.tokenKey)

    override fun find(): ConnectedAccount? =
        jdbcClient
            .sql("SELECT email, refresh_token, connected_by, connected_at FROM google_contacts_account")
            .query { rs, _ ->
                ConnectedAccount(
                    email = rs.getString("email"),
                    refreshToken = cipher.decrypt(rs.getString("refresh_token")),
                    connectedBy = rs.getString("connected_by"),
                    connectedAt = rs.getObject("connected_at", OffsetDateTime::class.java).toInstant(),
                )
            }.optional()
            .orElse(null)

    override fun save(
        email: String,
        refreshToken: String,
        by: String,
    ): ConnectedAccount {
        jdbcClient
            .sql(
                """
                INSERT INTO google_contacts_account (email, refresh_token, connected_by) VALUES (:email, :token, :by)
                ON CONFLICT (singleton) DO UPDATE SET email = :email, refresh_token = :token, connected_by = :by,
                    connected_at = now()
                """.trimIndent(),
            ).param("email", email)
            .param("token", cipher.encrypt(refreshToken))
            .param("by", by)
            .update()
        return checkNotNull(find())
    }

    override fun delete() {
        jdbcClient.sql("DELETE FROM google_contacts_account").update()
    }
}
