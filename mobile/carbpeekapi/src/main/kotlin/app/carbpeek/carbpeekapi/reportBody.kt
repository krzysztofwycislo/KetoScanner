package app.carbpeek.carbpeekapi

import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ReportParts
import app.carbpeek.shared.contract.ReportRequest
import io.ktor.client.request.forms.formData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.content.PartData

internal fun buildReportBody(
    request: ReportRequest,
    photos: Map<String, ByteArray>,
): List<PartData> =
    formData {
        append(key = ReportParts.REPORT, value = request.toJson(), headers = jsonHeaders())
        photos.forEach { (name, jpeg) ->
            append(key = name, value = jpeg, headers = photoHeaders(name))
        }
    }

private fun ReportRequest.toJson(): String =
    ApiJson.encodeToString(serializer = ReportRequest.serializer(), value = this)

private fun jsonHeaders(): Headers =
    Headers.build {
        append(name = HttpHeaders.ContentType, value = ContentType.Application.Json.toString())
    }

private fun photoHeaders(name: String): Headers =
    Headers.build {
        append(name = HttpHeaders.ContentType, value = ContentType.Image.JPEG.toString())
        append(name = HttpHeaders.ContentDisposition, value = "filename=\"$name.jpg\"")
    }
