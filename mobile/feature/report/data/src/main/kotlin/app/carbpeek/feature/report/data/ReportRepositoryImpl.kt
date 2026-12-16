package app.carbpeek.feature.report.data

import app.carbpeek.carbpeekapi.CarbPeekReportApi
import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.getOrThrow
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.report.api.ReportRepository
import app.carbpeek.feature.report.api.model.IssueReport
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.ReportRequest
import kotlinx.coroutines.withContext

internal class ReportRepositoryImpl(
    private val api: CarbPeekReportApi,
    private val photoEncoder: PhotoEncoder,
    private val installId: InstallIdPersistence,
    private val dispatchers: AppDispatchers,
) : ReportRepository {

    override suspend fun submitIssue(report: IssueReport): Outcome<Unit> =
        submit(request = report.toRequest(), photos = report.namedPhotos())

    override suspend fun submitMissingProduct(report: MissingProductReport): Outcome<Unit> =
        submit(request = report.toRequest(), photos = report.namedPhotos())

    private suspend fun submit(
        request: ReportRequest,
        photos: Map<String, ReportPhoto>,
    ): Outcome<Unit> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = { AppError.Storage }) {
                val jpegs = photos.mapValues { (_, photo) -> photoEncoder.encode(photo).getOrThrow() }
                api.send(
                    installId = installId.getOrCreate(),
                    request = request,
                    photos = jpegs,
                ).getOrThrow()
            }
        }
}
