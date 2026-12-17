package app.carbpeek.server.report

import app.carbpeek.server.LogRecorder
import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

private const val MAX_STORED_BYTES = 10_000_000L

class ReportServiceImplTest {

    private val repository = FakeReportRepository()
    private val photoStorage = FakeReportPhotoStorage()
    private val service = ReportServiceImpl(
        repository = repository,
        photoStorage = photoStorage,
        config = createReportConfig(maxStoredPhotoBytes = MAX_STORED_BYTES),
    )

    private val report = createReport(
        photos = listOf("front", "nutrition").map { ReportPhoto(name = it, jpeg = TEST_JPEG) },
    )
    private val frontKey = "reports/${report.id}/front.jpg"
    private val nutritionKey = "reports/${report.id}/nutrition.jpg"
    private val refusal = Outcome.Failure(ServerError.Unavailable(retryAfter = 1.hours))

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

    @Test
    fun `when the photos fill the space exactly then the report is stored`() =
        runTest {
            fillSpace(bytes = MAX_STORED_BYTES - 1_000)

            val outcome = service.receive(createReport(photoBytes = 1_000))

            assertEquals(expected = Outcome.Success(Unit), actual = outcome)
            assertEquals(expected = MAX_STORED_BYTES, actual = repository.saved.sumOf { it.photoBytes })
        }

    @Test
    fun `when the photos are one byte too large for the space then nothing of the report is stored`() =
        runTest {
            fillSpace(bytes = MAX_STORED_BYTES - 1_000)

            val outcome = service.receive(createReport(photoBytes = 1_001))

            assertEquals(expected = refusal, actual = outcome)
            assertEquals(expected = emptyList(), actual = photoStorage.keys)
            assertEquals(expected = 1, actual = repository.saved.size)
        }

    @Test
    fun `when the space is used up then a known report and one without photos still succeed`() =
        runTest {
            repository.save(report)
            fillSpace(bytes = MAX_STORED_BYTES)

            val known = service.receive(report)
            val withoutPhotos = service.receive(createReport(id = Uuid.random()))

            assertEquals(expected = Outcome.Success(Unit), actual = known)
            assertEquals(expected = Outcome.Success(Unit), actual = withoutPhotos)
            assertEquals(expected = emptyList(), actual = photoStorage.keys)
        }

    @Test
    fun `when stored reports are deleted then their space can be used again`() =
        runTest {
            fillSpace(bytes = MAX_STORED_BYTES)
            val new = createReport(photoBytes = 1_000)
            assertEquals(expected = refusal, actual = service.receive(new))

            repository.saved.clear()

            assertEquals(expected = Outcome.Success(Unit), actual = service.receive(new))
        }

    @Test
    fun `when 80 percent of the space is used then every new report logs a warning without its id`() =
        runTest {
            val cases = mapOf(
                7_999_999 to "",
                8_000_000 to "The space for report photos is almost used up: 8 of 10 MB",
                10_000_001 to "Report refused, its photos don't fit: 0 of 10 MB are used",
            )

            cases.forEach { (photoBytes, warning) ->
                repository.saved.clear()
                val new = createReport(photoBytes = photoBytes)

                val text = LogRecorder().use { log ->
                    service.receive(new)
                    log.text()
                }

                assertEquals(expected = warning, actual = text.substringBefore(" {"), message = "$photoBytes bytes")
                assertFalse(actual = "${new.id}" in text, message = text)
            }
        }

    private suspend fun fillSpace(bytes: Long) {
        repository.save(createReport(photoBytes = bytes.toInt()))
    }

    private fun createReport(photoBytes: Int): Report =
        createReport(
            id = Uuid.random(),
            photos = listOf(ReportPhoto(name = "front", jpeg = ByteArray(photoBytes))),
        )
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
