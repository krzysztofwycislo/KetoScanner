package app.carbpeek.feature.scanner.ui.state

import androidx.compose.runtime.Immutable
import app.carbpeek.core.designsystem.component.Rating
import app.carbpeek.core.designsystem.component.ScanFrameMode
import app.carbpeek.core.designsystem.icon.AppIcon
import app.carbpeek.core.designsystem.text.UiText
import kotlinx.collections.immutable.ImmutableList

@Immutable
internal data class ScanState(
    val query: String,
    val isLookUpEnabled: Boolean,
    val entryError: UiText?,
    val camera: CameraState,
    val found: FoundCardState?,
    val notFound: NotFoundCardState?,
)

@Immutable
internal sealed interface CameraState {
    data object Hidden : CameraState
    data class Preview(
        val isPaused: Boolean,
        val isTorchOn: Boolean,
        val torchButton: TorchButtonState?,
        val isTypeSheetOpen: Boolean,
        val trip: ImmutableList<TripItemState>,
        val frame: ScanFrameMode,
        val hint: CameraHintState,
    ) : CameraState
    data class PermissionPanel(val title: UiText, val message: UiText, val buttonLabel: UiText) : CameraState
}

@Immutable
internal data class CameraHintState(val text: UiText, val supportingText: UiText?)

@Immutable
internal data class FoundCardState(
    val name: UiText,
    val icon: AppIcon,
    val brand: UiText?,
    val rating: Rating,
    val title: UiText,
    val detail: UiText,
    val showVerdictTip: Boolean,
)

@Immutable
internal data class NotFoundCardState(
    val barcode: UiText,
    val message: UiText,
    val showTypeIt: Boolean,
    val dismissLabel: UiText,
)

@Immutable
internal data class TripItemState(
    val barcode: String,
    val name: UiText,
    val icon: AppIcon,
    val rating: Rating,
    val carbs: UiText,
    val description: UiText,
)

@Immutable
internal data class TorchButtonState(val isActive: Boolean, val contentDescription: UiText)
