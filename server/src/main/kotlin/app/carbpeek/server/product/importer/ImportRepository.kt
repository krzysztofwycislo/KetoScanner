package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal interface ImportRepository {
    suspend fun startRun(
        kind: ImportKind,
        source: String,
        startedAt: Instant,
    ): Long

    suspend fun findKnown(barcodes: Collection<String>): Set<String>

    suspend fun save(
        products: List<ImportedProduct>,
        importedAt: Instant,
    ): Int

    suspend fun markSelected(barcodes: Collection<String>)

    suspend fun clearSelected()

    suspend fun countImported(): Long

    suspend fun countObsolete(coveredUntil: Instant): Long

    suspend fun removeObsolete(coveredUntil: Instant): Long

    suspend fun finishSucceeded(
        runId: Long,
        result: ImportRunResult,
    )

    suspend fun finishFailed(
        runId: Long,
        result: ImportRunResult,
        failure: String,
    )

    suspend fun importedUntil(): Instant?

    suspend fun lastFullReloadAt(): Instant?

    suspend fun abandonRunning(finishedAt: Instant): Int
}
