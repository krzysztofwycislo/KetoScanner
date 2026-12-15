package app.carbpeek.server.report

import app.carbpeek.server.common.fold
import kotlinx.coroutines.delay
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

private val KEEP_FOR = 300.days
private val INTERVAL = 1.days

internal class ReportCleaner(
    private val repository: ReportRepository,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(ReportCleaner::class.java)

    suspend fun run(): Nothing {
        while (true) {
            deleteOldReports()
            delay(INTERVAL)
        }
    }

    private suspend fun deleteOldReports() {
        repository.deleteOlderThan(limit = clock.now() - KEEP_FOR).fold(
            onSuccess = { count -> logger.info("Deleted {} old reports", count) },
            onFailure = { logger.error("Deleting old reports failed, the next try is in {}", INTERVAL) },
        )
    }
}
