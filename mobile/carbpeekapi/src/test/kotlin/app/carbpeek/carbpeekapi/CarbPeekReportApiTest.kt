package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.DefaultAppDispatchers
import app.carbpeek.core.common.Outcome
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import app.carbpeek.shared.contract.ReportRequest
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class CarbPeekReportApiTest {

    private val requests = mutableListOf<HttpRequestData>()
    private var handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respondJson(body = RECEIPT, status = HttpStatusCode.Created)
    }
    private val engine = MockEngine { request ->
        requests += request
        handler(request)
    }

    @Test
    fun `when the server confirms the same id then the report is sent`() = runTest {
        assertEquals(Outcome.Success(Unit), send())
    }

    @Test
    fun `when the server confirms another id then the report is not sent`() = runTest {
        respondWith(body = """{"id":"$OTHER_ID"}""", status = HttpStatusCode.Created)

        assertEquals(Outcome.Failure(AppError.Parsing), send())
    }

    @Test
    fun `when the answer is not a receipt then the report is not sent`() = runTest {
        listOf("", "not json", "{}", """{"id":"1"}""", """{"id":null}""").forEach { body ->
            respondWith(body = body, status = HttpStatusCode.Created)

            assertEquals(expected = Outcome.Failure(AppError.Parsing), actual = send(), message = body)
        }
    }

    @Test
    fun `when a web page or an empty answer comes with a success status then the report is not sent`() = runTest {
        respondWith(body = "<html>Please log in</html>", status = HttpStatusCode.OK, contentType = "text/html")
        assertEquals(Outcome.Failure(AppError.Parsing), send())

        handler = { respond(content = "", status = HttpStatusCode.NoContent) }
        assertEquals(Outcome.Failure(AppError.Parsing), send())
    }

    @Test
    fun `when the server refuses the report then it is an http failure`() = runTest {
        listOf(400, 404, 413, 415, 429, 500, 503).forEach { code ->
            respondWith(body = ERROR_ENVELOPE, status = HttpStatusCode.fromValue(code))

            assertEquals(Outcome.Failure(AppError.Http(code)), send())
        }
    }

    @Test
    fun `when the connection fails then it is a network failure`() = runTest {
        handler = { throw IOException("connection reset") }

        assertEquals(Outcome.Failure(AppError.Network), send())
    }

    @Test
    fun `when the server never answers then sending ends after two minutes with a network failure`() = runTest {
        val config = MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { awaitCancellation() }
        }

        assertEquals(Outcome.Failure(AppError.Network), send(api = createApi(engine = MockEngine(config))))
        assertEquals(120_000L, currentTime)
    }

    @Test
    fun `when a report is sent then it has longer limits than a lookup`() = runTest {
        send()

        val timeouts = assertNotNull(requests.single().getCapabilityOrNull(HttpTimeoutCapability))
        assertEquals(10_000L, timeouts.connectTimeoutMillis)
        assertEquals(30_000L, timeouts.socketTimeoutMillis)
        assertEquals(120_000L, timeouts.requestTimeoutMillis)
    }

    @Test
    fun `when sending is cancelled then the cancellation is passed on`() = runTest {
        val started = CompletableDeferred<Unit>()
        handler = {
            started.complete(Unit)
            awaitCancellation()
        }

        val sending = async { send() }
        started.await()
        sending.cancel()

        assertFailsWith<CancellationException> { sending.await() }
    }

    @Test
    fun `when a report is sent then the url is the report path and the headers name the install and the version`() =
        runTest {
            send()

            val request = requests.single()
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://server.test/v1/reports", request.url.toString())
            assertEquals(INSTALL_ID.toString(), request.headers[ApiHeaders.INSTALL_ID])
            assertEquals("205", request.headers[ApiHeaders.APP_VERSION_CODE])
        }

    @Test
    fun `when a report has photos then each is a jpeg part with a file name after the json part`() = runTest {
        send(
            request = missingProduct,
            photos = mapOf("front" to FRONT_JPEG, "nutrition" to NUTRITION_JPEG),
        )

        val (report, front, nutrition) = sentParts(expectedCount = 3)
        assertEquals("form-data; name=\"report\"", report.headers[CONTENT_DISPOSITION])
        assertEquals("application/json", report.headers[CONTENT_TYPE])
        assertEquals(missingProduct, decode(report.body))
        assertEquals("form-data; name=\"front\"; filename=\"front.jpg\"", front.headers[CONTENT_DISPOSITION])
        assertEquals("image/jpeg", front.headers[CONTENT_TYPE])
        assertEquals(FRONT_JPEG.latin1(), front.body)
        assertEquals(
            "form-data; name=\"nutrition\"; filename=\"nutrition.jpg\"",
            nutrition.headers[CONTENT_DISPOSITION],
        )
        assertEquals("image/jpeg", nutrition.headers[CONTENT_TYPE])
        assertEquals(NUTRITION_JPEG.latin1(), nutrition.body)
    }

    @Test
    fun `when an issue has no photos then only the json part is sent`() = runTest {
        send(request = issue, photos = emptyMap())

        val report = sentParts(expectedCount = 1).single()
        assertEquals(issue, decode(report.body))
        assertEquals("form-data; name=\"report\"", report.headers[CONTENT_DISPOSITION])
    }

    @Test
    fun `when a report with photos goes over a real connection then it declares its exact length`() = runTest {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val received = async(Dispatchers.IO) {
                server.accept().use(::receiveRequest)
            }
            val api = createApi(
                engine = OkHttp.create(),
                baseUrl = "http://${server.inetAddress.hostAddress}:${server.localPort}",
            )

            val outcome = send(
                api = api,
                photos = mapOf("front" to ByteArray(3_000_000) { it.toByte() }, "nutrition" to NUTRITION_JPEG),
            )

            assertEquals(Outcome.Success(Unit), outcome)
            val request = received.await()
            assertTrue(request.declaredLength > 3_000_000)
            assertFalse(request.isChunked)
            assertTrue(request.endsWithBoundary)
        }
    }

    private suspend fun send(
        api: CarbPeekReportApi = createApi(),
        request: ReportRequest = missingProduct,
        photos: Map<String, ByteArray> = mapOf("front" to FRONT_JPEG, "nutrition" to NUTRITION_JPEG),
    ): Outcome<Unit> =
        api.send(
            installId = INSTALL_ID,
            request = request,
            photos = photos,
        )

    private suspend fun sentParts(expectedCount: Int): List<SentPart> {
        val body = requests.single().body
        val bytes = body.toByteArray()
        assertEquals(bytes.size.toLong(), body.contentLength)
        val boundary = "--" + assertNotNull(body.contentType?.parameter("boundary"))
        val parts = bytes.latin1().split(boundary).drop(1).dropLast(1).map(::toSentPart)
        assertEquals(expectedCount, parts.size)
        return parts
    }

    private fun toSentPart(text: String): SentPart =
        SentPart(
            headers = text.trimStart().substringBefore("\r\n\r\n").lines().associate { line ->
                line.substringBefore(": ") to line.substringAfter(": ")
            },
            body = text.substringAfter("\r\n\r\n").removeSuffix("\r\n"),
        )

    private fun decode(body: String): ReportRequest =
        ApiJson.decodeFromString(
            deserializer = ReportRequest.serializer(),
            string = body.toByteArray(Charsets.ISO_8859_1).decodeToString(),
        )

    private fun receiveRequest(connection: Socket): ReceivedRequest {
        val input = connection.getInputStream().buffered()
        val head = readHead(input)
        val length = head.firstNotNullOf { line ->
            line.lowercase().substringAfter("content-length: ", "").toIntOrNull()
        }
        val body = input.readNBytes(length)
        answer(connection)
        return ReceivedRequest(
            declaredLength = length,
            isChunked = head.any { it.lowercase().startsWith("transfer-encoding") },
            endsWithBoundary = body.size == length && body.latin1().endsWith("--\r\n"),
        )
    }

    private fun readHead(input: InputStream): List<String> {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            head.append(input.read().toChar())
        }
        return head.lines()
    }

    private fun answer(connection: Socket) {
        val head = "HTTP/1.1 201 Created\r\nContent-Type: application/json\r\nContent-Length: ${RECEIPT.length}\r\n\r\n"
        connection.getOutputStream().apply {
            write((head + RECEIPT).toByteArray())
            flush()
        }
    }

    private fun createApi(
        engine: HttpClientEngine = this.engine,
        baseUrl: String = "https://server.test",
    ): CarbPeekReportApi =
        CarbPeekReportApiImpl(
            client = createCarbPeekHttpClient(
                engine = engine,
                baseUrl = baseUrl,
                userAgent = "CarbPeek/test",
                appVersionCode = 205,
            ),
            dispatchers = DefaultAppDispatchers,
        )

    private fun respondWith(
        body: String,
        status: HttpStatusCode,
        contentType: String = "application/json",
    ) {
        handler = { respondJson(body = body, status = status, contentType = contentType) }
    }

    private fun MockRequestHandleScope.respondJson(
        body: String,
        status: HttpStatusCode,
        contentType: String = "application/json",
    ): HttpResponseData =
        respond(
            content = body,
            status = status,
            headers = headersOf(HttpHeaders.ContentType, contentType),
        )

    private fun ByteArray.latin1(): String = toString(Charsets.ISO_8859_1)

    private data class SentPart(
        val headers: Map<String, String>,
        val body: String,
    )

    private data class ReceivedRequest(
        val declaredLength: Int,
        val isChunked: Boolean,
        val endsWithBoundary: Boolean,
    )

    private companion object {
        const val CONTENT_DISPOSITION = "Content-Disposition"
        const val CONTENT_TYPE = "Content-Type"
        const val BARCODE = "5900512300320"
        const val OTHER_ID = "11111111-2222-4333-8444-555555555555"
        const val ERROR_ENVELOPE = """{"error":{"code":"INTERNAL","message":"Message","requestId":"1"}}"""
        val REPORT_ID = Uuid.parse("0b0f3a52-6f0e-4a3e-9d55-0d6a4d1f7a01")
        val INSTALL_ID = Uuid.parse("7c5f1f0e-3a1b-4b3c-8f0d-2b9f6c1e5d02")
        val RECEIPT = """{"id":"$REPORT_ID"}"""
        val FRONT_JPEG = byteArrayOf(-1, -40, 1, 13, 10, -1, -39)
        val NUTRITION_JPEG = byteArrayOf(-1, -40, 2, -1, -39)

        val missingProduct = MissingProductReportRequest(id = REPORT_ID, barcode = BARCODE)

        val issue = IssueReportRequest(
            id = REPORT_ID,
            barcode = BARCODE,
            reason = ReportReason.RATING,
            details = "Zażółć \"milk\"\n",
            expectedRating = ReportRating.NEUTRAL,
            dietMode = ReportDietMode.KETO,
        )
    }
}
