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
    private val repository: ImportRepository,
    private val recorder: ImportRunRecorder,
    private val remover: ObsoleteProductRemover,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(ProductImporter::class.java)

    suspend fun run(dump: ProductDump): ImportCounts =
        recorder.record(dump) { run ->
            if (run.removesObsolete) {
                repository.clearSelected()
            }
            dump.read { version, lines ->
                run.version = version
                importLines(run = run, lines = lines)
            }
            if (run.removesObsolete) {
                run.addRemoved(remover.remove(run.coveredUntil))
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
            .onEach { selection -> importBatch(run = run, selection = selection) }
            .onEach { logProgress(run) }
            .collect()
    }

    private suspend fun importBatch(
        run: ImportRun,
        selection: BatchSelection,
    ) {
        val saved = save(products = selection.products, run = run)
        if (run.removesObsolete) {
            repository.markSelected(selection.products.map { it.product.barcode })
        }
        run.add(selection = selection, saved = saved)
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
