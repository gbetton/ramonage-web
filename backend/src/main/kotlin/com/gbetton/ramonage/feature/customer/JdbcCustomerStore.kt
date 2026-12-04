package com.gbetton.ramonage.feature.customer

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class JdbcCustomerStore(
    private val jdbcClient: JdbcClient,
) : CustomerStore {
    override fun findAll(): List<StoredCustomer> =
        jdbcClient
            .sql(FIND_ALL)
            .query { rs, _ -> rs.toStoredCustomer() }
            .list()

    override fun insert(
        fields: CustomerFields,
        by: String,
    ): StoredCustomer =
        jdbcClient
            .sql(
                """
                INSERT INTO customer (id, first_name, last_name, phone, email, address, notes, created_by, updated_by)
                VALUES (:id, :firstName, :lastName, :phone, :email, :address, :notes, :by, :by)
                RETURNING $COLUMNS
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .fields(fields)
            .param("by", by)
            .query { rs, _ -> rs.toStoredCustomer() }
            .single()

    override fun update(
        id: UUID,
        fields: CustomerFields,
        by: String,
    ): StoredCustomer? =
        jdbcClient
            .sql(
                """
                UPDATE customer SET first_name = :firstName, last_name = :lastName, phone = :phone, email = :email,
                    address = :address, notes = :notes, updated_by = :by, updated_at = now()
                WHERE id = :id
                RETURNING $COLUMNS
                """.trimIndent(),
            ).param("id", id)
            .fields(fields)
            .param("by", by)
            .query { rs, _ -> rs.toStoredCustomer() }
            .optional()
            .orElse(null)

    override fun delete(id: UUID): StoredCustomer? =
        jdbcClient
            .sql("DELETE FROM customer WHERE id = :id RETURNING $COLUMNS")
            .param("id", id)
            .query { rs, _ -> rs.toStoredCustomer() }
            .optional()
            .orElse(null)

    private fun JdbcClient.StatementSpec.fields(fields: CustomerFields) =
        param("firstName", fields.firstName)
            .param("lastName", fields.lastName)
            .param("phone", fields.phone)
            .param("email", fields.email)
            .param("address", fields.address)
            .param("notes", fields.notes)

    private fun ResultSet.toStoredCustomer() =
        StoredCustomer(
            id = getObject("id", UUID::class.java),
            fields =
                CustomerFields(
                    firstName = getString("first_name"),
                    lastName = getString("last_name"),
                    phone = getString("phone"),
                    email = getString("email"),
                    address = getString("address"),
                    notes = getString("notes"),
                ),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toInstant(),
            updatedAt = getObject("updated_at", OffsetDateTime::class.java).toInstant(),
        )

    internal companion object {
        const val COLUMNS = "id, first_name, last_name, phone, email, address, notes, created_at, updated_at"

        // In the order of the customer_list_order index, so that the list is read from it without sorting.
        const val FIND_ALL =
            "SELECT $COLUMNS FROM customer ORDER BY lower(last_name), lower(first_name) NULLS FIRST, id"
    }
}
