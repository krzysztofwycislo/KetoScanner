package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.flatMap
import app.carbpeek.server.config.ReportConfig
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.hours

private const val BYTES_PER_MB = 1_000_000L
private const val WARNING_SHARE = 0.8
private val RETRY_AFTER = 1.hours

internal class ReportServiceImpl(
    private val repository: ReportRepository,
    private val photoStorage: ReportPhotoStorage,
    private val config: ReportConfig,
) : ReportService {
    private val logger = LoggerFactory.getLogger(ReportServiceImpl::class.java)

    override suspend fun receive(report: Report): Outcome<Unit> =
        repository.exists(report.id).flatMap { isKnown ->
            if (isKnown) {
                Outcome.Success(Unit)
            } else {
                store(report)
            }
        }

    private suspend fun store(report: Report): Outcome<Unit> =
        repository
            .storedPhotoBytes()
            .flatMap { storedBytes -> checkSpace(storedBytes = storedBytes, newBytes = report.photoBytes) }
            .flatMap { storePhotos(report) }
            .flatMap { repository.save(report) }

    private fun checkSpace(
        storedBytes: Long,
        newBytes: Long,
    ): Outcome<Unit> {
        val usedBytes = storedBytes + newBytes
        if (newBytes > 0 && usedBytes > config.maxStoredPhotoBytes) {
            warn(text = "Report refused, its photos don't fit: {} of {} MB are used", usedBytes = storedBytes)
            return Outcome.Failure(ServerError.Unavailable(retryAfter = RETRY_AFTER))
        }
        if (usedBytes >= config.maxStoredPhotoBytes * WARNING_SHARE) {
            warn(text = "The space for report photos is almost used up: {} of {} MB", usedBytes = usedBytes)
        }
        return Outcome.Success(Unit)
    }

    private fun warn(
        text: String,
        usedBytes: Long,
    ) {
        logger.warn(text, usedBytes / BYTES_PER_MB, config.maxStoredPhotoBytes / BYTES_PER_MB)
    }

    private suspend fun storePhotos(report: Report): Outcome<Unit> {
        report.photos.forEach { photo ->
            val stored = photoStorage.put(key = "reports/${report.id}/${photo.name}.jpg", jpeg = photo.jpeg)
            if (stored is Outcome.Failure) {
                return stored
            }
        }
        return Outcome.Success(Unit)
    }
}
