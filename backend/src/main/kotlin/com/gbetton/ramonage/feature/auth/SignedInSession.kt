package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

private val sessions = HttpSessionSecurityContextRepository()

/** Signs in the person of the [authentication], for the current request and the next ones of its session. */
fun openSession(authentication: Authentication) {
    val attributes = RequestContextHolder.currentRequestAttributes() as ServletRequestAttributes
    openSession(authentication, attributes.request, checkNotNull(attributes.response))
}

/** The same outside a controller, for the [request] being answered. */
fun openSession(
    authentication: Authentication,
    request: HttpServletRequest,
    response: HttpServletResponse,
) {
    // A new session id once signed in, as for the web sign-in, so that an id known before cannot be reused.
    request.getSession(false)?.let { request.changeSessionId() }
    val context = SecurityContextHolder.createEmptyContext().also { it.authentication = authentication }
    SecurityContextHolder.setContext(context)
    sessions.saveContext(context, request, response)
}
