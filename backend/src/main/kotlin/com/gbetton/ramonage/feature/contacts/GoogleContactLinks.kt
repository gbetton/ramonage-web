package com.gbetton.ramonage.feature.contacts

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

/** The Google contact of each customer sent, to change or delete that contact later. */
interface GoogleContactLinks {
    /** The resource name of the customer's contact, or null if it has none yet. */
    fun find(customerId: UUID): String?

    /** The contact of each customer linked, by customer. */
    fun all(): Map<UUID, String>

    /** The customer linked to the contact [resourceName], or null if there is none. */
    fun customerOf(resourceName: String): UUID?

    fun save(
        customerId: UUID,
        resourceName: String,
    )

    fun delete(customerId: UUID)
}

@Repository
class JdbcGoogleContactLinks(
    private val jdbcClient: JdbcClient,
) : GoogleContactLinks {
    override fun find(customerId: UUID): String? =
        jdbcClient
            .sql("SELECT resource_name FROM google_contact_link WHERE customer_id = :id")
            .param("id", customerId)
            .query(String::class.java)
            .optional()
            .orElse(null)

    override fun all(): Map<UUID, String> =
        jdbcClient
            .sql("SELECT customer_id, resource_name FROM google_contact_link")
            .query { rs, _ -> rs.getObject("customer_id", UUID::class.java) to rs.getString("resource_name") }
            .list()
            .toMap()

    override fun customerOf(resourceName: String): UUID? =
        jdbcClient
            .sql("SELECT customer_id FROM google_contact_link WHERE resource_name = :name")
            .param("name", resourceName)
            .query { rs, _ -> rs.getObject("customer_id", UUID::class.java) }
            .optional()
            .orElse(null)

    override fun save(
        customerId: UUID,
        resourceName: String,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO google_contact_link (customer_id, resource_name) VALUES (:id, :name)
                ON CONFLICT (customer_id) DO UPDATE SET resource_name = :name
                """.trimIndent(),
            ).param("id", customerId)
            .param("name", resourceName)
            .update()
    }

    override fun delete(customerId: UUID) {
        jdbcClient.sql("DELETE FROM google_contact_link WHERE customer_id = :id").param("id", customerId).update()
    }
}
