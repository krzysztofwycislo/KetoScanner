package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class ReportServiceImplTest {

    private val repository = FakeReportRepository()
    private val photoStorage = FakeReportPhotoStorage()
    private val service = ReportServiceImpl(repository = repository, photoStorage = photoStorage)

    private val report = createReport(
        photos = listOf("front", "nutrition").map { ReportPhoto(name = it, jpeg = TEST_JPEG) },
    )
    private val frontKey = "reports/${report.id}/front.jpg"
    private val nutritionKey = "reports/${report.id}/nutrition.jpg"

    @Test
    fun `when a report is new then its photos and its row are stored`() =
        runTest {
            val outcome = service.receive(report)

            assertEquals(expected = Outcome.Success(Unit), actual = outcome)
            assertEquals(expected = listOf(frontKey, nutritionKey), actual = photoStorage.keys)
            assertEquals(expected = listOf(report), actual = repository.saved)
        }

    @Test
    fun `when the same report arrives twice then it is stored once and both succeed`() =
        runTest {
            service.receive(report)

            val second = service.receive(report)

            assertEquals(expected = Outcome.Success(Unit), actual = second)
            assertEquals(expected = listOf(frontKey, nutritionKey), actual = photoStorage.keys)
            assertEquals(expected = listOf(report), actual = repository.saved)
        }

    @Test
    fun `when a photo cannot be stored then no row is written`() =
        runTest {
            photoStorage.failingKey = nutritionKey

            val outcome = service.receive(report)

            assertEquals(expected = photoStorage.failure, actual = outcome)
            assertEquals(expected = emptyList(), actual = repository.saved)
        }

    @Test
    fun `when a failed report is sent again then it is stored`() =
        runTest {
            photoStorage.failingKey = nutritionKey
            service.receive(report)
            photoStorage.failingKey = null

            val outcome = service.receive(report)

            assertEquals(expected = Outcome.Success(Unit), actual = outcome)
            assertEquals(expected = listOf(report), actual = repository.saved)
        }

    @Test
    fun `when the database is unavailable then nothing is uploaded`() =
        runTest {
            repository.isAvailable = false

            val outcome = service.receive(report)

            assertEquals(
                expected = Outcome.Failure(ServerError.Unavailable(retryAfter = 30.seconds)),
                actual = outcome,
            )
            assertEquals(expected = emptyList(), actual = photoStorage.keys)
        }
}

private class FakeReportPhotoStorage : ReportPhotoStorage {
    val failure = Outcome.Failure(ServerError.Unavailable(retryAfter = 10.seconds))
    val keys = mutableListOf<String>()
    var failingKey: String? = null

    override suspend fun put(
        key: String,
        jpeg: ByteArray,
    ): Outcome<Unit> {
        if (key == failingKey) {
            return failure
        }
        keys += key
        return Outcome.Success(Unit)
    }
}
