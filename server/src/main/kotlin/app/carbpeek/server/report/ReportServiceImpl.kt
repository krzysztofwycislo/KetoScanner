package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome

internal class ReportServiceImpl(
    private val repository: ReportRepository,
    private val photoStorage: ReportPhotoStorage,
) : ReportService {
    override suspend fun receive(report: Report): Outcome<Unit> =
        when (val known = repository.exists(report.id)) {
            is Outcome.Success -> {
                if (known.value) {
                    Outcome.Success(Unit)
                } else {
                    store(report)
                }
            }

            is Outcome.Failure -> {
                known
            }
        }

    private suspend fun store(report: Report): Outcome<Unit> =
        when (val stored = storePhotos(report)) {
            is Outcome.Success -> repository.save(report)
            is Outcome.Failure -> stored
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
