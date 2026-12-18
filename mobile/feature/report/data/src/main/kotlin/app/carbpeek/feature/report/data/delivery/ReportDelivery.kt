package app.carbpeek.feature.report.data.delivery

import app.carbpeek.carbpeekapi.CarbPeekReportApi
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.ErrorReporter
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.fold
import app.carbpeek.core.common.getOrThrow
import app.carbpeek.core.common.onFailure
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.core.datastore.InstallIdPersistence
import app.carbpeek.feature.report.data.photo.PhotoEncoder
import app.carbpeek.feature.report.data.waiting.WaitingReport
import app.carbpeek.feature.report.data.waiting.WaitingReportStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.Uuid

internal enum class DeliveryResult {
    FINISHED,
    TRY_LATER,
}

internal class ReportDelivery(
    private val store: WaitingReportStore,
    private val photoEncoder: PhotoEncoder,
    private val installId: InstallIdPersistence,
    private val api: CarbPeekReportApi,
    private val errorReporter: ErrorReporter,
) {

    private val mutex = Mutex()

    suspend fun deliver(id: Uuid, earlierTries: Int): DeliveryResult =
        mutex.withLock {
            store.read(id).fold(
                onSuccess = { report ->
                    if (report == null) {
                        DeliveryResult.FINISHED
                    } else {
                        deliver(report = report, earlierTries = earlierTries)
                    }
                },
                onFailure = { error -> drop(id = id, error = error) },
            )
        }

    private suspend fun deliver(report: WaitingReport, earlierTries: Int): DeliveryResult {
        val id = report.request.id
        if (earlierTries >= MAX_TRIES) {
            return drop(id = id, error = AppError.Timeout)
        }
        return send(report).fold(
            onSuccess = { finish(id) },
            onFailure = { error ->
                if (isRefused(error) || earlierTries + 1 >= MAX_TRIES) {
                    drop(id = id, error = error)
                } else {
                    tryLater(error)
                }
            },
        )
    }

    private suspend fun send(report: WaitingReport): Outcome<Unit> =
        outcomeOf(mapError = AppError::Unknown) {
            val jpegs = report.photos.mapValues { (_, photo) -> photoEncoder.encode(photo).getOrThrow() }
            api.send(
                installId = installId.getOrCreate(),
                request = report.request,
                photos = jpegs,
            ).getOrThrow()
        }

    private fun isRefused(error: AppError): Boolean =
        error == AppError.Storage || (error is AppError.Http && error.code in REFUSED_CODES)

    private fun tryLater(error: AppError): DeliveryResult {
        log(message = "Sending report failed, trying again later", error = error)
        return DeliveryResult.TRY_LATER
    }

    private suspend fun drop(id: Uuid, error: AppError): DeliveryResult {
        log(message = "Report dropped", error = error)
        return finish(id)
    }

    private suspend fun finish(id: Uuid): DeliveryResult {
        store.delete(id).onFailure { error -> log(message = "Deleting waiting report failed", error = error) }
        return DeliveryResult.FINISHED
    }

    private fun log(message: String, error: AppError) {
        errorReporter.report(tag = TAG, message = message, error = withoutContent(error))
    }

    private fun withoutContent(error: AppError): AppError =
        if (error is AppError.Unknown) {
            AppError.Unknown(IllegalStateException(error.cause.javaClass.name))
        } else {
            error
        }

    private companion object {
        const val TAG = "ReportDelivery"
        const val MAX_TRIES = 10
        val REFUSED_CODES = setOf(400, 413, 415)
    }
}
