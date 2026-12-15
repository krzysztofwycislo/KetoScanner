package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.product.api.ProductNetworkSource
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ProductResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.appendPathSegments
import kotlinx.coroutines.withContext

class CarbPeekProductSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
) : ProductNetworkSource {

    override suspend fun getProduct(barcode: String): Outcome<Product> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = AppError::Unknown) {
                requestProduct(barcode).body<ProductResponse>().toProduct()
            }
        }

    private suspend fun requestProduct(barcode: String): HttpResponse =
        client.get(ApiPaths.PRODUCTS) {
            url {
                appendPathSegments(barcode, encodeSlash = true)
            }
        }
}
