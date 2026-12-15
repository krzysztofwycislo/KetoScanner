package app.carbpeek.feature.product.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import app.carbpeek.core.designsystem.component.PrimaryButton
import app.carbpeek.core.designsystem.component.Rating
import app.carbpeek.core.designsystem.component.Ui
import app.carbpeek.core.designsystem.component.VerdictBanner
import app.carbpeek.core.designsystem.text.resolve
import app.carbpeek.core.designsystem.theme.AppTheme
import app.carbpeek.feature.product.ui.R
import app.carbpeek.feature.product.ui.event.ProductAction
import app.carbpeek.feature.product.ui.event.ProductAction.OnAddPhotosClicked
import app.carbpeek.feature.product.ui.state.VerdictState

@Composable
internal fun Verdict(state: VerdictState, onAction: (ProductAction) -> Unit) {
    when (state) {
        is VerdictState.Rated -> Ui.VerdictBanner(
            rating = state.rating,
            title = state.summary,
            details = listOfNotNull(state.reason),
            shape = RectangleShape,
        )

        is VerdictState.InsufficientData -> Ui.VerdictBanner(
            rating = Rating.Unknown,
            title = state.summary,
            details = listOf(state.detail),
            shape = RectangleShape,
        ) {
            Text(text = state.advice.resolve(), style = AppTheme.typography.body)
            Ui.PrimaryButton(
                text = stringResource(R.string.product_add_photos),
                onClick = { onAction(OnAddPhotosClicked) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun VerdictNotAdvisedPreview() {
    AppTheme {
        Verdict(state = VerdictState.exampleNotAdvised(), onAction = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 1.5f)
@Composable
private fun VerdictNotAdvisedLargeFontPreview() {
    VerdictNotAdvisedPreview()
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun VerdictNeutralPreview() {
    AppTheme {
        Verdict(state = VerdictState.exampleRated(), onAction = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 1.5f)
@Composable
private fun VerdictNeutralLargeFontPreview() {
    VerdictNeutralPreview()
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun VerdictGoodPreview() {
    AppTheme {
        Verdict(state = VerdictState.exampleGood(), onAction = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 1.5f)
@Composable
private fun VerdictGoodLargeFontPreview() {
    VerdictGoodPreview()
}
