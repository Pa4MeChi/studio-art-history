package org.studio.coordinator

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Read-only HTTP/1.1 transport for explicitly pinned HTTPS destinations.
 *
 * It does not perform DNS lookups. Every route must carry one or more manually
 * reviewed numeric IPv4 address pins. The TLS connection is made directly to
 * the selected address while SNI and HTTPS endpoint verification use the
 * configured DNS hostname. Redirects, transfer-encoding, compressed bodies,
 * missing/duplicate Content-Length and non-2xx responses are rejected.
 */
class PinnedHttpsTransport private constructor(
    private val socketFactory: SSLSocketFactory,
    private val clock: Clock,
    private val addressAllowed: (InetAddress) -> Boolean,
    private val connectPortOverrideForTests: Int?
) : EgressTransport {
    private val inFlight = Semaphore(8)

    constructor(clock: Clock = Clock.systemUTC()) : this(
        SSLSocketFactory.getDefault() as SSLSocketFactory,
        clock,
        ::isPublicRoutableIpv4,
        null
    )

    /** Test-only seam: permits loopback and maps port 443 to a local TLS fixture. */
    internal constructor(
        socketFactory: SSLSocketFactory,
        clock: Clock,
        allowPrivateAddressesForTests: Boolean,
        connectPortOverrideForTests: Int
    ) : this(
        socketFactory,
        clock,
        { address -> allowPrivateAddressesForTests || isPublicRoutableIpv4(address) },
        connectPortOverrideForTests
    )

    override fun get(
        route: FixedHttpsRoute,
        query: Map<String, String>,
        deadline: Instant,
        cancelled: () -> Boolean
    ): ByteArray {
        acquirePermit(deadline, cancelled)
        try {
            return executePinned(route, query, deadline, cancelled)
        } finally {
            inFlight.release()
        }
    }

    private fun executePinned(
        route: FixedHttpsRoute,
        query: Map<String, String>,
        deadline: Instant,
        cancelled: () -> Boolean
    ): ByteArray {
        require(route.endpoint.scheme.equals("https", ignoreCase = true))
        require(route.approvedAddresses.isNotEmpty()) { "External route has no approved address pins" }
        require(query.size <= 16)
        require(query.keys.all { it in route.allowedQueryKeys }) { "Unapproved query parameter" }
        require(route.endpoint.rawPath.length <= 2048)
        require(!route.endpoint.rawPath.contains('\r') && !route.endpoint.rawPath.contains('\n'))

        val host = route.endpoint.host ?: throw IOException("Route hostname is missing")
        val asciiHost = java.net.IDN.toASCII(host).lowercase()
        require(asciiHost.length <= 253 && asciiHost.matches(Regex("[a-z0-9.-]+")))
        val addresses = route.approvedAddresses.sorted().map(::parseNumericAddress)
        require(addresses.all(addressAllowed)) { "Route contains a non-public or unsupported address" }
        val address = addresses.first()
        val port = connectPortOverrideForTests ?: 443
        val path = route.endpoint.rawPath.ifEmpty { "/" }
        val queryString = query.toSortedMap().entries.joinToString("&") {
            "${encodeComponent(it.key)}=${encodeComponent(it.value)}"
        }
        val target = if (queryString.isEmpty()) path else "$path?$queryString"
        require(target.length <= 8192)
        val request = buildString {
            append("GET ").append(target).append(" HTTP/1.1\r\n")
            append("Host: ").append(asciiHost).append("\r\n")
            append("Accept: application/json, text/plain;q=0.9, */*;q=0.1\r\n")
            append("Accept-Encoding: identity\r\n")
            append("Connection: close\r\n")
            append("User-Agent: StudioArtHistory/0.1\r\n")
            append("\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        require(request.size <= 16 * 1024)

        val socket = socketFactory.createSocket() as? SSLSocket
            ?: throw IOException("TLS provider did not create an SSL socket")
        socket.use {
            socket.tcpNoDelay = true
            socket.soTimeout = timeoutMillis(deadline, cancelled, 2_000)
            socket.connect(InetSocketAddress(address, port), timeoutMillis(deadline, cancelled, 2_000))

            val parameters: SSLParameters = socket.sslParameters
            parameters.endpointIdentificationAlgorithm = "HTTPS"
            parameters.serverNames = listOf(SNIHostName(asciiHost))
            parameters.applicationProtocols = arrayOf("http/1.1")
            socket.sslParameters = parameters
            val enabled = socket.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
            if (enabled.isEmpty()) throw IOException("TLS 1.2 or TLS 1.3 is unavailable")
            socket.enabledProtocols = enabled.toTypedArray()
            socket.soTimeout = timeoutMillis(deadline, cancelled, 2_000)
            socket.startHandshake()
            checkActive(deadline, cancelled)

            val output = socket.getOutputStream()
            output.write(request)
            output.flush()
            val input = socket.getInputStream()
            val response = readResponse(input, socket, route.maxResponseBytes, deadline, cancelled)
            return response
        }
    }

    private fun readResponse(
        input: java.io.InputStream,
        socket: SSLSocket,
        maxBodyBytes: Int,
        deadline: Instant,
        cancelled: () -> Boolean
    ): ByteArray {
        var headerBytes = 0
        val statusLine = readLine(input, socket, deadline, cancelled, 4096).also {
            headerBytes += it.length + 2
        }
        val statusMatch = Regex("HTTP/1\\.[01] ([0-9]{3})(?: .*)?").matchEntire(statusLine)
            ?: throw IOException("Malformed HTTP status line")
        val status = statusMatch.groupValues[1].toInt()
        if (status in 300..399) throw IOException("Redirect responses are forbidden")
        if (status !in 200..299) throw IOException("Remote endpoint returned a non-success status")

        val headers = LinkedHashMap<String, MutableList<String>>()
        while (true) {
            val line = readLine(input, socket, deadline, cancelled, 4096)
            headerBytes += line.length + 2
            if (headerBytes > 16 * 1024) throw IOException("Response headers exceed limit")
            if (line.isEmpty()) break
            if (line.first() == ' ' || line.first() == '\t') throw IOException("Folded HTTP headers are forbidden")
            val separator = line.indexOf(':')
            if (separator <= 0) throw IOException("Malformed HTTP response header")
            val name = line.substring(0, separator).lowercase()
            if (!name.matches(Regex("[a-z0-9!#$%&'*+.^_`|~-]+"))) throw IOException("Invalid HTTP header name")
            val value = line.substring(separator + 1).trim()
            if (value.any { it.code < 0x20 && it != '\t' }) throw IOException("Invalid HTTP header value")
            headers.getOrPut(name) { ArrayList() }.add(value)
        }
        if (headers.containsKey("location")) throw IOException("Redirect header is forbidden")
        if (headers.containsKey("transfer-encoding")) throw IOException("Transfer-Encoding is forbidden")
        val encodings = headers["content-encoding"]
        if (encodings != null && (encodings.size != 1 || !encodings[0].equals("identity", true))) {
            throw IOException("Compressed response bodies are forbidden")
        }
        val lengths = headers["content-length"] ?: throw IOException("Content-Length is required")
        if (lengths.size != 1 || !lengths[0].matches(Regex("0|[1-9][0-9]{0,9}"))) {
            throw IOException("Invalid or duplicate Content-Length")
        }
        val length = lengths[0].toLong()
        if (length > maxBodyBytes || length > 1_048_576) throw IOException("Remote response exceeds configured limit")
        val body = ByteArray(length.toInt())
        var offset = 0
        while (offset < body.size) {
            socket.soTimeout = timeoutMillis(deadline, cancelled, 250)
            try {
                val count = input.read(body, offset, body.size - offset)
                if (count < 0) throw IOException("Remote response ended before Content-Length")
                if (count > 0) offset += count
            } catch (_: SocketTimeoutException) {
                checkActive(deadline, cancelled)
            }
        }
        checkActive(deadline, cancelled)
        return body
    }

    private fun readLine(
        input: java.io.InputStream,
        socket: SSLSocket,
        deadline: Instant,
        cancelled: () -> Boolean,
        maxLineBytes: Int
    ): String {
        val bytes = ByteArrayOutputStream()
        var sawCarriageReturn = false
        while (true) {
            socket.soTimeout = timeoutMillis(deadline, cancelled, 250)
            val next = try {
                input.read()
            } catch (_: SocketTimeoutException) {
                checkActive(deadline, cancelled)
                continue
            }
            if (next < 0) throw IOException("Unexpected end of HTTP headers")
            if (sawCarriageReturn) {
                if (next != 10) throw IOException("HTTP lines must use CRLF")
                return bytes.toString(StandardCharsets.US_ASCII)
            }
            if (next == 13) {
                sawCarriageReturn = true
            } else {
                if (next == 10 || next < 0x20 || next > 0x7e) throw IOException("Invalid HTTP header byte")
                bytes.write(next)
                if (bytes.size() > maxLineBytes) throw IOException("HTTP header line exceeds limit")
            }
        }
    }

    private fun acquirePermit(deadline: Instant, cancelled: () -> Boolean) {
        while (true) {
            checkActive(deadline, cancelled)
            val remaining = Duration.between(clock.instant(), deadline).toMillis().coerceAtLeast(1)
            if (inFlight.tryAcquire(minOf(250L, remaining), TimeUnit.MILLISECONDS)) return
        }
    }

    private fun timeoutMillis(deadline: Instant, cancelled: () -> Boolean, maximum: Int): Int {
        checkActive(deadline, cancelled)
        val remaining = Duration.between(clock.instant(), deadline).toMillis()
        return minOf(maximum.toLong(), remaining.coerceAtLeast(1)).toInt()
    }

    private fun checkActive(deadline: Instant, cancelled: () -> Boolean) {
        if (cancelled()) throw IOException("External request cancelled")
        if (!clock.instant().isBefore(deadline)) throw SocketTimeoutException("External request deadline elapsed")
    }

    private fun parseNumericAddress(value: String): InetAddress {
        if (!value.matches(Regex("[0-9A-Fa-f:.]+"))) throw IOException("Invalid pinned IP literal")
        return try {
            InetAddress.getByName(value)
        } catch (e: Exception) {
            throw IOException("Invalid pinned IP literal", e)
        }
    }

    private fun encodeComponent(value: String): String {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        val hex = "0123456789ABCDEF"
        val result = StringBuilder()
        bytes.forEach { byte ->
            val unsigned = byte.toInt() and 0xff
            val unreserved = (unsigned in 0x41..0x5a) || (unsigned in 0x61..0x7a) ||
                (unsigned in 0x30..0x39) || unsigned == 0x2d || unsigned == 0x2e ||
                unsigned == 0x5f || unsigned == 0x7e
            if (unreserved) result.append(unsigned.toChar())
            else result.append('%').append(hex[unsigned ushr 4]).append(hex[unsigned and 0x0f])
        }
        return result.toString()
    }

    companion object {
        private fun isPublicRoutableIpv4(address: InetAddress): Boolean {
            if (address !is Inet4Address || address.isAnyLocalAddress || address.isLoopbackAddress ||
                address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress) return false
            val b = address.address.map { it.toInt() and 0xff }
            val a = b[0]; val second = b[1]; val third = b[2]
            if (a == 0 || a == 10 || a == 127 || a >= 224) return false
            if (a == 100 && second in 64..127) return false
            if (a == 169 && second == 254) return false
            if (a == 172 && second in 16..31) return false
            if (a == 192 && (second == 0 || second == 2 || second == 168)) return false
            if (a == 192 && second == 88 && third == 99) return false
            if (a == 198 && second in 18..19) return false
            if (a == 198 && second == 51 && third == 100) return false
            if (a == 203 && second == 0 && third == 113) return false
            return true
        }
    }
}
