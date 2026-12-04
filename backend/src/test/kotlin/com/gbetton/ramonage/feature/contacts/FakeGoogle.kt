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

    /** The body of each request received, by path. */
    val received = mutableMapOf<String, MutableList<String>>()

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

    fun answer(
        path: String,
        json: String,
        status: Int = 200,
    ) {
        server.createContext(path) { exchange ->
            received.getOrPut(path) { mutableListOf() }.add(String(exchange.requestBody.readAllBytes()))
            val body = json.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
    }

    override fun close() {
        server.stop(0)
    }
}
