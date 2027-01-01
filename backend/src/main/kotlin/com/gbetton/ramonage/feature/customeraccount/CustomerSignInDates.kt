package com.gbetton.ramonage.feature.customeraccount

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/** When the customers signed in, as [CustomerAccountStore] keeps it. */
fun interface CustomerSignInDates {
    /** When the customer last signed in, or null when it is not known: it was not kept at first. */
    fun lastSignIn(customerId: UUID): Instant?
}

@Repository
class JdbcCustomerSignInDates(
    private val jdbcClient: JdbcClient,
) : CustomerSignInDates {
    override fun lastSignIn(customerId: UUID): Instant? =
        jdbcClient
            .sql(
                """
                SELECT last_sign_in_at FROM customer_account
                WHERE customer_id = :customerId AND last_sign_in_at IS NOT NULL
                """.trimIndent(),
            ).param("customerId", customerId)
            .query { rs, _ -> rs.getObject("last_sign_in_at", OffsetDateTime::class.java).toInstant() }
            .optional()
            .orElse(null)
}
