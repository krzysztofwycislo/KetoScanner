package app.carbpeek.server.report

import app.carbpeek.server.db.generated.app.tables.records.ReportRecord
import kotlin.uuid.toJavaUuid

internal fun Report.toRecord(): ReportRecord =
    ReportRecord(
        id = id.toJavaUuid(),
        kind = kind,
        barcode = barcode,
        reason = reason,
        details = details,
        expectedRating = expectedRating,
        dietMode = dietMode,
        photos = photos.map(ReportPhoto::name).toTypedArray(),
        photoBytes = photoBytes,
        installId = installId.toJavaUuid(),
        appVersionCode = appVersionCode,
    )
