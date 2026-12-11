package app.carbpeek.server.product.importer

import app.carbpeek.server.product.openfoodfacts.OpenFoodFactsDump
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val now = Instant.parse("2026-11-26T12:00:00Z")

class ProductImporterTest {

    private val repository = FakeImportRepository()

    @Test
    fun `when a product is sold in the EU then it is saved with its last change and the run start`() =
        runTest {
            val counts = runImport(lineOf(code = "5410041066005", lastModified = 1795675385))

            val saved = repository.recorded.saves.single()
            assertEquals(expected = now, actual = saved.importedAt)
            assertEquals(expected = listOf("5410041066005"), actual = saved.products.map { it.product.barcode })
            assertEquals(
                expected = Instant.fromEpochSeconds(1795675385),
                actual = saved.products.single().sourceModifiedAt,
            )
            assertEquals(expected = 63.0, actual = saved.products.single().product.nutrientsPer100g.carbohydrates)
            assertEquals(
                expected = ImportCounts(linesRead = 1, selected = 1, selectedWithMacros = 1, saved = 1),
                actual = counts,
            )
        }

    @Test
    fun `when a product outside the EU is unknown then it is not saved and counted outside the market`() =
        runTest {
            val counts = runImport(lineOf(code = "0000105000011", countries = listOf("en:united-states")))

            assertEquals(expected = listOf(listOf("0000105000011")), actual = repository.recorded.knownAsked)
            assertEquals(expected = emptyList(), actual = repository.recorded.saves)
            assertEquals(expected = ImportCounts(linesRead = 1, outsideMarket = 1), actual = counts)
        }

    @Test
    fun `when a product outside the EU is already known then it is saved`() =
        runTest {
            repository.known = setOf("0000105000011")

            val counts = runImport(lineOf(code = "0000105000011", countries = listOf("en:united-states")))

            assertEquals(
                expected = listOf("0000105000011"),
                actual = repository.recorded.saves.single().products.map { it.product.barcode },
            )
            assertEquals(expected = 1L, actual = counts.selected)
        }

    @Test
    fun `when lines are not food, have an invalid barcode or are malformed then they are counted and skipped`() =
        runTest {
            val counts = runImport(
                lineOf(code = "5410041066005", productType = "beauty"),
                lineOf(code = "54100410660a5"),
                lineOf(code = "0000"),
                "{\"code\": ",
                "not json",
            )

            assertEquals(expected = emptyList(), actual = repository.recorded.saves)
            assertEquals(expected = emptyList(), actual = repository.recorded.knownAsked)
            assertEquals(
                expected = ImportCounts(linesRead = 5, malformed = 2, notFood = 1, invalidBarcode = 2),
                actual = counts,
            )
        }

    @Test
    fun `when two codes normalise to one barcode then the newer line is kept`() =
        runTest {
            val counts = runImport(
                lineOf(code = "05410041066005", lastModified = 300, name = "newer"),
                lineOf(code = "5410041066005", lastModified = 200, name = "older"),
            )

            val product = repository.recorded.saves.single().products.single().product
            assertEquals(expected = "5410041066005", actual = product.barcode)
            assertEquals(expected = "newer", actual = product.name)
            assertEquals(expected = 1L, actual = counts.duplicates)
            assertEquals(expected = 1L, actual = counts.selected)
        }

    @Test
    fun `when there are more lines than one batch then no save holds more than 1000 products`() =
        runTest {
            val lines = List(2_500) { lineOf(code = (4_000_000_000_000L + it).toString()) }

            val counts = runImport(*lines.toTypedArray())

            assertEquals(
                expected = listOf(1_000, 1_000, 500),
                actual = repository.recorded.saves.map { it.products.size },
            )
            assertEquals(expected = 2_500L, actual = counts.saved)
        }

    @Test
    fun `when the run succeeds then it is started and finished as succeeded with the counts and the version`() =
        runTest {
            val counts = runImport(lineOf(code = "5410041066005"), version = "Thu, 26 Nov 2026 \"etag\"")

            assertEquals(
                expected = listOf(StartedRun(kind = ImportKind.FULL, source = "test dump", startedAt = now)),
                actual = repository.recorded.starts,
            )
            assertEquals(
                expected = listOf(
                    FinishedRun(
                        runId = RUN_ID,
                        result = ImportRunResult(
                            finishedAt = now,
                            version = "Thu, 26 Nov 2026 \"etag\"",
                            counts = counts,
                            coveredUntil = Instant.fromEpochSeconds(1795675385),
                        ),
                        failure = null,
                    ),
                ),
                actual = repository.recorded.finishes,
            )
        }

