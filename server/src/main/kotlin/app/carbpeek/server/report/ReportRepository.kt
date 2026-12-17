package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal interface ReportRepository {
    suspend fun exists(id: Uuid): Outcome<Boolean>

    suspend fun storedPhotoBytes(): Outcome<Long>

    suspend fun save(report: Report): Outcome<Unit>

    suspend fun deleteOlderThan(limit: Instant): Outcome<Int>
}
