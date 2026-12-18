package app.carbpeek.feature.report.data.delivery

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.uuid.Uuid

internal class ReportWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

    private val delivery: ReportDelivery by inject()

    override suspend fun doWork(): Result {
        val id = Uuid.parse(checkNotNull(inputData.getString(KEY_REPORT_ID)))
        return when (delivery.deliver(id = id, earlierTries = runAttemptCount)) {
            DeliveryResult.FINISHED -> Result.success()
            DeliveryResult.TRY_LATER -> Result.retry()
        }
    }

    companion object {
        const val KEY_REPORT_ID = "reportId"
    }
}
