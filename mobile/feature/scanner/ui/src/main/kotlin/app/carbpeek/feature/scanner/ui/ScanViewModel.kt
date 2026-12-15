package app.carbpeek.feature.scanner.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.ErrorReporter
import app.carbpeek.core.common.EventQueue
import app.carbpeek.core.common.ProgressTracker
import app.carbpeek.core.common.onFailure
import app.carbpeek.core.common.onSuccess
import app.carbpeek.core.common.retryOnAppError
import app.carbpeek.core.designsystem.component.MessageTone
import app.carbpeek.core.designsystem.event.AppEvent.HideKeyboard
import app.carbpeek.core.designsystem.event.AppEvent.RequestStoreReview
import app.carbpeek.core.designsystem.event.AppEvent.ShowMessage
import app.carbpeek.core.designsystem.event.AppEvents
import app.carbpeek.core.model.Barcode
import app.carbpeek.core.model.normalized
import app.carbpeek.feature.analysis.api.AnalyzeProduct
import app.carbpeek.feature.analysis.api.model.ProductAnalysis
import app.carbpeek.feature.history.api.AnalysisHistoryRepository
import app.carbpeek.feature.preferences.api.OnboardingRepository
import app.carbpeek.feature.preferences.api.ProfileSettingsRepository
import app.carbpeek.feature.preferences.api.ReviewPromptRepository
import app.carbpeek.feature.preferences.api.model.OnboardingTip
import app.carbpeek.feature.preferences.api.model.ProfileSettings
import app.carbpeek.feature.product.api.ProductRepository
import app.carbpeek.feature.scanner.ui.event.OpenAppSettings
import app.carbpeek.feature.scanner.ui.event.PerformHapticFeedback
import app.carbpeek.feature.scanner.ui.event.RequestCameraPermission
import app.carbpeek.feature.scanner.ui.event.ScanAction
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnAddItClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnBarcodeScanned
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnCameraPermissionResult
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnDetailsClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnPermissionButtonClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnQueryChanged
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnScanNextClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnSearchSubmitted
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnStart
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnStop
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTorchClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTripItemClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTypeItClicked
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnTypeSheetDismissed
import app.carbpeek.feature.scanner.ui.event.ScanAction.OnVerdictTipDismissed
import app.carbpeek.feature.scanner.ui.event.ScanEvent
import app.carbpeek.feature.scanner.ui.event.ScanEvent.ScanNavigation.NavigateToAddProduct
import app.carbpeek.feature.scanner.ui.event.ScanEvent.ScanNavigation.NavigateToProduct
import app.carbpeek.feature.scanner.ui.event.ScanFeedback
import app.carbpeek.feature.scanner.ui.state.CameraPermission
import app.carbpeek.feature.scanner.ui.state.CameraPermissionCheck
import app.carbpeek.feature.scanner.ui.state.ScanState
import app.carbpeek.feature.scanner.ui.state.ScanStateFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import app.carbpeek.feature.scanner.ui.state.ScanStatePrototype as Prototype

