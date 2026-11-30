package app.carbpeek.server.product.importer

import app.carbpeek.server.product.Product
import kotlin.time.Instant

internal data class ImportedProduct(
    val product: Product,
    val sourceModifiedAt: Instant?,
)
