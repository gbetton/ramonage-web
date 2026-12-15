package com.gbetton.ramonage.testing

import jakarta.servlet.http.Cookie
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

/** The XSRF-TOKEN cookie of an answer, and the session that keeps the token, which the back end checks it against. */
class XsrfToken(
    val cookie: Cookie,
    val session: MockHttpSession,
)

/**
 * Like the front end: gets the XSRF token, in the given [session] or a new one. A session that already has a token
 * gets no new cookie: the front end holds the one it was given then.
 */
fun MockMvc.xsrfToken(session: MockHttpSession = MockHttpSession()): XsrfToken {
    val given = get("/api/instance") { this.session = session }.andReturn().response.getCookie("XSRF-TOKEN")
    val kept = session.getAttribute(CSRF_TOKEN_ATTRIBUTE) as? CsrfToken
    val cookie = given ?: Cookie("XSRF-TOKEN", checkNotNull(kept).token)
    return XsrfToken(cookie, session)
}

// Where HttpSessionCsrfTokenRepository keeps the token.
private val CSRF_TOKEN_ATTRIBUTE = "${HttpSessionCsrfTokenRepository::class.java.name}.CSRF_TOKEN"

/** Like the front end: sends back the XSRF-TOKEN cookie in the X-XSRF-TOKEN header, in the session that keeps it. */
fun MockHttpServletRequestDsl.withXsrfToken(token: XsrfToken) {
    session = token.session
    cookie(token.cookie)
    header("X-XSRF-TOKEN", token.cookie.value)
}

/** Like the front end: gets the XSRF token, then sends it back in the X-XSRF-TOKEN header. */
fun MockHttpServletRequestDsl.withXsrfToken(mockMvc: MockMvc) = withXsrfToken(mockMvc.xsrfToken())
