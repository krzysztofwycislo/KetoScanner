package app.carbpeek.review

import android.app.Activity
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.ErrorReporter
import app.carbpeek.core.common.onFailure
import app.carbpeek.core.common.outcomeOf
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManager

internal class PlayStoreReview(
    private val reviewManager: ReviewManager,
    private val errorReporter: ErrorReporter,
    private val isEnabled: Boolean,
) {

    suspend fun request(activity: Activity) {
        if (!isEnabled) return
        outcomeOf(mapError = { AppError.Unknown(it) }) {
            val reviewInfo = reviewManager.requestReview()
            reviewManager.launchReview(activity = activity, reviewInfo = reviewInfo)
        }.onFailure { error ->
            errorReporter.report(tag = TAG, message = "Requesting store review failed", error = error)
        }
    }

    private companion object {
        const val TAG = "PlayStoreReview"
    }
}
