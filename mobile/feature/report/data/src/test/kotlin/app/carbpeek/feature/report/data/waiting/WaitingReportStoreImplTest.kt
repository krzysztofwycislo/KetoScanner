package app.carbpeek.feature.report.data.waiting

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.getOrThrow
import app.carbpeek.core.testing.TestAppDispatchers
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.data.photo.toFile
import app.carbpeek.feature.report.data.photo.toPhoto
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class WaitingReportStoreImplTest {

    private val root = Files.createTempDirectory("waiting-reports-test").toFile()
    private val directory = File(root, "waiting-reports")
    private val drafts = File(root, "report-photos").apply { mkdirs() }

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `when an issue is saved then a new store reads the same request and photos`() = runTest {
        val photos = mapOf("photo-1" to draft("a"), "photo-2" to draft("b"))

        assertEquals(Outcome.Success(Unit), store().save(request = issue, photos = photos))

        val report = assertNotNull(store().read(issue.id).getOrThrow())
        assertEquals(issue, report.request)
        assertEquals(mapOf("photo-1" to "a", "photo-2" to "b"), contents(report))
    }

    @Test
    fun `when a missing product is saved then it is read with its named photos`() = runTest {
        val photos = mapOf("front" to draft("a"), "nutrition" to draft("b"), "ingredients" to draft("c"))
        val store = store()

        store.save(request = missingProduct, photos = photos)

        val report = assertNotNull(store.read(missingProduct.id).getOrThrow())
        assertEquals(missingProduct, report.request)
        assertEquals(mapOf("front" to "a", "nutrition" to "b", "ingredients" to "c"), contents(report))
    }

    @Test
    fun `when the details are long and have special characters then they are read unchanged`() = runTest {
        val details = "\"quoted\" \\ \n\t 🥑 ą ".repeat(100).take(1_000)
        val request = issue.copy(details = details)
        val store = store()

        store.save(request = request, photos = emptyMap())

        assertEquals(WaitingReport(request = request, photos = emptyMap()), store.read(request.id).getOrThrow())
    }

    @Test
    fun `when a report is saved and deleted then the draft photos are untouched`() = runTest {
        val photo = draft("a")
        val store = store()

        store.save(request = issue, photos = mapOf("photo-1" to photo))
        store.delete(issue.id)

        assertEquals("a", text(photo))
    }

    @Test
    fun `when a draft photo is missing then saving fails and leaves no folder`() = runTest {
        val missing = File(drafts, "missing").toPhoto()
        val kept = draft("a")

        val outcome = store().save(request = issue, photos = mapOf("photo-1" to kept, "photo-2" to missing))

        assertEquals(Outcome.Failure(AppError.Storage), outcome)
        assertFalse(folder(issue.id).exists())
        assertEquals("a", text(kept))
    }

    @Test
    fun `when a photo is not a file then saving fails and leaves no folder`() = runTest {
        val photos = mapOf("photo-1" to ReportPhoto("content://media/1"))

        assertEquals(Outcome.Failure(AppError.Storage), store().save(request = issue, photos = photos))
        assertFalse(folder(issue.id).exists())
    }

    @Test
    fun `when the request file is broken then reading fails with storage`() = runTest {
        val store = store()
        store.save(request = issue, photos = emptyMap())
        File(folder(issue.id), "report.json").writeText("{\"type\":\"ISSUE\",")

        assertEquals(Outcome.Failure(AppError.Storage), store.read(issue.id))
    }

    @Test
    fun `when a report is unknown or incomplete then reading returns null`() = runTest {
        incompleteFolder(missingProduct.id)

        assertEquals(Outcome.Success(null), store().read(issue.id))
        assertEquals(Outcome.Success(null), store().read(missingProduct.id))
    }

    @Test
    fun `when a report is deleted then its folder is gone and the other report stays`() = runTest {
        val store = store()
        store.save(request = issue, photos = mapOf("photo-1" to draft("a")))
        store.save(request = missingProduct, photos = mapOf("front" to draft("b")))

        assertEquals(Outcome.Success(Unit), store.delete(issue.id))

        assertFalse(folder(issue.id).exists())
        assertNotNull(store.read(missingProduct.id).getOrThrow())
    }

    @Test
    fun `when an unknown report is deleted then nothing fails`() = runTest {
        assertEquals(Outcome.Success(Unit), store().delete(issue.id))
    }

    @Test
    fun `when cleaning up then incomplete folders are deleted and the ids of the others are returned`() = runTest {
        val store = store()
        store.save(request = issue, photos = mapOf("photo-1" to draft("a")))
        val incomplete = incompleteFolder(missingProduct.id)

        assertEquals(Outcome.Success(listOf(issue.id)), store.cleanUp())

        assertFalse(incomplete.exists())
        assertTrue(folder(issue.id).exists())
    }

    @Test
    fun `when a report is being saved then its request file is written after the last photo`() = runTest {
        var isRequestWritten: Boolean? = null
        val photos = ObservedPhotos(photos = mapOf("photo-1" to draft("a"), "photo-2" to draft("b"))) {
            assertEquals(listOf("photo-1", "photo-2"), folder(issue.id).list().orEmpty().sorted() - "report.json")
            isRequestWritten = File(folder(issue.id), "report.json").exists()
        }

        assertEquals(Outcome.Success(Unit), store().save(request = issue, photos = photos))

        assertEquals(false, isRequestWritten)
    }

    @Test
    fun `when cleaning up starts while a report is being saved then it waits and the report is complete`() = runTest {
        val dispatchers = TestAppDispatchers(testScheduler)
        val store = WaitingReportStoreImpl(directory = directory, dispatchers = dispatchers)
        var cleanUp: Deferred<Outcome<List<Uuid>>>? = null
        var isFinishedDuringSave: Boolean? = null
        val photos = ObservedPhotos(photos = mapOf("photo-1" to draft("a"))) {
            val started = async(context = dispatchers.io, start = CoroutineStart.UNDISPATCHED) { store.cleanUp() }
            isFinishedDuringSave = started.isCompleted
            cleanUp = started
        }

        assertEquals(Outcome.Success(Unit), store.save(request = issue, photos = photos))

        assertEquals(false, isFinishedDuringSave)
        assertEquals(Outcome.Success(listOf(issue.id)), cleanUp?.await())
        assertEquals(mapOf("photo-1" to "a"), contents(assertNotNull(store.read(issue.id).getOrThrow())))
    }

    @Test
    fun `when nothing was ever saved then cleaning up returns no ids and creates no folder`() = runTest {
        assertEquals(Outcome.Success(emptyList()), store().cleanUp())
        assertFalse(directory.exists())
    }

    private fun TestScope.store() =
        WaitingReportStoreImpl(
            directory = directory,
            dispatchers = TestAppDispatchers(testScheduler),
        )

    private fun draft(content: String): ReportPhoto =
        File(drafts, Uuid.random().toString()).apply { writeText(content) }.toPhoto()

    private fun incompleteFolder(id: Uuid): File =
        folder(id).apply {
            mkdirs()
            File(this, "front").writeText("a")
        }

    private fun folder(id: Uuid): File = File(directory, id.toString())

    private fun contents(report: WaitingReport): Map<String, String> = report.photos.mapValues { text(it.value) }

    private fun text(photo: ReportPhoto): String = checkNotNull(photo.toFile()).readText()

    private class ObservedPhotos(
        private val photos: Map<String, ReportPhoto>,
        private val onLastPhotoCopied: () -> Unit,
    ) : AbstractMap<String, ReportPhoto>() {

        override val entries: Set<Map.Entry<String, ReportPhoto>> =
            object : AbstractSet<Map.Entry<String, ReportPhoto>>() {

                override val size: Int = photos.size

                override fun iterator(): Iterator<Map.Entry<String, ReportPhoto>> =
                    iterator {
                        yieldAll(photos.entries)
                        onLastPhotoCopied()
                    }
            }
    }

    private companion object {
        val issue = IssueReportRequest(
            id = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a01"),
            barcode = "5449000000996",
            reason = ReportReason.RATING,
            details = "Plain milk",
            expectedRating = ReportRating.NEUTRAL,
            dietMode = ReportDietMode.LOW_CARB,
        )
        val missingProduct = MissingProductReportRequest(
            id = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a02"),
            barcode = "5449000000996",
        )
    }
}
