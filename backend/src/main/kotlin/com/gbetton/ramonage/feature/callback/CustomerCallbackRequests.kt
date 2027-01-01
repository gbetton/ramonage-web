package com.gbetton.ramonage.feature.callback

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

/** The callback requests that became a customer. */
@Repository
class CustomerCallbackRequests(
    private val jdbcClient: JdbcClient,
) {
    /**
     * The requests that the record of the customer was created from, the last one sent first, while they are kept. One
     * that only has their phone number is left out: nothing tells that it is theirs.
     */
    fun of(customerId: UUID): List<StoredCallbackRequest> =
        jdbcClient
            .sql("$SELECT_CALLBACK_REQUEST WHERE customer_id = :customerId ORDER BY sent_at DESC, id")
            .param("customerId", customerId)
            .query { rs, _ -> rs.toRequest() }
            .list()
}
