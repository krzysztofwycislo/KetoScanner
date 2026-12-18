package app.carbpeek.feature.report.data

import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.report.api.model.IssueReason
import app.carbpeek.feature.report.api.model.IssueReport
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportParts
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import kotlin.uuid.Uuid

private val issuePhotoNames = listOf(ReportParts.PHOTO_1, ReportParts.PHOTO_2, ReportParts.PHOTO_3)

internal fun IssueReport.toRequest(id: Uuid): IssueReportRequest =
    IssueReportRequest(
        id = id,
        barcode = barcode.value,
        reason = reason.toReportReason(),
        details = details.ifEmpty { null },
        expectedRating = expectedRate?.toReportRating(),
        dietMode = dietMode?.toReportDietMode(),
    )

internal fun MissingProductReport.toRequest(id: Uuid): MissingProductReportRequest =
    MissingProductReportRequest(id = id, barcode = barcode.value)

internal fun IssueReport.namedPhotos(): Map<String, ReportPhoto> = issuePhotoNames.zip(photos).toMap()

internal fun MissingProductReport.namedPhotos(): Map<String, ReportPhoto> =
    buildMap {
        put(key = ReportParts.FRONT, value = front)
        put(key = ReportParts.NUTRITION, value = nutritionTable)
        ingredients?.let { put(key = ReportParts.INGREDIENTS, value = it) }
    }

private fun IssueReason.toReportReason(): ReportReason =
    when (this) {
        IssueReason.RATING -> ReportReason.RATING
        IssueReason.NUTRITION -> ReportReason.NUTRITION
        IssueReason.PRODUCT -> ReportReason.PRODUCT
        IssueReason.OTHER -> ReportReason.OTHER
    }

private fun DietRate.toReportRating(): ReportRating =
    when (this) {
        DietRate.GOOD -> ReportRating.GOOD
        DietRate.NEUTRAL -> ReportRating.NEUTRAL
        DietRate.NOT_ADVISED -> ReportRating.NOT_ADVISED
    }

private fun DietMode.toReportDietMode(): ReportDietMode =
    when (this) {
        DietMode.KETO -> ReportDietMode.KETO
        DietMode.LOW_CARB -> ReportDietMode.LOW_CARB
    }
