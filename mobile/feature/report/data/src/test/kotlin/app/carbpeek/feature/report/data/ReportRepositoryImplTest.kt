package app.carbpeek.feature.report.data

import app.carbpeek.carbpeekapi.CarbPeekReportApi
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.model.Barcode
import app.carbpeek.core.testing.TestAppDispatchers
import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.report.api.model.IssueReason
import app.carbpeek.feature.report.api.model.IssueReport
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import app.carbpeek.shared.contract.ReportRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ReportRepositoryImplTest {

    private val api = FakeReportApi()
    private val photoEncoder = FakePhotoEncoder()
    private val installId = FakeInstallIdPersistence()

    @Test
    fun `when a rating issue is submitted then every field is sent`() = runTest {
        val outcome = repository().submitIssue(issue)

        assertEquals(Outcome.Success(Unit), outcome)
        assertEquals(
            SentReport(
                installId = INSTALL_ID,
                request = IssueReportRequest(
                    id = REPORT_ID,
                    barcode = BARCODE,
                    reason = ReportReason.RATING,
                    details = "Plain milk",
                    expectedRating = ReportRating.NEUTRAL,
                    dietMode = ReportDietMode.LOW_CARB,
                ),
                photos = emptyList(),
            ),
            api.sent.single(),
        )
    }

    @Test
    fun `when an issue has only a reason then the optional fields are empty`() = runTest {
        repository().submitIssue(
            issue.copy(reason = IssueReason.OTHER, details = "", expectedRate = null, dietMode = null),
        )

        assertEquals(
            IssueReportRequest(id = REPORT_ID, barcode = BARCODE, reason = ReportReason.OTHER),
            api.sent.single().request,
        )
    }

    @Test
    fun `when reasons, rates and diet modes are sent then each has the name the server knows`() = runTest {
        val repository = repository()
        IssueReason.entries.forEach { repository.submitIssue(issue.copy(reason = it)) }
        DietRate.entries.forEach { repository.submitIssue(issue.copy(expectedRate = it)) }
        DietMode.entries.forEach { repository.submitIssue(issue.copy(dietMode = it)) }

        val requests = api.sent.map { it.request as IssueReportRequest }
        val (reasons, others) = requests.take(4) to requests.drop(4)
        assertEquals(IssueReason.entries.map { it.name }, reasons.map { it.reason.name })
        assertEquals(DietRate.entries.map { it.name }, others.take(3).map { it.expectedRating?.name })
        assertEquals(DietMode.entries.map { it.name }, others.drop(3).map { it.dietMode?.name })
    }

    @Test
    fun `when an issue has photos then they are sent as numbered parts in their order`() = runTest {
        repository().submitIssue(issue.copy(photos = listOf(PHOTO_B, PHOTO_A, PHOTO_C)))

        assertEquals(
            listOf("photo-1" to PHOTO_B.uri, "photo-2" to PHOTO_A.uri, "photo-3" to PHOTO_C.uri),
            api.sent.single().photos,
        )
    }

    @Test
    fun `when a missing product is submitted then each photo is sent under its own name`() = runTest {
        val outcome = repository().submitMissingProduct(missingProduct)

        assertEquals(Outcome.Success(Unit), outcome)
        assertEquals(
            SentReport(
                installId = INSTALL_ID,
                request = MissingProductReportRequest(id = REPORT_ID, barcode = BARCODE),
                photos = listOf(
                    "front" to PHOTO_A.uri,
                    "nutrition" to PHOTO_B.uri,
                    "ingredients" to PHOTO_C.uri,
                ),
            ),
            api.sent.single(),
        )
    }

    @Test
    fun `when a missing product has no ingredients photo then two photos are sent`() = runTest {
        repository().submitMissingProduct(missingProduct.copy(ingredients = null))

        assertEquals(listOf("front" to PHOTO_A.uri, "nutrition" to PHOTO_B.uri), api.sent.single().photos)
    }

    @Test
    fun `when there are several photos then they are encoded one after the other`() = runTest {
        repository().submitMissingProduct(missingProduct)

        assertEquals(listOf(PHOTO_A, PHOTO_B, PHOTO_C), photoEncoder.encoded)
        assertEquals(1, photoEncoder.mostAtOnce)
    }

    @Test
    fun `when a photo cannot be read then nothing is sent and no install id is created`() = runTest {
        photoEncoder.unreadable = PHOTO_B

        val outcome = repository().submitMissingProduct(missingProduct)

        assertEquals(Outcome.Failure(AppError.Storage), outcome)
        assertTrue(api.sent.isEmpty())
        assertEquals(0, installId.calls)
    }

    @Test
    fun `when the install id cannot be stored then nothing is sent`() = runTest {
        installId.failure = IOException("disk full")

        val outcome = repository().submitIssue(issue)

        assertEquals(Outcome.Failure(AppError.Storage), outcome)
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun `when sending fails then the error is passed on`() = runTest {
        listOf(AppError.Network, AppError.Http(429), AppError.Parsing).forEach { error ->
            api.result = Outcome.Failure(error)

            assertEquals(Outcome.Failure(error), repository().submitIssue(issue))
            assertEquals(Outcome.Failure(error), repository().submitMissingProduct(missingProduct))
        }
    }

    private fun TestScope.repository() =
        ReportRepositoryImpl(
            api = api,
            photoEncoder = photoEncoder,
            installId = installId,
            dispatchers = TestAppDispatchers(testScheduler),
        )

    private data class SentReport(
        val installId: Uuid,
        val request: ReportRequest,
        val photos: List<Pair<String, String>>,
    )

    private class FakeReportApi : CarbPeekReportApi {

        var result: Outcome<Unit> = Outcome.Success(Unit)
        val sent = mutableListOf<SentReport>()

        override suspend fun send(
            installId: Uuid,
            request: ReportRequest,
            photos: Map<String, ByteArray>,
        ): Outcome<Unit> {
            sent += SentReport(
                installId = installId,
                request = request,
                photos = photos.map { (name, jpeg) -> name to jpeg.decodeToString() },
            )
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
        const val BARCODE = "5449000000996"
        val REPORT_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a01")
        val INSTALL_ID = Uuid.parse("7c5f1f0e-3a1b-4b3c-8f0d-2b9f6c1e5d02")
        val PHOTO_A = ReportPhoto("file:///photos/a")
        val PHOTO_B = ReportPhoto("file:///photos/b")
        val PHOTO_C = ReportPhoto("file:///photos/c")

        val issue = IssueReport(
            id = REPORT_ID,
            barcode = Barcode(BARCODE),
            reason = IssueReason.RATING,
            details = "Plain milk",
            expectedRate = DietRate.NEUTRAL,
            dietMode = DietMode.LOW_CARB,
            photos = emptyList(),
        )

        val missingProduct = MissingProductReport(
            id = REPORT_ID,
            barcode = Barcode(BARCODE),
            front = PHOTO_A,
            nutritionTable = PHOTO_B,
            ingredients = PHOTO_C,
        )
    }
}
