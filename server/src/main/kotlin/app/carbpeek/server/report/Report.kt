package app.carbpeek.server.report

import kotlin.uuid.Uuid

internal data class Report(
    val id: Uuid,
    val kind: String,
    val barcode: String,
    val reason: String?,
    val details: String?,
    val expectedRating: String?,
    val dietMode: String?,
    val photos: List<ReportPhoto>,
    val installId: Uuid,
    val appVersionCode: Int?,
) {
    val photoBytes: Long
        get() = photos.sumOf { it.jpeg.size.toLong() }
}
