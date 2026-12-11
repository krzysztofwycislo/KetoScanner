package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal class ImportRun(
    val id: Long,
    val startedAt: Instant,
    val kind: ImportKind,
    private val dumpCoversUntil: Instant?,
) {
    var version: String? = null
    var counts = ImportCounts()
        private set
    private var newestChange: Instant? = null

    val removesObsolete: Boolean
        get() = kind == ImportKind.FULL

    val coveredUntil: Instant?
        get() = listOfNotNull(dumpCoversUntil, newestChange?.let { minOf(it, startedAt) }).maxOrNull()

    fun add(
        selection: BatchSelection,
        saved: Long,
    ) {
        counts += selection.counts.copy(saved = saved)
        newestChange = listOfNotNull(newestChange, selection.newestChange).maxOrNull()
    }

    fun addRemoved(removed: Long) {
        counts += ImportCounts(removed = removed)
    }
}
