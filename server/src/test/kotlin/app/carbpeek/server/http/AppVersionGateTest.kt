package app.carbpeek.server.http

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.config.HttpConfig
import app.carbpeek.server.config.MetaConfig
import app.carbpeek.server.db.DatabaseHealthCheck
import app.carbpeek.server.module
import app.carbpeek.server.product.LookedUpProduct
import app.carbpeek.server.product.ProductLookup
import app.carbpeek.server.product.minimalProduct
import app.carbpeek.server.report.FakeReportService
import app.carbpeek.server.report.ReportService
import app.carbpeek.server.report.createReportConfig
import app.carbpeek.shared.contract.ApiError
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ApiPaths
import app.carbpeek.shared.contract.ErrorCode
import app.carbpeek.shared.contract.ErrorEnvelope
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.koin.dsl.module as koinModule

private const val BARCODE = "3017620422003"
private const val MIN_VERSION_CODE = 42

class AppVersionGateTest {

    private val lookup = RecordingProductLookup()

    @Test
    fun `when the version is below the minimum then a product answers 426 and nothing is looked up`() =
        testServer {
            val response = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = "41")

            assertEquals(expected = HttpStatusCode.UpgradeRequired, actual = response.status)
            response.assertEnvelope(code = ErrorCode.UPGRADE_REQUIRED, message = "Upgrade required")
            assertEquals(expected = listOf("no-store"), actual = response.headers.getAll(HttpHeaders.CacheControl))
            assertEquals(expected = emptyList(), actual = lookup.barcodes)
        }

    @Test
    fun `when the version equals the minimum then a product answers 200`() =
        testServer {
            val response = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = "42")

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        }

    @Test
    fun `when the version is above the minimum then a product answers 200`() =
        testServer {
            val response = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = "1000")

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        }

    @Test
    fun `when there is no version header then a product answers 200`() =
        testServer {
            val response = client.get(ApiPaths.product(BARCODE))

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        }

    @Test
    fun `when the version is not a whole number of 0 or more then it answers 400`() =
        testServer {
            listOf("abc", "-1", "", "4.2", "99999999999").forEach { versionCode ->
                val response = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = versionCode)

                assertEquals(expected = HttpStatusCode.BadRequest, actual = response.status, message = versionCode)
                response.assertEnvelope(code = ErrorCode.INVALID_REQUEST, message = "Invalid request")
            }
            assertEquals(expected = emptyList(), actual = lookup.barcodes)
        }

    @Test
    fun `when the version is below the minimum then health and meta still answer 200`() =
        testServer {
            listOf(ApiPaths.HEALTH, ApiPaths.META).forEach { path ->
                val response = getWithVersion(path = path, versionCode = "1")

                assertEquals(expected = HttpStatusCode.OK, actual = response.status, message = path)
            }
        }

    @Test
    fun `when the version is below the minimum then an unknown path answers 426`() =
        testServer {
            val response = getWithVersion(path = "${ApiPaths.V1}/nothing-here", versionCode = "1")

            assertEquals(expected = HttpStatusCode.UpgradeRequired, actual = response.status)
            response.assertEnvelope(code = ErrorCode.UPGRADE_REQUIRED, message = "Upgrade required")
        }

    @Test
    fun `when old versions are refused then they do not use up the product rate limit`() =
        testServer(limit = 1) {
            repeat(2) {
                val refused = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = "1")
                assertEquals(expected = HttpStatusCode.UpgradeRequired, actual = refused.status)
            }

            val response = getWithVersion(path = ApiPaths.product(BARCODE), versionCode = "42")

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        }

    private fun testServer(
        limit: Int = 60,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            module(
                listOf(
                    koinModule {
                        single { MetaConfig(serverVersion = "1.4.0", minSupportedVersionCode = MIN_VERSION_CODE) }
                        single { HttpConfig(productRequestsPerMinutePerIp = limit, behindCloudflare = false) }
                        single<DatabaseHealthCheck> { AlwaysUpDatabaseHealthCheck }
                        single<ProductLookup> { lookup }
                        single { createReportConfig() }
                        single<ReportService> { FakeReportService() }
                    },
                ),
            )
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.getWithVersion(
        path: String,
        versionCode: String,
    ): HttpResponse =
        client.get(path) {
            headers.append(name = ApiHeaders.APP_VERSION_CODE, value = versionCode)
        }

    private suspend fun HttpResponse.assertEnvelope(
        code: ErrorCode,
        message: String,
    ) {
        assertEquals(
            expected = ErrorEnvelope(
                error = ApiError(
                    code = code,
                    message = message,
                    requestId = assertNotNull(headers[ApiHeaders.REQUEST_ID]),
                ),
            ),
            actual = ApiJson.decodeFromString(deserializer = ErrorEnvelope.serializer(), string = bodyAsText()),
        )
    }
}

private class RecordingProductLookup : ProductLookup {
    val barcodes = mutableListOf<String>()

    override suspend fun find(barcode: String): Outcome<LookedUpProduct> {
        barcodes += barcode
        return Outcome.Success(LookedUpProduct(product = minimalProduct(barcode = barcode), isStale = false))
    }
}

private object AlwaysUpDatabaseHealthCheck : DatabaseHealthCheck {
    override suspend fun isUp(): Boolean = true
}
