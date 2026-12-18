package app.carbpeek.feature.report.data.photo

import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.onFailure
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.report.api.ReportPhotoStore
import app.carbpeek.feature.report.api.model.ReportPhoto
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.uuid.Uuid

internal class ReportPhotoStoreImpl(
    private val directory: File,
    private val openSource: (String) -> InputStream?,
    private val dispatchers: AppDispatchers,
) : ReportPhotoStore {

    private val mutex = Mutex()

    override suspend fun importPhoto(sourceUri: String): Outcome<ReportPhoto> =
        withContext(dispatchers.io) {
            mutex.withLock {
                val target = File(directory, Uuid.random().toString())
                outcomeOf(mapError = { AppError.Storage }) {
                    directory.mkdirs()
                    val source = checkNotNull(openSource(sourceUri))
                    source.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    target.toPhoto()
                }.onFailure { target.delete() }
            }
        }

    override suspend fun newPhoto(): Outcome<ReportPhoto> =
        withContext(dispatchers.io) {
            mutex.withLock {
                outcomeOf(mapError = { AppError.Storage }) {
                    directory.mkdirs()
                    val file = File(directory, Uuid.random().toString())
                    check(file.createNewFile())
                    file.toPhoto()
                }
            }
        }

    override suspend fun delete(photos: List<ReportPhoto>): Outcome<Unit> =
        withContext(dispatchers.io) {
            mutex.withLock {
                outcomeOf(mapError = { AppError.Storage }) {
                    photos.mapNotNull { it.toStoredFile() }.forEach { it.delete() }
                }
            }
        }

    override suspend fun retainOnly(photos: List<ReportPhoto>): Outcome<List<ReportPhoto>> =
        withContext(dispatchers.io) {
            mutex.withLock {
                outcomeOf(mapError = { AppError.Storage }) {
                    val kept = photos.map { it.uri }.toSet()
                    directory.listFiles()
                        ?.filter { it.toPhoto().uri !in kept }
                        ?.forEach { it.delete() }
                    photos.filter { photo -> photo.toStoredFile()?.isFile == true }
                }
            }
        }

    private fun ReportPhoto.toStoredFile(): File? =
        toFile()?.takeIf { it.parentFile?.absolutePath == directory.absolutePath }
}
