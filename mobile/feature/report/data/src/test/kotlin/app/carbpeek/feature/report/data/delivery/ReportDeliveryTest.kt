package app.carbpeek.feature.report.data.delivery

import app.carbpeek.carbpeekapi.CarbPeekReportApi
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.datastore.InstallIdPersistence
import app.carbpeek.core.testing.FakeErrorReporter
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.data.photo.PhotoEncoder
import app.carbpeek.feature.report.data.waiting.FakeWaitingReportStore
import app.carbpeek.feature.report.data.waiting.WaitingReport
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.ReportReason
import app.carbpeek.shared.contract.ReportRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ReportDeliveryTest {

    private val store = FakeWaitingReportStore()
    private val photoEncoder = FakePhotoEncoder()
    private val installId = FakeInstallIdPersistence()
    private val api = FakeReportApi()
    private val errorReporter = FakeErrorReporter()
    private val delivery = ReportDelivery(
        store = store,
        photoEncoder = photoEncoder,
        installId = installId,
        api = api,
        errorReporter = errorReporter,
    )

    @Test
    fun `when a report is sent then it is deleted and nothing is logged`() = runTest {
        addReport(REPORT_ID)

        assertEquals(DeliveryResult.FINISHED, deliver())

        assertEquals(
            SentReport(
                installId = INSTALL_ID,
                request = request(REPORT_ID),
                photos = mapOf("photo-1" to PHOTO_A.uri, "photo-2" to PHOTO_B.uri),
            ),
            api.sent.single(),
        )
        assertTrue(store.reports.isEmpty())
        assertTrue(errorReporter.reports.isEmpty())
    }

    @Test
    fun `when the report is not there any more then it is finished without sending and logging`() = runTest {
        assertEquals(DeliveryResult.FINISHED, deliver(earlierTries = 10))

        assertTrue(api.sent.isEmpty())
        assertTrue(errorReporter.reports.isEmpty())
    }

    @Test
    fun `when the server refuses the report then it is dropped at once with one log line`() = runTest {
        listOf(400, 413, 415).forEach { code -> assertDroppedAtOnce(AppError.Http(code)) }
    }

    @Test
    fun `when another error comes back then the report is kept and tried later`() = runTest {
        listOf(
            AppError.Network,
            AppError.Timeout,
            AppError.NotFound,
            AppError.Parsing,
            AppError.Http(404),
            AppError.Http(426),
            AppError.Http(429),
            AppError.Http(500),
            AppError.Http(503),
        ).forEach { error -> assertTriedLater(error) }
    }

    @Test
    fun `when a photo cannot be read then nothing is sent and the report is dropped`() = runTest {
        addReport(REPORT_ID)
        photoEncoder.unreadable = PHOTO_B

        assertEquals(DeliveryResult.FINISHED, deliver())

        assertTrue(api.sent.isEmpty())
        assertEquals(0, installId.calls)
        assertTrue(store.reports.isEmpty())
        assertLogged(message = "Report dropped", error = AppError.Storage)
    }

    @Test
    fun `when the saved report cannot be read then it is dropped`() = runTest {
        addReport(REPORT_ID)
        store.readFailure = AppError.Storage

        assertEquals(DeliveryResult.FINISHED, deliver())

        assertTrue(api.sent.isEmpty())
        assertTrue(store.reports.isEmpty())
        assertLogged(message = "Report dropped", error = AppError.Storage)
    }

    @Test
    fun `when the install id cannot be stored then nothing is sent and the report is tried later`() = runTest {
        addReport(REPORT_ID)
        installId.failure = IOException("disk full")

        assertEquals(DeliveryResult.TRY_LATER, deliver())

        assertTrue(api.sent.isEmpty())
        assertTrue(REPORT_ID in store.reports)
    }

    @Test
    fun `when the ninth try fails then the report is kept`() = runTest {
        addReport(REPORT_ID)
        api.result = Outcome.Failure(AppError.Network)

        assertEquals(DeliveryResult.TRY_LATER, deliver(earlierTries = 8))

        assertTrue(REPORT_ID in store.reports)
    }

    @Test
    fun `when the tenth try fails then the report is dropped`() = runTest {
        addReport(REPORT_ID)
        api.result = Outcome.Failure(AppError.Network)

        assertEquals(DeliveryResult.FINISHED, deliver(earlierTries = 9))

        assertEquals(1, api.sent.size)
        assertTrue(store.reports.isEmpty())
        assertLogged(message = "Report dropped", error = AppError.Network)
    }

    @Test
    fun `when ten tries did not finish then the report is dropped without sending`() = runTest {
        addReport(REPORT_ID)

        assertEquals(DeliveryResult.FINISHED, deliver(earlierTries = 10))

        assertTrue(api.sent.isEmpty())
        assertTrue(photoEncoder.encoded.isEmpty())
        assertTrue(store.reports.isEmpty())
        assertLogged(message = "Report dropped", error = AppError.Timeout)
    }

    @Test
    fun `when a report is tried again then the id and the content are the same`() = runTest {
        addReport(REPORT_ID)
        api.result = Outcome.Failure(AppError.Network)
        deliver()
        api.result = Outcome.Success(Unit)
        deliver(earlierTries = 1)

        assertEquals(2, api.sent.size)
        assertEquals(api.sent[0], api.sent[1])
    }

    @Test
    fun `when two reports start together then they run one after the other and both arrive`() = runTest {
        addReport(REPORT_ID)
        addReport(OTHER_ID)

        val results = listOf(REPORT_ID, OTHER_ID)
            .map { id -> async { deliver(id = id) } }
            .awaitAll()

        assertEquals(listOf(DeliveryResult.FINISHED, DeliveryResult.FINISHED), results)
        assertEquals(listOf(REPORT_ID, OTHER_ID), api.sent.map { it.request.id })
        assertEquals(1, photoEncoder.mostAtOnce)
        assertEquals(1, api.mostAtOnce)
    }

    @Test
    fun `when sending is cancelled then the report is kept, nothing is logged and the next one can be sent`() =
        runTest {
            addReport(REPORT_ID)
            api.gate = CompletableDeferred()
            var result: DeliveryResult? = null
            val job = launch { result = deliver() }
            testScheduler.advanceTimeBy(1_000)
            runCurrent()

            job.cancel()
            job.join()

            assertTrue(job.isCancelled)
            assertEquals(null, result)
            assertTrue(REPORT_ID in store.reports)
            assertTrue(errorReporter.reports.isEmpty())

            api.gate = null
            assertEquals(DeliveryResult.FINISHED, deliver(earlierTries = 1))
        }

    @Test
    fun `when a sent report cannot be deleted then it is finished and the error is logged`() = runTest {
        addReport(REPORT_ID)
        store.deleteFailure = AppError.Storage

        assertEquals(DeliveryResult.FINISHED, deliver())

        assertLogged(message = "Deleting waiting report failed", error = AppError.Storage)
    }

    @Test
    fun `when an unexpected error quotes the report then the log has only its type`() = runTest {
        addReport(REPORT_ID)
        val quoted = "$DETAILS $REPORT_ID $INSTALL_ID ${PHOTO_A.uri}"
        api.result = Outcome.Failure(AppError.Unknown(IOException(quoted, IllegalStateException(quoted))))

        assertEquals(DeliveryResult.TRY_LATER, deliver())

        val report = errorReporter.reports.single()
        val cause = (report.error as AppError.Unknown).cause
        val logged = report.message + report.error + cause.stackTraceToString()
        assertTrue("java.io.IOException" in logged)
        listOf(DETAILS, REPORT_ID.toString(), INSTALL_ID.toString(), PHOTO_A.uri).forEach { secret ->
            assertFalse(secret in logged)
        }
    }

    private suspend fun assertDroppedAtOnce(error: AppError) {
        errorReporter.reports.clear()
        addReport(REPORT_ID)
        api.result = Outcome.Failure(error)

        assertEquals(DeliveryResult.FINISHED, deliver())

        assertTrue(store.reports.isEmpty())
        assertLogged(message = "Report dropped", error = error)
    }

    private suspend fun assertTriedLater(error: AppError) {
        errorReporter.reports.clear()
        addReport(REPORT_ID)
        api.result = Outcome.Failure(error)

        assertEquals(DeliveryResult.TRY_LATER, deliver())

        assertTrue(REPORT_ID in store.reports)
        assertLogged(message = "Sending report failed, trying again later", error = error)
    }

    private fun assertLogged(message: String, error: AppError) {
        assertEquals(
            listOf(FakeErrorReporter.Report(tag = "ReportDelivery", message = message, error = error)),
            errorReporter.reports,
        )
    }

    private suspend fun deliver(id: Uuid = REPORT_ID, earlierTries: Int = 0): DeliveryResult =
        delivery.deliver(id = id, earlierTries = earlierTries)

    private fun addReport(id: Uuid) {
        store.reports[id] = WaitingReport(
            request = request(id),
            photos = mapOf("photo-1" to PHOTO_A, "photo-2" to PHOTO_B),
        )
    }

    private fun request(id: Uuid) =
        IssueReportRequest(
            id = id,
            barcode = "5449000000996",
            reason = ReportReason.OTHER,
            details = DETAILS,
        )

    private data class SentReport(
        val installId: Uuid,
        val request: ReportRequest,
        val photos: Map<String, String>,
    )

    private class FakeReportApi : CarbPeekReportApi {

        var result: Outcome<Unit> = Outcome.Success(Unit)
        var gate: CompletableDeferred<Unit>? = null
        val sent = mutableListOf<SentReport>()
        var mostAtOnce = 0
        private var running = 0

        override suspend fun send(
            installId: Uuid,
            request: ReportRequest,
            photos: Map<String, ByteArray>,
        ): Outcome<Unit> {
            running++
            mostAtOnce = maxOf(mostAtOnce, running)
            sent += SentReport(
                installId = installId,
                request = request,
                photos = photos.mapValues { (_, jpeg) -> jpeg.decodeToString() },
            )
            delay(10)
            gate?.await()
            running--
            return result
        }
    }

    private class FakePhotoEncoder : PhotoEncoder {

        var unreadable: ReportPhoto? = null
        val encoded = mutableListOf<ReportPhoto>()
        var mostAtOnce = 0
        private var running = 0

        override suspend fun encode(photo: ReportPhoto): Outcome<ByteArray> {
            running++
            mostAtOnce = maxOf(mostAtOnce, running)
            delay(10)
            running--
            encoded += photo
            return if (photo == unreadable) {
                Outcome.Failure(AppError.Storage)
            } else {
                Outcome.Success(photo.uri.encodeToByteArray())
            }
        }
    }

    private class FakeInstallIdPersistence : InstallIdPersistence {

        var failure: Exception? = null
        var calls = 0

        override suspend fun getOrCreate(): Uuid {
            calls++
            failure?.let { throw it }
            return INSTALL_ID
        }
    }

    private companion object {
        const val DETAILS = "Plain milk"
        val REPORT_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a01")
        val OTHER_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a02")
        val INSTALL_ID = Uuid.parse("7c5f1f0e-3a1b-4b3c-8f0d-2b9f6c1e5d02")
        val PHOTO_A = ReportPhoto("file:///waiting/a")
        val PHOTO_B = ReportPhoto("file:///waiting/b")
    }
}
