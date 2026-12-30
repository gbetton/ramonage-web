package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcCallbackRequestStore(
    private val jdbcClient: JdbcClient,
) : CallbackRequestStore {
    override fun insert(request: CallbackRequest) = insert(UUID.randomUUID(), request)

    override fun insert(stored: StoredCallbackRequest) =
        insert(stored.id, stored.request, stored.sentAt, stored.handledAt, stored.customerId)

    /** Sent now, by the clock of the database, without a [sentAt]. */
    private fun insert(
        id: UUID,
        request: CallbackRequest,
        sentAt: Instant? = null,
        handledAt: Instant? = null,
        customerId: UUID? = null,
    ) {
        jdbcClient
            .sql(
                """
                INSERT INTO callback_request (
                    id, services, inserts, last_name, first_name, phone, town, sent_at, handled_at, customer_id
                ) VALUES (
                    :id, :services, :inserts, :lastName, :firstName, :phone, :town,
                    COALESCE(CAST(:sentAt AS TIMESTAMPTZ), now()), CAST(:handledAt AS TIMESTAMPTZ),
                    CAST(:customerId AS UUID)
                )
                """.trimIndent(),
            ).param("id", id)
            .param("services", request.services.stored { it.value })
            .param("inserts", request.inserts.stored { it.value })
            .param("lastName", request.lastName)
            .param("firstName", request.firstName)
            .param("phone", request.phone)
            .param("town", request.town)
            .param("sentAt", sentAt?.atOffset(ZoneOffset.UTC))
            .param("handledAt", handledAt?.atOffset(ZoneOffset.UTC))
            .param("customerId", customerId)
            .update()
    }

    override fun findAll(): List<StoredCallbackRequest> =
        jdbcClient
            .sql("$SELECT ORDER BY $ORDER")
            .query { rs, _ -> rs.toRequest() }
            .list()

    override fun findPage(
        search: String?,
        offset: Long,
        limit: Int,
    ): StoredCallbackPage {
        val requests =
            jdbcClient
                .sql("$SELECT WHERE $MATCHES ORDER BY $ORDER LIMIT :limit OFFSET :offset")
                .param("search", search)
                .param("limit", limit)
                .param("offset", offset)
                .query { rs, _ -> rs.toRequest() }
                .list()
        return jdbcClient
            .sql(
                """
                SELECT count(*) AS total, count(*) FILTER (WHERE handled_at IS NULL) AS to_handle
                FROM callback_request WHERE $MATCHES
                """.trimIndent(),
            ).param("search", search)
            .query { rs, _ -> StoredCallbackPage(requests, rs.getInt("total"), rs.getInt("to_handle")) }
            .single()
    }

    override fun countToHandle(): Int =
        jdbcClient
            .sql("SELECT count(*) FROM callback_request WHERE handled_at IS NULL")
            .query(Int::class.java)
            .single()

    override fun find(id: UUID): StoredCallbackRequest? =
        jdbcClient
            .sql("$SELECT WHERE id = :id")
            .param("id", id)
            .query { rs, _ -> rs.toRequest() }
            .optional()
            .orElse(null)

    override fun setHandled(
        id: UUID,
        handled: Boolean,
    ): Boolean =
        jdbcClient
            .sql(
                """
                UPDATE callback_request
                SET handled_at = CASE WHEN :handled THEN COALESCE(handled_at, now()) END
                WHERE id = :id
                """.trimIndent(),
            ).param("handled", handled)
            .param("id", id)
            .update() > 0

    override fun setCustomer(
        id: UUID,
        customerId: UUID,
    ): Boolean =
        jdbcClient
            .sql(
                """
                UPDATE callback_request
                SET customer_id = :customerId, handled_at = COALESCE(handled_at, now())
                WHERE id = :id AND customer_id IS NULL
                """.trimIndent(),
            ).param("customerId", customerId)
            .param("id", id)
            .update() > 0

    override fun deleteOld() {
        jdbcClient
            .sql("DELETE FROM callback_request WHERE sent_at < now() - make_interval(months => :months)")
            .param("months", CallbackRequestStore.RETENTION.months)
            .update()
    }

    private companion object {
        // With the customer who has the number, one at most: national_phone() and its unique index come from V54.
        const val SELECT =
            """
            SELECT id, services, inserts, last_name, first_name, phone, town, sent_at, handled_at, customer_id,
                phone_customer_id, phone_customer_first_name, phone_customer_last_name
            FROM callback_request
            LEFT JOIN (
                SELECT id AS phone_customer_id, first_name AS phone_customer_first_name,
                    last_name AS phone_customer_last_name, national_phone(phone) AS customer_phone
                FROM customer
            ) AS phone_customer ON customer_phone = national_phone(phone)
            """

        const val ORDER = "handled_at DESC NULLS FIRST, sent_at, id"

        // The name both ways, as the list shows it and as it is said; simplified() comes from V25.
        const val MATCHES =
            """
            (CAST(:search AS TEXT) IS NULL OR EXISTS (
                SELECT 1 FROM unnest(ARRAY[
                    concat_ws(' ', last_name, first_name), concat_ws(' ', first_name, last_name), phone, town
                ]) AS field
                WHERE strpos(simplified(field), simplified(:search)) > 0
            ))
            """
    }
}

private fun <T : Enum<T>> Set<T>.stored(value: (T) -> String): Array<String> = sorted().map(value).toTypedArray()

private fun ResultSet.toRequest() =
    StoredCallbackRequest(
        id = getObject("id", UUID::class.java),
        request =
            CallbackRequest(
                services = values("services").mapTo(mutableSetOf(), ServiceKind::of),
                inserts = values("inserts").mapTo(mutableSetOf(), Insert::of),
                lastName = getString("last_name"),
                firstName = getString("first_name"),
                phone = getString("phone"),
                town = getString("town"),
            ),
        sentAt = getObject("sent_at", OffsetDateTime::class.java).toInstant(),
        handledAt = getObject("handled_at", OffsetDateTime::class.java)?.toInstant(),
        customerId = getObject("customer_id", UUID::class.java),
        phoneCustomer =
            getObject("phone_customer_id", UUID::class.java)?.let { id ->
                PhoneCustomer(id, getString("phone_customer_first_name"), getString("phone_customer_last_name"))
            },
    )

@Suppress("UNCHECKED_CAST") // A TEXT[] column is read as an array of strings.
private fun ResultSet.values(column: String): Array<String> = getArray(column).array as Array<String>
