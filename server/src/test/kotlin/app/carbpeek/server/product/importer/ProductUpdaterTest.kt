package app.carbpeek.server.product.importer

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val FULL = "full"
private val now = Instant.parse("2026-11-30T12:00:00Z")
private val coversFrom = Instant.fromEpochSeconds(1795675416)
private val first = dailyFile(from = coversFrom, until = coversFrom + 1.days)
private val second = dailyFile(from = coversFrom + 1.days, until = coversFrom + 2.days)
private val third = dailyFile(from = coversFrom + 2.days, until = coversFrom + 3.days)

class ProductUpdaterTest {

    private val repository = FakeImportRepository()

    @Test
    fun `when no run has succeeded then everything is reloaded and the files after the reload are applied`() =
        runTest {
            val dumps = FakeProductDumps(
                files = listOf(first, second, third),
                fullChange = second.coversFrom + 100.seconds,
            )

            val counts = createUpdater(dumps).update()

            assertEquals(expected = listOf(FULL, second.name, third.name), actual = dumps.requested)
            assertEquals(
                expected = listOf(ImportKind.FULL, ImportKind.DAILY, ImportKind.DAILY),
                actual = repository.recorded.starts.map { it.kind },
            )
            assertEquals(expected = 3, actual = counts.size)
            assertEquals(expected = 10_000L, actual = testScheduler.currentTime)
        }

    @Test
    fun `when the last full reload started more than 30 days ago then everything is reloaded first`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 31.days
            val dumps = FakeProductDumps(files = listOf(first, second, third), fullChange = third.coversUntil)

            createUpdater(dumps).update()

            assertEquals(expected = listOf(FULL), actual = dumps.requested)
        }

    @Test
    fun `when the imported data ends before the oldest listed file then everything is reloaded first`() =
        runTest {
            repository.importedBefore = first.coversFrom - 1.seconds
            repository.lastFullReloadAt = now - 1.days
            val dumps = FakeProductDumps(files = listOf(first, second, third), fullChange = third.coversFrom)

            createUpdater(dumps).update()

            assertEquals(expected = listOf(FULL, third.name), actual = dumps.requested)
        }

    @Test
    fun `when two listed files after the imported data do not join then everything is reloaded first`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 1.days
            val dumps = FakeProductDumps(files = listOf(first, third), fullChange = third.coversFrom)

            createUpdater(dumps).update()

            assertEquals(expected = listOf(FULL, third.name), actual = dumps.requested)
        }

    @Test
    fun `when two listed files do not join before the imported data then only the due files are applied`() =
        runTest {
            repository.importedBefore = third.coversFrom + 1.seconds
            repository.lastFullReloadAt = now - 1.days
            val dumps = FakeProductDumps(files = listOf(first, third), fullChange = third.coversUntil)

            createUpdater(dumps).update()

            assertEquals(expected = listOf(third.name), actual = dumps.requested)
        }

    @Test
    fun `when the reload is recent and the files join then only the newer files are applied oldest first`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 1.days
            val dumps = FakeProductDumps(files = listOf(first, second, third))

            val counts = createUpdater(dumps).update()

            assertEquals(expected = listOf(second.name, third.name), actual = dumps.requested)
            assertEquals(expected = 2, actual = counts.size)
            assertEquals(
                expected = listOf(second.coversUntil, third.coversUntil),
                actual = repository.recorded.finishes.map { it.result.coveredUntil },
            )
        }

    @Test
    fun `when nothing is due then no run is started`() =
        runTest {
            repository.importedBefore = third.coversUntil
            repository.lastFullReloadAt = now - 1.days
            val dumps = FakeProductDumps(files = listOf(first, second, third))

            val counts = createUpdater(dumps).update()

            assertEquals(expected = emptyList(), actual = counts)
            assertEquals(expected = emptyList(), actual = dumps.requested)
            assertEquals(expected = emptyList(), actual = repository.recorded.starts)
        }

    @Test
    fun `when the second file fails then the loop stops, the first stays and the exception reaches the caller`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 1.days
            val failure = IOException("Open Food Facts dump answered HTTP 429")
            val dumps = FakeProductDumps(
                files = listOf(first, second, third, dailyFile(from = third.coversUntil, until = now)),
                failures = mapOf(third to failure),
            )

            val thrown = assertFailsWith<IOException> { createUpdater(dumps).update() }

            assertTrue(actual = generateSequence<Throwable>(thrown) { it.cause }.any { it === failure })
            assertEquals(expected = listOf(second.name, third.name), actual = dumps.requested)
            assertEquals(
                expected = listOf(null, "java.io.IOException"),
                actual = repository.recorded.finishes.map { it.failure },
            )
        }

    @Test
    fun `when a reload due only by age fails then the due files are still applied and the reload failure is thrown`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 31.days
            val failure = IOException("Open Food Facts dump answered HTTP 503")
            val dumps = FakeProductDumps(files = listOf(first, second, third), fullFailure = failure)

            val thrown = assertFailsWith<IOException> { createUpdater(dumps).update() }

            assertTrue(actual = generateSequence<Throwable>(thrown) { it.cause }.any { it === failure })
            assertEquals(expected = listOf(FULL, second.name, third.name), actual = dumps.requested)
            assertEquals(
                expected = listOf("java.io.IOException", null, null),
                actual = repository.recorded.finishes.map { it.failure },
            )
        }

    @Test
    fun `when a reload due to a gap fails then no daily file is applied and the reload failure is thrown`() =
        runTest {
            repository.importedBefore = first.coversUntil
            repository.lastFullReloadAt = now - 1.days
            val failure = IOException("Open Food Facts dump answered HTTP 503")
            val dumps = FakeProductDumps(files = listOf(first, third), fullFailure = failure)

            val thrown = assertFailsWith<IOException> { createUpdater(dumps).update() }

            assertTrue(actual = generateSequence<Throwable>(thrown) { it.cause }.any { it === failure })
            assertEquals(expected = listOf(FULL), actual = dumps.requested)
            assertEquals(
                expected = listOf("java.io.IOException"),
                actual = repository.recorded.finishes.map { it.failure },
            )
        }

    @Test
    fun `when a reload is asked then only the full dump is imported`() =
        runTest {
            val dumps = FakeProductDumps(files = listOf(first), fullChange = first.coversUntil)

            createUpdater(dumps).reload()

            assertEquals(expected = listOf(FULL), actual = dumps.requested)
        }

    private fun createUpdater(dumps: ProductDumps): ProductUpdater =
        ProductUpdater(
            dumps = dumps,
            importer = ProductImporter(
                repository = repository,
                recorder = ImportRunRecorder(repository = repository, clock = UpdaterClock),
                remover = ObsoleteProductRemover(repository),
                clock = UpdaterClock,
            ),
            repository = repository,
            clock = UpdaterClock,
        )
}

