package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal class ImportRun(
    val id: Long,
    val startedAt: Instant,
) {
    var version: String? = null
    var counts = ImportCounts()
        private set

    fun add(batch: ImportCounts) {
        counts += batch
    }
}
