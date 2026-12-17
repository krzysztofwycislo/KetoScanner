package app.carbpeek.server.http

import app.carbpeek.server.LogRecorder
import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.config.HttpConfig
import app.carbpeek.server.config.MetaConfig
import app.carbpeek.server.db.DatabaseHealthCheck
import app.carbpeek.server.module
import app.carbpeek.server.product.LookedUpProduct
import app.carbpeek.server.product.ProductLookup
import app.carbpeek.server.report.FakeReportService
import app.carbpeek.server.report.ReportPhoto
import app.carbpeek.server.report.ReportService
import app.carbpeek.server.report.TEST_JPEG
import app.carbpeek.server.report.createJpeg
import app.carbpeek.server.report.createReportConfig
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ErrorCode
import app.carbpeek.shared.contract.ErrorEnvelope
import app.carbpeek.shared.contract.IssueReportRequest
import app.carbpeek.shared.contract.MissingProductReportRequest
import app.carbpeek.shared.contract.ReportDietMode
import app.carbpeek.shared.contract.ReportParts
import app.carbpeek.shared.contract.ReportRating
import app.carbpeek.shared.contract.ReportReason
import app.carbpeek.shared.contract.ReportRequest
import app.carbpeek.shared.contract.ReportResponse
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.ChannelWriterContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.PartData
import io.ktor.http.content.TextContent
import io.ktor.server.response.respondText
import io.ktor.server.routing.post
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import org.koin.dsl.module as koinModule

private const val INSTALL_ID = "7d1f2b60-52c8-4d0e-8f5a-0c9b6f3f5a22"
private const val SECRET_TEXT = "my secret report text"
private const val CLOUDFLARE_IP = "CF-Connecting-IP"
private const val MAX_PHOTO_SIZE = 4 * 1024 * 1024
private const val MAX_BODY_SIZE = 13 * 1024 * 1024
private const val PARALLEL_UPLOADS = 8

class ReportRoutesTest {

    private val service = FakeReportService()
    private val id = Uuid.parse("3f0d6c1e-8a57-4b1c-9a52-6f1f0e2b7c11")
    private val formType = ContentType.MultiPart.FormData.withParameter(name = "boundary", value = "cut")

    private val issue = IssueReportRequest(
        id = id,
        barcode = "3017620422003",
        reason = ReportReason.RATING,
        details = SECRET_TEXT,
        expectedRating = ReportRating.NOT_ADVISED,
        dietMode = ReportDietMode.LOW_CARB,
    )
    private val minimalIssue = IssueReportRequest(
        id = id,
        barcode = "4963406",
        reason = ReportReason.OTHER,
    )
    private val missingProduct = MissingProductReportRequest(id = id, barcode = "3017620422003")

    @Test
    fun `when a full issue arrives then it is stored with every field and answered with its id`() =
        testServer {
            val photos = listOf(ReportParts.PHOTO_3, ReportParts.PHOTO_1, ReportParts.PHOTO_2).map(::photoPart)

            val response = send(
                parts = listOf(reportPart(issue)) + photos,
                headers = mapOf(ApiHeaders.APP_VERSION_CODE to "77"),
            )

            val report = service.reports.single()
            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
            assertEquals(expected = """{"id":"$id"}""", actual = response.bodyAsText())
            assertEquals(expected = "application/json", actual = response.headers[HttpHeaders.ContentType])
            assertNull(response.headers[HttpHeaders.CacheControl])
            assertEquals(expected = id, actual = report.id)
            assertEquals(expected = "ISSUE", actual = report.kind)
            assertEquals(expected = "3017620422003", actual = report.barcode)
            assertEquals(expected = "RATING", actual = report.reason)
            assertEquals(expected = SECRET_TEXT, actual = report.details)
            assertEquals(expected = "NOT_ADVISED", actual = report.expectedRating)
            assertEquals(expected = "LOW_CARB", actual = report.dietMode)
            assertEquals(expected = listOf("photo-1", "photo-2", "photo-3"), actual = report.photos.map { it.name })
            report.photos.forEach { assertContentEquals(expected = TEST_JPEG, actual = it.jpeg) }
            assertEquals(expected = Uuid.parse(INSTALL_ID), actual = report.installId)
            assertEquals(expected = 77, actual = report.appVersionCode)
        }

