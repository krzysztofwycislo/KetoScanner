package app.carbpeek.server.report

import app.carbpeek.server.LogRecorder
import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

private const val KEY = "reports/3f0d6c1e-8a57-4b1c-9a52-6f1f0e2b7c11/front.jpg"

class S3ReportPhotoStorageFailureTest {

    @Test
    fun `when the storage is unreachable then it is unavailable and the log names neither the photo nor the host`() {
        LogRecorder().use { log ->
            val (outcome, _) = put(endpoint = "http://127.0.0.1:1")

            val text = log.text()
            assertIs<ServerError.Unavailable>(assertIs<Outcome.Failure>(outcome).error)
            assertTrue("Storing a report photo failed" in text)
            listOf(KEY, "front", "127.0.0.1", "test-bucket").forEach { secret ->
                assertFalse(actual = secret in text, message = "$secret in $text")
            }
        }
    }

    @Test
    fun `when the storage never answers then the call ends after 8 seconds`() {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { silent ->
            val (outcome, duration) = put(endpoint = "http://127.0.0.1:${silent.localPort}")

            assertIs<ServerError.Unavailable>(assertIs<Outcome.Failure>(outcome).error)
            assertTrue(actual = duration in 7.seconds..10.seconds, message = "took $duration")
        }
    }

    private fun put(endpoint: String): Pair<Outcome<Unit>, Duration> {
        val config = createReportConfig(endpoint = endpoint)
        return createS3Client(config).use { client ->
            val storage = S3ReportPhotoStorage(client = client, config = config)
            val (outcome, duration) = measureTimedValue {
                runBlocking { storage.put(key = KEY, jpeg = TEST_JPEG) }
            }
            outcome to duration
        }
    }
}
