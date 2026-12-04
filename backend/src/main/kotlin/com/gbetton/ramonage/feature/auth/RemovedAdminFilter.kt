package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.admin.AdminDirectory
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Ends the session of an administrator who was removed since signing in: the request then goes on as if nobody
 * were signed in, so the API answers 401 and the front end shows the sign-in screen.
 */
class RemovedAdminFilter(
    private val admins: AdminDirectory,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val email = signedInAdmin()?.email
        if (email != null && !admins.isAdmin(email)) {
            log.info("Signing out {}, who is no longer an administrator", email)
            SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        }
        filterChain.doFilter(request, response)
    }

    private companion object {
        val log = LoggerFactory.getLogger(RemovedAdminFilter::class.java)
    }
}
