package app.carbpeek.feature.report.data

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.model.Barcode
import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.report.api.model.IssueReason
import app.carbpeek.feature.report.api.model.IssueReport
import app.carbpeek.feature.report.api.model.MissingProductReport
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.data.delivery.FakeReportScheduler
import app.carbpeek.feature.report.data.waiting.FakeWaitingReportStore
import app.carbpeek.feature.report.data.waiting.WaitingReport
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ReportRepositoryImplTest {

    private val store = FakeWaitingReportStore()
    private val scheduler = FakeReportScheduler()
    private val repository = ReportRepositoryImpl(store = store, scheduler = scheduler)

    @Test
    fun `when a rating issue is submitted then every field is saved and the report is scheduled`() = runTest {
        assertEquals(Outcome.Success(Unit), repository.submitIssue(issue))

        val (id, report) = store.reports.entries.single()
        assertEquals(
            WaitingReport(
                request = IssueReportRequest(
                    id = id,
                    barcode = BARCODE,
                    reason = ReportReason.RATING,
                    details = "Plain milk",
                    expectedRating = ReportRating.NEUTRAL,
                    dietMode = ReportDietMode.LOW_CARB,
                ),
                photos = emptyMap(),
            ),
            report,
        )
        assertEquals(listOf(id), scheduler.scheduled)
    }

    @Test
    fun `when an issue has only a reason then the optional fields are empty`() = runTest {
        repository.submitIssue(
            issue.copy(reason = IssueReason.OTHER, details = "", expectedRate = null, dietMode = null),
        )

        val (id, report) = store.reports.entries.single()
        assertEquals(IssueReportRequest(id = id, barcode = BARCODE, reason = ReportReason.OTHER), report.request)
    }

    @Test
    fun `when reasons, rates and diet modes are saved then each has the name the server knows`() = runTest {
        IssueReason.entries.forEach { repository.submitIssue(issue.copy(reason = it)) }
        DietRate.entries.forEach { repository.submitIssue(issue.copy(expectedRate = it)) }
        DietMode.entries.forEach { repository.submitIssue(issue.copy(dietMode = it)) }

        val requests = store.reports.values.map { it.request as IssueReportRequest }
        val (reasons, others) = requests.take(4) to requests.drop(4)
        assertEquals(IssueReason.entries.map { it.name }, reasons.map { it.reason.name })
        assertEquals(DietRate.entries.map { it.name }, others.take(3).map { it.expectedRating?.name })
        assertEquals(DietMode.entries.map { it.name }, others.drop(3).map { it.dietMode?.name })
    }

    @Test
    fun `when an issue has photos then they are saved as numbered parts in their order`() = runTest {
        repository.submitIssue(issue.copy(photos = listOf(PHOTO_B, PHOTO_A, PHOTO_C)))

        assertEquals(
            mapOf("photo-1" to PHOTO_B, "photo-2" to PHOTO_A, "photo-3" to PHOTO_C),
            store.reports.values.single().photos,
        )
    }

    @Test
    fun `when a missing product is submitted then each photo is saved under its own name and it is scheduled`() =
        runTest {
            assertEquals(Outcome.Success(Unit), repository.submitMissingProduct(missingProduct))

            val (id, report) = store.reports.entries.single()
            assertEquals(
                WaitingReport(
                    request = MissingProductReportRequest(id = id, barcode = BARCODE),
                    photos = mapOf("front" to PHOTO_A, "nutrition" to PHOTO_B, "ingredients" to PHOTO_C),
                ),
                report,
            )
            assertEquals(listOf(id), scheduler.scheduled)
        }

    @Test
    fun `when a missing product has no ingredients photo then two photos are saved`() = runTest {
        repository.submitMissingProduct(missingProduct.copy(ingredients = null))

        assertEquals(mapOf("front" to PHOTO_A, "nutrition" to PHOTO_B), store.reports.values.single().photos)
    }

    @Test
    fun `when the same report is submitted twice then each gets its own id`() = runTest {
        repository.submitIssue(issue)
        repository.submitIssue(issue)

        assertEquals(2, scheduler.scheduled.size)
        assertNotEquals(scheduler.scheduled[0], scheduler.scheduled[1])
    }

    @Test
    fun `when saving fails then the error is returned and nothing is scheduled`() = runTest {
        store.saveFailure = AppError.Storage

        assertEquals(Outcome.Failure(AppError.Storage), repository.submitIssue(issue))

        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun `when scheduling fails then the error is returned and the saved report is deleted`() = runTest {
        scheduler.failsAt = 1

        assertEquals(Outcome.Failure(AppError.Storage), repository.submitMissingProduct(missingProduct))

        assertTrue(store.reports.isEmpty())
    }

    private companion object {
        const val BARCODE = "5449000000996"
        val PHOTO_A = ReportPhoto("file:///photos/a")
        val PHOTO_B = ReportPhoto("file:///photos/b")
        val PHOTO_C = ReportPhoto("file:///photos/c")

        val issue = IssueReport(
            barcode = Barcode(BARCODE),
            reason = IssueReason.RATING,
            details = "Plain milk",
            expectedRate = DietRate.NEUTRAL,
            dietMode = DietMode.LOW_CARB,
            photos = emptyList(),
        )

        val missingProduct = MissingProductReport(
            barcode = Barcode(BARCODE),
            front = PHOTO_A,
            nutritionTable = PHOTO_B,
            ingredients = PHOTO_C,
        )
    }
}
