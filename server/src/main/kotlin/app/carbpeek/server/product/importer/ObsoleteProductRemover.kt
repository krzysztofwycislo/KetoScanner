package app.carbpeek.server.product.importer

import kotlin.time.Instant

private const val MAX_REMOVED_PERCENT = 5

internal class ObsoleteProductRemover(
    private val repository: ImportRepository,
) {
    suspend fun remove(coveredUntil: Instant?): Long {
        if (coveredUntil == null) {
            return 0
        }
        checkShare(coveredUntil)
        val removed = repository.removeObsolete(coveredUntil)
        repository.clearSelected()
        return removed
    }

    private suspend fun checkShare(coveredUntil: Instant) {
        val imported = repository.countImported()
        val obsolete = repository.countObsolete(coveredUntil)
        check(obsolete * 100 <= imported * MAX_REMOVED_PERCENT) {
            "Refused to remove $obsolete of $imported imported products"
        }
    }
}
