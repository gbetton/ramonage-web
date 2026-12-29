package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccountHolders
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Duration
import java.util.UUID

/** Whom a link was sent to, at the address of their record, in its stored form. */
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
    /**
     * The account of the customer whose record has this [email], in its stored form; none if several accounts had it,
     * which CustomerBook prevents.
     */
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
     * Uses the link up, and returns whom it was sent to, or null when it is unknown, used or expired, or when
     * their record has another address since. Until the end of the transaction, the record cannot change.
     */
    fun useLink(hash: ByteArray): LinkOwner?

    /** Opens the account of the customer with this password, or changes the one it has; their links work no more. */
    fun savePassword(
        customerId: UUID,
        passwordHash: String,
    )

    /** Deletes the account and the links of the customer. */
    fun forget(customerId: UUID)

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
            .sql(
                """
                SELECT account.customer_id, account.password_hash
                FROM customer_account account JOIN customer ON customer.id = account.customer_id
                WHERE customer.email = :email
                """.trimIndent(),
            ).param("email", email)
            .query { rs, _ ->
                CustomerAccount(rs.getObject("customer_id", UUID::class.java), rs.getString("password_hash"))
            }.list()
            .singleOrNull()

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
        // The customer first, like a change of their record, which then deletes their links.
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
                DELETE FROM customer_link link USING customer
                WHERE link.token_hash = :hash AND link.expires_at > now()
                    AND customer.id = link.customer_id AND customer.email = link.email
                RETURNING link.customer_id, link.email
                """.trimIndent(),
            ).param("hash", hash)
            .query { rs, _ -> LinkOwner(rs.getObject("customer_id", UUID::class.java), rs.getString("email")) }
            .optional()
            .orElse(null)
    }

    override fun savePassword(
        customerId: UUID,
        passwordHash: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer_account (customer_id, password_hash)
                VALUES (:customerId, :passwordHash)
                ON CONFLICT (customer_id)
                DO UPDATE SET password_hash = excluded.password_hash, updated_at = now()
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("passwordHash", passwordHash)
            .update()
        jdbcClient
            .sql("DELETE FROM customer_link WHERE customer_id = :customerId")
            .param("customerId", customerId)
            .update()
    }

    override fun forget(customerId: UUID) {
        for (table in listOf("customer_account", "customer_link")) {
            jdbcClient
                .sql("DELETE FROM $table WHERE customer_id = :customerId")
                .param("customerId", customerId)
                .update()
        }
    }

    override fun deleteExpiredLinks() {
        jdbcClient.sql("DELETE FROM customer_link WHERE expires_at <= now()").update()
    }
}
