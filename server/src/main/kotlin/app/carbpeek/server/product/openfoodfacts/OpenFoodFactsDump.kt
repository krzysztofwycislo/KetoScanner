package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.config.ProductImportConfig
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
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.zip.GZIPInputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val BUFFER_SIZE = 64 * 1024
private val CONNECT_TIMEOUT = 30.seconds.toJavaDuration()
private val VERSION_HEADERS = listOf("Last-Modified", "ETag")

internal class OpenFoodFactsDump(
    private val config: ProductImportConfig,
    private val serverVersion: String,
    private val stallTimeout: Duration = 5.minutes,
) : ProductDump {
    override val source: String
        get() = config.dumpUrl

    override suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T =
        withContext(Dispatchers.IO) {
            HttpClient
                .newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(CONNECT_TIMEOUT)
                .build()
                .use { client -> read(client = client, block = block) }
        }

    private suspend fun <T> read(
        client: HttpClient,
        block: suspend (version: String?, lines: Flow<String>) -> T,
    ): T {
        val response = send(client)
        return response.body().use { body -> block(response.dumpVersion(), linesOf(body)) }
    }

    private fun send(client: HttpClient): HttpResponse<InputStream> {
        val request = HttpRequest
            .newBuilder(URI.create(source))
            .header("User-Agent", openFoodFactsUserAgent(serverVersion))
            .GET()
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        if (response.statusCode() !in 200..299) {
            response.body().close()
            throw IOException("Open Food Facts dump answered HTTP ${response.statusCode()}")
        }
        return response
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
