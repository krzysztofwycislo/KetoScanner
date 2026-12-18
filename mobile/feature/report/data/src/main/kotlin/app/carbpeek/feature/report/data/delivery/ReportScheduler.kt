package app.carbpeek.feature.report.data.delivery

import app.carbpeek.core.common.Outcome
import kotlin.uuid.Uuid

internal interface ReportScheduler {
    suspend fun schedule(id: Uuid): Outcome<Unit>
}
