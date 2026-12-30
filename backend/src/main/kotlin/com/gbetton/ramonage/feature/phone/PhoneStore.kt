package com.gbetton.ramonage.feature.phone

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Where the phones of the administrators are kept, by their Firebase installation ID. Addresses are in lower case. */
interface PhoneStore {
    /** Registers the phone for this administrator, in place of the one it was registered for, if any. */
    fun register(
        installationId: String,
        adminEmail: String,
    )

    /** Removes the phone, unless it is registered for another administrator. */
    fun remove(
        installationId: String,
        adminEmail: String,
    )

    /** Removes the phone, whoever it is registered for: nothing can be sent to it any more. */
    fun forget(installationId: String)

    /** Removes every phone of an administrator. */
    fun removeAllOf(adminEmail: String)
}

@Repository
class JdbcPhoneStore(
    private val jdbcClient: JdbcClient,
) : PhoneStore {
    override fun register(
        installationId: String,
        adminEmail: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO admin_phone (installation_id, admin_email) VALUES (:installationId, :adminEmail)
                ON CONFLICT (installation_id) DO UPDATE
                SET admin_email = excluded.admin_email, registered_at = excluded.registered_at
                """.trimIndent(),
            ).param("installationId", installationId)
            .param("adminEmail", adminEmail)
            .update()
    }

    override fun remove(
        installationId: String,
        adminEmail: String,
    ) {
        jdbcClient
            .sql("DELETE FROM admin_phone WHERE installation_id = :installationId AND admin_email = :adminEmail")
            .param("installationId", installationId)
            .param("adminEmail", adminEmail)
            .update()
    }

    override fun forget(installationId: String) {
        jdbcClient.sql("DELETE FROM admin_phone WHERE installation_id = :id").param("id", installationId).update()
    }

    override fun removeAllOf(adminEmail: String) {
        jdbcClient.sql("DELETE FROM admin_phone WHERE admin_email = :email").param("email", adminEmail).update()
    }
}
