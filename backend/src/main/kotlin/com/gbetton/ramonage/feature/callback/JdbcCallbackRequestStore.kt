package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.services.ServiceKind
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class JdbcCallbackRequestStore(
    private val jdbcClient: JdbcClient,
) : CallbackRequestStore {
    override fun insert(request: CallbackRequest) {
        jdbcClient
            .sql(
                """
                INSERT INTO callback_request (id, services, inserts, last_name, first_name, phone, town)
                VALUES (:id, :services, :inserts, :lastName, :firstName, :phone, :town)
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .param("services", request.services.stored { it.value })
            .param("inserts", request.inserts.stored { it.value })
            .param("lastName", request.lastName)
            .param("firstName", request.firstName)
            .param("phone", request.phone)
            .param("town", request.town)
            .update()
    }

    override fun findAll(): List<StoredCallbackRequest> =
        jdbcClient
            .sql(
                """
                SELECT id, services, inserts, last_name, first_name, phone, town, sent_at, handled_at
                FROM callback_request
                ORDER BY handled_at DESC NULLS FIRST, sent_at, id
                """.trimIndent(),
            ).query { rs, _ ->
                StoredCallbackRequest(
                    id = rs.getObject("id", UUID::class.java),
                    request =
                        CallbackRequest(
                            services = rs.values("services").mapTo(mutableSetOf(), ServiceKind::of),
                            inserts = rs.values("inserts").mapTo(mutableSetOf(), Insert::of),
                            lastName = rs.getString("last_name"),
                            firstName = rs.getString("first_name"),
                            phone = rs.getString("phone"),
                            town = rs.getString("town"),
                        ),
                    sentAt = rs.getObject("sent_at", OffsetDateTime::class.java).toInstant(),
                    handledAt = rs.getObject("handled_at", OffsetDateTime::class.java)?.toInstant(),
                )
            }.list()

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

    private fun <T : Enum<T>> Set<T>.stored(value: (T) -> String): Array<String> = sorted().map(value).toTypedArray()

    @Suppress("UNCHECKED_CAST") // A TEXT[] column is read as an array of strings.
    private fun ResultSet.values(column: String): Array<String> = getArray(column).array as Array<String>
}