internal class ScanViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val products: ProductRepository,
    private val analyzeProduct: AnalyzeProduct,
    private val history: AnalysisHistoryRepository,
    private val appEvents: AppEvents,
    private val stateFactory: ScanStateFactory,
    private val resources: ScanResources,
    private val errorReporter: ErrorReporter,
    private val profileSettings: ProfileSettingsRepository,
    private val onboarding: OnboardingRepository,
    private val clock: Clock,
    private val applicationScope: CoroutineScope,
    initialQuery: String,
    private val reviewPrompt: ReviewPromptRepository,
) : ViewModel() {

    private val progress = ProgressTracker()

    private val statePrototype = MutableStateFlow(
        Prototype(
            query = savedStateHandle.get<String>(KEY_QUERY) ?: initialQuery,
            cameraPermission = savedStateHandle.get<String>(KEY_CAMERA_PERMISSION)
                ?.let(CameraPermission::valueOf)
                ?.takeUnless { it == CameraPermission.Granted }
                ?: CameraPermission.Unchecked,
            isTorchOn = savedStateHandle.get<Boolean>(KEY_TORCH) ?: false,
            isTypeSheetOpen = savedStateHandle.get<Boolean>(KEY_TYPE_SHEET_OPEN) ?: false,
            isResuming = savedStateHandle.get<Boolean>(KEY_RESUMING) ?: false,
            foundBarcode = savedStateHandle.get<String>(KEY_FOUND_BARCODE),
            notFoundBarcode = savedStateHandle.get<String>(KEY_NOT_FOUND_BARCODE),
            now = clock.now(),
        )
    )

    val state: StateFlow<ScanState> = statePrototype.map(stateFactory::createFor).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = stateFactory.createFor(statePrototype.value),
    )

    private val screenEvents = EventQueue<ScanEvent>(viewModelScope)
    val events: Flow<ScanEvent> = screenEvents.events

    fun onAction(action: ScanAction) {
        when (action) {
            is OnStart -> onStart(action.check, action.hasTorch)
            OnStop -> statePrototype.update { it.copy(isStarted = false) }
            is OnCameraPermissionResult -> onCameraPermissionResult(action.check)
            OnPermissionButtonClicked -> onPermissionButtonClicked()
            is OnQueryChanged -> setQuery(action.query)
            OnSearchSubmitted -> search(statePrototype.value.query.trim(), fromCamera = false)
            is OnBarcodeScanned -> {
                if (!statePrototype.value.isScanBlocked) search(action.barcode, fromCamera = true)
            }
            OnTorchClicked -> toggleTorch()
            OnTypeItClicked -> openTypeSheet()
            OnTypeSheetDismissed -> setTypeSheetOpen(false)
            OnScanNextClicked -> scanNext()
            OnAddItClicked -> addNotFoundProduct()
            OnDetailsClicked -> openDetails()
            OnVerdictTipDismissed -> dismissVerdictTip()
            is OnTripItemClicked -> screenEvents send NavigateToProduct(action.barcode)
        }
    }

    private fun observeTrip() {
        viewModelScope.launch {
            history.observeLastUniqueEntries(Prototype.TRIP_LIMIT)
                .retryOnAppError(::onTripFailed)
                .collect { entries ->
                    statePrototype.update { it.copy(tripEntries = entries, now = clock.now()) }
                }
        }
    }

    private suspend fun onTripFailed(error: AppError) {
        errorReporter.report(tag = TAG, message = "Loading trip entries failed", error = error)
        delay(LOAD_RETRY_DELAY)
    }

    private fun observeSettings() {
        viewModelScope.launch {
            profileSettings.observeSettings()
                .retryOnAppError(::onSettingsFailed)
                .distinctUntilChanged()
                .collect(::showSettings)
        }
    }

    private suspend fun onSettingsFailed(error: AppError) {
        errorReporter.report(tag = TAG, message = "Loading diet preferences failed", error = error)
        statePrototype.update { it.copy(profileSettings = it.profileSettings ?: ProfileSettings.Default) }
        delay(LOAD_RETRY_DELAY)
    }

    private fun showSettings(settings: ProfileSettings) {
        if (settings.showsQuickCard || statePrototype.value.foundBarcode == null) {
            statePrototype.update { it.copy(profileSettings = settings) }
        } else {
            savedStateHandle[KEY_FOUND_BARCODE] = null
            statePrototype.update {
                it.copy(
                    profileSettings = settings,
                    foundBarcode = null,
                    foundAnalysis = null,
                    isScanPaused = false,
                )
            }
        }
    }

    private fun loadPendingTips() {
        viewModelScope.launch {
            onboarding.pendingTips()
                .onSuccess { tips -> statePrototype.update { it.copy(pendingTips = tips) } }
                .onFailure { error ->
                    errorReporter.report(
                        tag = TAG,
                        message = "Loading onboarding tips failed",
                        error = error,
                    )
                }
        }
    }

    private fun dismissVerdictTip() {
        if (statePrototype.value.isVerdictTipVisible) markTipShown(OnboardingTip.VERDICT_TIP)
    }

    private fun markTipShown(tip: OnboardingTip) {
        if (tip !in statePrototype.value.pendingTips) return
        statePrototype.update { it.copy(pendingTips = it.pendingTips - tip) }
        applicationScope.launch {
            onboarding.markTipShown(tip).onFailure { error ->
                errorReporter.report(tag = TAG, message = "Saving shown tip failed", error = error)
            }
        }
    }

    private fun observeProgress() {
        viewModelScope.launch {
            progress.inProgress.collect { isSearching ->
                statePrototype.update { it.copy(isSearching = isSearching) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeFoundAnalysis() {
        viewModelScope.launch {
            statePrototype
                .map { it.foundBarcode }
                .distinctUntilChanged()
                .flatMapLatest { barcode ->
                    if (barcode == null) flowOf(null)
                    else analyzeProduct(barcode).catch { onFoundAnalysisFailed() }
                }
                .collect { analysis ->
                    statePrototype.update { it.copy(foundAnalysis = analysis.takeIf { _ -> it.foundBarcode != null }) }
                }
        }
    }

    private fun observeResuming() {
        viewModelScope.launch {
            statePrototype
                .map { it.isStarted && it.isResuming }
                .distinctUntilChanged()
                .collectLatest { isWaiting ->
                    if (isWaiting) {
                        delay(SCAN_RESUME_DELAY)
                        setResuming(false)
                    }
                }
        }
    }

    private fun onFoundAnalysisFailed() {
        errorReporter.report(tag = TAG, message = "Observing found product failed", error = AppError.Storage)
        setFoundBarcode(null)
        recordLookup(isSuccessful = false)
        viewModelScope.launch { showFailureAndResume(AppError.Storage) }
    }

    private fun onStart(check: CameraPermissionCheck, hasTorch: Boolean) {
        statePrototype.update {
            it.copy(
                isStarted = true,
                isScanPaused = progress.inProgress.value,
                hasTorch = hasTorch,
                now = clock.now(),
            )
        }
        val current = statePrototype.value.cameraPermission
        when {
            check.isGranted -> setCameraPermission(CameraPermission.Granted)
            current == CameraPermission.Denied || current == CameraPermission.Requesting -> Unit
            check.shouldShowRationale -> setCameraPermission(CameraPermission.Rationale)
            else -> requestCameraPermission()
        }
        if (!isProductShownOrSearched()) requestReviewIfDue()
    }

    private fun isProductShownOrSearched(): Boolean {
        val prototype = statePrototype.value
        return prototype.foundBarcode != null || prototype.notFoundBarcode != null || progress.inProgress.value
    }

    private fun onCameraPermissionResult(check: CameraPermissionCheck) {
        val permission = when {
            check.isGranted -> CameraPermission.Granted
            check.shouldShowRationale -> CameraPermission.Rationale
            else -> CameraPermission.Denied
        }
        setCameraPermission(permission)
    }

    private fun onPermissionButtonClicked() {
        when (statePrototype.value.cameraPermission) {
            CameraPermission.Rationale -> requestCameraPermission()
            CameraPermission.Denied -> screenEvents send OpenAppSettings
            CameraPermission.Unchecked, CameraPermission.Requesting, CameraPermission.Granted -> Unit
        }
    }

    private fun requestCameraPermission() {
        setCameraPermission(CameraPermission.Requesting)
        screenEvents send RequestCameraPermission
    }

    private fun setCameraPermission(permission: CameraPermission) {
        savedStateHandle[KEY_CAMERA_PERMISSION] = permission.name
        statePrototype.update { it.copy(cameraPermission = permission) }
    }

    private fun setQuery(query: String) {
        savedStateHandle[KEY_QUERY] = query
        statePrototype.update { it.copy(query = query) }
        setEntryError(null)
    }

    private fun setEntryError(error: AppError?) {
        statePrototype.update { it.copy(entryError = error) }
    }

    private fun toggleTorch() {
        val isTorchOn = !statePrototype.value.isTorchOn
        savedStateHandle[KEY_TORCH] = isTorchOn
        statePrototype.update { it.copy(isTorchOn = isTorchOn) }
    }

    private fun setTypeSheetOpen(isOpen: Boolean) {
        savedStateHandle[KEY_TYPE_SHEET_OPEN] = isOpen
        statePrototype.update { it.copy(isTypeSheetOpen = isOpen) }
        setEntryError(null)
    }

    private fun openTypeSheet() {
        statePrototype.value.notFoundBarcode?.let { barcode ->
            setQuery(barcode)
            setNotFoundBarcode(null)
            statePrototype.update { it.copy(isScanPaused = false) }
        }
        setTypeSheetOpen(true)
    }

    private fun setResuming(isResuming: Boolean) {
        savedStateHandle[KEY_RESUMING] = isResuming
        statePrototype.update { it.copy(isResuming = isResuming) }
    }

    private fun setFoundBarcode(barcode: String?) {
        savedStateHandle[KEY_FOUND_BARCODE] = barcode
        statePrototype.update { it.copy(foundBarcode = barcode, foundAnalysis = null) }
    }

    private fun setNotFoundBarcode(barcode: String?) {
        savedStateHandle[KEY_NOT_FOUND_BARCODE] = barcode
        statePrototype.update { it.copy(notFoundBarcode = barcode) }
    }

    private fun openDetails() {
        val barcode = statePrototype.value.foundBarcode ?: return
        dismissVerdictTip()
        openProduct(barcode)
        statePrototype.update { it.copy(isScanPaused = true) }
    }

    private fun openDetailsDirectly() {
        val barcode = statePrototype.value.foundBarcode ?: return
        setResuming(true)
        openProduct(barcode)
        statePrototype.update { it.copy(isScanPaused = false) }
    }

    private fun openProduct(barcode: String) {
        screenEvents send NavigateToProduct(barcode)
        setFoundBarcode(null)
        setNotFoundBarcode(null)
    }

    private fun scanNext() {
        dismissVerdictTip()
        setFoundBarcode(null)
        setNotFoundBarcode(null)
        statePrototype.update { it.copy(isScanPaused = false) }
        requestReviewIfDue()
    }

    private fun requestReviewIfDue() {
        viewModelScope.launch {
            reviewPrompt.claimReviewRequest()
                .onSuccess { isClaimed -> if (isClaimed) appEvents send RequestStoreReview }
                .onFailure { error ->
                    errorReporter.report(tag = TAG, message = "Claiming review request failed", error = error)
                }
        }
    }

    private fun addNotFoundProduct() {
        val barcode = statePrototype.value.notFoundBarcode ?: return
        screenEvents send NavigateToAddProduct(barcode)
    }

    private fun search(enteredBarcode: String, fromCamera: Boolean) {
        val barcode = Barcode(enteredBarcode).normalized().value
        val prototype = statePrototype.value
        if (barcode.isBlank() || progress.inProgress.value) return
        if (prototype.foundBarcode != null || prototype.notFoundBarcode != null) return
        statePrototype.update { it.copy(isScanPaused = true) }
        setEntryError(null)
        setResuming(false)
        if (fromCamera) screenEvents send PerformHapticFeedback(ScanFeedback.Detected)
        appEvents send HideKeyboard

        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progress.reportWork {
                statePrototype.first { it.profileSettings != null }
                products.refreshProduct(barcode)
            }
                .onSuccess { onSearchSucceeded(barcode) }
                .onFailure { error -> onSearchFailed(barcode = barcode, error = error, fromCamera = fromCamera) }
        }
    }

    private suspend fun onSearchSucceeded(barcode: String) {
        setTypeSheetOpen(false)
        setFoundBarcode(barcode)
        markTipShown(OnboardingTip.FIRST_SCAN_HINT)
        saveFoundAnalysisToHistory()
    }

    private suspend fun saveFoundAnalysisToHistory() {
        val prototype = statePrototype.first { it.foundBarcode == null || it.foundAnalysis != null }
        val analysis = prototype.foundAnalysis ?: return
        screenEvents send PerformHapticFeedback(ScanFeedback.Found)
        applicationScope.launch {
            history.save(analysis.product).onFailure { error ->
                errorReporter.report(tag = TAG, message = "Saving history entry failed", error = error)
            }
        }
        recordLookup(isSuccessful = analysis.hasFullData())
        if (prototype.opensDetailsDirectly) {
            openDetailsDirectly()
        }
    }

    private suspend fun onSearchFailed(barcode: String, error: AppError, fromCamera: Boolean) {
        errorReporter.report(tag = TAG, message = "Searching product failed", error = error)
        recordLookup(isSuccessful = false)
        when {
            error == AppError.NotFound -> showNotFound(barcode)
            fromCamera || !isEntryFieldShown() -> showFailureAndResume(error)
            else -> showEntryError(error)
        }
    }

    private fun ProductAnalysis.hasFullData(): Boolean = when (this) {
        is ProductAnalysis.Rated, is ProductAnalysis.Unrated -> true
        is ProductAnalysis.InsufficientData -> false
    }

    private fun recordLookup(isSuccessful: Boolean) {
        applicationScope.launch {
            val outcome = if (isSuccessful) {
                reviewPrompt.recordSuccessfulLookup()
            } else {
                reviewPrompt.recordFailedLookup()
            }
            outcome.onFailure { error ->
                errorReporter.report(tag = TAG, message = "Recording lookup failed", error = error)
            }
        }
    }

    private fun isEntryFieldShown(): Boolean {
        val prototype = statePrototype.value
        return prototype.isTypeSheetOpen || prototype.cameraPermission != CameraPermission.Granted
    }

    private fun showNotFound(barcode: String) {
        setTypeSheetOpen(false)
        setNotFoundBarcode(barcode)
        screenEvents send PerformHapticFeedback(ScanFeedback.NotFound)
    }

    private fun showEntryError(error: AppError) {
        setEntryError(error)
        statePrototype.update { it.copy(isScanPaused = false) }
    }

    private suspend fun showFailureAndResume(error: AppError) {
        appEvents send ShowMessage(resources.searchFailed(error), MessageTone.Error)
        delay(SCAN_RESUME_DELAY)
        statePrototype.update { it.copy(isScanPaused = false) }
    }

    init {
        observeProgress()
        observeFoundAnalysis()
        observeResuming()
        observeTrip()
        observeSettings()
        loadPendingTips()
    }

    private companion object {
        const val TAG = "ScanViewModel"
        const val KEY_QUERY = "query"
        const val KEY_CAMERA_PERMISSION = "cameraPermission"
        const val KEY_TORCH = "torch"
        const val KEY_TYPE_SHEET_OPEN = "typeSheetOpen"
        const val KEY_RESUMING = "resuming"
        const val KEY_FOUND_BARCODE = "foundBarcode"
        const val KEY_NOT_FOUND_BARCODE = "notFoundBarcode"
        val SCAN_RESUME_DELAY = 2.seconds
        val LOAD_RETRY_DELAY = 5.seconds
    }
}
