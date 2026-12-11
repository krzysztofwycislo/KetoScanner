package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal const val RUN_ID = 7L

internal data class StartedRun(
    val kind: ImportKind,
    val source: String,
    val startedAt: Instant,
)

internal data class SavedBatch(
    val products: List<ImportedProduct>,
    val importedAt: Instant,
)

internal data class FinishedRun(
    val runId: Long,
    val result: ImportRunResult,
    val failure: String?,
)

internal class RecordedImport {
    val starts = mutableListOf<StartedRun>()
    val knownAsked = mutableListOf<List<String>>()
    val saves = mutableListOf<SavedBatch>()
    val selected = mutableListOf<List<String>>()
    var selectedCleared = 0
    val removals = mutableListOf<Instant>()
    val finishes = mutableListOf<FinishedRun>()
}

internal class FakeImportRepository : ImportRepository {
    val recorded = RecordedImport()
    var known: Set<String> = emptySet()
    var unchanged: Set<String> = emptySet()
    var imported = 100L
    var obsolete = 0L
    var importedBefore: Instant? = null
    var lastFullReloadAt: Instant? = null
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
        return products.count { it.product.barcode !in unchanged }
    }

    override suspend fun markSelected(barcodes: Collection<String>) {
        recorded.selected += barcodes.toList()
    }

    override suspend fun clearSelected() {
        recorded.selectedCleared++
    }

    override suspend fun countImported(): Long = imported

    override suspend fun countObsolete(coveredUntil: Instant): Long = obsolete

    override suspend fun removeObsolete(coveredUntil: Instant): Long {
        recorded.removals += coveredUntil
        return obsolete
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

    override suspend fun importedUntil(): Instant? =
        (listOfNotNull(importedBefore) + succeededCoverage()).maxOrNull()

    override suspend fun lastFullReloadAt(): Instant? = lastFullReloadAt

    override suspend fun abandonRunning(finishedAt: Instant): Int = 0

    private fun succeededCoverage(): List<Instant> =
        recorded.finishes
            .filter { it.failure == null }
            .mapNotNull { it.result.coveredUntil }
}
