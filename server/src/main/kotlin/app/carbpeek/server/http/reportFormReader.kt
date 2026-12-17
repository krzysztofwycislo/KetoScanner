package app.carbpeek.server.http

import app.carbpeek.server.common.catching
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ReportParts
import app.carbpeek.shared.contract.ReportRequest
import io.ktor.http.ContentType
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.plugins.UnsupportedMediaTypeException
import io.ktor.server.request.ApplicationRequest
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveMultipart
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlin.time.Duration

private const val MAX_BODY_BYTES = 13L * 1024 * 1024
private const val MAX_PHOTO_BYTES = 4L * 1024 * 1024
private const val MAX_PHOTOS = 3
private const val MAX_REPORT_LENGTH = 16 * 1024

internal class ReportForm(
    val request: ReportRequest,
    val photos: Map<String, ByteArray>,
)

internal class ReportFormReader(
    private val timeLimit: Duration,
) {
    suspend fun read(call: ApplicationCall): ReportForm =
        catching(onFailure = { e -> throw withoutContent(e) }) {
            requireForm(call.request)
            requireAllowedLength(call.request)
            val form = withTimeoutOrNull(timeLimit) {
                FormPartsReader(call.receiveMultipart(formFieldLimit = MAX_BODY_BYTES)).read()
            }
            requireNotNull(form)
        }

    private fun withoutContent(error: Exception): Exception =
        when (error) {
            is ContentTransformationException -> error
            else -> BadRequestException("Invalid report")
        }

    private fun requireForm(request: ApplicationRequest) {
        val contentType = request.contentType()
        if (!contentType.match(ContentType.MultiPart.FormData)) {
            throw UnsupportedMediaTypeException(contentType)
        }
    }

    private fun requireAllowedLength(request: ApplicationRequest) {
        val length = requireNotNull(request.contentLength())
        if (length > MAX_BODY_BYTES) {
            throw PayloadTooLargeException(MAX_BODY_BYTES)
        }
    }
}

private class FormPartsReader(
    private val multipart: MultiPartData,
) {
    private var request: ReportRequest? = null
    private val photos = mutableMapOf<String, ByteArray>()

    suspend fun read(): ReportForm {
        while (true) {
            val part = multipart.readPart() ?: break
            readPart(part)
            part.release()
        }
        return ReportForm(request = requireNotNull(request), photos = photos)
    }

    private suspend fun readPart(part: PartData) {
        when (part) {
            is PartData.FormItem -> readRequest(part)
            is PartData.FileItem -> readPhoto(part)
            else -> throw BadRequestException("Unexpected part")
        }
    }

    private fun readRequest(part: PartData.FormItem) {
        require(part.name == ReportParts.REPORT && request == null)
        if (part.value.length > MAX_REPORT_LENGTH) {
            throw PayloadTooLargeException(MAX_REPORT_LENGTH.toLong())
        }
        request = ApiJson.decodeFromString(deserializer = ReportRequest.serializer(), string = part.value)
    }

    private suspend fun readPhoto(part: PartData.FileItem) {
        val name = requireNotNull(part.name)
        require(name !in photos && photos.size < MAX_PHOTOS)
        val bytes = part.provider().readRemaining(MAX_PHOTO_BYTES + 1).readByteArray()
        if (bytes.size > MAX_PHOTO_BYTES) {
            throw PayloadTooLargeException(MAX_PHOTO_BYTES)
        }
        require(isCleanJpeg(bytes))
        photos[name] = bytes
    }
}
