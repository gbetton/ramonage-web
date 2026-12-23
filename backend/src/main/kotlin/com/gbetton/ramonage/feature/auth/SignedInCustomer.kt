package com.gbetton.ramonage.feature.auth

import org.springframework.security.core.AuthenticatedPrincipal
import org.springframework.security.core.context.SecurityContextHolder
import java.io.Serializable
import java.util.UUID

/** The customer of a session, kept with it in the database: the only customer whose data the session can reach. */
data class SignedInCustomer(
    val customerId: UUID,
) : AuthenticatedPrincipal,
    Serializable {
    override fun getName(): String = customerId.toString()

    private companion object {
        private const val serialVersionUID = 1L
    }
}

/**
 * The customer who sent the current request, or null if nobody or an administrator is signed in. The customer routes
 * take the customer from here, never from the request.
 */
fun signedInCustomer(): SignedInCustomer? =
    SecurityContextHolder.getContext().authentication?.principal as? SignedInCustomer
