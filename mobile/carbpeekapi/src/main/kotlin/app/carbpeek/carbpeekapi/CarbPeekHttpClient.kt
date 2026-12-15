package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppErrorException
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

fun createCarbPeekHttpClient(
    engine: HttpClientEngine,
    baseUrl: String,
    userAgent: String,
    appVersionCode: Int,
    connectTimeout: Duration = 2.seconds,
    requestTimeout: Duration = 3.seconds,
): HttpClient =
    HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = connectTimeout.inWholeMilliseconds
            requestTimeoutMillis = requestTimeout.inWholeMilliseconds
        }
        install(UserAgent) {
            agent = userAgent
        }
        install(ContentNegotiation) {
            json(ApiJson)
        }
        HttpResponseValidator {
            validateResponse { response ->
                if (!response.status.isSuccess()) {
                    throw AppErrorException(response.toAppError())
                }
            }
        }
        defaultRequest {
            url(baseUrl)
            header(key = ApiHeaders.APP_VERSION_CODE, value = appVersionCode)
        }
    }
