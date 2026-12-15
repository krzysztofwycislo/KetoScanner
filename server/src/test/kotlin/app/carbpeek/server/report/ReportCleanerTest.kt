package app.carbpeek.server.report

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ReportCleanerTest {

    private val start = Instant.parse("2026-12-15T12:00:00Z")
    private val repository = FakeReportRepository()
    private val clock = MutableClock(start)
    private val cleaner = ReportCleaner(repository = repository, clock = clock)

    @Test
    fun `when the server runs then reports older than 300 days are deleted at start and every day`() =
        runTest {
            backgroundScope.launch { cleaner.run() }
            runCurrent()
            assertEquals(expected = listOf(start - 300.days), actual = repository.deleteLimits)

            clock.now = start + 1.days
            advanceTimeBy(23.hours)
            assertEquals(expected = 1, actual = repository.deleteLimits.size)
            advanceTimeBy(2.hours)

            assertEquals(expected = listOf(start - 300.days, start - 299.days), actual = repository.deleteLimits)
        }

    @Test
    fun `when deleting fails then it is tried again the next day`() =
        runTest {
            repository.isAvailable = false
            backgroundScope.launch { cleaner.run() }
            runCurrent()

            advanceTimeBy(25.hours)

            assertEquals(expected = 2, actual = repository.deleteLimits.size)
        }
}

private class MutableClock(
    var now: Instant,
) : Clock {
    override fun now(): Instant = now
}
