package com.gbetton.ramonage.feature.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Ends the session of a customer whose account is gone since they signed in, with their record or with its address: the
 * request then goes on as if nobody were signed in, as [RemovedAdminFilter] does for the administrators.
 */
class RemovedCustomerFilter(
    private val holders: CustomerAccountHolders,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val customer = signedInCustomer()
        if (customer != null && !holders.hasAccount(customer.customerId)) {
            log.info("Signing out a customer, whose account is gone")
            SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        }
        filterChain.doFilter(request, response)
    }

    private companion object {
        val log = LoggerFactory.getLogger(RemovedCustomerFilter::class.java)
    }
}
