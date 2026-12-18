package app.carbpeek.feature.report.data.waiting

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.ReportRequest
import kotlin.uuid.Uuid

internal class FakeWaitingReportStore : WaitingReportStore {

    val reports = linkedMapOf<Uuid, WaitingReport>()
    var saveFailure: AppError? = null
    var readFailure: AppError? = null
    var deleteFailure: AppError? = null
    var cleanUpFailure: AppError? = null

    override suspend fun save(request: ReportRequest, photos: Map<String, ReportPhoto>): Outcome<Unit> =
        outcome(saveFailure) { reports[request.id] = WaitingReport(request = request, photos = photos) }

    override suspend fun read(id: Uuid): Outcome<WaitingReport?> = outcome(readFailure) { reports[id] }

    override suspend fun delete(id: Uuid): Outcome<Unit> = outcome(deleteFailure) { reports.remove(id) }

    override suspend fun cleanUp(): Outcome<List<Uuid>> = outcome(cleanUpFailure) { reports.keys.toList() }

    private fun <T> outcome(failure: AppError?, block: () -> T): Outcome<T> =
        if (failure == null) {
            Outcome.Success(block())
        } else {
            Outcome.Failure(failure)
        }
}
