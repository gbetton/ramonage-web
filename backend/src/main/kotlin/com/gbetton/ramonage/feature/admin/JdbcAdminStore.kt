package com.gbetton.ramonage.feature.admin

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.OffsetDateTime

@Repository
class JdbcAdminStore(
    private val jdbcClient: JdbcClient,
) : AdminStore {
    override fun findAll(): List<StoredAdmin> =
        jdbcClient
            .sql("SELECT email, display_name, added_by, added_at FROM admin ORDER BY added_at, email")
            .query { rs, _ -> rs.toStoredAdmin() }
            .list()

    override fun exists(email: String): Boolean =
        jdbcClient
            .sql("SELECT EXISTS (SELECT 1 FROM admin WHERE email = :email)")
            .param("email", email)
            .query(Boolean::class.java)
            .single()

    override fun insert(
        email: String,
        name: String?,
        addedBy: String,
    ): StoredAdmin? =
        jdbcClient
            .sql(
                """
                INSERT INTO admin (email, display_name, added_by) VALUES (:email, :name, :addedBy)
                ON CONFLICT (email) DO NOTHING
                RETURNING email, display_name, added_by, added_at
                """.trimIndent(),
            ).param("email", email)
            .param("name", name)
            .param("addedBy", addedBy)
            .query { rs, _ -> rs.toStoredAdmin() }
            .optional()
            .orElse(null)

    override fun updateName(
        email: String,
        name: String?,
    ): StoredAdmin? =
        jdbcClient
            .sql(
                """
                UPDATE admin SET display_name = :name WHERE email = :email
                RETURNING email, display_name, added_by, added_at
                """.trimIndent(),
            ).param("email", email)
            .param("name", name)
            .query { rs, _ -> rs.toStoredAdmin() }
            .optional()
            .orElse(null)

    override fun delete(email: String): Boolean =
        jdbcClient.sql("DELETE FROM admin WHERE email = :email").param("email", email).update() > 0

    private fun ResultSet.toStoredAdmin() =
        StoredAdmin(
            email = getString("email"),
            name = getString("display_name"),
            addedBy = getString("added_by"),
            addedAt = getObject("added_at", OffsetDateTime::class.java).toInstant(),
        )
}
