package app.carbpeek.feature.report.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import app.carbpeek.core.common.AppDispatchers
import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.common.outcomeOf
import app.carbpeek.feature.report.api.model.ReportPhoto
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal class CoilPhotoEncoder(
    private val context: Context,
    private val imageLoader: ImageLoader,
    private val dispatchers: AppDispatchers,
) : PhotoEncoder {

    override suspend fun encode(photo: ReportPhoto): Outcome<ByteArray> =
        withContext(dispatchers.default) {
            outcomeOf(mapError = { AppError.Storage }) {
                decode(photo).redrawn().toSmallJpeg()
            }
        }

    private suspend fun decode(photo: ReportPhoto): Bitmap =
        when (val result = imageLoader.execute(decodeRequest(photo))) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }

    private fun decodeRequest(photo: ReportPhoto): ImageRequest =
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(MAX_SIDE)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()

    // The JPEG gets no metadata: decoding already drops EXIF with the location, and the new bitmap drops
    // the HDR gain map, which Android would otherwise write into the JPEG with XMP.
    private fun Bitmap.redrawn(): Bitmap {
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(width, height))
        val area = Rect(0, 0, scaledSide(side = width, scale = scale), scaledSide(side = height, scale = scale))
        val copy = createBitmap(width = area.width(), height = area.height())
        Canvas(copy).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@redrawn, null, area, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return copy
    }

    private fun scaledSide(side: Int, scale: Float): Int = (side * scale).roundToInt().coerceAtLeast(1)

    private fun Bitmap.toSmallJpeg(): ByteArray =
        JPEG_QUALITIES.asSequence()
            .map { quality -> toJpeg(quality) }
            .first { it.size <= MAX_BYTES }

    private fun Bitmap.toJpeg(quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        check(compress(Bitmap.CompressFormat.JPEG, quality, output))
        return output.toByteArray()
    }

    private companion object {
        const val MAX_SIDE = 2048
        const val MAX_BYTES = 4 * 1024 * 1024
        val JPEG_QUALITIES = listOf(85, 70, 50)
    }
}
