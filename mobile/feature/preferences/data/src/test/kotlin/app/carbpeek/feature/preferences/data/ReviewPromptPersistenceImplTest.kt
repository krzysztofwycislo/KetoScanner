package app.carbpeek.feature.preferences.data

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReviewPromptPersistenceImplTest {

    private val job = Job()
    private val directory: Path =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "reviewPrompt-${Random.nextLong().toULong()}"

    private lateinit var persistence: ReviewPromptPersistenceImpl

    @BeforeTest
    fun setUp() {
        persistence = createPersistence(job)
    }

    @AfterTest
    fun tearDown() {
        job.cancel()
        FileSystem.SYSTEM.deleteRecursively(directory)
    }

    @Test
    fun `when store is empty then no review request is claimed`() = runTest {
        assertFalse(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when seven lookups succeed then no review request is claimed`() = runTest {
        repeat(7) { persistence.recordSuccessfulLookup() }

        assertFalse(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when eight lookups succeed then a review request is claimed once`() = runTest {
        repeat(8) { persistence.recordSuccessfulLookup() }

        assertTrue(persistence.claimReviewRequest(requiredSuccesses = 8))
        assertFalse(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when the run is reset after seven lookups then one more success claims nothing`() = runTest {
        repeat(7) { persistence.recordSuccessfulLookup() }
        persistence.resetSuccessfulLookups()
        persistence.recordSuccessfulLookup()

        assertFalse(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when the run is reset after seven lookups then eight more successes claim a review request`() = runTest {
        repeat(7) { persistence.recordSuccessfulLookup() }
        persistence.resetSuccessfulLookups()
        repeat(8) { persistence.recordSuccessfulLookup() }

        assertTrue(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when a review request was claimed then a new run of eight claims nothing`() = runTest {
        repeat(8) { persistence.recordSuccessfulLookup() }
        persistence.claimReviewRequest(requiredSuccesses = 8)
        persistence.resetSuccessfulLookups()
        repeat(8) { persistence.recordSuccessfulLookup() }

        assertFalse(persistence.claimReviewRequest(requiredSuccesses = 8))
    }

    @Test
    fun `when the store is reopened then the run of successes is kept`() = runTest {
        repeat(8) { persistence.recordSuccessfulLookup() }
        job.cancelAndJoin()
        val reopenedJob = Job()

        try {
            assertTrue(createPersistence(reopenedJob).claimReviewRequest(requiredSuccesses = 8))
        } finally {
            reopenedJob.cancel()
        }
    }

    @Test
    fun `when the store is reopened after a claim then no review request is claimed again`() = runTest {
        repeat(8) { persistence.recordSuccessfulLookup() }
        persistence.claimReviewRequest(requiredSuccesses = 8)
        job.cancelAndJoin()
        val reopenedJob = Job()

        try {
            assertFalse(createPersistence(reopenedJob).claimReviewRequest(requiredSuccesses = 8))
        } finally {
            reopenedJob.cancel()
        }
    }

    private fun createPersistence(job: Job): ReviewPromptPersistenceImpl {
        val dataStore = PreferenceDataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PreferencesSerializer,
                producePath = { directory / "test.preferences_pb" },
            ),
            scope = CoroutineScope(Dispatchers.IO + job),
        )
        return ReviewPromptPersistenceImpl(dataStore)
    }
}
