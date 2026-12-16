package app.carbpeek.feature.report.api.model

import app.carbpeek.core.model.Barcode
import kotlin.uuid.Uuid

data class MissingProductReport(
    val id: Uuid,
    val barcode: Barcode,
    val front: ReportPhoto,
    val nutritionTable: ReportPhoto,
    val ingredients: ReportPhoto?,
)
