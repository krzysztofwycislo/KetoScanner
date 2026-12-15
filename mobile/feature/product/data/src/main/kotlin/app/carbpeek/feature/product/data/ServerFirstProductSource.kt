package app.carbpeek.feature.product.data

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.AppLogger
import app.carbpeek.core.common.Outcome
import app.carbpeek.feature.product.api.ProductNetworkSource
import app.carbpeek.feature.product.api.model.Product

private const val TAG = "ServerFirstProductSource"

internal class ServerFirstProductSource(
    private val server: ProductNetworkSource,
    private val openFoodFacts: ProductNetworkSource,
    private val logger: AppLogger,
) : ProductNetworkSource {

    override suspend fun getProduct(barcode: String): Outcome<Product> {
        val answer = server.getProduct(barcode)
        if (answer !is Outcome.Failure || answer.error == AppError.NotFound) {
            return answer
        }
        logger.warn(
            tag = TAG,
            message = "Server lookup failed, asking Open Food Facts: ${answer.error.withoutDetails()}",
        )
        return openFoodFacts.getProduct(barcode)
    }

    private fun AppError.withoutDetails(): String =
        when (this) {
            is AppError.Unknown -> cause::class.simpleName.orEmpty()
            else -> toString()
        }
}
