package app.carbpeek.feature.report.data.photo

import app.carbpeek.core.common.Outcome
import app.carbpeek.feature.report.api.model.ReportPhoto

internal interface PhotoEncoder {
    suspend fun encode(photo: ReportPhoto): Outcome<ByteArray>
}
