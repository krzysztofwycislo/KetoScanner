package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.AppErrorException
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ReportRequest
import app.carbpeek.shared.contract.ReportResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

interface CarbPeekReportApi {
    suspend fun send(
        installId: Uuid,
        request: ReportRequest,
        photos: Map<String, ByteArray>,
    ): Outcome<Unit>
}

class CarbPeekReportApiImpl(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
) : CarbPeekReportApi {

    override suspend fun send(
        installId: Uuid,
        request: ReportRequest,
        photos: Map<String, ByteArray>,
    ): Outcome<Unit> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = Throwable::toReportError) {
                val response = postReport(installId = installId, request = request, photos = photos)
                requireReceipt(sentId = request.id, receivedId = response.body<ReportResponse>().id)
            }
        }

    private suspend fun postReport(
        installId: Uuid,
        request: ReportRequest,
        photos: Map<String, ByteArray>,
    ): HttpResponse =
        client.post(ApiPaths.REPORTS) {
            timeout {
                connectTimeoutMillis = CONNECT_TIMEOUT.inWholeMilliseconds
                socketTimeoutMillis = SILENCE_TIMEOUT.inWholeMilliseconds
                requestTimeoutMillis = REQUEST_TIMEOUT.inWholeMilliseconds
            }
            header(key = ApiHeaders.INSTALL_ID, value = installId.toString())
            setBody(MultiPartFormDataContent(buildReportBody(request = request, photos = photos)))
        }

    private fun requireReceipt(sentId: Uuid, receivedId: Uuid) {
        if (receivedId != sentId) {
            throw AppErrorException(AppError.Parsing)
        }
    }

    private companion object {
        val CONNECT_TIMEOUT = 10.seconds
        val SILENCE_TIMEOUT = 30.seconds
        val REQUEST_TIMEOUT = 120.seconds
    }
}
