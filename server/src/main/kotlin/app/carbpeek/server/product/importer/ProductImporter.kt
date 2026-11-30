package app.carbpeek.server.product.importer

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.chunked
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.withIndex
import org.slf4j.LoggerFactory
import kotlin.time.Clock

private const val BATCH_SIZE = 1_000
private const val PROGRESS_EVERY_LINES = 100_000L

internal class ProductImporter(
    private val dump: ProductDump,
    private val repository: ImportRepository,
    private val recorder: ImportRunRecorder,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(ProductImporter::class.java)

    suspend fun run(): ImportCounts =
        recorder.record(kind = ImportKind.FULL, source = dump.source) { run ->
            dump.read { version, lines ->
                run.version = version
                importLines(run = run, lines = lines)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun importLines(
        run: ImportRun,
        lines: Flow<String>,
    ) {
        val selector = BatchSelector(repository)
        lines
            .chunked(BATCH_SIZE)
            .withIndex()
            .map { (index, batch) -> selector.select(lines = batch, firstLineNumber = index * BATCH_SIZE + 1L) }
            .map { selection -> selection.counts.copy(saved = save(products = selection.products, run = run)) }
            .onEach(run::add)
            .onEach { logProgress(run) }
            .collect()
    }

    private suspend fun save(
        products: List<ImportedProduct>,
        run: ImportRun,
    ): Long =
        if (products.isEmpty()) {
            0
        } else {
            repository.save(products = products, importedAt = run.startedAt).toLong()
        }

    private fun logProgress(run: ImportRun) {
        if (run.counts.linesRead % PROGRESS_EVERY_LINES == 0L) {
            logger.info("Import progress after {}: {}", clock.now() - run.startedAt, run.counts)
        }
    }
}
