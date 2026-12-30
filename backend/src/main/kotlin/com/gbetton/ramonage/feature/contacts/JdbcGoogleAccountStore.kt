package com.gbetton.ramonage.feature.contacts

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Keeps the connected account in the database, with its refresh token encrypted by the key of the configuration. */
@Repository
class JdbcGoogleAccountStore(
    private val jdbcClient: JdbcClient,
    properties: GoogleContactsProperties,
) : GoogleAccountStore {
    private val cipher = TokenCipher(properties.tokenKey)

    override fun find(): ConnectedAccount? =
        jdbcClient
            .sql(
                "SELECT $COLUMNS FROM google_contacts_account",
            ).query { rs, _ ->
                ConnectedAccount(
                    email = rs.getString("email"),
                    refreshToken = cipher.decrypt(rs.getString("refresh_token")),
                    connectedBy = rs.getString("connected_by"),
                    connectedAt = rs.getObject("connected_at", OffsetDateTime::class.java).toInstant(),
                    calendarGranted = rs.getBoolean("calendar_granted"),
                    emailGranted = rs.getBoolean("email_granted"),
                    driveGranted = rs.getBoolean("drive_granted"),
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
                INSERT INTO google_contacts_account
                    (email, refresh_token, connected_by, calendar_granted, email_granted, drive_granted)
                VALUES (:email, :token, :by, true, true, true)
                ON CONFLICT (singleton) DO UPDATE SET email = :email, refresh_token = :token, connected_by = :by,
                    connected_at = now(), calendar_granted = true, email_granted = true, drive_granted = true
                """.trimIndent(),
            ).param("email", email)
            .param("token", cipher.encrypt(refreshToken))
            .param("by", by)
            .update()
        return checkNotNull(find())
    }

    override fun delete(account: ConnectedAccount) {
        // The refresh token is encrypted with a random IV, so the connection is told apart by its time instead.
        jdbcClient
            .sql("DELETE FROM google_contacts_account WHERE connected_at = :connectedAt")
            .param("connectedAt", OffsetDateTime.ofInstant(account.connectedAt, ZoneOffset.UTC))
            .update()
    }

    private companion object {
        const val COLUMNS =
            "email, refresh_token, connected_by, connected_at, calendar_granted, email_granted, drive_granted"
    }
}
