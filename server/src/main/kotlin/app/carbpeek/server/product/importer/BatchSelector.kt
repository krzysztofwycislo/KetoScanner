package app.carbpeek.server.product.importer

import app.carbpeek.server.product.openfoodfacts.ApiProduct
import app.carbpeek.server.product.openfoodfacts.isFood
import app.carbpeek.server.product.openfoodfacts.isSoldInEu
import app.carbpeek.server.product.openfoodfacts.parseExportLine
import app.carbpeek.server.product.openfoodfacts.toProduct
import app.carbpeek.shared.contract.normalizeBarcode
import org.slf4j.LoggerFactory
import kotlin.time.Instant

private const val MALFORMED_LINES_LOGGED = 20

internal class BatchSelector(
    private val repository: ImportRepository,
) {
    private val logger = LoggerFactory.getLogger(BatchSelector::class.java)
    private var malformedLogged = 0

    suspend fun select(
        lines: List<String>,
        firstLineNumber: Long,
    ): BatchSelection {
        val parsed = parse(lines = lines, firstLineNumber = firstLineNumber)
        val food = parsed.filter { it.isFood }
        val withBarcode = food.withNormalizedBarcodes()
        val (inEu, outsideEu) = withBarcode.partition { it.product.isSoldInEu }
        val knownOutsideEu = keepKnown(outsideEu)
        val selected = (inEu + knownOutsideEu).newestPerBarcode()
        val products = selected.map { it.toImportedProduct() }
        return BatchSelection(
            products = products,
            counts = ImportCounts(
                linesRead = lines.size.toLong(),
                malformed = (lines.size - parsed.size).toLong(),
                notFood = (parsed.size - food.size).toLong(),
                invalidBarcode = (food.size - withBarcode.size).toLong(),
                outsideMarket = (outsideEu.size - knownOutsideEu.size).toLong(),
                duplicates = (inEu.size + knownOutsideEu.size - selected.size).toLong(),
                selected = selected.size.toLong(),
                selectedWithMacros = products.count { it.product.nutrientsPer100g.hasMacros }.toLong(),
            ),
            newestChange = parsed.newestChange(),
        )
    }

    private fun parse(
        lines: List<String>,
        firstLineNumber: Long,
    ): List<ApiProduct> =
        lines.mapIndexedNotNull { index, line ->
            parseExportLine(line) { reason -> logMalformed(lineNumber = firstLineNumber + index, reason = reason) }
        }

    private fun logMalformed(
        lineNumber: Long,
        reason: String,
    ) {
        if (malformedLogged < MALFORMED_LINES_LOGGED) {
            logger.warn("Malformed export line {}: {}", lineNumber, reason)
            malformedLogged++
        }
    }

    private suspend fun keepKnown(products: List<ExportProduct>): List<ExportProduct> {
        if (products.isEmpty()) {
            return emptyList()
        }
        val known = repository.findKnown(products.map { it.barcode })
        return products.filter { it.barcode in known }
    }
}

private class ExportProduct(
    val barcode: String,
    val product: ApiProduct,
)

private fun List<ApiProduct>.newestChange(): Instant? =
    mapNotNull { it.lastModifiedSeconds }
        .maxOrNull()
        ?.let { Instant.fromEpochSeconds(it) }

private fun List<ApiProduct>.withNormalizedBarcodes(): List<ExportProduct> =
    mapNotNull { product ->
        product.code
            ?.let(::normalizeBarcode)
            ?.let { ExportProduct(barcode = it, product = product) }
    }

private fun List<ExportProduct>.newestPerBarcode(): List<ExportProduct> =
    groupBy { it.barcode }
        .values
        .map { sameBarcode -> sameBarcode.maxBy { it.product.lastModifiedSeconds ?: Long.MIN_VALUE } }

private fun ExportProduct.toImportedProduct(): ImportedProduct =
    ImportedProduct(
        product = product.toProduct(barcode),
        sourceModifiedAt = product.lastModifiedSeconds?.let { Instant.fromEpochSeconds(it) },
    )
