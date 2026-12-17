package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.config.ReportConfig
import app.carbpeek.server.config.Secret
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

private const val END_OF_IMAGE_SIZE = 2

internal val TEST_JPEG: ByteArray by lazy {
    ByteArrayOutputStream().use { output ->
        ImageIO.write(BufferedImage(16, 24, BufferedImage.TYPE_INT_RGB), "jpg", output)
        output.toByteArray()
    }
}

internal fun createJpeg(size: Int): ByteArray =
    TEST_JPEG.copyOfRange(fromIndex = 0, toIndex = TEST_JPEG.size - END_OF_IMAGE_SIZE) +
        ByteArray(size - TEST_JPEG.size) +
        TEST_JPEG.takeLast(END_OF_IMAGE_SIZE)

internal fun createReportConfig(
    endpoint: String = "http://127.0.0.1:1",
    perHourPerIp: Int = 10,
    perHour: Int = 50,
    maxStoredPhotoBytes: Long = 50_000_000_000,
    uploadTimeLimit: Duration = 120.seconds,
): ReportConfig =
    ReportConfig(
        endpoint = endpoint,
        bucket = "test-bucket",
        accessKey = Secret("test"),
        secretKey = Secret("test"),
        perHourPerIp = perHourPerIp,
        perHour = perHour,
        maxStoredPhotoBytes = maxStoredPhotoBytes,
        uploadTimeLimit = uploadTimeLimit,
    )

internal fun createReport(
    id: Uuid = Uuid.parse("3f0d6c1e-8a57-4b1c-9a52-6f1f0e2b7c11"),
    photos: List<ReportPhoto> = emptyList(),
): Report =
    Report(
        id = id,
        kind = "ISSUE",
        barcode = "3017620422003",
        reason = "OTHER",
        details = null,
        expectedRating = null,
        dietMode = null,
        photos = photos,
        installId = Uuid.parse("7d1f2b60-52c8-4d0e-8f5a-0c9b6f3f5a22"),
        appVersionCode = null,
    )

internal class FakeReportService : ReportService {
    val reports = CopyOnWriteArrayList<Report>()
    var answer: Outcome<Unit> = Outcome.Success(Unit)
    val canAnswer = MutableStateFlow(true)

    override suspend fun receive(report: Report): Outcome<Unit> {
        reports += report
        canAnswer.first { it }
        return answer
    }
}
