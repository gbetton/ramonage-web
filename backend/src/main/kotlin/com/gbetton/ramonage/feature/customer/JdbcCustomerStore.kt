package com.gbetton.ramonage.feature.customer

import com.gbetton.ramonage.common.Insert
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

    override fun find(id: UUID): StoredCustomer? =
        jdbcClient.customerBy("SELECT $COLUMNS FROM customer WHERE id = :id", id)

    override fun findToChange(id: UUID): StoredCustomer? =
        jdbcClient.customerBy("SELECT $COLUMNS FROM customer WHERE id = :id FOR UPDATE", id)

    override fun findByEmail(email: String): List<StoredCustomer> =
        jdbcClient
            .sql("SELECT $COLUMNS FROM customer WHERE email = :email ORDER BY $ORDER")
            .param("email", email)
            .query { rs, _ -> rs.toStoredCustomer() }
            .list()

    override fun findPage(
        search: String?,
        sharedEmail: Boolean,
        offset: Long,
        limit: Int,
    ): StoredPage {
        val matches = if (sharedEmail) "$MATCHES AND $SHARED_EMAIL" else MATCHES
        // Those who share an e-mail one after the other.
        val order = if (sharedEmail) "email, $ORDER" else ORDER
        val customers =
            jdbcClient
                .sql("SELECT $COLUMNS FROM customer WHERE $matches ORDER BY $order LIMIT :limit OFFSET :offset")
                .param("search", search)
                .param("limit", limit)
                .param("offset", offset)
                .query { rs, _ -> rs.toStoredCustomer() }
                .list()
        val total =
            jdbcClient
                .sql("SELECT count(*) FROM customer WHERE $matches")
                .param("search", search)
                .query(Int::class.java)
                .single()
        val sharedEmailCount =
            jdbcClient
                .sql("SELECT count(*) FROM customer WHERE $SHARED_EMAIL")
                .query(Int::class.java)
                .single()
        return StoredPage(customers, total, sharedEmailCount)
    }

    override fun findByPhone(phone: String): StoredCustomer? =
        jdbcClient
            .sql("SELECT $COLUMNS FROM customer WHERE national_phone(phone) = national_phone(:phone)")
            .param("phone", phone)
            .query { rs, _ -> rs.toStoredCustomer() }
            .optional()
            .orElse(null)

    // Always in this order: two transactions cannot each hold what the other one waits for.
    override fun lockUnique(
        phone: String,
        email: String?,
    ) {
        jdbcClient.lock("customer.phone", "national_phone(:value)", phone)
        if (email != null) jdbcClient.lock("customer.email", ":value", email)
    }

    override fun insert(
        fields: CustomerFields,
        by: String,
    ): StoredCustomer =
        jdbcClient
            .sql("$INSERT_CUSTOMER RETURNING $COLUMNS")
            .customer(UUID.randomUUID(), fields, by)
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
                    address = :address, notes = :notes, inserts = :inserts, flue_pipe = :fluePipe,
                    heating_systems = :heatingSystems, updated_by = :by, updated_at = now()
                WHERE id = :id
                RETURNING $COLUMNS
                """.trimIndent(),
            ).param("id", id)
            .customerFields(fields)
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

    internal companion object {
        const val COLUMNS =
            "id, first_name, last_name, phone, email, address, notes, inserts, flue_pipe, heating_systems, " +
                "created_at, updated_at"

        // In the order of the customer_list_order index, so that the list is read from it without sorting.
        const val ORDER = "lower(last_name), lower(first_name) NULLS FIRST, id"
        const val FIND_ALL = "SELECT $COLUMNS FROM customer ORDER BY $ORDER"

        const val SHARED_EMAIL = "email IN (SELECT email FROM customer GROUP BY email HAVING count(*) > 1)"

        // The name both ways, as the list shows it and as it is said; simplified() comes from V25.
        const val MATCHES =
            """
            (CAST(:search AS TEXT) IS NULL OR EXISTS (
                SELECT 1 FROM unnest(ARRAY[
                    concat_ws(' ', last_name, first_name), concat_ws(' ', first_name, last_name), phone, email, address
                ]) AS field
                WHERE strpos(simplified(field), simplified(:search)) > 0
            ))
            """
    }
}

/**
 * Locks the [value] of a [field] until the end of the transaction, as the SQL expression [compared] makes it. Two keys,
 * the first for the field: never the lock of a background work, which has a single one.
 */
private fun JdbcClient.lock(
    field: String,
    compared: String,
    value: String,
) {
    sql("SELECT pg_advisory_xact_lock(hashtext(:field), hashtext($compared))")
        .param("field", field)
        .param("value", value)
        .query { _, _ -> }
        .list()
}

/** The customer [id] that [sql] selects, or null if it is not there. */
private fun JdbcClient.customerBy(
    sql: String,
    id: UUID,
): StoredCustomer? =
    sql(sql)
        .param("id", id)
        .query { rs, _ -> rs.toStoredCustomer() }
        .optional()
        .orElse(null)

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
                inserts = values("inserts").mapTo(sortedSetOf(), Insert::of),
                fluePipe = getBoolean("flue_pipe"),
                heatingSystems = values("heating_systems").mapTo(sortedSetOf(), HeatingSystem::of),
            ),
        createdAt = getObject("created_at", OffsetDateTime::class.java).toInstant(),
        updatedAt = getObject("updated_at", OffsetDateTime::class.java).toInstant(),
    )

@Suppress("UNCHECKED_CAST") // A TEXT[] column is read as an array of strings.
private fun ResultSet.values(column: String): List<String> = (getArray(column).array as Array<String>).toList()

/**
 * The insertion of a customer, for whoever adds customers: the parameters are given by [customer]. Followed by what to
 * do on a conflict, or what to return.
 */
internal const val INSERT_CUSTOMER =
    """
    INSERT INTO customer (id, first_name, last_name, phone, email, address, notes, inserts, flue_pipe,
        heating_systems, created_by, updated_by)
    VALUES (:id, :firstName, :lastName, :phone, :email, :address, :notes, :inserts, :fluePipe,
        :heatingSystems, :by, :by)
    """

/** The parameters of [INSERT_CUSTOMER]: the customer [id], its [fields], and who adds it. */
internal fun JdbcClient.StatementSpec.customer(
    id: UUID,
    fields: CustomerFields,
    by: String,
) = param("id", id).customerFields(fields).param("by", by)

private fun JdbcClient.StatementSpec.customerFields(fields: CustomerFields) =
    param("firstName", fields.firstName)
        .param("lastName", fields.lastName)
        .param("phone", fields.phone)
        .param("email", fields.email)
        .param("address", fields.address)
        .param("notes", fields.notes)
        // In the order of the enums, so that the same choice is always stored the same way.
        .param(
            "inserts",
            fields.inserts
                .sorted()
                .map { it.value }
                .toTypedArray(),
        ).param("fluePipe", fields.fluePipe)
        .param(
            "heatingSystems",
            fields.heatingSystems
                .sorted()
                .map { it.value }
                .toTypedArray(),
        )
