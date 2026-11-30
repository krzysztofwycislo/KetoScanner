package app.carbpeek.server.product.importer

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.db.PostgresTestDatabase
import app.carbpeek.server.db.generated.products.tables.references.IMPORT_RUN
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT
import app.carbpeek.server.db.generated.products.tables.references.PRODUCT_MISSING
import app.carbpeek.server.product.JooqProductRepository
import app.carbpeek.server.product.Nutrients
import app.carbpeek.server.product.Product
import app.carbpeek.server.product.ProductCategory
import app.carbpeek.server.product.StoredLookup
import app.carbpeek.server.product.openfoodfacts.parseExportLine
import app.carbpeek.server.product.openfoodfacts.toProduct
import app.carbpeek.server.product.toProduct
import kotlinx.coroutines.runBlocking
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.time.toJavaInstant

private const val BARCODE = "5410041066005"

class JooqImportRepositoryTest {

    private val database = PostgresTestDatabase.database
    private val repository = JooqImportRepository(database)
    private val productRepository = JooqProductRepository(database)
    private val importedAt = Instant.parse("2026-11-26T12:00:00Z")
    private val modifiedAt = Instant.parse("2026-11-26T06:43:05Z")

    @BeforeTest
    fun setUp() =
        runBlocking {
            PostgresTestDatabase.clean()
        }

    @Test
    fun `when a new product is saved then it reads back as imported with its last change`() =
        runBlocking {
            val product = createProduct(name = "Tuc")

            val saved = repository.save(products = listOf(imported(product, modifiedAt)), importedAt = importedAt)

            val record = assertNotNull(database.transaction { fetchOne(PRODUCT, PRODUCT.BARCODE.eq(BARCODE)) })
            assertEquals(expected = 1, actual = saved)
            assertEquals(expected = importedAt.toJavaInstant(), actual = record.importedAt?.toInstant())
            assertEquals(expected = modifiedAt.toJavaInstant(), actual = record.sourceModifiedAt?.toInstant())
            assertEquals(
                expected = Outcome.Success(
                    StoredLookup.Found(product = product, fetchedAt = importedAt, isImported = true),
                ),
                actual = productRepository.find(BARCODE),
            )
        }

    @Test
    fun `when an export line contains U+0000 in its texts then the import and a live save both store it`() =
        runBlocking {
            val line = "{\"code\": \"$BARCODE\", \"product_name\": \"Tuc\\u0000\", \"brands\": \"T\\u0000uc\", " +
                "\"ingredients_text\": \"zout\\u0000\", \"countries_tags\": [\"en:france\"], " +
                "\"ingredients\": [{\"id\": \"en:salt\\u0000\", \"text\": \"zo\\u0000ut\", \"is_in_taxonomy\": 1}]}"
            val product = assertNotNull(parseExportLine(line)).toProduct(barcode = BARCODE)

            val saved = repository.save(products = listOf(imported(product, modifiedAt)), importedAt = importedAt)
            val liveSaved = productRepository.saveFound(
                product = product.copy(barcode = "00001373"),
                fetchedAt = importedAt,
            )

            val stored = assertNotNull(database.transaction { fetchOne(PRODUCT, PRODUCT.BARCODE.eq(BARCODE)) })
            assertEquals(expected = 1, actual = saved)
            assertEquals(expected = Outcome.Success(Unit), actual = liveSaved)
            assertEquals(expected = "Tuc", actual = stored.name)
            assertEquals(expected = "Tuc", actual = stored.brand)
            assertEquals(expected = "zout", actual = stored.ingredientsText)
            assertEquals(
                expected = listOf("en:salt" to "zout"),
                actual = stored.toProduct().ingredients?.map { it.id to it.labelName },
            )
        }

    @Test
    fun `when a live row is stored then an import replaces it`() =
        runBlocking {
            productRepository.saveFound(product = createProduct(name = "live"), fetchedAt = importedAt + 1.days)

            val saved = saveProduct(name = "imported", sourceModifiedAt = modifiedAt - 300.days)

            assertEquals(expected = 1, actual = saved)
            assertEquals(expected = "imported", actual = storedName())
        }

    @Test
    fun `when the incoming last change is older than the stored one then the row stays, an equal one replaces it`() =
        runBlocking {
            saveProduct(name = "first", sourceModifiedAt = modifiedAt)

            val older = saveProduct(name = "older", sourceModifiedAt = modifiedAt - 1.days)
            val olderName = storedName()
            val equal = saveProduct(name = "equal", sourceModifiedAt = modifiedAt)

            assertEquals(expected = 0, actual = older)
            assertEquals(expected = "first", actual = olderName)
            assertEquals(expected = 1, actual = equal)
            assertEquals(expected = "equal", actual = storedName())
        }

    @Test
    fun `when a stored row is replaced then created_at stays`() =
        runBlocking {
            val createdAt = OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC)
            saveProduct(name = "first", sourceModifiedAt = modifiedAt)
            database.transaction { update(PRODUCT).set(PRODUCT.CREATED_AT, createdAt).execute() }

            saveProduct(name = "second", sourceModifiedAt = modifiedAt + 1.days, at = importedAt + 1.days)

