package app.carbpeek.feature.report.data.waiting

import app.carbpeek.core.common.Outcome
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.ReportRequest
import kotlin.uuid.Uuid

internal interface WaitingReportStore {
    suspend fun save(request: ReportRequest, photos: Map<String, ReportPhoto>): Outcome<Unit>

    suspend fun read(id: Uuid): Outcome<WaitingReport?>

    suspend fun delete(id: Uuid): Outcome<Unit>

    suspend fun cleanUp(): Outcome<List<Uuid>>
}
