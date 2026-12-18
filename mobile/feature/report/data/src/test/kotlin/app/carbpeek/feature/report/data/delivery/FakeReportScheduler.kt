package app.carbpeek.feature.report.data.delivery

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import kotlin.uuid.Uuid

internal class FakeReportScheduler : ReportScheduler {

    var failsAt: Int? = null
    val scheduled = mutableListOf<Uuid>()

    override suspend fun schedule(id: Uuid): Outcome<Unit> {
        scheduled += id
        return if (scheduled.size == failsAt) {
            Outcome.Failure(AppError.Storage)
        } else {
            Outcome.Success(Unit)
        }
    }
}
