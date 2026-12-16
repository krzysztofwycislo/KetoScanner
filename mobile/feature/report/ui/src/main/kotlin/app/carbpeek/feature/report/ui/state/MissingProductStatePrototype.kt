package app.carbpeek.feature.report.ui.state

import androidx.compose.runtime.Immutable
import app.carbpeek.core.model.Barcode
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.ui.capture.state.PhotoCaptureRequest
import app.carbpeek.feature.report.ui.capture.state.PhotoSubject
import kotlin.uuid.Uuid

internal enum class PhotoSlot(val subject: PhotoSubject, val isRequired: Boolean) {
    FRONT(subject = PhotoSubject.FRONT, isRequired = true),
    NUTRITION_TABLE(subject = PhotoSubject.NUTRITION_TABLE, isRequired = true),
    INGREDIENTS(subject = PhotoSubject.INGREDIENTS, isRequired = false),
}

@Immutable
internal data class MissingProductStatePrototype(
    val barcode: Barcode,
    val slotPhotos: Map<PhotoSlot, ReportPhoto> = emptyMap(),
    val captureSlot: PhotoSlot = PhotoSlot.FRONT,
    val status: ReportStatus = ReportStatus.EDITING,
) {

    val photos: List<ReportPhoto> get() = PhotoSlot.entries.mapNotNull(slotPhotos::get)

    val canSend: Boolean get() = PhotoSlot.entries.filter { it.isRequired }.all { it in slotPhotos }

    fun captureRequest(): PhotoCaptureRequest = PhotoCaptureRequest(
        number = captureSlot.ordinal + 1,
        total = PhotoSlot.entries.size,
        subject = captureSlot.subject,
        namesSubject = true,
    )

    fun toReport(id: Uuid): MissingProductReport? {
        val front = slotPhotos[PhotoSlot.FRONT] ?: return null
        val nutritionTable = slotPhotos[PhotoSlot.NUTRITION_TABLE] ?: return null
        return MissingProductReport(
            id = id,
            barcode = barcode,
            front = front,
            nutritionTable = nutritionTable,
            ingredients = slotPhotos[PhotoSlot.INGREDIENTS],
        )
    }
}
