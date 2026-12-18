package app.carbpeek.feature.report.data

import app.carbpeek.core.common.AppError
import app.carbpeek.core.testing.FakeErrorReporter
import app.carbpeek.feature.report.data.delivery.FakeReportScheduler
import app.carbpeek.feature.report.data.waiting.FakeWaitingReportStore
import app.carbpeek.feature.report.data.waiting.WaitingReport
import app.carbpeek.shared.contract.MissingProductReportRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ResumeWaitingReportsTaskTest {

    private val store = FakeWaitingReportStore()
    private val scheduler = FakeReportScheduler()
    private val errorReporter = FakeErrorReporter()
    private val task = ResumeWaitingReportsTask(store = store, scheduler = scheduler, errorReporter = errorReporter)

    @Test
    fun `when waiting reports are resumed then each one is scheduled and kept`() = runTest {
        addWaitingReports(FIRST_ID, SECOND_ID)

        task.run()

        assertEquals(listOf(FIRST_ID, SECOND_ID), scheduler.scheduled)
        assertEquals(setOf(FIRST_ID, SECOND_ID), store.reports.keys.toSet())
        assertTrue(errorReporter.reports.isEmpty())
    }

    @Test
    fun `when nothing waits then resuming schedules nothing`() = runTest {
        task.run()

        assertTrue(scheduler.scheduled.isEmpty())
        assertTrue(errorReporter.reports.isEmpty())
    }

    @Test
    fun `when one report cannot be resumed then the others are scheduled, all are kept and it is logged once`() =
        runTest {
            addWaitingReports(FIRST_ID, SECOND_ID)
            scheduler.failsAt = 1

            task.run()

            assertEquals(listOf(FIRST_ID, SECOND_ID), scheduler.scheduled)
            assertEquals(2, store.reports.size)
            assertLogged(AppError.Storage)
        }

    @Test
    fun `when cleaning up fails then nothing is scheduled and it is logged once`() = runTest {
        store.cleanUpFailure = AppError.Storage

        task.run()

        assertTrue(scheduler.scheduled.isEmpty())
        assertLogged(AppError.Storage)
    }

    private fun assertLogged(error: AppError) {
        assertEquals(
            listOf(
                FakeErrorReporter.Report(
                    tag = "ResumeWaitingReportsTask",
                    message = "Resuming waiting reports failed",
                    error = error,
                ),
            ),
            errorReporter.reports,
        )
    }

    private fun addWaitingReports(vararg ids: Uuid) {
        ids.forEach { id ->
            store.reports[id] = WaitingReport(
                request = MissingProductReportRequest(id = id, barcode = "5449000000996"),
                photos = emptyMap(),
            )
        }
    }

    private companion object {
        val FIRST_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a01")
        val SECOND_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a02")
    }
}
