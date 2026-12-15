package app.carbpeek.feature.product.data

import app.carbpeek.carbpeekapi.CarbPeekProductSource
import app.carbpeek.carbpeekapi.createCarbPeekHttpClient
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.testing.TestAppDispatchers
import app.carbpeek.feature.product.api.ProductNetworkSource
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.openfoodapi.OpenFoodFactsProductSource
import app.carbpeek.openfoodapi.api.OpenFoodFactsApi
import app.carbpeek.openfoodapi.api.createOpenFoodFactsHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SourceParityTest {

    @Test
    fun `when a real product comes from either source then it is the same product`() = runTest {
        fixtures().forEach { fixture ->
            val barcode = fixture.name

            assertEquals(
                expected = productFrom(source = openFoodFacts(fixture), barcode = barcode),
                actual = productFrom(source = server(fixture), barcode = barcode),
                message = barcode,
            )
        }
    }

    private fun fixtures(): List<File> {
        val directory = assertNotNull(javaClass.classLoader?.getResource("parity"), "No parity fixtures found")
        val fixtures = File(directory.toURI()).listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name }
        assertTrue(fixtures.isNotEmpty(), "No parity fixtures found")
        return fixtures
    }

    private suspend fun productFrom(
        source: ProductNetworkSource,
        barcode: String,
    ): Product = assertIs<Outcome.Success<Product>>(source.getProduct(barcode), barcode).value

    private fun TestScope.openFoodFacts(fixture: File): ProductNetworkSource =
        OpenFoodFactsProductSource(
            openFoodFactsApi = OpenFoodFactsApi(
                createOpenFoodFactsHttpClient(
                    engine = engineOf(fixture.resolve("openfoodfacts.json")),
                    appName = "CarbPeek",
                    appVersion = "test",
                    contact = "contact",
                    enableBodyLogging = false,
                ),
            ),
            dispatchers = TestAppDispatchers(testScheduler),
        )

    private fun TestScope.server(fixture: File): ProductNetworkSource =
        CarbPeekProductSource(
            client = createCarbPeekHttpClient(
                engine = engineOf(fixture.resolve("server.json")),
                baseUrl = "https://server.test",
                userAgent = "CarbPeek/test",
                appVersionCode = 1,
            ),
            dispatchers = TestAppDispatchers(testScheduler),
        )

    private fun engineOf(answer: File): MockEngine =
        MockEngine {
            respond(
                content = answer.readText(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
}
