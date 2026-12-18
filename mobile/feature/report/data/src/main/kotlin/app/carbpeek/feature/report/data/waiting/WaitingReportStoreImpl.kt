package app.carbpeek.feature.report.data.waiting

import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.onFailure
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.report.api.model.ReportPhoto
import app.carbpeek.feature.report.data.photo.toFile
import app.carbpeek.feature.report.data.photo.toPhoto
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ReportRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.uuid.Uuid

internal class WaitingReportStoreImpl(
    private val directory: File,
    private val dispatchers: AppDispatchers,
) : WaitingReportStore {

    private val mutex = Mutex()

    override suspend fun save(request: ReportRequest, photos: Map<String, ReportPhoto>): Outcome<Unit> {
        val folder = folderOf(request.id)
        return storageCall {
            outcomeOf(mapError = { AppError.Storage }) {
                check(folder.mkdirs())
                copyPhotos(photos = photos, folder = folder)
                writeRequest(request = request, folder = folder)
            }.onFailure { folder.deleteRecursively() }
        }
    }

    override suspend fun read(id: Uuid): Outcome<WaitingReport?> =
        storageCall {
            outcomeOf(mapError = { AppError.Storage }) {
                folderOf(id).takeIf(::isComplete)?.let(::readReport)
            }
        }

    override suspend fun delete(id: Uuid): Outcome<Unit> =
        storageCall {
            outcomeOf(mapError = { AppError.Storage }) {
                val folder = folderOf(id)
                check(requestFile(folder).delete() || !isComplete(folder))
                check(folder.deleteRecursively())
            }
        }

    override suspend fun cleanUp(): Outcome<List<Uuid>> =
        storageCall {
            outcomeOf(mapError = { AppError.Storage }) {
                val (complete, incomplete) = directory.listFiles().orEmpty().partition(::isComplete)
                incomplete.forEach { it.deleteRecursively() }
                complete.map { Uuid.parse(it.name) }
            }
        }

    private suspend fun <T> storageCall(block: () -> Outcome<T>): Outcome<T> =
        withContext(dispatchers.io) {
            mutex.withLock { block() }
        }

    private fun copyPhotos(photos: Map<String, ReportPhoto>, folder: File) {
        photos.forEach { (name, photo) ->
            checkNotNull(photo.toFile()).copyTo(File(folder, name))
        }
    }

    private fun writeRequest(request: ReportRequest, folder: File) {
        val json = ApiJson.encodeToString(serializer = ReportRequest.serializer(), value = request)
        requestFile(folder).writeText(json)
    }

    private fun readReport(folder: File): WaitingReport =
        WaitingReport(
            request = ApiJson.decodeFromString(
                deserializer = ReportRequest.serializer(),
                string = requestFile(folder).readText(),
            ),
            photos = folder.listFiles().orEmpty()
                .filter { it.name != REQUEST_FILE }
                .sortedBy { it.name }
                .associate { it.name to it.toPhoto() },
        )

    private fun folderOf(id: Uuid): File = File(directory, id.toString())

    private fun requestFile(folder: File): File = File(folder, REQUEST_FILE)

    private fun isComplete(folder: File): Boolean = requestFile(folder).isFile

    private companion object {
        const val REQUEST_FILE = "report.json"
    }
}
