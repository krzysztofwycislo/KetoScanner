package app.carbpeek.server.report

import app.carbpeek.server.common.Outcome

internal interface ReportPhotoStorage {
    suspend fun put(
        key: String,
        jpeg: ByteArray,
    ): Outcome<Unit>
}
