package app.carbpeek.feature.report.data.delivery

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ExperimentalWorkRequestBuilderApi
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.outcomeOf
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

internal class WorkManagerReportScheduler(
    private val context: Context,
    private val dispatchers: AppDispatchers,
) : ReportScheduler {

    override suspend fun schedule(id: Uuid): Outcome<Unit> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = { AppError.Storage }) {
                WorkManager.getInstance(context)
                    .enqueueUniqueWork(
                        uniqueWorkName = "send-report-$id",
                        existingWorkPolicy = ExistingWorkPolicy.KEEP,
                        request = workRequest(id),
                    )
                    .await()
                Unit
            }
        }

    @OptIn(ExperimentalWorkRequestBuilderApi::class)
    private fun workRequest(id: Uuid): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<ReportWorker>()
            .setInputData(workDataOf(ReportWorker.KEY_REPORT_ID to id.toString()))
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(
                backoffPolicy = BackoffPolicy.EXPONENTIAL,
                backoffDelay = FIRST_PAUSE_MINUTES,
                timeUnit = TimeUnit.MINUTES,
            )
            .setBackoffForSystemInterruptions()
            .build()

    private companion object {
        const val FIRST_PAUSE_MINUTES = 10L
    }
}