    @Test
    fun `when an issue has no diet mode, rating, text or photo then it is stored`() =
        testServer {
            val response = send(listOf(reportPart(minimalIssue)))

            val report = service.reports.single()
            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
            assertEquals(expected = "04963406", actual = report.barcode)
            assertEquals(expected = "OTHER", actual = report.reason)
            assertEquals(
                expected = listOf(null, null, null, null),
                actual = listOf(report.details, report.expectedRating, report.dietMode, report.appVersionCode),
            )
            assertEquals(expected = emptyList(), actual = report.photos)
        }

    @Test
    fun `when a missing product arrives with two or three photos then it is stored`() =
        testServer {
            val required = listOf(ReportParts.FRONT, ReportParts.NUTRITION)

            listOf(required, required + ReportParts.INGREDIENTS).forEach { names ->
                service.reports.clear()

                val response = send(names.map(::photoPart) + reportPart(missingProduct))

                val report = service.reports.single()
                assertEquals(expected = HttpStatusCode.Created, actual = response.status)
                assertEquals(expected = "MISSING_PRODUCT", actual = report.kind)
                assertEquals(expected = null, actual = report.reason)
                assertEquals(expected = names, actual = report.photos.map { it.name })
            }
        }

    @Test
    fun `when the client accepts only text then the answer is still JSON`() =
        testServer {
            val response = send(
                parts = listOf(reportPart(minimalIssue)),
                headers = mapOf(HttpHeaders.Accept to "text/plain"),
            )

            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
            assertEquals(expected = ReportResponse(id = id), actual = decodeReport(response))
        }

    @Test
    fun `when the install id is missing or no UUID then it responds 400`() =
        testServer {
            listOf(null, "", "12345").forEach { installId ->
                val response = send(parts = listOf(reportPart(minimalIssue)), installId = installId)

                response.assertRefused(status = HttpStatusCode.BadRequest, case = "install id $installId")
            }
        }

    @Test
    fun `when a field of the report is invalid then it responds 400`() =
        testServer {
            val reports = listOf(
                """{"type":"ISSUE","id":"$id","barcode":"abc","reason":"OTHER"}""",
                """{"type":"ISSUE","id":"$id","barcode":"3017620422003","reason":"PRICE"}""",
                """{"type":"ISSUE","id":"12","barcode":"3017620422003","reason":"OTHER"}""",
                """{"type":"PRAISE","id":"$id","barcode":"3017620422003"}""",
                """{"type":"ISSUE","id":"$id","barcode":"3017620422003","reason":"OTHER","details":"a\u0000b"}""",
                encode(minimalIssue.copy(details = "a".repeat(2001))),
                "{",
                "",
            )

            reports.forEach { json ->
                send(listOf(textPart(name = ReportParts.REPORT, text = json)))
                    .assertRefused(status = HttpStatusCode.BadRequest, case = json.take(100))
            }
        }

    @Test
    fun `when the text has 2000 characters then it is stored`() =
        testServer {
            val response = send(listOf(reportPart(minimalIssue.copy(details = "a".repeat(2000)))))

            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
        }

    @Test
    fun `when 2000 characters are all written as JSON escapes then they are stored`() =
        testServer {
            val escaped = "\\u0119".repeat(2000)
            val json = encode(issue).replace(oldValue = SECRET_TEXT, newValue = escaped)

            val response = send(listOf(textPart(name = ReportParts.REPORT, text = json)))

            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
            assertEquals(expected = "ę".repeat(2000), actual = service.reports.single().details)
        }

    @Test
    fun `when the report part is longer than 16384 characters then it responds 413`() =
        testServer {
            val json = encode(minimalIssue)

            send(listOf(textPart(name = ReportParts.REPORT, text = json.padEnd(16 * 1024 + 1))))
                .assertRefused(
                    status = HttpStatusCode.PayloadTooLarge,
                    code = ErrorCode.PAYLOAD_TOO_LARGE,
                    case = "long report",
                )

            val longest = send(listOf(textPart(name = ReportParts.REPORT, text = json.padEnd(16 * 1024))))
            assertEquals(expected = HttpStatusCode.Created, actual = longest.status)
        }

