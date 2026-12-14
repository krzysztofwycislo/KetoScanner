package app.carbpeek.feature.preferences.data

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.testing.TestAppDispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewPromptRepositoryImplTest {

    @Test
    fun `when a successful lookup is recorded then the persistence counts it`() = runTest {
        val persistence = FakePersistence()
        val repository = createRepository(persistence = persistence)

        assertEquals(Outcome.Success(Unit), repository.recordSuccessfulLookup())
        assertEquals(listOf("success"), persistence.calls)
    }

    @Test
    fun `when a failed lookup is recorded then the persistence resets the run`() = runTest {
        val persistence = FakePersistence()
        val repository = createRepository(persistence = persistence)

        assertEquals(Outcome.Success(Unit), repository.recordFailedLookup())
        assertEquals(listOf("reset"), persistence.calls)
    }

    @Test
    fun `when a review request is claimed then eight successes are required`() = runTest {
        val persistence = FakePersistence(isClaimed = true)
        val repository = createRepository(persistence = persistence)

        assertEquals(Outcome.Success(true), repository.claimReviewRequest())
        assertEquals(listOf(8), persistence.requiredSuccesses)
    }

    @Test
    fun `when the persistence claims nothing then false is returned`() = runTest {
        val repository = createRepository(persistence = FakePersistence(isClaimed = false))

        assertEquals(Outcome.Success(false), repository.claimReviewRequest())
    }

    @Test
    fun `when recording a success throws then storage failure is returned`() = runTest {
        val repository = createRepository(persistence = FakePersistence(failure = IllegalStateException("disk")))

        assertEquals(Outcome.Failure(AppError.Storage), repository.recordSuccessfulLookup())
    }

    @Test
    fun `when recording a failure throws then storage failure is returned`() = runTest {
        val repository = createRepository(persistence = FakePersistence(failure = IllegalStateException("disk")))

        assertEquals(Outcome.Failure(AppError.Storage), repository.recordFailedLookup())
    }

    @Test
    fun `when claiming throws then storage failure is returned`() = runTest {
        val repository = createRepository(persistence = FakePersistence(failure = IllegalStateException("disk")))

        assertEquals(Outcome.Failure(AppError.Storage), repository.claimReviewRequest())
    }

    private fun TestScope.createRepository(persistence: FakePersistence) = ReviewPromptRepositoryImpl(
        persistence = persistence,
        dispatchers = TestAppDispatchers(testScheduler),
    )

    private class FakePersistence(
        private val isClaimed: Boolean = false,
        private val failure: Throwable? = null,
    ) : ReviewPromptPersistence {

        val calls = mutableListOf<String>()
        val requiredSuccesses = mutableListOf<Int>()

        override suspend fun recordSuccessfulLookup() {
            failure?.let { throw it }
            calls += "success"
        }

        override suspend fun resetSuccessfulLookups() {
            failure?.let { throw it }
            calls += "reset"
        }

        override suspend fun claimReviewRequest(requiredSuccesses: Int): Boolean {
            failure?.let { throw it }
            this.requiredSuccesses += requiredSuccesses
            return isClaimed
        }
    }
}
