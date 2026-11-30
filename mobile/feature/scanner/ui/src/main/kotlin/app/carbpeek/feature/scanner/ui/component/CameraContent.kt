package app.carbpeek.feature.scanner.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import app.carbpeek.core.designsystem.component.CameraHint
import app.carbpeek.core.designsystem.component.CameraIconButton
import app.carbpeek.core.designsystem.component.CameraPillButton
import app.carbpeek.core.designsystem.component.ScanFrame
import app.carbpeek.core.designsystem.component.ScanFrameMode
import app.carbpeek.core.designsystem.component.Screen
import app.carbpeek.core.designsystem.component.Ui
import app.carbpeek.core.designsystem.component.withBottomBarClearance
import app.carbpeek.core.designsystem.icon.AppIcons
import app.carbpeek.core.designsystem.icon.imageVector
import app.carbpeek.core.designsystem.text.resolve
import app.carbpeek.core.designsystem.theme.AppTheme
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.scanner.ui.R
import app.carbpeek.feature.scanner.ui.ScanScreenPreview
import app.carbpeek.feature.scanner.ui.camera.CameraPreview
import app.carbpeek.feature.scanner.ui.camera.LightStatusBarIconsEffect
import app.carbpeek.feature.scanner.ui.event.ScanAction
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnBarcodeScanned
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTorchClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTypeItClicked
import app.carbpeek.feature.scanner.ui.state.CameraHintState
import app.carbpeek.feature.scanner.ui.state.CameraState
import app.carbpeek.feature.scanner.ui.state.ScanState
import app.carbpeek.feature.scanner.ui.state.TorchButtonState

private const val WIDE_FRAME_WIDTH_FRACTION = 0.5f
private const val AIM_GAP_WEIGHT = 1f
private const val AIM_FRAME_WEIGHT = 3f

@Composable
internal fun CameraContent(state: ScanState, camera: CameraState.Preview, onAction: (ScanAction) -> Unit) {
    Ui.Screen(containerColor = AppTheme.colors.camera.background) { screenPadding ->
        val innerPadding = screenPadding.withBottomBarClearance()
        LightStatusBarIconsEffect()
        var scanArea by remember { mutableStateOf<Rect?>(null) }
        Box(modifier = Modifier.fillMaxSize()) {
            CameraPreview(
                isPaused = camera.isPaused,
                torchEnabled = camera.isTorchOn,
                scanArea = scanArea,
                onBarcodeScanned = { barcode -> onAction(OnBarcodeScanned(barcode)) },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("cameraPreviewView"),
            )
            val frameModifier = Modifier.onGloballyPositioned { scanArea = it.boundsInWindow() }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (maxWidth > maxHeight) {
                    WideCameraLayout(camera, frameModifier, onAction)
                } else {
                    TallCameraLayout(camera, frameModifier, onAction)
                }
            }
            TypeSheet(
                query = state.query,
                isLookUpEnabled = state.isLookUpEnabled,
                error = state.entryError,
                visible = camera.isTypeSheetOpen,
                innerPadding = innerPadding,
                onAction = onAction,
            )
            FoundOverlay(state.found, innerPadding, onAction)
            NotFoundOverlay(state.notFound, innerPadding, onAction)
        }
    }
}

@Composable
private fun TallCameraLayout(
    camera: CameraState.Preview,
    frameModifier: Modifier,
    onAction: (ScanAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CameraHeader(camera.torchButton, onAction)
        AimArea(
            camera = camera,
            frameModifier = frameModifier,
            modifier = Modifier.weight(1f),
        )
        TripOverlay(
            trip = camera.trip,
            vertical = false,
            onAction = onAction,
            modifier = Modifier,
            stripModifier = Modifier.padding(
                start = AppTheme.spacing.m,
                end = AppTheme.spacing.m,
                bottom = AppTheme.spacing.s,
            ),
        )
    }
}

@Composable
private fun AimArea(camera: CameraState.Preview, frameModifier: Modifier, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier
                .weight(weight = AIM_GAP_WEIGHT, fill = false)
                .height(AppTheme.spacing.xl * 2),
        )
        Ui.ScanFrame(
            mode = camera.frame,
            modifier = Modifier
                .weight(weight = AIM_FRAME_WEIGHT, fill = false)
                .then(frameModifier),
        )
        ScanHint(
            hint = camera.hint,
            modifier = Modifier.padding(
                start = AppTheme.spacing.m,
                top = AppTheme.spacing.m,
                end = AppTheme.spacing.m,
            ),
        )
    }
}

@Composable
private fun WideCameraLayout(
    camera: CameraState.Preview,
    frameModifier: Modifier,
    onAction: (ScanAction) -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            horizontalAlignment = Alignment.Start,
        ) {
            TorchButton(camera.torchButton, onAction)
            TypeItButton(onAction)
        }
        WideAimArea(
            camera = camera,
            frameModifier = frameModifier,
        )
        WideTripArea(
            camera = camera,
            onAction = onAction,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun WideAimArea(camera: CameraState.Preview, frameModifier: Modifier) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(WIDE_FRAME_WIDTH_FRACTION)
            .padding(vertical = AppTheme.spacing.m),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ui.ScanFrame(
            mode = camera.frame,
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .then(frameModifier),
        )
        ScanHint(
            hint = camera.hint,
            modifier = Modifier.padding(top = AppTheme.spacing.s),
        )
    }
}

