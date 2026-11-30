package app.carbpeek.server.product.importer

import app.carbpeek.server.config.ProductImportConfig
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

private val now = Instant.parse("2026-11-26T12:00:00Z")

class ProductImporterTest {

    private val repository = FakeImportRepository()

    @Test
    fun `when a product is sold in the EU then it is saved with its last change and the run start`() =
        runTest {
            val counts = createImporter(lineOf(code = "5410041066005", lastModified = 1795675385)).run()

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
            val counts = createImporter(lineOf(code = "0000105000011", countries = listOf("en:united-states"))).run()

            assertEquals(expected = listOf(listOf("0000105000011")), actual = repository.recorded.knownAsked)
            assertEquals(expected = emptyList(), actual = repository.recorded.saves)
            assertEquals(expected = ImportCounts(linesRead = 1, outsideMarket = 1), actual = counts)
        }

    @Test
    fun `when a product outside the EU is already known then it is saved`() =
        runTest {
            repository.known = setOf("0000105000011")

            val counts = createImporter(lineOf(code = "0000105000011", countries = listOf("en:united-states"))).run()

            assertEquals(
                expected = listOf("0000105000011"),
                actual = repository.recorded.saves.single().products.map { it.product.barcode },
            )
            assertEquals(expected = 1L, actual = counts.selected)
        }

    @Test
    fun `when lines are not food, have an invalid barcode or are malformed then they are counted and skipped`() =
        runTest {
            val counts = createImporter(
                lineOf(code = "5410041066005", productType = "beauty"),
                lineOf(code = "54100410660a5"),
                lineOf(code = "0000"),
                "{\"code\": ",
                "not json",
            ).run()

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
            val counts = createImporter(
                lineOf(code = "05410041066005", lastModified = 300, name = "newer"),
                lineOf(code = "5410041066005", lastModified = 200, name = "older"),
            ).run()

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

            val counts = createImporter(*lines.toTypedArray()).run()

            assertEquals(
                expected = listOf(1_000, 1_000, 500),
                actual = repository.recorded.saves.map { it.products.size },
            )
            assertEquals(expected = 2_500L, actual = counts.saved)
        }

    @Test
    fun `when the run succeeds then it is started and finished as succeeded with the counts and the version`() =
        runTest {
            val counts = createImporter(lineOf(code = "5410041066005"), version = "Thu, 26 Nov 2026 \"etag\"").run()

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
                        ),
                        failure = null,
                    ),
                ),
                actual = repository.recorded.finishes,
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
            val importer = ProductImporter(
                dump = FakeProductDump(lines = lines, version = "v1"),
                repository = repository,
                recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
                clock = FixedClock,
            )

            val thrown = assertFailsWith<IOException> { importer.run() }

            assertSame(expected = failure, actual = thrown)
            assertEquals(expected = 1, actual = repository.recorded.saves.size)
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
            val importer = ProductImporter(
                dump = OpenFoodFactsDump(
                    config = ProductImportConfig(dumpUrl = "http://127.0.0.1:${server.address.port}/dump.jsonl.gz"),
                    serverVersion = "1.0.0",
                    stallTimeout = 500.milliseconds,
                ),
                repository = repository,
                recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
                clock = FixedClock,
            )

            try {
                val thrown = assertFailsWith<IOException> { importer.run() }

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
            val importer = ProductImporter(
                dump = OpenFoodFactsDump(
                    config = ProductImportConfig(dumpUrl = "http://127.0.0.1:${server.address.port}/dump.jsonl.gz"),
                    serverVersion = "1.0.0",
                ),
                repository = repository,
                recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
                clock = FixedClock,
            )

            try {
                val thrown = assertFailsWith<IllegalStateException> { importer.run() }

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
            val importer = ProductImporter(
                dump = FakeProductDump(lines = sequence<String> { throw failure }, version = null),
                repository = repository,
                recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
                clock = FixedClock,
            )

            val thrown = assertFailsWith<IOException> { importer.run() }

            assertSame(expected = failure, actual = thrown)
            assertEquals(expected = listOf("database gone"), actual = thrown.suppressed.map { it.message })
        }

    private fun createImporter(
        vararg lines: String,
        version: String? = "v1",
    ): ProductImporter =
        ProductImporter(
            dump = FakeProductDump(lines = lines.asSequence(), version = version),
            repository = repository,
            recorder = ImportRunRecorder(repository = repository, clock = FixedClock),
            clock = FixedClock,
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

private const val RUN_ID = 7L

private object FixedClock : Clock {
    override fun now(): Instant = app.carbpeek.server.product.importer.now
}

private class FakeProductDump(
    private val lines: Sequence<String>,
    private val version: String?,
) : ProductDump {
    override val source: String = "test dump"

    override suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T =
        block(version, lines.asFlow())
}

private data class StartedRun(
    val kind: ImportKind,
    val source: String,
    val startedAt: Instant,
)

private data class SavedBatch(
    val products: List<ImportedProduct>,
    val importedAt: Instant,
)

private data class FinishedRun(
    val runId: Long,
    val result: ImportRunResult,
    val failure: String?,
)

private class RecordedImport {
    val starts = mutableListOf<StartedRun>()
    val knownAsked = mutableListOf<List<String>>()
    val saves = mutableListOf<SavedBatch>()
    val finishes = mutableListOf<FinishedRun>()
}

private class FakeImportRepository : ImportRepository {
    val recorded = RecordedImport()
    var known: Set<String> = emptySet()
    var finishFailure: Exception? = null
    var saveFailure: Exception? = null

    override suspend fun startRun(
        kind: ImportKind,
        source: String,
        startedAt: Instant,
    ): Long {
        recorded.starts += StartedRun(kind = kind, source = source, startedAt = startedAt)
        return RUN_ID
    }

    override suspend fun findKnown(barcodes: Collection<String>): Set<String> {
        recorded.knownAsked += barcodes.toList()
        return barcodes.filter { it in known }.toSet()
    }

    override suspend fun save(
        products: List<ImportedProduct>,
        importedAt: Instant,
    ): Int {
        saveFailure?.let { throw it }
        recorded.saves += SavedBatch(products = products, importedAt = importedAt)
        return products.size
    }

    override suspend fun finishSucceeded(
        runId: Long,
        result: ImportRunResult,
    ) {
        recorded.finishes += FinishedRun(runId = runId, result = result, failure = null)
    }

    override suspend fun finishFailed(
        runId: Long,
        result: ImportRunResult,
        failure: String,
    ) {
        finishFailure?.let { throw it }
        recorded.finishes += FinishedRun(runId = runId, result = result, failure = failure)
    }
}
