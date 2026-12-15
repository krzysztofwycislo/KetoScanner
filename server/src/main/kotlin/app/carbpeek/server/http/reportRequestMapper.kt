package app.carbpeek.server.http

import app.carbpeek.server.report.Report
import app.carbpeek.server.report.ReportPhoto
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportParts
import app.carbpeek.shared.contract.normalizeBarcode
import io.ktor.server.plugins.BadRequestException
import kotlin.uuid.Uuid

private const val ISSUE = "ISSUE"
private const val MISSING_PRODUCT = "MISSING_PRODUCT"
private const val MAX_DETAILS_LENGTH = 2000
private const val NULL_CHARACTER = '\u0000'

private val issuePhotos = listOf(ReportParts.PHOTO_1, ReportParts.PHOTO_2, ReportParts.PHOTO_3)
private val requiredProductPhotos = listOf(ReportParts.FRONT, ReportParts.NUTRITION)
private val productPhotos = requiredProductPhotos + ReportParts.INGREDIENTS

internal data class ReportSender(
    val installId: Uuid,
    val appVersionCode: Int?,
)

internal fun ReportForm.toReport(sender: ReportSender): Report =
    when (request) {
        is IssueReportRequest -> request.toReport(photos = photosNamed(issuePhotos), sender = sender)
        is MissingProductReportRequest -> request.toReport(photos = productPhotos(), sender = sender)
    }

private fun IssueReportRequest.toReport(
    photos: List<ReportPhoto>,
    sender: ReportSender,
): Report =
    Report(
        id = id,
        kind = ISSUE,
        barcode = validBarcode(barcode),
        reason = reason.name,
        details = details?.let(::validDetails),
        expectedRating = expectedRating?.name,
        dietMode = dietMode?.name,
        photos = photos,
        installId = sender.installId,
        appVersionCode = sender.appVersionCode,
    )

private fun MissingProductReportRequest.toReport(
    photos: List<ReportPhoto>,
    sender: ReportSender,
): Report =
    Report(
        id = id,
        kind = MISSING_PRODUCT,
        barcode = validBarcode(barcode),
        reason = null,
        details = null,
        expectedRating = null,
        dietMode = null,
        photos = photos,
        installId = sender.installId,
        appVersionCode = sender.appVersionCode,
    )

private fun ReportForm.productPhotos(): List<ReportPhoto> {
    if (!photos.keys.containsAll(requiredProductPhotos)) {
        throw BadRequestException("Missing photo")
    }
    return photosNamed(productPhotos)
}

private fun ReportForm.photosNamed(allowed: List<String>): List<ReportPhoto> {
    if (!allowed.containsAll(photos.keys)) {
        throw BadRequestException("Unexpected photo")
    }
    return allowed.mapNotNull { name ->
        photos[name]?.let { jpeg -> ReportPhoto(name = name, jpeg = jpeg) }
    }
}

private fun validBarcode(raw: String): String = normalizeBarcode(raw) ?: throw BadRequestException("Invalid barcode")

private fun validDetails(raw: String): String {
    if (raw.length > MAX_DETAILS_LENGTH || NULL_CHARACTER in raw) {
        throw BadRequestException("Invalid details")
    }
    return raw
}
