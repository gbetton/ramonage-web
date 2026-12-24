package com.gbetton.ramonage.feature.callback

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcCallbackRequestStore(
    private val jdbcClient: JdbcClient,
) : CallbackRequestStore {
    override fun insert(request: CallbackRequest) {
        jdbcClient
            .sql(
                """
                INSERT INTO callback_request (id, last_name, first_name, phone, town)
                VALUES (:id, :lastName, :firstName, :phone, :town)
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .param("lastName", request.lastName)
            .param("firstName", request.firstName)
            .param("phone", request.phone)
            .param("town", request.town)
            .update()
    }
}
