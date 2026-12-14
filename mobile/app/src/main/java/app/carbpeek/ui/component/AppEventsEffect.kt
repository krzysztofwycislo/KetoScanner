package app.carbpeek.ui.component

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import app.carbpeek.core.designsystem.component.showAppMessage
import app.carbpeek.core.designsystem.event.AppEvent
import app.carbpeek.core.designsystem.event.ObserveEvents
import app.carbpeek.core.designsystem.text.rememberUiTextResolver
import app.carbpeek.review.PlayStoreReview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
internal fun AppEventsEffect(
    events: Flow<AppEvent>,
    snackbarHostState: SnackbarHostState,
    storeReview: PlayStoreReview,
) {
    val scope = rememberCoroutineScope()
    val resolver = rememberUiTextResolver()
    val hideKeyboard = rememberHideKeyboard()
    val activity = LocalActivity.current

    ObserveEvents(events) { event ->
        when (event) {
            is AppEvent.ShowMessage -> scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showAppMessage(resolver.resolve(event.text), event.tone)
            }

            AppEvent.HideKeyboard -> hideKeyboard()

            AppEvent.RequestStoreReview -> activity?.let {
                scope.launch {
                    storeReview.request(it)
                }
            }
        }
    }
}
