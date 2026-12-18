package app.carbpeek.feature.report.data.photo

import app.carbpeek.feature.report.api.model.ReportPhoto
import java.io.File

private const val FILE_SCHEME = "file://"

internal fun File.toPhoto(): ReportPhoto = ReportPhoto(FILE_SCHEME + absolutePath)

internal fun ReportPhoto.toFile(): File? =
    if (uri.startsWith(FILE_SCHEME)) {
        File(uri.removePrefix(FILE_SCHEME))
    } else {
        null
    }