@Composable
private fun WideTripArea(camera: CameraState.Preview, onAction: (ScanAction) -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(
                start = AppTheme.spacing.m,
                top = AppTheme.spacing.xs,
                end = AppTheme.spacing.m,
                bottom = AppTheme.spacing.m,
            ),
    ) {
        TripOverlay(
            trip = camera.trip,
            vertical = true,
            onAction = onAction,
            modifier = Modifier.align(Alignment.BottomCenter),
            stripModifier = Modifier,
        )
    }
}

@Composable
private fun ScanHint(hint: CameraHintState, modifier: Modifier = Modifier) {
    Ui.CameraHint(
        text = hint.text.resolve(),
        supportingText = hint.supportingText?.resolve(),
        modifier = modifier,
    )
}

@Composable
private fun CameraHeader(torch: TorchButtonState?, onAction: (ScanAction) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.l),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TorchButton(torch, onAction)
        TypeItButton(onAction)
    }
}

@Composable
private fun TorchButton(torch: TorchButtonState?, onAction: (ScanAction) -> Unit) {
    if (torch == null) {
        Spacer(Modifier)
    } else {
        Ui.CameraIconButton(
            icon = AppIcons.Torch.imageVector,
            contentDescription = torch.contentDescription,
            active = torch.isActive,
            onClick = { onAction(OnTorchClicked) },
        )
    }
}

@Composable
private fun TypeItButton(onAction: (ScanAction) -> Unit) {
    Ui.CameraPillButton(
        text = stringResource(R.string.scan_type_it),
        icon = AppIcons.Keyboard.imageVector,
        onClick = { onAction(OnTypeItClicked) },
    )
}

@Preview
@Composable
private fun ScanAimingPreview() {
    ScanScreenPreview(previewState())
}

@Preview
@Composable
private fun ScanTorchOnPreview() {
    ScanScreenPreview(
        previewState(
            isTorchOn = true,
            torchButton = TorchButtonState(isActive = true, contentDescription = previewResources.torchOff()),
        ),
    )
}

@Preview
@Composable
private fun ScanTorchUnavailablePreview() {
    ScanScreenPreview(previewState(torchButton = null))
}

@Preview
@Composable
private fun ScanSearchingCameraPreview() {
    ScanScreenPreview(
        previewState(
            isLookUpEnabled = false,
            isPaused = true,
            frame = ScanFrameMode.Searching,
            hint = previewResources.searchingHint(),
        ),
    )
}

@Preview
@Composable
private fun ScanWaitingNoDietPreview() {
    ScanScreenPreview(
        previewState(
            isPaused = true,
            frame = ScanFrameMode.Waiting,
            trip = previewTripNoDiet,
        ),
    )
}

@Preview(widthDp = 891, heightDp = 411)
@Composable
private fun ScanAimingLandscapePreview() {
    ScanAimingPreview()
}

@Preview
@Composable
private fun ScanFirstHintPreview() {
    ScanScreenPreview(
        previewState(
            hint = previewResources.firstScanHintTitle(),
            hintSupportingText = previewResources.firstScanHintBody(DietMode.KETO),
        ),
    )
}

@Preview
@Composable
private fun ScanFirstHintNoDietPreview() {
    ScanScreenPreview(
        previewState(
            hint = previewResources.firstScanHintTitle(),
            hintSupportingText = previewResources.firstScanHintBody(mode = null),
        ),
    )
}

@Preview(widthDp = 360, fontScale = 1.5f)
@Composable
private fun ScanFirstHintLargeFontPreview() {
    ScanFirstHintPreview()
}

@Preview(widthDp = 891, heightDp = 411)
@Composable
private fun ScanFirstHintLandscapePreview() {
    ScanFirstHintPreview()
}

@Preview(name = "100%", widthDp = 360, heightDp = 640)
@Preview(name = "115%", widthDp = 360, heightDp = 640, fontScale = 1.15f)
@Preview(name = "150%", widthDp = 360, heightDp = 640, fontScale = 1.5f)
@Composable
private fun ScanTripShortScreenPreview() {
    ScanScreenPreview(previewState(trip = previewTrip))
}

@Preview(widthDp = 360, heightDp = 640, fontScale = 1.5f)
@Composable
private fun ScanFirstHintShortScreenPreview() {
    ScanFirstHintPreview()
}

@Preview(name = "100%", widthDp = 800, heightDp = 360)
@Preview(name = "150%", widthDp = 800, heightDp = 360, fontScale = 1.5f)
@Composable
private fun ScanTripShortLandscapePreview() {
    ScanScreenPreview(previewState(trip = previewTrip))
}
