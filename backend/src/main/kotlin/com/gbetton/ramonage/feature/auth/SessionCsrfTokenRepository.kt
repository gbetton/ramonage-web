package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository

/**
 * Keeps the CSRF token in the session, and gives it to the front end in the XSRF-TOKEN cookie, which it sends back in
 * the X-XSRF-TOKEN header. The token is checked against the session, not against the cookie: Firebase Hosting forwards
 * no cookie to the back end but the session's.
 *
 * A token is only kept in a session that is already open, so that a request without one, from a robot for instance,
 * writes nothing to the database: its token is not kept, and a change it sends is refused. Only `GET /api/instance`
 * opens a session before signing in: the Android app calls it to get a token for `POST /api/sign-in/google`. The
 * browser signs in through Google, which opens the session.
 */
class SessionCsrfTokenRepository : CsrfTokenRepository {
    private val session = HttpSessionCsrfTokenRepository().apply { setHeaderName(HEADER_NAME) }
    private val cookie = CookieCsrfTokenRepository.withHttpOnlyFalse()

    override fun generateToken(request: HttpServletRequest): CsrfToken = session.generateToken(request)

    override fun saveToken(
        token: CsrfToken?,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ) {
        if (token != null && request.getSession(false) == null && !opensSession(request)) return
        session.saveToken(token, request, response)
        cookie.saveToken(token, request, response)
    }

    override fun loadToken(request: HttpServletRequest): CsrfToken? = session.loadToken(request)

    private fun opensSession(request: HttpServletRequest) =
        request.method == "GET" && request.requestURI == OPENS_SESSION

    private companion object {
        const val HEADER_NAME = "X-XSRF-TOKEN"
        const val OPENS_SESSION = "/api/instance"
    }
}
