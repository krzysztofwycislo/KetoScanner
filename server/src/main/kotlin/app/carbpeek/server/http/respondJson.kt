package app.carbpeek.server.http

import app.carbpeek.shared.contract.ApiJson
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import kotlinx.serialization.SerializationStrategy

internal suspend fun <T> respondJson(
    call: ApplicationCall,
    serializer: SerializationStrategy<T>,
    value: T,
    status: HttpStatusCode = HttpStatusCode.OK,
    cacheControl: String? = null,
) {
    val json = ApiJson.encodeToString(serializer = serializer, value = value)
    if (cacheControl != null) {
        call.response.header(name = HttpHeaders.CacheControl, value = cacheControl)
    }
    call.respondText(
        text = json,
        contentType = ContentType.Application.Json,
        status = status,
    )
}
