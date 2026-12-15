package app.carbpeek.carbpeekapi

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.DefaultAppDispatchers
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.model.ProductCategory
import app.carbpeek.feature.product.api.model.Ingredient
import app.carbpeek.feature.product.api.model.NovaGroup
import app.carbpeek.feature.product.api.model.NutriScoreGrade
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.feature.product.api.model.ProductNutriments
import app.carbpeek.shared.contract.ApiHeaders
import app.carbpeek.shared.contract.ProductCategoryCode
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CarbPeekProductSourceTest {

    private val requests = mutableListOf<HttpRequestData>()
    private var handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respondJson(body = MINIMAL_PRODUCT)
    }
    private val engine = MockEngine { request ->
        requests += request
        handler(request)
    }
    private val source = createSource()

    @Test
    fun `when the answer is a full product then every field is mapped`() = runTest {
        respondWith(body = FULL_PRODUCT)

        assertEquals(Outcome.Success(fullProduct), source.getProduct(BARCODE))
    }

    @Test
    fun `when the answer has only a barcode then the other fields are empty`() = runTest {
        val product = successValue(source.getProduct(BARCODE))

        assertEquals(minimalProduct, product)
    }

    @Test
    fun `when the ingredient list is empty then the product has no ingredients`() = runTest {
        respondWith(body = """{"barcode":"$BARCODE","ingredients":[]}""")

        assertNull(successValue(source.getProduct(BARCODE)).ingredients)
    }

    @Test
    fun `when the category the score and the group are unknown then the product is still read`() = runTest {
        respondWith(body = """{"barcode":"$BARCODE","category":"PET_FOOD","nutriScore":"F","novaGroup":9}""")

        assertEquals(minimalProduct, successValue(source.getProduct(BARCODE)))
    }

    @Test
    fun `when the server names any known category then the app has the same one`() {
        val names = ProductCategoryCode.entries.map { it.name } - ProductCategoryCode.UNKNOWN.name

        assertEquals(ProductCategory.entries.map { it.name }, names)
    }

    @Test
    fun `when a 404 carries our not found code then the product is not found`() = runTest {
        respondWith(body = envelope("NOT_FOUND"), status = HttpStatusCode.NotFound)

        assertEquals(Outcome.Failure(AppError.NotFound), source.getProduct(BARCODE))
    }

    @Test
    fun `when a 404 does not carry our not found code then it is an http failure`() = runTest {
        val bodies = listOf("", "not json", "{}", envelope("INTERNAL"), envelope("SOMETHING_NEW"))
        bodies.forEach { body ->
            respondWith(body = body, status = HttpStatusCode.NotFound)

            assertEquals(
                expected = Outcome.Failure(AppError.Http(404)),
                actual = source.getProduct(BARCODE),
                message = body,
            )
        }
    }

    @Test
    fun `when a 404 is a web page then it is an http failure`() = runTest {
        respondWith(body = WEB_PAGE, status = HttpStatusCode.NotFound, contentType = "text/html")

        assertEquals(Outcome.Failure(AppError.Http(404)), source.getProduct(BARCODE))
    }

    @Test
    fun `when the status is another error then it is an http failure with its code`() = runTest {
        listOf(400, 403, 426, 429, 500, 502, 503).forEach { code ->
            respondWith(body = envelope("NOT_FOUND"), status = HttpStatusCode.fromValue(code))

            assertEquals(Outcome.Failure(AppError.Http(code)), source.getProduct(BARCODE))
        }
    }

    @Test
    fun `when a web page comes with status 200 then the lookup fails`() = runTest {
        respondWith(body = WEB_PAGE, contentType = "text/html")

        unknownFailure(source.getProduct(BARCODE))
    }

    @Test
    fun `when the answer is not a product then the lookup fails`() = runTest {
        listOf("", "not json", "{}", """{"barcode":"$BARCODE","novaGroup":"many"}""").forEach { body ->
            respondWith(body = body)

            unknownFailure(source.getProduct(BARCODE))
        }
    }

    @Test
    fun `when the connection fails then the lookup fails with its cause`() = runTest {
        handler = { throw IOException("connection reset") }

        assertIs<IOException>(unknownFailure(source.getProduct(BARCODE)).cause)
    }

    @Test
    fun `when the server never answers then the lookup fails after the request limit`() = runTest {
        handler = { awaitCancellation() }

        val result = createSource(requestTimeout = 100.milliseconds).getProduct(BARCODE)

        assertIs<HttpRequestTimeoutException>(unknownFailure(result).cause)
    }

    @Test
    fun `when the answer stops halfway then the lookup fails after the request limit`() = runTest {
        assertStalledAnswerTimesOut(status = "200 OK")
    }

    @Test
    fun `when an error answer stops halfway then the lookup fails after the request limit`() = runTest {
        assertStalledAnswerTimesOut(status = "404 Not Found")
        assertStalledAnswerTimesOut(status = "503 Service Unavailable")
    }

    @Test
    fun `when no limits are given then the client connects within 2 and answers within 3 seconds`() = runTest {
        source.getProduct(BARCODE)

        val timeouts = assertNotNull(requests.single().getCapabilityOrNull(HttpTimeoutCapability))
        assertEquals(2_000L, timeouts.connectTimeoutMillis)
        assertEquals(3_000L, timeouts.requestTimeoutMillis)
    }

    @Test
    fun `when the lookup is cancelled then the cancellation is passed on`() = runTest {
        val started = CompletableDeferred<Unit>()
        handler = {
            started.complete(Unit)
            awaitCancellation()
        }

        val lookup = async { source.getProduct(BARCODE) }
        started.await()
        lookup.cancel()

        assertFailsWith<CancellationException> { lookup.await() }
    }

    @Test
    fun `when a product is requested then the url is the product path of the server`() = runTest {
        source.getProduct(BARCODE)

        assertEquals("https://server.test/v1/products/$BARCODE", requests.single().url.toString())
    }

    @Test
    fun `when the typed text has special characters then they are encoded`() = runTest {
        source.getProduct("12/3 4?5")

        assertEquals("https://server.test/v1/products/12%2F3%204%3F5", requests.single().url.toString())
    }

    @Test
    fun `when the server address has a port then it is kept`() = runTest {
        createSource(baseUrl = "http://10.0.2.2:8080").getProduct(BARCODE)

        assertEquals("http://10.0.2.2:8080/v1/products/$BARCODE", requests.single().url.toString())
    }

    @Test
    fun `when a product is requested then it carries the version and no id of the phone`() = runTest {
        source.getProduct(BARCODE)

        val headers = requests.single().headers
        assertEquals("205", headers[ApiHeaders.APP_VERSION_CODE])
        assertEquals("CarbPeek/test", headers[HttpHeaders.UserAgent])
        assertNull(headers[ApiHeaders.INSTALL_ID])
        assertEquals(
            setOf(ApiHeaders.APP_VERSION_CODE, HttpHeaders.UserAgent, HttpHeaders.Accept),
            headers.names(),
        )
    }

    private suspend fun TestScope.assertStalledAnswerTimesOut(status: String) {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val connection = async(Dispatchers.IO) {
                server.accept().also { startAnswer(connection = it, status = status) }
            }
            val stallingSource = createSource(
                engine = OkHttp.create(),
                baseUrl = "http://${server.inetAddress.hostAddress}:${server.localPort}",
                requestTimeout = 1.seconds,
            )

            val result = stallingSource.getProduct(BARCODE)

            connection.await().close()
            assertIs<HttpRequestTimeoutException>(unknownFailure(result).cause)
        }
    }

    private fun startAnswer(
        connection: Socket,
        status: String,
    ) {
        connection.getOutputStream().apply {
            write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: 100\r\n\r\n{".toByteArray())
            flush()
        }
    }

    private fun createSource(
        engine: HttpClientEngine = this.engine,
        baseUrl: String = "https://server.test",
        requestTimeout: Duration = 3.seconds,
    ): CarbPeekProductSource =
        CarbPeekProductSource(
            client = createCarbPeekHttpClient(
                engine = engine,
                baseUrl = baseUrl,
                userAgent = "CarbPeek/test",
                appVersionCode = 205,
                requestTimeout = requestTimeout,
            ),
            dispatchers = DefaultAppDispatchers,
        )

    private fun respondWith(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        contentType: String = "application/json",
    ) {
        handler = { respondJson(body = body, status = status, contentType = contentType) }
    }

    private fun MockRequestHandleScope.respondJson(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        contentType: String = "application/json",
    ): HttpResponseData =
        respond(
            content = body,
            status = status,
            headers = headersOf(HttpHeaders.ContentType, contentType),
        )

    private fun successValue(outcome: Outcome<Product>): Product = assertIs<Outcome.Success<Product>>(outcome).value

    private fun unknownFailure(outcome: Outcome<Product>): AppError.Unknown =
        assertIs<AppError.Unknown>(assertIs<Outcome.Failure>(outcome).error)

    private companion object {
        const val BARCODE = "5900951311505"
        const val WEB_PAGE = "<html><body>Please log in</body></html>"
        const val MINIMAL_PRODUCT = """{"barcode":"$BARCODE"}"""
        const val FULL_PRODUCT = """
            {
              "barcode": "$BARCODE",
              "name": "Chocolate bar",
              "brand": "Brand",
              "imageUrl": "https://images.test/front.jpg",
              "servingQuantity": "37.5",
              "category": "CHOCOLATE_AND_BARS",
              "labelLanguage": "pl",
              "ingredientsText": "czekolada (cukier (cukier))",
              "ingredients": [
                {
                  "id": "en:chocolate",
                  "name": "chocolate",
                  "labelName": "czekolada",
                  "declaredPercent": 35.5,
                  "subIngredients": [
                    {
                      "id": "en:sugar",
                      "name": "sugar",
                      "labelName": "cukier",
                      "subIngredients": [
                        {
                          "id": "en:sugar",
                          "name": "sugar",
                          "labelName": "cukier trzcinowy"
                        }
                      ]
                    }
                  ]
                }
              ],
              "nutriScore": "E",
              "novaGroup": 4,
              "nutrients": {
                "per100g": {
                  "energyKcal": 1.0,
                  "fat": 2.0,
                  "saturatedFat": 3.0,
                  "carbohydrates": 4.0,
                  "sugars": 5.0,
                  "fibre": 6.0,
                  "proteins": 7.0,
                  "salt": 8.0
                },
                "perServing": {
                  "energyKcal": 11.0,
                  "fat": 12.0,
                  "saturatedFat": 13.0,
                  "carbohydrates": 14.0,
                  "sugars": 15.0,
                  "fibre": 16.0,
                  "proteins": 17.0,
                  "salt": 18.0
                }
              }
            }
        """

        val fullProduct = Product(
            name = "Chocolate bar",
            barcode = BARCODE,
            brand = "Brand",
            nutriments = ProductNutriments(
                energyPerServing = 11.0,
                energyPer100g = 1.0,
                fatsPerServing = 12.0,
                fatsPer100g = 2.0,
                proteinsPerServing = 17.0,
                proteinsPer100g = 7.0,
                carbohydratesPerServing = 14.0,
                carbohydratesPer100g = 4.0,
                saltPerServing = 18.0,
                saltPer100g = 8.0,
                sugarsPerServing = 15.0,
                sugarsPer100g = 5.0,
                fibrePerServing = 16.0,
                fibrePer100g = 6.0,
            ),
            imageUrl = "https://images.test/front.jpg",
            servingAmount = "37.5",
            category = ProductCategory.CHOCOLATE_AND_BARS,
            ingredients = listOf(
                Ingredient(
                    id = "en:chocolate",
                    name = "chocolate",
                    labelName = "czekolada",
                    declaredPercent = 35.5,
                    subIngredients = listOf(
                        sugar(
                            labelName = "cukier",
                            subIngredients = listOf(
                                sugar(labelName = "cukier trzcinowy", subIngredients = emptyList()),
                            ),
                        ),
                    ),
                ),
            ),
            nutriScore = NutriScoreGrade.E,
            novaGroup = NovaGroup.ULTRA_PROCESSED,
        )

        val minimalProduct = Product(
            name = "",
            barcode = BARCODE,
            brand = "",
            nutriments = ProductNutriments(
                energyPerServing = null,
                energyPer100g = null,
                fatsPerServing = null,
                fatsPer100g = null,
                proteinsPerServing = null,
                proteinsPer100g = null,
                carbohydratesPerServing = null,
                carbohydratesPer100g = null,
                saltPerServing = null,
                saltPer100g = null,
            ),
            imageUrl = null,
            servingAmount = null,
            category = ProductCategory.OTHER,
        )

        fun sugar(
            labelName: String,
            subIngredients: List<Ingredient>,
        ): Ingredient =
            Ingredient(
                id = "en:sugar",
                name = "sugar",
                labelName = labelName,
                declaredPercent = null,
                subIngredients = subIngredients,
            )

        fun envelope(code: String): String = """{"error":{"code":"$code","message":"Message","requestId":"1"}}"""
    }
}
