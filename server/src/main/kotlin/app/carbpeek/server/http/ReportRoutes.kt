package app.carbpeek.server.http

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.report.Report
import app.carbpeek.server.report.ReportService
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ReportResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.header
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
    val formReader = ReportFormReader(uploadTimeLimit)
    rateLimit(REPORT_IP_RATE_LIMIT) {
        rateLimit(REPORT_TOTAL_RATE_LIMIT) {
            post(ApiPaths.REPORTS) {
                val sender = reportSender(call)
                val id = uploads.withPermitOrRefuse {
                    val report = formReader.read(call).toReport(sender)
                    storeReport(service = service, report = report)
                    report.id
                }
                respondReceived(call = call, id = id)
            }
        }
    }
}

private suspend fun <T> Semaphore.withPermitOrRefuse(block: suspend () -> T): T {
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

private suspend fun storeReport(
    service: ReportService,
    report: Report,
) {
    val outcome = service.receive(report)
    if (outcome is Outcome.Failure) {
        throw ErrorResponseException(error = outcome.error, message = "Report not stored")
    }
}

private fun reportSender(call: ApplicationCall): ReportSender =
    ReportSender(
        installId = call.request.header(ApiHeaders.INSTALL_ID)?.let(Uuid::parseOrNull)
            ?: throw BadRequestException("Invalid ${ApiHeaders.INSTALL_ID}"),
        appVersionCode = call.request.header(ApiHeaders.APP_VERSION_CODE)?.toIntOrNull(),
    )

private suspend fun respondReceived(
    call: ApplicationCall,
    id: Uuid,
) {
    respondJson(
        call = call,
        serializer = ReportResponse.serializer(),
        value = ReportResponse(id = id),
        status = HttpStatusCode.Created,
    )
}
