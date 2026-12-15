package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.http.toResponse
import app.carbpeek.shared.contract.ApiJson
import app.carbpeek.shared.contract.ProductResponse
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SourceParityTest {

    @Test
    fun `when a real product comes from the export then the answer is the expected one`() {
        fixtures().forEach { fixture ->
            val product = assertNotNull(parseExportLine(fixture.resolve("export.json").readText()))

            assertEquals(
                expected = expectedResponse(fixture),
                actual = responseOf(product = product, barcode = fixture.name),
                message = fixture.name,
            )
        }
    }

    @Test
    fun `when a real product comes from the API then the answer is the expected one`() {
        fixtures().forEach { fixture ->
            val answer = openFoodFactsJson.decodeFromString<GetProductResponse>(
                fixture.resolve("openfoodfacts.json").readText(),
            )

            assertEquals(
                expected = expectedResponse(fixture),
                actual = responseOf(product = assertNotNull(answer.product), barcode = fixture.name),
                message = fixture.name,
            )
        }
    }

    private fun fixtures(): List<File> {
        val directory = assertNotNull(javaClass.classLoader.getResource("parity"), "No parity fixtures found")
        val fixtures = File(directory.toURI()).listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name }
        assertTrue(fixtures.isNotEmpty(), "No parity fixtures found")
        return fixtures
    }

    private fun expectedResponse(fixture: File): ProductResponse =
        ApiJson.decodeFromString<ProductResponse>(fixture.resolve("server.json").readText())

    private fun responseOf(
        product: ApiProduct,
        barcode: String,
    ): ProductResponse = product.toProduct(barcode).toResponse()
}
