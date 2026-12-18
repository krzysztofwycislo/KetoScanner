package app.carbpeek.feature.report.data.delivery

import androidx.work.Configuration
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.ErrorReporter

internal fun createWorkManagerConfiguration(errorReporter: ErrorReporter): Configuration =
    Configuration.Builder()
        .setInitializationExceptionHandler { cause ->
            errorReporter.report(
                tag = "WorkManager",
                message = "Starting WorkManager failed",
                error = AppError.Unknown(cause),
            )
        }
        .build()
