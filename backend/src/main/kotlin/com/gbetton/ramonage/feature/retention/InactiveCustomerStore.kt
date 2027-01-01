package com.gbetton.ramonage.feature.retention

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Period
import java.util.UUID

/**
 * Tells which customers are inactive: added more than [RETENTION] ago, and without an appointment or a sign-in since.
 * An appointment to come counts too.
 */
interface InactiveCustomerStore {
    fun findInactive(): List<UUID>

    fun isInactive(customerId: UUID): Boolean

    companion object {
        /** How long a customer is kept once inactive: see docs/PERSONAL_DATA.md. */
        val RETENTION: Period = Period.ofYears(3)
    }
}

@Repository
class JdbcInactiveCustomerStore(
    private val jdbcClient: JdbcClient,
) : InactiveCustomerStore {
    override fun findInactive(): List<UUID> = inactive("TRUE").list()

    override fun isInactive(customerId: UUID): Boolean =
        inactive("customer.id = :customerId") { param("customerId", customerId) }.optional().isPresent

    private fun inactive(
        condition: String,
        parameters: JdbcClient.StatementSpec.() -> JdbcClient.StatementSpec = { this },
    ) = jdbcClient
        // GREATEST leaves out what is null: no appointment, or no sign-in.
        .sql(
            """
            SELECT customer.id
            FROM customer LEFT JOIN customer_account account ON account.customer_id = customer.id
            WHERE $condition AND GREATEST(
                customer.created_at,
                (SELECT max(starts_at) FROM appointment WHERE appointment.customer_id = customer.id),
                account.last_sign_in_at
            ) < now() - make_interval(years => :years)
            """.trimIndent(),
        ).param("years", InactiveCustomerStore.RETENTION.years)
        .parameters()
        .query { rs, _ -> rs.getObject("id", UUID::class.java) }
}
