package app.carbpeek.core.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StartupTaskRunnerTest {

    private val finished = mutableListOf<String>()
    private val errorReporter = RecordingErrorReporter()

    @Test
    fun `when started then every task runs and nothing is reported`() = runTest {
        val scope = startAll(task("first"), task("second"))

        assertEquals(listOf("first", "second"), finished)
        assertTrue(errorReporter.reports.isEmpty())
        assertTrue(scope.isActive)
    }

    @Test
    fun `when a task fails then the others run and the failure is reported once`() = runTest {
        val scope = startAll(
            task("first"),
            StartupTask { throw AppErrorException(AppError.Storage) },
            task("last"),
        )

        assertEquals(listOf("first", "last"), finished)
        assertEquals(listOf<AppError>(AppError.Storage), errorReporter.reports.map { it.error })
        assertTrue(scope.isActive)
    }

    @Test
    fun `when a task throws an unexpected exception then the others run and it is reported once as unknown`() =
        runTest {
            val cause = IllegalStateException("boom")

            val scope = startAll(task("first"), StartupTask { throw cause }, task("last"))

            assertEquals(listOf("first", "last"), finished)
            val report = errorReporter.reports.single()
            assertEquals("Startup task failed", report.message)
            assertEquals(cause, assertIs<AppError.Unknown>(report.error).cause)
            assertTrue(scope.isActive)
        }

    @Test
    fun `when a task is cancelled then the others run and nothing is reported`() = runTest {
        val scope = startAll(task("first"), StartupTask { throw CancellationException("stopped") }, task("last"))

        assertEquals(listOf("first", "last"), finished)
        assertTrue(errorReporter.reports.isEmpty())
        assertTrue(scope.isActive)
    }

    private fun TestScope.startAll(vararg tasks: StartupTask): CoroutineScope {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        StartupTaskRunner(tasks = tasks.toList(), scope = scope, errorReporter = errorReporter).start()
        runCurrent()
        return scope
    }

    private fun task(name: String) = StartupTask { finished += name }

    private class RecordingErrorReporter : ErrorReporter {

        data class Report(val tag: String, val message: String, val error: AppError)

        val reports = mutableListOf<Report>()

        override fun report(tag: String, message: String, error: AppError) {
            reports += Report(tag = tag, message = message, error = error)
        }
    }
}
