package app.carbpeek.server.product.importer

import app.carbpeek.server.common.catching
import kotlinx.coroutines.delay
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private val PAUSE_BETWEEN_FILES = 10.seconds

internal class ProductUpdater(
    private val dumps: ProductDumps,
    private val importer: ProductImporter,
    private val repository: ImportRepository,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(ProductUpdater::class.java)

    suspend fun reload(): ImportCounts = importer.run(dumps.full())

    suspend fun update(): List<ImportCounts> {
        val files = dumps.dailyFiles()
        return when (history().reloadNeed(files = files, now = clock.now())) {
            ReloadNeed.NONE -> applyDue(files)
            ReloadNeed.FOR_COVERAGE -> listOf(reload()) + applyDue(files)
            ReloadNeed.BY_AGE -> reloadByAge(files)
        }
    }

    private suspend fun reloadByAge(files: List<DailyFile>): List<ImportCounts> {
        val reloaded = catching(onFailure = { e -> applyDueAndThrow(files = files, failure = e) }) { reload() }
        return listOf(reloaded) + applyDue(files)
    }

    private suspend fun applyDueAndThrow(
        files: List<DailyFile>,
        failure: Exception,
    ): Nothing {
        logger.warn("Reload failed, applying the due daily files anyway: {}", failure::class.java.name)
        catching(onFailure = { e -> failure.addSuppressed(e) }) { applyDue(files) }
        throw failure
    }

    private suspend fun history(): ImportHistory =
        ImportHistory(importedUntil = repository.importedUntil(), lastFullReloadAt = repository.lastFullReloadAt())

    private suspend fun applyDue(files: List<DailyFile>): List<ImportCounts> = applyAll(history().dueFiles(files))

    private suspend fun applyAll(files: List<DailyFile>): List<ImportCounts> {
        if (files.isEmpty()) {
            logger.info("Product data is up to date")
        }
        return files.mapIndexed { index, file ->
            if (index > 0) {
                delay(PAUSE_BETWEEN_FILES)
            }
            applyDaily(file)
        }
    }

    private suspend fun applyDaily(file: DailyFile): ImportCounts =
        importer
            .run(dumps.daily(file))
            .also { counts -> logger.info("Daily file {} applied: {}", file.name, counts) }
}
