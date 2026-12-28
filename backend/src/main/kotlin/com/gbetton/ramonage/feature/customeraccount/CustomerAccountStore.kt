package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccountHolders
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Duration
import java.util.UUID

/** Whom a link was sent to. */
data class LinkOwner(
    val customerId: UUID,
    val email: String,
)

/** What a customer signs in with. */
data class CustomerAccount(
    val customerId: UUID,
    val passwordHash: String,
)

/** Where the accounts of the customers and the links sent to them are kept. */
interface CustomerAccountStore : CustomerAccountHolders {
    /** The account opened with this [email], in its stored form. */
    fun find(email: String): CustomerAccount?

    /** Keeps that the customer signs in now. */
    fun recordSignIn(customerId: UUID)

    /** Keeps a link sent to [owner], by the [hash] of its token, valid for [validity] from now. */
    fun addLink(
        hash: ByteArray,
        owner: LinkOwner,
        validity: Duration,
    )

    /**
     * Uses the link up, and returns whom it was sent to, or null when it is unknown, used or expired. Until the end of
     * the transaction, the record of the customer cannot change.
     */
    fun useLink(hash: ByteArray): LinkOwner?

    /** Opens the account of [owner] with this password, or changes the one it has; their other links work no more. */
    fun savePassword(
        owner: LinkOwner,
        passwordHash: String,
    )

    /** Deletes the account and the links of the customer that are for another address than [email]. */
    fun forgetOtherAddresses(
        customerId: UUID,
        email: String?,
    )

    fun deleteExpiredLinks()
}

@Repository
class JdbcCustomerAccountStore(
    private val jdbcClient: JdbcClient,
) : CustomerAccountStore {
    override fun hasAccount(customerId: UUID): Boolean =
        jdbcClient
            .sql("SELECT EXISTS (SELECT 1 FROM customer_account WHERE customer_id = :customerId)")
            .param("customerId", customerId)
            .query(Boolean::class.java)
            .single()

    override fun find(email: String): CustomerAccount? =
        jdbcClient
            .sql("SELECT customer_id, password_hash FROM customer_account WHERE email = :email")
            .param("email", email)
            .query { rs, _ ->
                CustomerAccount(rs.getObject("customer_id", UUID::class.java), rs.getString("password_hash"))
            }.optional()
            .orElse(null)

    override fun recordSignIn(customerId: UUID) {
        jdbcClient
            .sql("UPDATE customer_account SET last_sign_in_at = now() WHERE customer_id = :customerId")
            .param("customerId", customerId)
            .update()
    }

    override fun addLink(
        hash: ByteArray,
        owner: LinkOwner,
        validity: Duration,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer_link (token_hash, customer_id, email, expires_at)
                VALUES (:hash, :customerId, :email, now() + make_interval(secs => :seconds))
                """.trimIndent(),
            ).param("hash", hash)
            .param("customerId", owner.customerId)
            .param("email", owner.email)
            .param("seconds", validity.toSeconds())
            .update()
    }

    override fun useLink(hash: ByteArray): LinkOwner? {
        // The customer first, like a change of their record, which then deletes the links to the previous address.
        jdbcClient
            .sql(
                """
                SELECT id FROM customer WHERE id = (SELECT customer_id FROM customer_link WHERE token_hash = :hash)
                FOR UPDATE
                """.trimIndent(),
            ).param("hash", hash)
            .query(UUID::class.java)
            .optional()
        return jdbcClient
            .sql(
                """
                DELETE FROM customer_link WHERE token_hash = :hash AND expires_at > now()
                RETURNING customer_id, email
                """.trimIndent(),
            ).param("hash", hash)
            .query { rs, _ -> LinkOwner(rs.getObject("customer_id", UUID::class.java), rs.getString("email")) }
            .optional()
            .orElse(null)
    }

    override fun savePassword(
        owner: LinkOwner,
        passwordHash: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer_account (customer_id, email, password_hash)
                VALUES (:customerId, :email, :passwordHash)
                ON CONFLICT (customer_id)
                DO UPDATE SET email = excluded.email, password_hash = excluded.password_hash, updated_at = now()
                """.trimIndent(),
            ).param("customerId", owner.customerId)
            .param("email", owner.email)
            .param("passwordHash", passwordHash)
            .update()
        jdbcClient
            .sql("DELETE FROM customer_link WHERE customer_id = :customerId")
            .param("customerId", owner.customerId)
            .update()
    }

    override fun forgetOtherAddresses(
        customerId: UUID,
        email: String?,
    ) {
        for (table in listOf("customer_account", "customer_link")) {
            jdbcClient
                .sql("DELETE FROM $table WHERE customer_id = :customerId AND email IS DISTINCT FROM :email")
                .param("customerId", customerId)
                .param("email", email)
                .update()
        }
    }

    override fun deleteExpiredLinks() {
        jdbcClient.sql("DELETE FROM customer_link WHERE expires_at <= now()").update()
    }
}
