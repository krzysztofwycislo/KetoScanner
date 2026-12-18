package app.carbpeek.feature.report.data.waiting

import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.ReportRequest

internal data class WaitingReport(
    val request: ReportRequest,
    val photos: Map<String, ReportPhoto>,
)
