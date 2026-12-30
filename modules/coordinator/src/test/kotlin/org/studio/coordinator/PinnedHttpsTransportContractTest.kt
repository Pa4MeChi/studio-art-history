package org.studio.coordinator

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyStore
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

fun runPinnedHttpsTransportContractTests() {
    val directory = Files.createTempDirectory("studio-pinned-https")
    val executor = Executors.newSingleThreadExecutor()
    try {
        val serverStorePath = directory.resolve("server.p12")
        val trustStorePath = directory.resolve("trust.p12")
        val certificatePath = directory.resolve("server.cer")
        val password = "changeit".toCharArray()
        val keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString()

        fun runKeytool(vararg arguments: String) {
            val process = ProcessBuilder(keytool, *arguments).redirectErrorStream(true).start()
            val output = process.inputStream.readBytes().toString(StandardCharsets.UTF_8)
            check(process.waitFor(20, TimeUnit.SECONDS)) { "keytool timed out: $output" }
            check(process.exitValue() == 0) { "keytool failed: $output" }
        }

        runKeytool(
            "-genkeypair", "-alias", "server", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "2", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost",
            "-storetype", "PKCS12", "-keystore", serverStorePath.toString(),
            "-storepass", "changeit", "-keypass", "changeit", "-noprompt"
        )
        runKeytool(
            "-exportcert", "-alias", "server", "-keystore", serverStorePath.toString(),
            "-storepass", "changeit", "-file", certificatePath.toString()
        )
        runKeytool(
            "-importcert", "-alias", "server", "-file", certificatePath.toString(),
            "-keystore", trustStorePath.toString(), "-storetype", "PKCS12",
            "-storepass", "changeit", "-noprompt"
        )

        val serverStore = KeyStore.getInstance("PKCS12")
        Files.newInputStream(serverStorePath).use { serverStore.load(it, password) }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyManagers.init(serverStore, password)
        val serverContext = SSLContext.getInstance("TLS")
        serverContext.init(keyManagers.keyManagers, null, SecureRandom())

        val trustStore = KeyStore.getInstance("PKCS12")
        Files.newInputStream(trustStorePath).use { trustStore.load(it, password) }
        val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trustManagers.init(trustStore)
        val clientContext = SSLContext.getInstance("TLS")
        clientContext.init(null, trustManagers.trustManagers, SecureRandom())

        fun serve(status: String, headers: String, body: ByteArray): Pair<SSLServerSocket, java.util.concurrent.Future<String>> {
            val server = serverContext.serverSocketFactory.createServerSocket(
                0, 10, InetAddress.getByName("127.0.0.1")
            ) as SSLServerSocket
            server.soTimeout = 10_000
            val requestLine = AtomicReference<String>()
            val future = executor.submit<String> {
                server.use {
                    val socket = server.accept() as SSLSocket
                    socket.use {
                        socket.soTimeout = 5_000
                        socket.startHandshake()
                        val reader = BufferedReader(InputStreamReader(socket.inputStream, StandardCharsets.US_ASCII))
                        requestLine.set(reader.readLine())
                        while (reader.readLine()?.isNotEmpty() == true) { }
                        val headerBytes = headers.toByteArray(StandardCharsets.US_ASCII)
                        val output = socket.getOutputStream()
                        output.write("HTTP/1.1 $status\r\n".toByteArray(StandardCharsets.US_ASCII))
                        output.write(headerBytes)
                        output.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
                        output.write(body)
                        output.flush()
                    }
                }
                requestLine.get()
            }
            return server to future
        }

        val route = FixedHttpsRoute(
            "museum-test-route", java.net.URI("https://localhost/api/items"),
            setOf("q"), 256, setOf("127.0.0.1")
        )
        val fixedClock = Clock.fixed(Instant.parse("2026-12-28T07:00:00Z"), ZoneOffset.UTC)

        val body = "catalogue result".toByteArray(StandardCharsets.UTF_8)
        val (successServer, successFuture) = serve(
            "200 OK", "Content-Length: ${body.size}\r\nConnection: close\r\n", body
        )
        val successRoute = FixedHttpsRoute(
            "museum-test-route", java.net.URI("https://localhost/api/items"),
            setOf("q"), 256, setOf("127.0.0.1")
        )
        val successTransport = PinnedHttpsTransport(clientContext.socketFactory, fixedClock, true, successServer.localPort)
        val response = successTransport.get(
            successRoute, mapOf("q" to "water colour & ink"),
            Instant.parse("2026-12-28T07:00:10Z")
        ) { false }
        check(response.contentEquals(body))
        check(successFuture.get(10, TimeUnit.SECONDS) ==
            "GET /api/items?q=water%20colour%20%26%20ink HTTP/1.1")

        val (redirectServer, redirectFuture) = serve(
            "302 Found", "Location: https://other.example/\r\nContent-Length: 0\r\nConnection: close\r\n",
            ByteArray(0)
        )
        val redirectRoute = FixedHttpsRoute(
            "museum-test-route", java.net.URI("https://localhost/api/items"),
            setOf("q"), 256, setOf("127.0.0.1")
        )
        val redirectTransport = PinnedHttpsTransport(clientContext.socketFactory, fixedClock, true, redirectServer.localPort)
        check(runCatching {
            redirectTransport.get(redirectRoute, emptyMap(), Instant.parse("2026-12-28T07:00:10Z")) { false }
        }.isFailure)
        redirectFuture.get(10, TimeUnit.SECONDS)

        val (chunkedServer, chunkedFuture) = serve(
            "200 OK", "Transfer-Encoding: chunked\r\nConnection: close\r\n",
            "0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)
        )
        val chunkedRoute = FixedHttpsRoute(
            "museum-test-route", java.net.URI("https://localhost/api/items"),
            setOf("q"), 256, setOf("127.0.0.1")
        )
        val chunkedTransport = PinnedHttpsTransport(clientContext.socketFactory, fixedClock, true, chunkedServer.localPort)
        check(runCatching {
            chunkedTransport.get(chunkedRoute, emptyMap(), Instant.parse("2026-12-28T07:00:10Z")) { false }
        }.isFailure)
        chunkedFuture.get(10, TimeUnit.SECONDS)

        val (mismatchServer, mismatchFuture) = serve(
            "200 OK", "Content-Length: 0\\r\\nConnection: close\\r\\n", ByteArray(0)
        )
        val mismatchRoute = FixedHttpsRoute(
            "museum-test-route", java.net.URI("https://otherhost.example/api/items"),
            setOf("q"), 256, setOf("127.0.0.1")
        )
        val mismatchTransport = PinnedHttpsTransport(
            clientContext.socketFactory, fixedClock, true, mismatchServer.localPort
        )
        check(runCatching {
            mismatchTransport.get(mismatchRoute, emptyMap(), Instant.parse("2026-12-28T07:00:10Z")) { false }
        }.isFailure)
        check(runCatching { mismatchFuture.get(10, TimeUnit.SECONDS) }.isFailure)

        val publicTransport = PinnedHttpsTransport(Clock.systemUTC())
        check(runCatching {
            publicTransport.get(route, emptyMap(), Instant.now().plusSeconds(2)) { false }
        }.isFailure)
        val reservedRoute = FixedHttpsRoute(
            "reserved-test-route", java.net.URI("https://museum.example/api/items"),
            emptySet(), 128, setOf("203.0.113.10")
        )
        check(runCatching {
            publicTransport.get(reservedRoute, emptyMap(), Instant.now().plusSeconds(2)) { false }
        }.isFailure)
        check(runCatching {
            successTransport.get(successRoute, mapOf("unapproved" to "x"),
                Instant.parse("2026-12-28T07:00:10Z")) { false }
        }.isFailure)
        check(runCatching {
            successTransport.get(successRoute, emptyMap(),
                Instant.parse("2026-12-28T06:59:59Z")) { false }
        }.isFailure)
        check(runCatching {
            successTransport.get(successRoute, emptyMap(),
                Instant.parse("2026-12-28T07:00:10Z")) { true }
        }.isFailure)

        println("pinned HTTPS transport contract tests: PASS")
    } finally {
        executor.shutdownNow()
        directory.toFile().deleteRecursively()
    }
}
