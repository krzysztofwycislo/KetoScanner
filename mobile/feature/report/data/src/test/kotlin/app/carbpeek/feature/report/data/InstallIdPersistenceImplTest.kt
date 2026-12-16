package app.carbpeek.feature.report.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InstallIdPersistenceImplTest {

    private val job = Job()
    private val directory: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "installId-${Random.nextLong().toULong()}"

    @AfterTest
    fun tearDown() {
        job.cancel()
        FileSystem.SYSTEM.deleteRecursively(directory)
    }

    @Test
    fun `when no id was asked for then none is stored and the first one asked for is stored`() = runTest {
        val dataStore = createDataStore(job)
        assertNull(dataStore.data.first()[INSTALL_ID])

        val id = InstallIdPersistenceImpl(dataStore).getOrCreate()

        assertEquals(id.toString(), dataStore.data.first()[INSTALL_ID])
    }

    @Test
    fun `when many reports ask at once then all get the same id`() = runTest {
        val persistence = InstallIdPersistenceImpl(createDataStore(job))

        val ids = List(20) { async(Dispatchers.Default) { persistence.getOrCreate() } }.awaitAll()

        assertEquals(1, ids.toSet().size)
    }

    @Test
    fun `when the store is reopened then the id is the same`() = runTest {
        val id = InstallIdPersistenceImpl(createDataStore(job)).getOrCreate()
        job.cancelAndJoin()
        val reopenedJob = Job()

        try {
            assertEquals(id, InstallIdPersistenceImpl(createDataStore(reopenedJob)).getOrCreate())
        } finally {
            reopenedJob.cancel()
        }
    }

    private fun createDataStore(job: Job): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PreferencesSerializer,
                producePath = { directory / "test.preferences_pb" },
            ),
            scope = CoroutineScope(Dispatchers.IO + job),
        )

    private companion object {
        val INSTALL_ID = stringPreferencesKey("reportInstallId")
    }
}
