package app.carbpeek.feature.product.data

import app.carbpeek.core.common.AppError
import app.carbpeek.core.common.Outcome
import app.carbpeek.core.model.ProductCategory
import app.carbpeek.core.testing.FakeAppLogger
import app.carbpeek.feature.product.api.ProductNetworkSource
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.feature.product.api.model.ProductNutriments
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerFirstProductSourceTest {

    private val server = FakeSource(Outcome.Success(serverProduct))
    private val openFoodFacts = FakeSource(Outcome.Success(openFoodFactsProduct))
    private val logger = FakeAppLogger()
    private val source = ServerFirstProductSource(
        server = server,
        openFoodFacts = openFoodFacts,
        logger = logger,
    )

    @Test
    fun `when the server has the product then Open Food Facts is not asked`() = runTest {
        val result = source.getProduct(BARCODE)

        assertEquals(Outcome.Success(serverProduct), result)
        assertEquals(listOf(BARCODE), server.requests)
        assertTrue(openFoodFacts.requests.isEmpty())
        assertTrue(logger.entries.isEmpty())
    }

    @Test
    fun `when the server does not know the product then Open Food Facts is not asked`() = runTest {
        server.answer = Outcome.Failure(AppError.NotFound)

        val result = source.getProduct(BARCODE)

        assertEquals(Outcome.Failure(AppError.NotFound), result)
        assertTrue(openFoodFacts.requests.isEmpty())
        assertTrue(logger.entries.isEmpty())
    }

    @Test
    fun `when the server fails then the product comes from Open Food Facts`() = runTest {
        serverFailures.forEach { error ->
            server.answer = Outcome.Failure(error)
            openFoodFacts.requests.clear()

            val result = source.getProduct(BARCODE)

            assertEquals(expected = Outcome.Success(openFoodFactsProduct), actual = result, message = "$error")
            assertEquals(expected = listOf(BARCODE), actual = openFoodFacts.requests, message = "$error")
        }
    }

    @Test
    fun `when both sources fail then the error of Open Food Facts is returned`() = runTest {
        server.answer = Outcome.Failure(AppError.Http(503))
        openFoodFacts.answer = Outcome.Failure(AppError.Network)

        val result = source.getProduct(BARCODE)

        assertEquals(Outcome.Failure(AppError.Network), result)
        assertEquals(listOf(BARCODE), openFoodFacts.requests)
    }

    @Test
    fun `when the server answers with an error status then one warning names it`() = runTest {
        server.answer = Outcome.Failure(AppError.Http(503))

        source.getProduct(BARCODE)

        val entry = logger.entries.single()
        assertEquals(FakeAppLogger.Level.Warn, entry.level)
        assertTrue("503" in entry.message)
    }

    @Test
    fun `when the request fails then the warning names the error without the barcode`() = runTest {
        server.answer = Outcome.Failure(AppError.Unknown(IllegalStateException("timeout for /v1/products/$BARCODE")))

        source.getProduct(BARCODE)

        val entry = logger.entries.single()
        assertEquals(FakeAppLogger.Level.Warn, entry.level)
        assertTrue("IllegalStateException" in entry.message)
        assertFalse(BARCODE in entry.message)
    }

    private class FakeSource(var answer: Outcome<Product>) : ProductNetworkSource {

        val requests = mutableListOf<String>()

        override suspend fun getProduct(barcode: String): Outcome<Product> {
            requests += barcode
            return answer
        }
    }

    private companion object {
        const val BARCODE = "5900951311505"

        val serverProduct = product(name = "From the server")
        val openFoodFactsProduct = product(name = "From Open Food Facts")

        val serverFailures = listOf(
            AppError.Network,
            AppError.Timeout,
            AppError.Parsing,
            AppError.Storage,
            AppError.Http(400),
            AppError.Http(403),
            AppError.Http(404),
            AppError.Http(426),
            AppError.Http(429),
            AppError.Http(500),
            AppError.Http(503),
            AppError.Unknown(IllegalStateException("broken")),
        )

        fun product(name: String): Product =
            Product(
                name = name,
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
    }
}
