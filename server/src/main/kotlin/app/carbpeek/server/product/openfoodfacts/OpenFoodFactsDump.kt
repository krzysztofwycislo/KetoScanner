package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.importer.ImportKind
import app.carbpeek.server.product.importer.ProductDump
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.http.HttpResponse
import java.util.zip.GZIPInputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val BUFFER_SIZE = 64 * 1024
private val VERSION_HEADERS = listOf("Last-Modified", "ETag")

internal class OpenFoodFactsDump(
    private val url: String,
    override val kind: ImportKind,
    override val coversUntil: Instant?,
    private val serverVersion: String,
    private val stallTimeout: Duration = 5.minutes,
    private val headerTimeout: Duration = OpenFoodFactsFileClient.DEFAULT_TIMEOUT,
) : ProductDump {
    override val source: String
        get() = url

    override suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T =
        withContext(Dispatchers.IO) {
            OpenFoodFactsFileClient(serverVersion = serverVersion, timeout = headerTimeout).use { files ->
                val response = files.stream(url)
                response.body().use { body -> block(response.dumpVersion(), linesOf(body)) }
            }
        }

    @OptIn(FlowPreview::class)
    private fun linesOf(body: InputStream): Flow<String> =
        gzipLines(body)
            .timeout(stallTimeout)
            .catch { e ->
                throw if (e is TimeoutCancellationException) {
                    IOException("No data from the dump for $stallTimeout", e)
                } else {
                    e
                }
            }
}

private fun gzipLines(body: InputStream): Flow<String> =
    flow {
        val reader = interruptibleRead { GZIPInputStream(body, BUFFER_SIZE).bufferedReader(Charsets.UTF_8) }
        reader.use {
            while (true) {
                val line = interruptibleRead { reader.readLine() } ?: break
                emit(line)
            }
        }
    }

private suspend fun <T> interruptibleRead(read: () -> T): T =
    try {
        runInterruptible(block = read)
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw e
    }

private fun HttpResponse<*>.dumpVersion(): String? =
    VERSION_HEADERS
        .mapNotNull { headers().firstValue(it).orElse(null) }
        .joinToString(separator = " ")
        .ifEmpty { null }
