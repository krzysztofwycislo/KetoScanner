package app.carbpeek.server.http

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.report.Report
import app.carbpeek.server.report.ReportService
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ReportResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.sync.Semaphore
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

private const val MAX_PARALLEL_UPLOADS = 8
private val RETRY_AFTER = 30.seconds

internal fun Route.reportRoutes(
    service: ReportService,
    uploadTimeLimit: Duration,
) {
    val uploads = Semaphore(permits = MAX_PARALLEL_UPLOADS)
    rateLimit(REPORT_IP_RATE_LIMIT) {
        rateLimit(REPORT_TOTAL_RATE_LIMIT) {
            post(ApiPaths.REPORTS) {
                val sender = call.reportSender()
                val id = uploads.withFreePermit {
                    val report = call.receiveReportForm(uploadTimeLimit).toReport(sender)
                    service.store(report)
                    report.id
                }
                call.respondReceived(id)
            }
        }
    }
}

private suspend fun <T> Semaphore.withFreePermit(block: suspend () -> T): T {
    if (!tryAcquire()) {
        throw ErrorResponseException(
            error = ServerError.Unavailable(retryAfter = RETRY_AFTER),
            message = "Too many uploads",
        )
    }
    try {
        return block()
    } finally {
        release()
    }
}

private suspend fun ReportService.store(report: Report) {
    val outcome = receive(report)
    if (outcome is Outcome.Failure) {
        throw ErrorResponseException(error = outcome.error, message = "Report not stored")
    }
}

private fun ApplicationCall.reportSender(): ReportSender =
    ReportSender(
        installId = request.header(ApiHeaders.INSTALL_ID)?.let(Uuid::parseOrNull)
            ?: throw BadRequestException("Invalid ${ApiHeaders.INSTALL_ID}"),
        appVersionCode = request.header(ApiHeaders.APP_VERSION_CODE)?.toIntOrNull(),
    )

private suspend fun ApplicationCall.respondReceived(id: Uuid) {
    val json = ApiJson.encodeToString(serializer = ReportResponse.serializer(), value = ReportResponse(id = id))
    respondText(
        text = json,
        contentType = ContentType.Application.Json,
        status = HttpStatusCode.Created,
    )
}
