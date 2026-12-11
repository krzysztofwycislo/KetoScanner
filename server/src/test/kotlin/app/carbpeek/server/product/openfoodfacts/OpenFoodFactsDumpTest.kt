package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.importer.ImportKind
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.http.HttpTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class OpenFoodFactsDumpTest {

    private val lines = listOf("{\"code\": \"5410041066005\"}", "{\"code\": \"0000101209159\"}", "{}")
    private var server: HttpServer? = null
    private val serverRelease = CountDownLatch(1)

    @AfterTest
    fun tearDown() {
        serverRelease.countDown()
        server?.stop(0)
    }

    @Test
    fun `when the URL redirects then the lines and the version of the final answer arrive`() =
        runTest {
            val userAgents = mutableListOf<String?>()
            val baseUrl = startServer { path, exchange ->
                userAgents += exchange.requestHeaders.getFirst("User-Agent")
                when (path) {
                    "/data/dump.jsonl.gz" -> {
                        exchange.responseHeaders.add("Location", "/s3/dump.jsonl.gz")
                        exchange.sendResponseHeaders(302, -1)
                    }

                    else -> {
                        val body = gzip(lines)
                        exchange.responseHeaders.add("Last-Modified", "Thu, 26 Nov 2026 05:41:49 GMT")
                        exchange.responseHeaders.add("ETag", "\"abc\"")
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.write(body)
                    }
                }
            }

            val (read, version) = createDump("$baseUrl/data/dump.jsonl.gz").read { dumpVersion, dumped ->
                dumped.toList() to dumpVersion
            }

            assertEquals(expected = lines, actual = read)
            assertEquals(expected = "Thu, 26 Nov 2026 05:41:49 GMT \"abc\"", actual = version)
            assertEquals(
                expected = List<String?>(2) { "CarbPeek-Server/1.0.0 (support@carbpeek.app)" },
                actual = userAgents,
            )
        }

    @Test
    fun `when the URL is not found then reading fails with the status`() =
        runTest {
            val baseUrl = startServer { _, exchange -> exchange.sendResponseHeaders(404, -1) }

            val error = assertFailsWith<IOException> {
                createDump("$baseUrl/data/dump.jsonl.gz").read { _, dumped -> dumped.toList() }
            }

            assertTrue(actual = "404" in error.message.orEmpty(), message = error.message)
        }

    @Test
    fun `when the gzip stream ends in the middle then reading fails`() =
        runTest {
            val whole = gzip(List(2_000) { "{\"code\": \"$it\", \"product_name\": \"product $it\"}" })
            val baseUrl = serve(whole.copyOf(whole.size / 2))

            assertFailsWith<EOFException> {
                createDump("$baseUrl/dump.jsonl.gz").read { _, dumped -> dumped.toList() }
            }
        }

    @Test
    fun `when the stream goes silent in the middle then reading fails after the stall time`() =
        runTest {
            val baseUrl = startServer { _, exchange ->
                val whole = gzip(List(2_000) { "{\"code\": \"$it\", \"product_name\": \"product $it\"}" })
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write(whole.copyOf(whole.size / 2))
                exchange.responseBody.flush()
                serverRelease.await(10, TimeUnit.SECONDS)
            }
            val start = TimeSource.Monotonic.markNow()

            val error = assertFailsWith<IOException> {
                createDump(url = "$baseUrl/data/dump.jsonl.gz", stallTimeout = 500.milliseconds)
                    .read { _, dumped -> dumped.toList() }
            }

            val duration = start.elapsedNow()
            assertTrue(actual = error.message.orEmpty().startsWith("No data from the dump"), message = error.message)
            assertTrue(actual = duration < 5.seconds, message = "took $duration")
        }

    @Test
    fun `when the reader waits for nothing then a slow consumer does not trip the stall time`() =
        runTest {
            val baseUrl = serve(gzip(lines))

            val read = createDump(url = "$baseUrl/dump.jsonl.gz", stallTimeout = 100.milliseconds).read { _, dumped ->
                dumped.map { line ->
                    Thread.sleep(300)
                    line
                }.toList()
            }

            assertEquals(expected = lines, actual = read)
        }

    @Test
    fun `when the server accepts the request and sends no headers then reading fails after the header time`() =
        runTest {
            val baseUrl = startServer { _, _ -> serverRelease.await(10, TimeUnit.SECONDS) }
            val start = TimeSource.Monotonic.markNow()

            val error = assertFailsWith<IOException> {
                createDump(url = "$baseUrl/dump.jsonl.gz", headerTimeout = 300.milliseconds)
                    .read { _, dumped -> dumped.toList() }
            }

            val duration = start.elapsedNow()
            assertTrue(actual = generateSequence<Throwable>(error) { it.cause }.any { it is HttpTimeoutException })
            assertTrue(actual = duration < 5.seconds, message = "took $duration")
        }

    @Test
    fun `when the server answers 429 then reading fails with the status`() =
        runTest {
            val baseUrl = startServer { _, exchange -> exchange.sendResponseHeaders(429, -1) }

            val error = assertFailsWith<IOException> {
                createDump("$baseUrl/data/dump.jsonl.gz").read { _, dumped -> dumped.toList() }
            }

            assertTrue(actual = "429" in error.message.orEmpty(), message = error.message)
        }

    private fun createDump(
        url: String,
        stallTimeout: Duration = 5.minutes,
        headerTimeout: Duration = 5.seconds,
    ): OpenFoodFactsDump =
        OpenFoodFactsDump(
            url = url,
            kind = ImportKind.FULL,
            coversUntil = null,
            serverVersion = "1.0.0",
            stallTimeout = stallTimeout,
            headerTimeout = headerTimeout,
        )

    private fun serve(body: ByteArray): String =
        startServer { _, exchange ->
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
        }

    private fun startServer(handle: (String, HttpExchange) -> Unit): String {
        val started = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        started.createContext("/") { exchange ->
            try {
                handle(exchange.requestURI.path, exchange)
            } finally {
                exchange.close()
            }
        }
        started.start()
        server = started
        return "http://127.0.0.1:${started.address.port}"
    }

    private fun gzip(lines: List<String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).bufferedWriter(Charsets.UTF_8).use { writer ->
            lines.forEach { line ->
                writer.write(line)
                writer.write("\n")
            }
        }
        return bytes.toByteArray()
    }
}
