package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal data class ImportRunResult(
    val finishedAt: Instant,
    val version: String?,
    val counts: ImportCounts,
    val coveredUntil: Instant?,
)