    @Test
    fun `when a full run saves only changed rows then every selected barcode is marked as selected`() =
        runTest {
            repository.unchanged = setOf("4000000000001")

            val counts = runImport(lineOf(code = "4000000000000"), lineOf(code = "4000000000001"))

            assertEquals(
                expected = listOf(listOf("4000000000000", "4000000000001")),
                actual = repository.recorded.selected,
            )
            assertEquals(expected = 1L, actual = counts.saved)
        }

    @Test
    fun `when a full run ends then the obsolete products up to its newest change are removed and counted`() =
        runTest {
            repository.obsolete = 3

            val counts = runImport(
                lineOf(code = "4000000000000", lastModified = 1795675385),
                lineOf(code = "4000000000001", lastModified = 1795675999),
            )

            assertEquals(expected = listOf(Instant.fromEpochSeconds(1795675999)), actual = repository.recorded.removals)
            assertEquals(expected = 3L, actual = counts.removed)
            assertEquals(expected = 2, actual = repository.recorded.selectedCleared)
            assertEquals(
                expected = listOf(3L to Instant.fromEpochSeconds(1795675999)),
                actual = repository.recorded.finishes.map { it.result.counts.removed to it.result.coveredUntil },
            )
        }

    @Test
    fun `when a line changed after the run start then the full run covers and removes only up to its start`() =
        runTest {
            runImport(
                lineOf(code = "4000000000000", lastModified = 1795675385),
                lineOf(code = "4000000000001", lastModified = (now + 1.days).epochSeconds),
            )

            assertEquals(expected = listOf(now), actual = repository.recorded.removals)
            assertEquals(
                expected = listOf(now),
                actual = repository.recorded.finishes.map { it.result.coveredUntil },
            )
        }

    @Test
    fun `when a full run would remove more than 5 percent then it fails and removes nothing`() =
        runTest {
            repository.imported = 100
            repository.obsolete = 6

            val thrown = assertFailsWith<IllegalStateException> { runImport(lineOf(code = "4000000000000")) }

            assertEquals(expected = "Refused to remove 6 of 100 imported products", actual = thrown.message)
            assertEquals(expected = emptyList(), actual = repository.recorded.removals)
            assertEquals(
                expected = listOf("java.lang.IllegalStateException"),
                actual = repository.recorded.finishes.map { it.failure },
            )
        }

    @Test
    fun `when a daily run ends then nothing is marked as selected or removed and it covers the time of its file`() =
        runTest {
            repository.obsolete = 3
            val coversUntil = Instant.fromEpochSeconds(1796020408)

            val counts = createImporter().run(
                FakeProductDump(
                    lines = sequenceOf(lineOf(code = "4000000000000")),
                    version = "v1",
                    kind = ImportKind.DAILY,
                    coversUntil = coversUntil,
                ),
            )

            assertEquals(expected = 0, actual = repository.recorded.selectedCleared)
            assertEquals(expected = emptyList(), actual = repository.recorded.selected)
            assertEquals(expected = emptyList(), actual = repository.recorded.removals)
            assertEquals(expected = 0L, actual = counts.removed)
            assertEquals(
                expected = listOf(StartedRun(kind = ImportKind.DAILY, source = "test dump", startedAt = now)),
                actual = repository.recorded.starts,
            )
            assertEquals(
                expected = listOf(coversUntil),
                actual = repository.recorded.finishes.map { it.result.coveredUntil },
            )
        }

    @Test
    fun `when the reader fails then the run is finished as failed and the exception reaches the caller`() =
        runTest {
            val failure = IOException("Unexpected end of ZLIB input stream")
            val lines = sequence {
                repeat(1_000) { yield(lineOf(code = (4_000_000_000_000L + it).toString())) }
                throw failure
            }

            val thrown = assertFailsWith<IOException> {
                createImporter().run(FakeProductDump(lines = lines, version = "v1"))
            }

            assertSame(expected = failure, actual = thrown)
            assertEquals(expected = 1, actual = repository.recorded.saves.size)
            assertEquals(expected = emptyList(), actual = repository.recorded.removals)
            assertEquals(
                expected = listOf(
                    FinishedRun(
                        runId = RUN_ID,
                        result = ImportRunResult(
                            finishedAt = now,
                            version = "v1",
                            counts = ImportCounts(
                                linesRead = 1_000,
                                selected = 1_000,
                                selectedWithMacros = 1_000,
                                saved = 1_000,
                            ),
                            coveredUntil = Instant.fromEpochSeconds(1795675385),
                        ),
                        failure = "java.io.IOException",
                    ),
                ),
                actual = repository.recorded.finishes,
            )
        }

