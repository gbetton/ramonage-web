package com.gbetton.ramonage.feature.contacts

import com.sun.net.httpserver.HttpServer
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider
import org.springframework.security.oauth2.client.registration.ClientRegistration
import java.net.InetSocketAddress

/**
 * A Google made up for the tests, on a local port: answers each path with the JSON given, and keeps the requests,
 * so that the code that talks to Google is tested with the real HTTP clients of Spring.
 */
class FakeGoogle : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0).apply { start() }

    /** A request received: its method, its path with the query, and its body. */
    data class Request(
        val method: String,
        val uri: String,
        val body: String,
    )

    /** The body of each request received, by path. */
    val received = mutableMapOf<String, MutableList<String>>()

    /** Every request received, in order. */
    val requests = mutableListOf<Request>()

    /** The headers of every request received, in order, each by its name as the server writes it: Authorization. */
    val headers = mutableListOf<Map<String, String>>()

    val url = "http://localhost:${server.address.port}"

    /** The Google client of the sign-in, with its endpoints on this server. */
    val registration: ClientRegistration =
        CommonOAuth2Provider.GOOGLE
            .getBuilder("google")
            .clientId("test-client-id")
            .clientSecret("test-client-secret")
            .tokenUri("$url/token")
            .userInfoUri("$url/userinfo")
            .build()

    private val answered = mutableSetOf<String>()

    /** Answers [path] this way from now on, in place of an earlier answer. */
    fun answer(
        path: String,
        json: String,
        status: Int = 200,
    ) {
        if (!answered.add(path)) server.removeContext(path)
        server.createContext(path) { exchange ->
            val request =
                Request(
                    exchange.requestMethod,
                    exchange.requestURI.toString(),
                    String(exchange.requestBody.readAllBytes()),
                )
            received.getOrPut(path) { mutableListOf() }.add(request.body)
            requests += request
            headers += exchange.requestHeaders.mapValues { it.value.first() }
            val body = json.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            // -1: no body at all, which an empty answer such as a 204 must have.
            exchange.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
            exchange.responseBody.use { if (body.isNotEmpty()) it.write(body) }
        }
    }

    override fun close() {
        server.stop(0)
    }
}
