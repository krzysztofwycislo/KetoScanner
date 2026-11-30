package app.carbpeek.server.product.openfoodfacts

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal fun createOpenFoodFactsHttpClient(
    engine: HttpClientEngine,
    serverVersion: String,
    connectTimeout: Duration = 3.seconds,
    requestTimeout: Duration = 6.seconds,
): HttpClient =
    HttpClient(engine) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = connectTimeout.inWholeMilliseconds
            requestTimeoutMillis = requestTimeout.inWholeMilliseconds
        }
        install(UserAgent) {
            agent = openFoodFactsUserAgent(serverVersion)
        }
        install(ContentNegotiation) {
            json(openFoodFactsJson)
        }
    }
