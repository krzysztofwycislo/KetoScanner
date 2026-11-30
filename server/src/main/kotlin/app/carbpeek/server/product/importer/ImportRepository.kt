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

    suspend fun finishSucceeded(
        runId: Long,
        result: ImportRunResult,
    )

    suspend fun finishFailed(
        runId: Long,
        result: ImportRunResult,
        failure: String,
    )
}
