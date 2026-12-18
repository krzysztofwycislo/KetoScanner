package app.carbpeek.feature.report.data

import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.fold
import app.carbpeek.core.common.onFailure
import app.carbpeek.feature.report.api.ReportRepository
import app.carbpeek.feature.report.api.model.IssueReport
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.data.delivery.ReportScheduler
import app.carbpeek.feature.report.data.waiting.WaitingReportStore
import app.carbpeek.shared.contract.ReportRequest
import kotlin.uuid.Uuid

internal class ReportRepositoryImpl(
    private val store: WaitingReportStore,
    private val scheduler: ReportScheduler,
) : ReportRepository {

    override suspend fun submitIssue(report: IssueReport): Outcome<Unit> =
        submit(request = report.toRequest(id = Uuid.random()), photos = report.namedPhotos())

    override suspend fun submitMissingProduct(report: MissingProductReport): Outcome<Unit> =
        submit(request = report.toRequest(id = Uuid.random()), photos = report.namedPhotos())

    private suspend fun submit(
        request: ReportRequest,
        photos: Map<String, ReportPhoto>,
    ): Outcome<Unit> =
        store.save(request = request, photos = photos).fold(
            onSuccess = { scheduleOrDelete(request.id) },
            onFailure = { error -> Outcome.Failure(error) },
        )

    private suspend fun scheduleOrDelete(id: Uuid): Outcome<Unit> =
        scheduler.schedule(id).onFailure { store.delete(id) }
}
