package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.importer.DailyFile
import java.io.IOException
import java.net.URI
import kotlin.time.Instant

private val DAILY_FILE_NAME = Regex("openfoodfacts_products_(\\d+)_(\\d+)\\.json\\.gz")

internal fun parseDailyIndex(
    index: String,
    indexUrl: String,
): List<DailyFile> =
    index
        .lines()
        .withIndex()
        .filter { (_, line) -> line.isNotBlank() }
        .map { (number, line) -> parseDailyFileName(name = line.trim(), indexUrl = indexUrl, lineNumber = number + 1) }
        .sortedBy { it.coversFrom }

internal fun parseDailyFileName(
    name: String,
    indexUrl: String,
    lineNumber: Int,
): DailyFile {
    val match = DAILY_FILE_NAME.matchEntire(name)
        ?: throw IOException("Unexpected line $lineNumber in the Open Food Facts daily index")
    val (first, last) = match.destructured
    return DailyFile(
        name = name,
        url = URI.create(indexUrl).resolve(name).toString(),
        coversFrom = Instant.fromEpochSeconds(first.toLong()),
        coversUntil = Instant.fromEpochSeconds(last.toLong()),
    )
}
