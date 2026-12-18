package app.carbpeek.feature.report.data

import app.carbpeek.core.common.ErrorReporter
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.StartupTask
import app.carbpeek.core.common.fold
import app.carbpeek.core.common.onFailure
import app.carbpeek.feature.report.data.delivery.ReportScheduler
import app.carbpeek.feature.report.data.waiting.WaitingReportStore
import kotlin.uuid.Uuid

internal class ResumeWaitingReportsTask(
    private val store: WaitingReportStore,
    private val scheduler: ReportScheduler,
    private val errorReporter: ErrorReporter,
) : StartupTask {

    override suspend fun run() {
        resume().onFailure { error ->
            errorReporter.report(tag = TAG, message = "Resuming waiting reports failed", error = error)
        }
    }

    private suspend fun resume(): Outcome<Unit> =
        store.cleanUp().fold(
            onSuccess = { ids -> scheduleAll(ids) },
            onFailure = { error -> Outcome.Failure(error) },
        )

    private suspend fun scheduleAll(ids: List<Uuid>): Outcome<Unit> {
        val outcomes = ids.map { id -> scheduler.schedule(id) }
        return outcomes.firstOrNull { it is Outcome.Failure } ?: Outcome.Success(Unit)
    }

    private companion object {
        const val TAG = "ResumeWaitingReportsTask"
    }
}
