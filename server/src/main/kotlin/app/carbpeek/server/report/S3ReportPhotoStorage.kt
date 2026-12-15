package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import app.carbpeek.server.config.ReportConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import kotlin.time.Duration.Companion.seconds

private const val JPEG_CONTENT_TYPE = "image/jpeg"
private val RETRY_AFTER = 30.seconds

internal class S3ReportPhotoStorage(
    private val client: S3Client,
    private val config: ReportConfig,
) : ReportPhotoStorage {
    private val logger = LoggerFactory.getLogger(S3ReportPhotoStorage::class.java)

    override suspend fun put(
        key: String,
        jpeg: ByteArray,
    ): Outcome<Unit> =
        outcomeOf(
            mapError = { e ->
                logger.warn("Storing a report photo failed: {}", e::class.java.name)
                ServerError.Unavailable(retryAfter = RETRY_AFTER)
            },
        ) {
            withContext(Dispatchers.IO) {
                client.putObject(putRequest(key), RequestBody.fromBytes(jpeg))
            }
        }

    private fun putRequest(key: String): PutObjectRequest =
        PutObjectRequest
            .builder()
            .bucket(config.bucket)
            .key(key)
            .contentType(JPEG_CONTENT_TYPE)
            .build()
}
