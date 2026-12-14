package app.carbpeek.feature.preferences.api

import app.carbpeek.core.common.Outcome

interface ReviewPromptRepository {

    suspend fun recordSuccessfulLookup(): Outcome<Unit>

    suspend fun recordFailedLookup(): Outcome<Unit>

    suspend fun claimReviewRequest(): Outcome<Boolean>
}
