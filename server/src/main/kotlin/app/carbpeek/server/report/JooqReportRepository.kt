package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.db.Database
import app.carbpeek.server.db.generated.app.tables.references.REPORT
import app.carbpeek.server.db.toOffsetDateTime
import org.jooq.impl.DSL.sum
import org.slf4j.LoggerFactory
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

internal class JooqReportRepository(
    private val database: Database,
) : ReportRepository {
    private val logger = LoggerFactory.getLogger(JooqReportRepository::class.java)

    override suspend fun exists(id: Uuid): Outcome<Boolean> =
        database.transactionOutcome(logger) {
            fetchExists(REPORT, REPORT.ID.eq(id.toJavaUuid()))
        }

    override suspend fun storedPhotoBytes(): Outcome<Long> =
        database.transactionOutcome(logger) {
            select(sum(REPORT.PHOTO_BYTES))
                .from(REPORT)
                .fetchSingle()
                .value1()
                ?.toLong()
                ?: 0L
        }

    override suspend fun save(report: Report): Outcome<Unit> =
        database.transactionOutcome(logger) {
            insertInto(REPORT)
                .set(report.toRecord())
                .onConflict(REPORT.ID)
                .doNothing()
                .execute()
        }

    override suspend fun deleteOlderThan(limit: Instant): Outcome<Int> =
        database.transactionOutcome(logger) {
            deleteFrom(REPORT)
                .where(REPORT.CREATED_AT.lt(limit.toOffsetDateTime()))
                .execute()
        }
}
