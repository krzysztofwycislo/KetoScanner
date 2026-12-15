package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome

internal interface ReportService {
    suspend fun receive(report: Report): Outcome<Unit>
}