    @Test
    fun `when the download goes silent then the run is finished as failed and the exception reaches the caller`() =
        runTest {
            val release = CountDownLatch(1)
            val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            server.createContext("/") { exchange ->
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write(gzipStart(lineOf(code = "5410041066005")))
                exchange.responseBody.flush()
                release.await(10, TimeUnit.SECONDS)
                exchange.close()
            }
            server.start()
            val dump = createDump(port = server.address.port, stallTimeout = 500.milliseconds)

            try {
                val thrown = assertFailsWith<IOException> { createImporter().run(dump) }

                assertTrue(
                    actual = thrown.message.orEmpty().startsWith("No data from the dump"),
                    message = thrown.message,
                )
                assertEquals(
                    expected = listOf("java.io.IOException"),
                    actual = repository.recorded.finishes.map { it.failure },
                )
            } finally {
                release.countDown()
                server.stop(0)
            }
        }

    @Test
    fun `when saving fails while the real dump is read then the save exception reaches the caller and is recorded`() =
        runTest {
            val failure = IllegalStateException("database gone")
            repository.saveFailure = failure
            val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            server.createContext("/") { exchange ->
                val body = gzipWhole(lineOf(code = "5410041066005"))
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
                exchange.close()
            }
            server.start()
            val dump = createDump(port = server.address.port)

            try {
                val thrown = assertFailsWith<IllegalStateException> { createImporter().run(dump) }

                assertTrue(actual = generateSequence<Throwable>(thrown) { it.cause }.any { it === failure })
                assertEquals(
                    expected = listOf("java.lang.IllegalStateException"),
                    actual = repository.recorded.finishes.map { it.failure },
                )
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `when recording the failure fails too then the original exception reaches the caller`() =
        runTest {
            val failure = IOException("cut")
            repository.finishFailure = IllegalStateException("database gone")

            val thrown = assertFailsWith<IOException> {
                createImporter().run(FakeProductDump(lines = sequence<String> { throw failure }, version = null))
            }

            assertSame(expected = failure, actual = thrown)
            assertEquals(expected = listOf("database gone"), actual = thrown.suppressed.map { it.message })
        }

    private suspend fun runImport(
        vararg lines: String,
        version: String? = "v1",
    ): ImportCounts = createImporter().run(FakeProductDump(lines = lines.asSequence(), version = version))

    private fun createImporter(): ProductImporter =
        ProductImporter(
            repository = repository,
            recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
            remover = ObsoleteProductRemover(repository),
            clock = FixedClock,
        )

    private fun createDump(
        port: Int,
        stallTimeout: Duration = 5.minutes,
    ): OpenFoodFactsDump =
        OpenFoodFactsDump(
            url = "http://127.0.0.1:$port/dump.jsonl.gz",
            kind = ImportKind.FULL,
            coversUntil = null,
            serverVersion = "1.0.0",
            stallTimeout = stallTimeout,
        )

    private fun lineOf(
        code: String,
        countries: List<String> = listOf("en:france"),
        productType: String = "food",
        lastModified: Long = 1795675385,
        name: String = "Tuc",
    ): String =
        buildJsonObject {
            put("code", code)
            put("product_name", name)
            put("product_type", productType)
            put("last_modified_t", lastModified)
            putJsonArray("countries_tags") { countries.forEach { add(JsonPrimitive(it)) } }
            putJsonObject("nutrition") {
                putJsonObject("aggregated_set") {
                    put("per", "100g")
                    put("preparation", "as_sold")
                    putJsonObject("nutrients") {
                        putNutrient(name = "carbohydrates", value = 63.0)
                        putNutrient(name = "fat", value = 23.0)
                        putNutrient(name = "proteins", value = 7.8)
                    }
                }
            }
        }.toString()

    private fun gzipWhole(line: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { gzip -> gzip.write("$line\n".toByteArray(Charsets.UTF_8)) }
        return bytes.toByteArray()
    }

    private fun gzipStart(line: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        val gzip = GZIPOutputStream(bytes, true)
        gzip.write("$line\n".toByteArray(Charsets.UTF_8))
        gzip.flush()
        return bytes.toByteArray()
    }

    private fun JsonObjectBuilder.putNutrient(
        name: String,
        value: Double,
    ) {
        putJsonObject(name) {
            put("value", value)
            put("unit", "g")
            put("source", "packaging")
        }
    }
}

private object FixedClock : Clock {
    override fun now(): Instant = app.carbpeek.server.product.importer.now
}

private class FakeProductDump(
    private val lines: Sequence<String>,
    private val version: String?,
    override val kind: ImportKind = ImportKind.FULL,
    override val coversUntil: Instant? = null,
) : ProductDump {
    override val source: String = "test dump"

    override suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T =
        block(version, lines.asFlow())
}
