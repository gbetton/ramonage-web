package com.gbetton.ramonage.feature.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Ends the session of a customer once the customer accounts are closed: the request then goes on as if nobody were
 * signed in, as [RemovedAdminFilter] does for the administrators.
 */
class ClosedCustomerAccountsFilter(
    private val customerAccounts: CustomerAccounts,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        if (signedInCustomer() != null && !customerAccounts.areOpen()) {
            SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        }
        filterChain.doFilter(request, response)
    }
}
