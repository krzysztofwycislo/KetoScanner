package app.carbpeek.server.product.importer

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private val RELOAD_EVERY = 30.days

internal data class ImportHistory(
    val importedUntil: Instant?,
    val lastFullReloadAt: Instant?,
) {
    fun reloadNeed(
        files: List<DailyFile>,
        now: Instant,
    ): ReloadNeed =
        when {
            importedUntil == null || hasGap(importedUntil = importedUntil, files = files) -> ReloadNeed.FOR_COVERAGE
            isFullReloadOld(now) -> ReloadNeed.BY_AGE
            else -> ReloadNeed.NONE
        }

    fun dueFiles(files: List<DailyFile>): List<DailyFile> =
        files.filter { importedUntil == null || it.coversUntil > importedUntil }

    private fun isFullReloadOld(now: Instant): Boolean =
        lastFullReloadAt == null || now - lastFullReloadAt > RELOAD_EVERY
}

private fun hasGap(
    importedUntil: Instant,
    files: List<DailyFile>,
): Boolean {
    val oldest = files.firstOrNull() ?: return false
    return importedUntil < oldest.coversFrom ||
        files.zipWithNext().any { (previous, next) ->
            next.coversFrom > previous.coversUntil && next.coversFrom > importedUntil
        }
}