private fun dailyFile(
    from: Instant,
    until: Instant,
): DailyFile {
    val name = "openfoodfacts_products_${from.epochSeconds}_${until.epochSeconds}.json.gz"
    return DailyFile(
        name = name,
        url = "https://static.example.org/delta/$name",
        coversFrom = from,
        coversUntil = until,
    )
}

private fun lineOf(lastChange: Instant): String =
    "{\"code\": \"4000000000000\", \"countries_tags\": [\"en:france\"], " +
        "\"last_modified_t\": ${lastChange.epochSeconds}}"

private object UpdaterClock : Clock {
    override fun now(): Instant = app.carbpeek.server.product.importer.now
}

private class FakeProductDumps(
    private val files: List<DailyFile>,
    private val fullChange: Instant = files.last().coversUntil,
    private val failures: Map<DailyFile, Exception> = emptyMap(),
    private val fullFailure: Exception? = null,
) : ProductDumps {
    val requested = mutableListOf<String>()

    override fun full(): ProductDump {
        requested += FULL
        val lines = if (fullFailure == null) sequenceOf(lineOf(fullChange)) else sequence { throw fullFailure }
        return FakeDump(kind = ImportKind.FULL, coversUntil = null, lines = lines)
    }

    override fun daily(file: DailyFile): ProductDump {
        requested += file.name
        val failure = failures[file]
        val lines = if (failure == null) sequenceOf(lineOf(file.coversUntil)) else sequence { throw failure }
        return FakeDump(kind = ImportKind.DAILY, coversUntil = file.coversUntil, lines = lines)
    }

    override suspend fun dailyFiles(): List<DailyFile> = files
}

private class FakeDump(
    override val kind: ImportKind,
    override val coversUntil: Instant?,
    private val lines: Sequence<String>,
) : ProductDump {
    override val source: String = "test dump"

    override suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T =
        block(null, lines.asFlow())
}
