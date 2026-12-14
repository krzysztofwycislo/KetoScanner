package app.carbpeek.feature.preferences.data

import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.preferences.api.ReviewPromptRepository
import kotlinx.coroutines.withContext

internal class ReviewPromptRepositoryImpl(
    private val persistence: ReviewPromptPersistence,
    private val dispatchers: AppDispatchers,
) : ReviewPromptRepository {

    override suspend fun recordSuccessfulLookup(): Outcome<Unit> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = { AppError.Storage }) {
                persistence.recordSuccessfulLookup()
            }
        }

    override suspend fun recordFailedLookup(): Outcome<Unit> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = { AppError.Storage }) {
                persistence.resetSuccessfulLookups()
            }
        }

    override suspend fun claimReviewRequest(): Outcome<Boolean> =
        withContext(dispatchers.io) {
            outcomeOf(mapError = { AppError.Storage }) {
                persistence.claimReviewRequest(requiredSuccesses = REQUIRED_SUCCESSES)
            }
        }

    private companion object {
        const val REQUIRED_SUCCESSES = 8
    }
}
