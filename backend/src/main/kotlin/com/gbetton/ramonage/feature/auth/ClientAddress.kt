package com.gbetton.ramonage.feature.auth

import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletRequestWrapper
import jakarta.servlet.http.HttpServletRequest
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Who sends a request, to count its attempts: an IPv4 address, or the /64 network of an IPv6 address, since a single
 * client has a whole network of them.
 *
 * `X-Forwarded-For` is read from its end, as a client can write anything at its start (docs/CONVENTIONS.md, Sign-in
 * attempts). Cloud Run adds the address that called it last: the client itself, or the proxy of Firebase Hosting, which
 * drops what the client wrote and puts the client's address just before.
 */
internal fun clientNetwork(request: HttpServletRequest): String {
    // The original request: Spring's ForwardedHeaderFilter hides the header, and takes its first address.
    val original = request.original()
    val headers = original.getHeaders(FORWARDED_FOR).toList()
    return when (headers.size) {
        0 -> original.remoteAddr.toAddress()?.network() ?: UNKNOWN

        1 -> client(headers.single().split(','))?.network() ?: UNKNOWN

        // Neither Firebase Hosting nor Cloud Run was seen sending several: such requests share a count, like those with
        // an unreadable address, rather than choose their own.
        else -> UNKNOWN
    }
}

/** The client among the [addresses] of the header, or null when its address is not readable. */
private fun client(addresses: List<String>): InetAddress? {
    val caller = addresses.last().toAddress()
    val behindHosting = caller != null && caller.isHostingProxy() && addresses.size > 1
    return if (behindHosting) addresses[addresses.lastIndex - 1].toAddress() else caller
}

private fun HttpServletRequest.original(): HttpServletRequest {
    var request: ServletRequest = this
    while (request is ServletRequestWrapper) {
        request = request.request
    }
    return request as HttpServletRequest
}

/** Null when the text is not an IP address; never looks a name up. */
private fun String.toAddress(): InetAddress? =
    try {
        InetAddress.ofLiteral(trim())
    } catch (_: IllegalArgumentException) {
        null
    }

private fun InetAddress.isHostingProxy() = HOSTING_PROXIES.any { prefix(it.bits) == it.start }

private fun InetAddress.network(): String =
    if (this is Inet6Address) "${prefix(IPV6_NETWORK_BITS)}/$IPV6_NETWORK_BITS" else hostAddress

/** The address with only its first [bits] kept. */
private fun InetAddress.prefix(bits: Int): String {
    val bytes = address
    val kept =
        ByteArray(bytes.size) { index ->
            val keptBits = (bits - index * Byte.SIZE_BITS).coerceIn(0, Byte.SIZE_BITS)
            val mask = BYTE_MASK shl (Byte.SIZE_BITS - keptBits)
            (bytes[index].toInt() and mask).toByte()
        }
    return InetAddress.getByAddress(kept).hostAddress
}

private class Network(
    val start: String,
    val bits: Int,
)

private const val FORWARDED_FOR = "X-Forwarded-For"
private const val UNKNOWN = "unknown"
private const val IPV6_NETWORK_BITS = 64
private const val BYTE_MASK = 0xFF

/**
 * The networks of Google that Firebase Hosting calls Cloud Run from, among those of
 * https://www.gstatic.com/ipranges/goog.json; none is rented to the customers of Google Cloud (cloud.json), who could
 * otherwise call from there. From a network missing here, the clients of a same proxy share a count.
 */
private val HOSTING_PROXIES = listOf(Network("66.249.64.0", bits = 19), Network("142.250.0.0", bits = 15))
