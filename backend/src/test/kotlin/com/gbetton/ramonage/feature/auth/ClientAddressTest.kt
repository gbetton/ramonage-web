package com.gbetton.ramonage.feature.auth

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.filter.ForwardedHeaderFilter

class ClientAddressTest {
    @Test
    fun `takes the address before the proxy of Firebase Hosting`() {
        assertEquals("198.51.100.4", networkOf("198.51.100.4,66.249.93.38"))
        assertEquals("198.51.100.4", networkOf("198.51.100.4,142.250.32.102"))
    }

    @Test
    fun `takes the address that called Cloud Run directly, whatever it wrote before`() {
        assertEquals("198.51.100.4", networkOf("198.51.100.4"))
        assertEquals("198.51.100.4", networkOf("203.0.113.7,198.51.100.4"))
        assertEquals("198.51.100.4", networkOf("203.0.113.7, 66.249.93.38,198.51.100.4"))
    }

    @Test
    fun `takes an address next to the proxies' networks as a client`() {
        assertEquals("66.249.96.1", networkOf("203.0.113.7,66.249.96.1"))
        assertEquals("142.252.0.1", networkOf("203.0.113.7,142.252.0.1"))
    }

    @Test
    fun `counts the IPv6 addresses of a same network together`() {
        val network = networkOf("2001:db8:1:2:aaaa::1,66.249.93.38")

        assertEquals(network, networkOf("2001:db8:1:2:bbbb::2"))
        assertNotEquals(network, networkOf("2001:db8:1:3:aaaa::1"))
    }

    @Test
    fun `counts together the requests whose address cannot be told`() {
        val unreadable = networkOf("198.51.100.4,made-up")

        assertEquals(unreadable, networkOf("made-up,66.249.93.38"))
        assertEquals(unreadable, networkOf(""))
        assertEquals(unreadable, networkOf("198.51.100.4", "198.51.100.5"))
    }

    @Test
    fun `takes a proxy alone in the header as the client`() {
        assertEquals("66.249.93.38", networkOf("66.249.93.38"))
    }

    @Test
    fun `takes the address of the connection without the header, as locally`() {
        assertEquals("127.0.0.1", networkOf())
        assertEquals(networkOf("2001:db8:1:2:aaaa::1"), networkOf(remoteAddress = "2001:db8:1:2:bbbb::2"))
    }

    /** Through Spring's filter, as in the app: it hides the header from the request. */
    private fun networkOf(
        vararg forwardedFor: String,
        remoteAddress: String = "127.0.0.1",
    ): String {
        val request = MockHttpServletRequest().apply { remoteAddr = remoteAddress }
        forwardedFor.forEach { request.addHeader("X-Forwarded-For", it) }
        val chain = MockFilterChain()
        ForwardedHeaderFilter(false).doFilter(request, MockHttpServletResponse(), chain)
        return clientNetwork(chain.request as HttpServletRequest)
    }
}
