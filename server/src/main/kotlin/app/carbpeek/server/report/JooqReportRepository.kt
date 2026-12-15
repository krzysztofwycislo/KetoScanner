package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import app.carbpeek.server.db.Database
import app.carbpeek.server.db.generated.app.tables.references.REPORT
import app.carbpeek.server.db.sqlStateOrNull
import app.carbpeek.server.db.toOffsetDateTime
import org.jooq.DSLContext
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

private val RETRY_AFTER = 30.seconds

internal class JooqReportRepository(
    private val database: Database,
) : ReportRepository {
    private val logger = LoggerFactory.getLogger(JooqReportRepository::class.java)

    override suspend fun exists(id: Uuid): Outcome<Boolean> =
        transaction {
            fetchExists(REPORT, REPORT.ID.eq(id.toJavaUuid()))
        }

    override suspend fun save(report: Report): Outcome<Unit> =
        transaction {
            insertInto(REPORT)
                .set(report.toRecord())
                .onConflict(REPORT.ID)
                .doNothing()
                .execute()
        }

    override suspend fun deleteOlderThan(limit: Instant): Outcome<Int> =
        transaction {
            deleteFrom(REPORT)
                .where(REPORT.CREATED_AT.lt(limit.toOffsetDateTime()))
                .execute()
        }

    private suspend fun <T> transaction(block: DSLContext.() -> T): Outcome<T> =
        outcomeOf(
            mapError = { e ->
                logger.warn(
                    "Report query failed: {}, SQL state {}",
                    e::class.java.name,
                    e.sqlStateOrNull(),
                )
                ServerError.Unavailable(retryAfter = RETRY_AFTER)
            },
        ) {
            database.transaction(block)
        }
}
