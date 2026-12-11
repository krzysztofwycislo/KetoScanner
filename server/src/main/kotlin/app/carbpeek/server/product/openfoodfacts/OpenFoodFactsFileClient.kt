package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.common.catching
import kotlinx.coroutines.future.await
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private val CONNECT_TIMEOUT = 30.seconds.toJavaDuration()
private val SUCCESS = 200..299

internal class OpenFoodFactsFileClient(
    private val serverVersion: String,
    private val timeout: Duration,
) : AutoCloseable {
    private val client = HttpClient
        .newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(CONNECT_TIMEOUT)
        .build()

    fun stream(url: String): HttpResponse<InputStream> {
        val response = client.send(request(url), HttpResponse.BodyHandlers.ofInputStream())
        if (!isSuccessful(response)) {
            response.body().close()
            throw failure(response)
        }
        return response
    }

    suspend fun text(url: String): String {
        val response = sendForText(url)
        if (!isSuccessful(response)) {
            throw failure(response)
        }
        return response.body()
    }

    override fun close() {
        client.close()
    }

    private suspend fun sendForText(url: String): HttpResponse<String> =
        catching(onFailure = { e -> throw textFailure(url = url, failure = e) }) {
            client
                .sendAsync(request(url), HttpResponse.BodyHandlers.ofString())
                .orTimeout(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .await()
        }

    private fun textFailure(
        url: String,
        failure: Exception,
    ): Exception {
        client.shutdownNow()
        return if (failure is TimeoutException) {
            IOException("Open Food Facts did not send $url within $timeout", failure)
        } else {
            failure
        }
    }

    private fun request(url: String): HttpRequest =
        HttpRequest
            .newBuilder(URI.create(url))
            .header("User-Agent", openFoodFactsUserAgent(serverVersion))
            .timeout(timeout.toJavaDuration())
            .GET()
            .build()

    private fun isSuccessful(response: HttpResponse<*>): Boolean = response.statusCode() in SUCCESS

    private fun failure(response: HttpResponse<*>): IOException =
        IOException("Open Food Facts answered HTTP ${response.statusCode()} for ${response.uri()}")

    companion object {
        val DEFAULT_TIMEOUT = 60.seconds
    }
}
