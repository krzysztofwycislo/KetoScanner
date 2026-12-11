package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal class BatchSelection(
    val products: List<ImportedProduct>,
    val counts: ImportCounts,
    val newestChange: Instant?,
)