            val record = assertNotNull(database.transaction { fetchOne(PRODUCT, PRODUCT.BARCODE.eq(BARCODE)) })
            assertEquals(expected = "second", actual = record.name)
            assertEquals(expected = (importedAt + 1.days).toJavaInstant(), actual = record.importedAt?.toInstant())
            assertEquals(expected = createdAt.toInstant(), actual = record.createdAt?.toInstant())
        }

    @Test
    fun `when products are saved then only their barcodes leave the missing products`() =
        runBlocking {
            productRepository.saveMissing(barcode = BARCODE, checkedAt = importedAt)
            productRepository.saveMissing(barcode = "00001373", checkedAt = importedAt)

            saveProduct(name = "Tuc", sourceModifiedAt = modifiedAt)

            val missing = database.transaction { fetch(PRODUCT_MISSING).map { it.barcode } }
            assertEquals(expected = listOf("00001373"), actual = missing)
        }

    @Test
    fun `when known barcodes are asked then only those in the products or the missing products come back`() =
        runBlocking {
            productRepository.saveFound(product = createProduct(name = "Tuc"), fetchedAt = importedAt)
            productRepository.saveMissing(barcode = "00001373", checkedAt = importedAt)

            val known = repository.findKnown(listOf(BARCODE, "00001373", "0000105000011"))

            assertEquals(expected = setOf(BARCODE, "00001373"), actual = known)
            assertEquals(expected = emptySet(), actual = repository.findKnown(emptyList()))
        }

    @Test
    fun `when 1000 products are saved in one call then all are stored`() =
        runBlocking {
            val products = List(1_000) { index ->
                imported(createProduct(name = "p$index", barcode = (4_000_000_000_000L + index).toString()), modifiedAt)
            }

            val saved = repository.save(products = products, importedAt = importedAt)

            assertEquals(expected = 1_000, actual = saved)
            assertEquals(expected = 1_000, actual = database.transaction { fetchCount(PRODUCT) })
        }

    @Test
    fun `when a run is started and finished then it reads back as running and then with its result`() =
        runBlocking {
            val runId = repository.startRun(
                kind = ImportKind.FULL,
                source = "https://example.org/dump.gz",
                startedAt = importedAt,
            )
            val running = database.transaction { fetchOne(IMPORT_RUN, IMPORT_RUN.ID.eq(runId)) }
            val counts = ImportCounts(
                linesRead = 9,
                malformed = 1,
                notFood = 1,
                invalidBarcode = 1,
                outsideMarket = 1,
                duplicates = 1,
                selected = 4,
                selectedWithMacros = 3,
                saved = 2,
            )

            repository.finishFailed(
                runId = runId,
                result = ImportRunResult(
                    finishedAt = importedAt + 1.days,
                    version = "Thu, 26 Nov 2026 05:41:49 GMT",
                    counts = counts,
                ),
                failure = "java.io.EOFException",
            )

            val finished = assertNotNull(database.transaction { fetchOne(IMPORT_RUN, IMPORT_RUN.ID.eq(runId)) })
            assertEquals(expected = "RUNNING", actual = running?.status)
            assertEquals(expected = 0L, actual = running?.linesRead)
            assertEquals(expected = "FULL", actual = finished.kind)
            assertEquals(expected = "https://example.org/dump.gz", actual = finished.source)
            assertEquals(expected = "FAILED", actual = finished.status)
            assertEquals(expected = importedAt.toJavaInstant(), actual = finished.startedAt?.toInstant())
            assertEquals(expected = (importedAt + 1.days).toJavaInstant(), actual = finished.finishedAt?.toInstant())
            assertEquals(expected = "Thu, 26 Nov 2026 05:41:49 GMT", actual = finished.sourceVersion)
            assertEquals(expected = "java.io.EOFException", actual = finished.failure)
            assertEquals(
                expected = listOf(9L, 1L, 1L, 1L, 1L, 1L, 4L, 3L, 2L),
                actual = listOf(
                    finished.linesRead,
                    finished.malformed,
                    finished.notFood,
                    finished.invalidBarcode,
                    finished.outsideMarket,
                    finished.duplicates,
                    finished.selected,
                    finished.selectedWithMacros,
                    finished.saved,
                ),
            )
        }

    private suspend fun saveProduct(
        name: String,
        sourceModifiedAt: Instant,
        at: Instant = importedAt,
    ): Int = repository.save(products = listOf(imported(createProduct(name = name), sourceModifiedAt)), importedAt = at)

    private suspend fun storedName(): String? =
        database.transaction { fetchOne(PRODUCT, PRODUCT.BARCODE.eq(BARCODE))?.name }

    private fun imported(
        product: Product,
        sourceModifiedAt: Instant,
    ): ImportedProduct = ImportedProduct(product = product, sourceModifiedAt = sourceModifiedAt)

    private fun createProduct(
        name: String,
        barcode: String = BARCODE,
    ): Product =
        Product(
            barcode = barcode,
            name = name,
            brand = "Tuc",
            imageUrl = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_nl.101.400.jpg",
            servingQuantity = "100.0",
            category = ProductCategory.BISCUITS,
            labelLanguage = "nl",
            ingredientsText = "Tarwebloem",
            ingredients = null,
            nutriScore = null,
            novaGroup = 4,
            nutrientsPer100g = Nutrients(
                energyKcal = 495.0,
                fat = 23.0,
                saturatedFat = 10.0,
                carbohydrates = 63.0,
                sugars = 4.8,
                fibre = 2.5,
                proteins = 7.8,
                salt = 2.1,
            ),
            nutrientsPerServing = Nutrients(
                energyKcal = null,
                fat = null,
                saturatedFat = null,
                carbohydrates = null,
                sugars = null,
                fibre = null,
                proteins = null,
                salt = null,
            ),
        )
}
