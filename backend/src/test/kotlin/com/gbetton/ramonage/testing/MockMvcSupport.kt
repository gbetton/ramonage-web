package com.gbetton.ramonage.testing

import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.RequestPostProcessor

/** Like the front end: reads the XSRF-TOKEN cookie, then sends it back in the X-XSRF-TOKEN header. */
fun MockHttpServletRequestDsl.withXsrfToken(mockMvc: MockMvc) {
    val token =
        checkNotNull(
            mockMvc
                .get("/api/instance")
                .andReturn()
                .response
                .getCookie("XSRF-TOKEN"),
        )
    cookie(token)
    header("X-XSRF-TOKEN", token.value)
}

/** Sends a JSON [body] on behalf of the account signed in with [login], with the XSRF token. */
fun MockHttpServletRequestDsl.json(
    mockMvc: MockMvc,
    login: RequestPostProcessor,
    body: String,
) {
    with(login)
    withXsrfToken(mockMvc)
    contentType = MediaType.APPLICATION_JSON
    content = body
}
