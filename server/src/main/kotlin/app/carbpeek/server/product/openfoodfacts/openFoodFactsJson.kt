package app.carbpeek.server.product.openfoodfacts

import kotlinx.serialization.json.Json

private const val CONTACT = "support@carbpeek.app"

internal val openFoodFactsJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal fun openFoodFactsUserAgent(serverVersion: String): String = "CarbPeek-Server/$serverVersion ($CONTACT)"
