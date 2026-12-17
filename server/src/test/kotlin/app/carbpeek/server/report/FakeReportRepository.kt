package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal class FakeReportRepository : ReportRepository {
    val saved = mutableListOf<Report>()
    val deleteLimits = mutableListOf<Instant>()
    var isAvailable = true

    override suspend fun exists(id: Uuid): Outcome<Boolean> = answer { saved.any { it.id == id } }

    override suspend fun storedPhotoBytes(): Outcome<Long> = answer { saved.sumOf { it.photoBytes } }

    override suspend fun save(report: Report): Outcome<Unit> = answer { saved += report }

    override suspend fun deleteOlderThan(limit: Instant): Outcome<Int> {
        deleteLimits += limit
        return answer { 0 }
    }

    private fun <T> answer(block: () -> T): Outcome<T> =
        if (isAvailable) {
            Outcome.Success(block())
        } else {
            Outcome.Failure(ServerError.Unavailable(retryAfter = 30.seconds))
        }
}
