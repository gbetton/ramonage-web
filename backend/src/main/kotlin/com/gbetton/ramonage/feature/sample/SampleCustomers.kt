package com.gbetton.ramonage.feature.sample

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

/** The fictitious customers added to fill a local test instance, which never leave the app. */
interface SampleCustomers {
    /** The sample customers, deleted ones included. */
    fun ids(): Set<UUID>

    /** Whether the customer is a sample one, even deleted. */
    fun isSample(id: UUID): Boolean
}

@Repository
class JdbcSampleCustomers(
    private val jdbcClient: JdbcClient,
) : SampleCustomers {
    override fun ids(): Set<UUID> =
        jdbcClient
            .sql("SELECT customer_id FROM sample_customer")
            .query(UUID::class.java)
            .list()
            .filterNotNull()
            .toSet()

    override fun isSample(id: UUID): Boolean =
        jdbcClient
            .sql("SELECT EXISTS (SELECT 1 FROM sample_customer WHERE customer_id = :id)")
            .param("id", id)
            .query(Boolean::class.java)
            .single()
}
