package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.config.ProductImportConfig
import app.carbpeek.server.product.importer.DailyFile
import app.carbpeek.server.product.importer.ImportKind
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val NEWER = "openfoodfacts_products_1795934560_1796020408.json.gz"
private const val OLDER = "openfoodfacts_products_1795848505_1795934560.json.gz"

class OpenFoodFactsDumpsTest {

    private var server: HttpServer? = null

    @AfterTest
    fun tearDown() {
        server?.stop(0)
    }

    @Test
    fun `when a daily file name is parsed then it gives the first and the last change and the resolved URL`() {
        val file = parseDailyFileName(
            name = NEWER,
            indexUrl = "https://static.example.org/data/delta/index.txt",
            lineNumber = 1,
        )

        assertEquals(
            expected = DailyFile(
                name = NEWER,
                url = "https://static.example.org/data/delta/$NEWER",
                coversFrom = Instant.fromEpochSeconds(1795934560),
                coversUntil = Instant.fromEpochSeconds(1796020408),
            ),
            actual = file,
        )
    }

    @Test
    fun `when the index lists files newest first with a blank line then they come back oldest first`() =
        runTest {
            val baseUrl = serve(status = 200, body = "$NEWER\n\n$OLDER\n")

            val files = createDumps(baseUrl).dailyFiles()

            assertEquals(expected = listOf(OLDER, NEWER), actual = files.map { it.name })
            assertEquals(
                expected = listOf("$baseUrl/data/delta/$OLDER", "$baseUrl/data/delta/$NEWER"),
                actual = files.map { it.url },
            )
        }

    @Test
    fun `when the index has a line that is no daily file then reading it fails`() =
        runTest {
            val baseUrl = serve(status = 200, body = "$NEWER\nopenfoodfacts_products.csv.gz\n")

            val error = assertFailsWith<IOException> { createDumps(baseUrl).dailyFiles() }

            assertTrue(actual = "line 2" in error.message.orEmpty(), message = error.message)
        }

    @Test
    fun `when the index answers 429 then reading it fails with the status`() =
        runTest {
            val baseUrl = serve(status = 429, body = "")

            val error = assertFailsWith<IOException> { createDumps(baseUrl).dailyFiles() }

            assertTrue(actual = "429" in error.message.orEmpty(), message = error.message)
        }

    @Test
    fun `when the index body stalls after the headers then reading it fails within the time limit`() =
        runTest {
            val release = CountDownLatch(1)
            val started = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            started.createContext("/") { exchange ->
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write("$NEWER\n".toByteArray(Charsets.UTF_8))
                exchange.responseBody.flush()
                release.await(10, TimeUnit.SECONDS)
                exchange.close()
            }
            started.start()
            server = started

            try {
                val error = assertFailsWith<IOException> {
                    createDumps(
                        baseUrl = "http://127.0.0.1:${started.address.port}",
                        indexTimeout = 500.milliseconds,
                    ).dailyFiles()
                }

                assertTrue(actual = error.message.orEmpty().endsWith("within 500ms"), message = error.message)
            } finally {
                release.countDown()
            }
        }

    @Test
    fun `when dumps are made then the full one has no end time and a daily one has that of its file`() {
        val dumps = createDumps("https://static.example.org")
        val file = parseDailyFileName(name = NEWER, indexUrl = "https://static.example.org/delta/", lineNumber = 1)

        val full = dumps.full()
        val daily = dumps.daily(file)

        assertEquals(
            expected = listOf(
                Triple("https://static.example.org/dump.jsonl.gz", ImportKind.FULL, null),
                Triple("https://static.example.org/delta/$NEWER", ImportKind.DAILY, file.coversUntil),
            ),
            actual = listOf(full, daily).map { Triple(it.source, it.kind, it.coversUntil) },
        )
    }

    private fun createDumps(
        baseUrl: String,
        indexTimeout: Duration = 5.seconds,
    ): OpenFoodFactsDumps =
        OpenFoodFactsDumps(
            config = ProductImportConfig(
                dumpUrl = "$baseUrl/dump.jsonl.gz",
                dailyIndexUrl = "$baseUrl/data/delta/index.txt",
            ),
            serverVersion = "1.0.0",
            indexTimeout = indexTimeout,
        )

    private fun serve(
        status: Int,
        body: String,
    ): String {
        val started = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        started.createContext("/") { exchange -> respond(exchange = exchange, status = status, body = body) }
        started.start()
        server = started
        return "http://127.0.0.1:${started.address.port}"
    }

    private fun respond(
        exchange: HttpExchange,
        status: Int,
        body: String,
    ) {
        exchange.use {
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }
}
