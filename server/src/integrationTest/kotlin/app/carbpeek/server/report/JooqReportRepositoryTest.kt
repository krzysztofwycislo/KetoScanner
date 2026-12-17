package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.config.DatabaseConfig
import app.carbpeek.server.config.Secret
import app.carbpeek.server.db.Database
import app.carbpeek.server.db.PostgresTestDatabase
import app.carbpeek.server.db.createDataSource
import app.carbpeek.server.db.generated.app.tables.records.ReportRecord
import app.carbpeek.server.db.generated.app.tables.references.REPORT
import app.carbpeek.server.db.toOffsetDateTime
import kotlinx.coroutines.runBlocking
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

class JooqReportRepositoryTest {

    private val database = PostgresTestDatabase.database
    private val repository = JooqReportRepository(database)

    private val full = Report(
        id = Uuid.random(),
        kind = "ISSUE",
        barcode = "3017620422003",
        reason = "RATING",
        details = "Na etykiecie są 4 g węglowodanów 🥑",
        expectedRating = "GOOD",
        dietMode = "KETO",
        photos = listOf("photo-1", "photo-3").map { ReportPhoto(name = it, jpeg = ByteArray(100)) },
        installId = Uuid.random(),
        appVersionCode = 12,
    )
    private val minimal = full.copy(
        id = Uuid.random(),
        kind = "MISSING_PRODUCT",
        reason = null,
        details = null,
        expectedRating = null,
        dietMode = null,
        photos = emptyList(),
        appVersionCode = null,
    )

    @BeforeTest
    fun setUp() =
        runBlocking {
            PostgresTestDatabase.clean()
        }

    @Test
    fun `when a report is saved then every field is stored`() =
        runBlocking {
            listOf(full, minimal).forEach { report ->
                val saved = repository.save(report)

                val record = assertNotNull(find(report))
                assertEquals(expected = Outcome.Success(Unit), actual = saved)
                assertEquals(expected = report.kind, actual = record.kind)
                assertEquals(expected = report.barcode, actual = record.barcode)
                assertEquals(expected = report.reason, actual = record.reason)
                assertEquals(expected = report.details, actual = record.details)
                assertEquals(expected = report.expectedRating, actual = record.expectedRating)
                assertEquals(expected = report.dietMode, actual = record.dietMode)
                assertEquals(expected = report.photos.map { it.name }, actual = record.photos?.toList())
                assertEquals(expected = report.photoBytes, actual = record.photoBytes)
                assertEquals(expected = report.installId.toJavaUuid(), actual = record.installId)
                assertEquals(expected = report.appVersionCode, actual = record.appVersionCode)
                assertNotNull(record.createdAt)
            }
        }

    @Test
    fun `when the text has half of a character pair then it is stored`() =
        runBlocking {
            assertEquals(expected = Outcome.Success(Unit), actual = repository.save(full.copy(details = "a\uD83E")))
        }

    @Test
    fun `when a report is saved then only its own id exists`() =
        runBlocking {
            repository.save(full)

            assertEquals(expected = Outcome.Success(true), actual = repository.exists(full.id))
            assertEquals(expected = Outcome.Success(false), actual = repository.exists(minimal.id))
        }

    @Test
    fun `when the same id is saved again then the first report stays`() =
        runBlocking {
            repository.save(full)

            val second = repository.save(full.copy(details = "changed"))

            assertEquals(expected = Outcome.Success(Unit), actual = second)
            assertEquals(expected = full.details, actual = find(full)?.details)
        }

    @Test
    fun `when old reports are deleted then only those before the limit go`() =
        runBlocking {
            val limit = Instant.parse("2026-12-15T12:00:00Z")
            val reports = mapOf(
                limit - 1.seconds to full,
                limit to minimal,
                limit + 1.days to full.copy(id = Uuid.random()),
            )
            reports.forEach { (createdAt, report) -> saveAt(report = report, createdAt = createdAt) }

            val deleted = repository.deleteOlderThan(limit)

            assertEquals(expected = Outcome.Success(1), actual = deleted)
            assertEquals(expected = null, actual = find(full))
            assertEquals(expected = 2, actual = database.transaction { fetchCount(REPORT) })
        }

    @Test
    fun `when reports are saved and deleted then the stored photo bytes follow`() =
        runBlocking {
            val limit = Instant.parse("2026-12-15T12:00:00Z")
            val newer = full.copy(id = Uuid.random(), photos = full.photos.take(1))
            assertEquals(expected = Outcome.Success(0L), actual = repository.storedPhotoBytes())

            saveAt(report = full, createdAt = limit - 1.seconds)
            saveAt(report = newer, createdAt = limit)
            assertEquals(expected = Outcome.Success(300L), actual = repository.storedPhotoBytes())

            repository.deleteOlderThan(limit)
            assertEquals(expected = Outcome.Success(100L), actual = repository.storedPhotoBytes())
        }

    @Test
    fun `when the database is unreachable then every call is unavailable`() {
        val config = DatabaseConfig(
            url = "jdbc:postgresql://127.0.0.1:1/none",
            user = "none",
            password = Secret("none"),
            poolSize = 1,
        )
        createDataSource(config).use { dataSource ->
            val unreachable = JooqReportRepository(Database(dataSource))

            runBlocking {
                listOf(
                    unreachable.exists(full.id),
                    unreachable.storedPhotoBytes(),
                    unreachable.save(full),
                    unreachable.deleteOlderThan(Instant.parse("2026-12-15T12:00:00Z")),
                ).forEach { outcome ->
                    assertIs<ServerError.Unavailable>(assertIs<Outcome.Failure>(outcome).error)
                }
            }
        }
    }

    private suspend fun saveAt(
        report: Report,
        createdAt: Instant,
    ) {
        repository.save(report)
        database.transaction {
            update(REPORT)
                .set(REPORT.CREATED_AT, createdAt.toOffsetDateTime())
                .where(REPORT.ID.eq(report.id.toJavaUuid()))
                .execute()
        }
    }

    private suspend fun find(report: Report): ReportRecord? =
        database.transaction { fetchOne(REPORT, REPORT.ID.eq(report.id.toJavaUuid())) }
}
