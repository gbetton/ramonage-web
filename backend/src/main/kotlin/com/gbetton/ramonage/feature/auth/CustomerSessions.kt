package com.gbetton.ramonage.feature.auth

import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.Session
import org.springframework.stereotype.Component
import java.util.UUID

/** The open sessions of the customers, on all their devices. */
@Component
class CustomerSessions(
    private val sessions: FindByIndexNameSessionRepository<out Session>,
) {
    /** Signs the customer out everywhere: their sessions are found by the name of [SignedInCustomer]. */
    fun close(customerId: UUID) =
        sessions.findByPrincipalName(SignedInCustomer(customerId).name).keys.forEach(sessions::deleteById)
}