    @Test
    fun `when eight reports are being stored then the ninth responds 503 until one is done`() =
        testServer {
            service.canAnswer.value = false
            coroutineScope {
                val first = List(PARALLEL_UPLOADS) { async { send(listOf(reportPart(minimalIssue))) } }
                awaitReports(PARALLEL_UPLOADS)

                val ninth = send(listOf(reportPart(minimalIssue)))

                assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = ninth.status)
                assertEquals(expected = ErrorCode.UNAVAILABLE, actual = decodeError(ninth).code)
                assertEquals(expected = listOf("30"), actual = ninth.headers.getAll(HttpHeaders.RetryAfter))
                assertEquals(expected = PARALLEL_UPLOADS, actual = service.reports.size)
                service.canAnswer.value = true
                first.awaitAll().forEach { assertEquals(expected = HttpStatusCode.Created, actual = it.status) }
            }
            assertEverySlotIsFree()
        }

    @Test
    fun `when two reports are read at the same time then each keeps its own fields and photos`() =
        testServer {
            val other = minimalIssue.copy(id = Uuid.random())
            val started = MutableStateFlow(0)

            coroutineScope {
                listOf(
                    slowForm(request = issue, photo = ReportParts.PHOTO_1, started = started),
                    slowForm(request = other, photo = ReportParts.PHOTO_2, started = started),
                ).map { form -> async { sendBody(form) } }
                    .awaitAll()
                    .forEach { assertEquals(expected = HttpStatusCode.Created, actual = it.status) }
            }

            assertEquals(
                expected = mapOf(
                    id to listOf("3017620422003", ReportParts.PHOTO_1),
                    other.id to listOf("04963406", ReportParts.PHOTO_2),
                ),
                actual = service.reports.associate { it.id to listOf(it.barcode) + it.photos.map(ReportPhoto::name) },
            )
        }

    @Test
    fun `when reports were refused or not stored then their places are free again`() =
        testServer {
            repeat(PARALLEL_UPLOADS + 1) {
                val refused = send(listOf(textPart(name = ReportParts.REPORT, text = "{")))
                assertEquals(expected = HttpStatusCode.BadRequest, actual = refused.status)
            }
            service.answer = Outcome.Failure(ServerError.Unavailable(retryAfter = 10.seconds))
            repeat(PARALLEL_UPLOADS + 1) {
                val failed = send(listOf(reportPart(minimalIssue)))
                assertEquals(expected = listOf("10"), actual = failed.headers.getAll(HttpHeaders.RetryAfter))
            }
            service.answer = Outcome.Success(Unit)
            service.reports.clear()

            assertEverySlotIsFree()
        }

    @Test
    fun `when an upload stalls then it responds 400 after the time limit and its place is free again`() =
        testServer(uploadTimeLimit = 200.milliseconds) {
            repeat(PARALLEL_UPLOADS + 1) {
                sendBody(stalledForm()).assertRefused(status = HttpStatusCode.BadRequest, case = "stalled")
            }

            assertEverySlotIsFree()
        }

    @Test
    fun `when reading a report is cancelled then the cancellation passes through`() =
        testServer {
            val failure = CompletableDeferred<Throwable>()
            routing {
                post("/test/cancelled") {
                    coroutineScope {
                        val reading = launch {
                            try {
                                ReportFormReader(timeLimit = 120.seconds).read(call)
                            } catch (e: Throwable) {
                                failure.complete(e)
                                throw e
                            }
                        }
                        delay(200.milliseconds)
                        reading.cancelAndJoin()
                    }
                    call.respondText("cancelled")
                }
            }

            client.post("/test/cancelled") { setBody(stalledForm()) }

            assertIs<CancellationException>(failure.await())
        }

    @Test
    fun `when a part is missing, unknown, repeated or of the other type then it responds 400`() =
        testServer {
            val report = reportPart(issue)
            val product = reportPart(missingProduct)
            val front = photoPart(ReportParts.FRONT)
            val nutrition = photoPart(ReportParts.NUTRITION)
            val cases = mapOf(
                "no report" to listOf(photoPart(ReportParts.PHOTO_1)),
                "no nutrition" to listOf(product, front),
                "no front" to listOf(product, nutrition),
                "unknown photo" to listOf(report, photoPart("photo-4")),
                "unknown text" to listOf(report, textPart(name = "note", text = "a")),
                "two reports" to listOf(report, report),
                "two first photos" to listOf(report) + List(2) { photoPart(ReportParts.PHOTO_1) },
                "front in an issue" to listOf(report, front),
                "first photo in a product" to listOf(product, front, nutrition, photoPart(ReportParts.PHOTO_1)),
                "photo without a file name" to listOf(report, textPart(name = ReportParts.PHOTO_1, text = "a")),
            )

            cases.forEach { (name, parts) ->
                send(parts).assertRefused(status = HttpStatusCode.BadRequest, case = name)
            }
        }

    @Test
    fun `when a photo is no JPEG or has EXIF then it responds 400`() =
        testServer {
            val exif = byteArrayOf(-1, -40, -1, -31, 0, 6) + "Exif".toByteArray() + TEST_JPEG.drop(2)

            listOf("GIF89a".toByteArray(), ByteArray(0), exif).forEach { bytes ->
                send(listOf(reportPart(issue), photoPart(name = ReportParts.PHOTO_1, bytes = bytes)))
                    .assertRefused(status = HttpStatusCode.BadRequest, case = "${bytes.size} bytes")
            }
        }

    @Test
    fun `when three photos have the largest size then they are stored`() =
        testServer {
            val largest = createJpeg(size = MAX_PHOTO_SIZE)
            val names = listOf(ReportParts.PHOTO_1, ReportParts.PHOTO_2, ReportParts.PHOTO_3)

            val response = send(listOf(reportPart(issue)) + names.map { photoPart(name = it, bytes = largest) })

            assertEquals(expected = HttpStatusCode.Created, actual = response.status)
            assertEquals(
                expected = List(3) { MAX_PHOTO_SIZE },
                actual = service.reports.single().photos.map { it.jpeg.size },
            )
        }

    @Test
    fun `when a photo is too large then it responds 413`() =
        testServer {
            listOf(MAX_PHOTO_SIZE + 1, 2 * MAX_PHOTO_SIZE).forEach { size ->
                send(listOf(reportPart(issue), photoPart(name = ReportParts.PHOTO_1, bytes = createJpeg(size))))
                    .assertRefused(
                        status = HttpStatusCode.PayloadTooLarge,
                        code = ErrorCode.PAYLOAD_TOO_LARGE,
                        case = "$size bytes",
                    )
            }
        }

    @Test
    fun `when the declared length is too large then it responds 413`() =
        testServer {
            sendBody(ByteArrayContent(bytes = ByteArray(MAX_BODY_SIZE + 1), contentType = formType))
                .assertRefused(
                    status = HttpStatusCode.PayloadTooLarge,
                    code = ErrorCode.PAYLOAD_TOO_LARGE,
                    case = "declared length",
                )
        }

    @Test
    fun `when the length is not declared then it responds 400`() =
        testServer {
            val body = ChannelWriterContent(
                body = { writeFully(rawForm(encode(minimalIssue)).toByteArray()) },
                contentType = formType,
            )

            sendBody(body).assertRefused(status = HttpStatusCode.BadRequest, case = "no length")
        }

    @Test
    fun `when the body is broken then it responds 400`() =
        testServer {
            val form = rawForm(encode(issue))
            val bodies = mapOf(
                "empty" to "",
                "no form" to SECRET_TEXT,
                "cut in the headers" to form.take(30),
                "wrong part length" to form.replace(oldValue = "\r\n\r\n", newValue = "\r\nContent-Length: 3\r\n\r\n"),
                "no disposition" to form.replace(oldValue = "Content-Disposition", newValue = "X-Other"),
            )

            bodies.forEach { (name, body) ->
                sendBody(ByteArrayContent(bytes = body.toByteArray(), contentType = formType))
                    .assertRefused(status = HttpStatusCode.BadRequest, case = name)
            }
            sendBody(ByteArrayContent(bytes = form.toByteArray(), contentType = ContentType.MultiPart.FormData))
                .assertRefused(status = HttpStatusCode.BadRequest, case = "no boundary")
        }

    @Test
    fun `when the body is no form then it responds 415`() =
        testServer {
            val bodies = listOf(
                TextContent(text = encode(minimalIssue), contentType = ContentType.Application.Json),
                ByteArrayContent(bytes = ByteArray(10), contentType = null),
                ByteArrayContent(bytes = ByteArray(10), contentType = ContentType.MultiPart.Mixed),
            )

            bodies.forEach { body ->
                sendBody(body).assertRefused(
                    status = HttpStatusCode.UnsupportedMediaType,
                    case = "${body.contentType}",
                )
            }
        }

    @Test
    fun `when an address has used up its limit then it responds 429 and another address still can send`() =
        testServer(perHourPerIp = 2, perHour = 3) {
            repeat(2) {
                assertEquals(expected = HttpStatusCode.Created, actual = sendFrom("192.0.2.1").status)
            }

            sendFrom("192.0.2.1").assertTooMany()

            assertEquals(expected = HttpStatusCode.Created, actual = sendFrom("192.0.2.2").status)
            assertEquals(expected = 3, actual = service.reports.size)
        }

    @Test
    fun `when the limit of all addresses is used up then it responds 429`() =
        testServer(perHourPerIp = 2, perHour = 3) {
            listOf("192.0.2.1", "192.0.2.2", "192.0.2.3").forEach { address ->
                assertEquals(expected = HttpStatusCode.Created, actual = sendFrom(address).status)
            }

            sendFrom("192.0.2.4").assertTooMany()

            assertEquals(expected = 3, actual = service.reports.size)
        }

    @Test
    fun `when the report cannot be stored then it responds 503 with the time to wait`() =
        testServer {
            service.answer = Outcome.Failure(ServerError.Unavailable(retryAfter = 30.seconds))

            val response = send(listOf(reportPart(issue)))

            assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = response.status)
            assertEquals(expected = ErrorCode.UNAVAILABLE, actual = decodeError(response).code)
            assertEquals(expected = listOf("30"), actual = response.headers.getAll(HttpHeaders.RetryAfter))
        }

    @Test
    fun `when reports are stored or refused then no log line has the text, the install id or a photo name`() {
        LogRecorder().use { log ->
            testServer {
                val photo = photoPart(ReportParts.PHOTO_1)
                send(listOf(reportPart(issue), photo))
                send(listOf(textPart(name = ReportParts.REPORT, text = """{"type":"$SECRET_TEXT"}"""), photo))
                send(listOf(textPart(name = ReportParts.REPORT, text = SECRET_TEXT), photo))
                send(listOf(textPart(name = SECRET_TEXT, text = SECRET_TEXT), photo))
                send(listOf(reportPart(issue), photoPart(name = ReportParts.PHOTO_1, bytes = ByteArray(10))))
                send(parts = listOf(reportPart(issue)), installId = "$INSTALL_ID-broken")
                sendBody(ByteArrayContent(bytes = SECRET_TEXT.toByteArray(), contentType = formType))
                service.answer = Outcome.Failure(ServerError.Unavailable(retryAfter = 30.seconds))
                send(listOf(reportPart(issue), photo))
            }

            val text = log.text()
            assertEquals(expected = 8, actual = text.split("POST ${ApiPaths.REPORTS}").size - 1)
            listOf(SECRET_TEXT, INSTALL_ID, ReportParts.PHOTO_1, "secret-file", "Unhandled").forEach { secret ->
                assertFalse(actual = secret in text, message = "$secret in $text")
            }
        }
    }

    private fun slowForm(
        request: ReportRequest,
        photo: String,
        started: MutableStateFlow<Int>,
    ): OutgoingContent {
        val report = rawForm(encode(request)).removeSuffix("--\r\n")
        val start = "$report\r\nContent-Disposition: form-data; name=$photo; filename=a.jpg\r\n\r\n".toByteArray()
        val end = TEST_JPEG + "\r\n--cut--\r\n".toByteArray()
        return ChannelWriterContent(
            body = {
                writeFully(start)
                flush()
                started.update { it + 1 }
                started.first { it == 2 }
                delay(200.milliseconds)
                writeFully(end)
            },
            contentType = formType,
            contentLength = (start.size + end.size).toLong(),
        )
    }

    private fun stalledForm(): OutgoingContent =
        ChannelWriterContent(
            body = {
                writeFully(rawForm(encode(minimalIssue)).take(50).toByteArray())
                flush()
                awaitCancellation()
            },
            contentType = formType,
            contentLength = 1000,
        )

    private suspend fun awaitReports(count: Int) {
        withTimeout(10.seconds) {
            while (service.reports.size < count) {
                delay(10.milliseconds)
            }
        }
    }

    private suspend fun ApplicationTestBuilder.assertEverySlotIsFree() {
        service.reports.clear()
        service.canAnswer.value = false
        coroutineScope {
            val sending = List(PARALLEL_UPLOADS) { async { send(listOf(reportPart(minimalIssue))) } }
            awaitReports(PARALLEL_UPLOADS)
            service.canAnswer.value = true
            sending.awaitAll().forEach { assertEquals(expected = HttpStatusCode.Created, actual = it.status) }
        }
    }

    private fun testServer(
        perHourPerIp: Int = 100,
        perHour: Int = 100,
        uploadTimeLimit: Duration = 120.seconds,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            module(
                listOf(
                    koinModule {
                        single { MetaConfig(serverVersion = "1.4.0", minSupportedVersionCode = 42) }
                        single { HttpConfig(productRequestsPerMinutePerIp = 60, behindCloudflare = true) }
                        single {
                            createReportConfig(
                                perHourPerIp = perHourPerIp,
                                perHour = perHour,
                                uploadTimeLimit = uploadTimeLimit,
                            )
                        }
                        single<DatabaseHealthCheck> { IdleDatabaseHealthCheck }
                        single<ProductLookup> { UnusedProductLookup }
                        single<ReportService> { service }
                    },
                ),
            )
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.send(
        parts: List<PartData>,
        installId: String? = INSTALL_ID,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse =
        sendBody(body = MultiPartFormDataContent(parts), installId = installId, headers = headers)

    private suspend fun ApplicationTestBuilder.sendBody(
        body: OutgoingContent,
        installId: String? = INSTALL_ID,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse =
        client.post(ApiPaths.REPORTS) {
            installId?.let { header(key = ApiHeaders.INSTALL_ID, value = it) }
            headers.forEach { (name, value) -> header(key = name, value = value) }
            setBody(body)
        }

    private suspend fun ApplicationTestBuilder.sendFrom(address: String): HttpResponse =
        send(parts = listOf(reportPart(minimalIssue)), headers = mapOf(CLOUDFLARE_IP to address))

    private fun reportPart(request: ReportRequest): PartData =
        textPart(name = ReportParts.REPORT, text = encode(request))

    private fun textPart(
        name: String,
        text: String,
    ): PartData = formData { append(key = name, value = text) }.single()

    private fun photoPart(
        name: String,
        bytes: ByteArray = TEST_JPEG,
    ): PartData {
        val headers = Headers.build {
            append(name = HttpHeaders.ContentType, value = "image/jpeg")
            append(name = HttpHeaders.ContentDisposition, value = "filename=\"secret-file.jpg\"")
        }
        return formData { append(key = name, value = bytes, headers = headers) }.single()
    }

    private fun rawForm(json: String): String =
        "--cut\r\nContent-Disposition: form-data; name=report\r\n\r\n$json\r\n--cut--\r\n"

    private fun encode(request: ReportRequest): String =
        ApiJson.encodeToString(serializer = ReportRequest.serializer(), value = request)

    private suspend fun decodeReport(response: HttpResponse): ReportResponse =
        ApiJson.decodeFromString(deserializer = ReportResponse.serializer(), string = response.bodyAsText())

    private suspend fun decodeError(response: HttpResponse) =
        ApiJson.decodeFromString(deserializer = ErrorEnvelope.serializer(), string = response.bodyAsText()).error

    private suspend fun HttpResponse.assertRefused(
        status: HttpStatusCode,
        case: String,
        code: ErrorCode = ErrorCode.INVALID_REQUEST,
    ) {
        assertEquals(expected = status, actual = this.status, message = case)
        assertEquals(expected = code, actual = decodeError(this).code, message = case)
        assertEquals(expected = "application/json", actual = headers[HttpHeaders.ContentType], message = case)
        assertEquals(expected = listOf("no-store"), actual = headers.getAll(HttpHeaders.CacheControl), message = case)
        assertEquals(expected = emptyList(), actual = service.reports, message = case)
    }

    private suspend fun HttpResponse.assertTooMany() {
        val waits = assertNotNull(headers.getAll(HttpHeaders.RetryAfter)).map { it.toInt() }
        assertEquals(expected = HttpStatusCode.TooManyRequests, actual = status)
        assertEquals(expected = ErrorCode.RATE_LIMITED, actual = decodeError(this).code)
        assertTrue(actual = waits.single() in 1..3600, message = "waits: $waits")
    }
}

private object IdleDatabaseHealthCheck : DatabaseHealthCheck {
    override suspend fun isUp(): Boolean = true
}

private object UnusedProductLookup : ProductLookup {
    override suspend fun find(barcode: String): Outcome<LookedUpProduct> = Outcome.Failure(ServerError.NotFound)
}
