package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.noNutrients
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenFoodFactsSelectionTest {

    private val lines = readSample()
    private val fatValuePattern = Regex("(?<=\"fat\": \\{[^}]{0,80})\"value\": 23\\b")

    @Test
    fun `when real export lines are parsed then every line decodes and unknown fields are ignored`() {
        val products = lines.map(::parseExportLine)

        assertEquals(
            expected = listOf(
                "0000101209159",
                "0000105000011",
                "0000105000042",
                "0000140323687",
                "00001373",
                "5410041066005",
                "33870398331850",
            ),
            actual = products.map { it?.code },
        )
    }

    @Test
    fun `when numbers stand where the mapping expects text then they decode`() {
        val product = assertNotNull(parseExportLine(lineOf("5410041066005")))

        assertEquals(expected = "4", actual = product.novaGroup)
        assertEquals(expected = "100.0", actual = product.servingQuantity)
        assertEquals(expected = "22", actual = product.ingredients?.get(1)?.percent)
        assertEquals(expected = 1795675385L, actual = product.lastModifiedSeconds)
        assertEquals(expected = "45", actual = parseExportLine(lineOf("0000105000042"))?.servingQuantity)
    }

    @Test
    fun `when a real line with only the new nutrition data is mapped then it has macros and an image`() {
        val product = assertNotNull(parseExportLine(lineOf("5410041066005"))).toProduct(barcode = "5410041066005")

        assertEquals(expected = 4, actual = product.novaGroup)
        assertEquals(expected = 22.0, actual = product.ingredients?.get(1)?.declaredPercent)
        assertEquals(expected = 63.0, actual = product.nutrientsPer100g.carbohydrates)
        assertEquals(expected = 23.0, actual = product.nutrientsPer100g.fat)
        assertEquals(expected = 7.8, actual = product.nutrientsPer100g.proteins)
        assertEquals(expected = 495.0, actual = product.nutrientsPer100g.energyKcal)
        assertEquals(expected = 63.0, actual = product.nutrientsPerServing.carbohydrates)
        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_nl.101.400.jpg",
            actual = product.imageUrl,
        )
    }

    @Test
    fun `when a real line has only estimated values then it has no nutrients`() {
        val product = assertNotNull(parseExportLine(lineOf("00001373"))).toProduct(barcode = "00001373")

        assertEquals(expected = noNutrients, actual = product.nutrientsPer100g)
        assertFalse(product.nutrientsPer100g.hasMacros)
    }

    @Test
    fun `when a line is broken then it gives null`() {
        listOf(
            "",
            "not json",
            "{\"code\": \"5410041066005\", \"countries_tags\": ",
            "{\"code\": \"5410041066005\", \"last_modified_t\": \"yesterday\"}",
        ).forEach { line ->
            assertNull(parseExportLine(line), message = line)
        }
    }

    @Test
    fun `when a line is broken then the reason is reported without the content of the line`() {
        val reasons = mutableListOf<String>()
        val line = "{\"code\": \"5410041066005\", \"product_name\": \"secret name\", " +
            "\"last_modified_t\": \"yesterday\"}"

        val product = parseExportLine(line) { reasons += it }

        assertNull(product)
        val reason = reasons.single()
        assertTrue(actual = reason.startsWith("kotlinx.serialization."), message = reason)
        assertFalse(actual = "secret name" in reason, message = reason)
        assertFalse(actual = "5410041066005" in reason, message = reason)
    }

    @Test
    fun `when a line is broken then the reason names the JSON path`() {
        val reasons = mutableListOf<String>()

        parseExportLine("{\"code\": \"5410041066005\", \"last_modified_t\": \"yesterday\"}") { reasons += it }

        val reason = reasons.single()
        assertTrue(actual = reason.endsWith(" at path \$.last_modified_t"), message = reason)
        assertFalse(actual = "yesterday" in reason, message = reason)
    }

    @Test
    fun `when an aggregated nutrient value is an empty text then that nutrient has no value and the others stay`() {
        val line = lineOf("5410041066005").replace(fatValuePattern) { "\"value\": \"\"" }

        val product = assertNotNull(parseExportLine(line))

        val nutrients = assertNotNull(product.nutrition?.aggregatedSet?.nutrients)
        assertNull(nutrients["fat"]?.value)
        assertEquals(expected = 63.0, actual = nutrients["carbohydrates"]?.value)
        assertNull(product.toProduct(barcode = "5410041066005").nutrientsPer100g.fat)
    }

    @Test
    fun `when an aggregated nutrient value is no number then the line is malformed and the reason holds no value`() {
        val reasons = mutableListOf<String>()
        val line = lineOf("5410041066005").replace(fatValuePattern) { "\"value\": \"12,5\"" }

        val product = parseExportLine(line) { reasons += it }

        assertNull(product)
        val reason = reasons.single()
        assertTrue(actual = reason.startsWith("kotlinx.serialization."), message = reason)
        listOf("12,5", "Tuc", "5410041066005").forEach { value ->
            assertFalse(actual = value in reason, message = reason)
        }
    }

    @Test
    fun `when an export line contains an escaped U+0000 then the mapped product has none in any text`() {
        val line = lineOf("5410041066005")
            .replace("\"brands\": \"Tuc\"", "\"brands\": \"Tuc\\u0000\"")
            .replace("\"text\": \"zonnebloemolie\"", "\"text\": \"zonnebloem\\u0000olie\"")
            .replace("\"ingredients_text\": \"_Tarwebloem_", "\"ingredients_text\": \"_Tarwe\\u0000bloem_")

        val product = assertNotNull(parseExportLine(line)).toProduct(barcode = "5410041066005")

        assertEquals(expected = "Tuc", actual = product.brand)
        assertEquals(expected = "zonnebloemolie", actual = product.ingredients?.get(1)?.labelName)
        assertTrue(product.ingredientsText.orEmpty().startsWith("_Tarwebloem_"))
        assertEquals(expected = 3, actual = line.split("\\u0000").size - 1)
    }

    @Test
    fun `when a line is fine then no reason is reported`() {
        val reasons = mutableListOf<String>()

        parseExportLine(lineOf("5410041066005")) { reasons += it }

        assertEquals(expected = emptyList(), actual = reasons)
    }

    @Test
    fun `when a product is tagged with an EU country or the European Union then it is sold in the EU`() {
        val soldInEu = lines.mapNotNull(::parseExportLine).filter { it.isSoldInEu }.map { it.code }

        assertEquals(expected = listOf("0000101209159", "0000140323687", "5410041066005"), actual = soldInEu)
        assertTrue(ApiProduct(countriesTags = listOf("en:world", "en:european-union")).isSoldInEu)
        assertFalse(ApiProduct(countriesTags = listOf("en:united-states")).isSoldInEu)
        assertFalse(ApiProduct(countriesTags = listOf("en:guadeloupe")).isSoldInEu)
        assertFalse(ApiProduct().isSoldInEu)
    }

    @Test
    fun `when the product type is food or missing then it is food and anything else is not`() {
        assertTrue(ApiProduct(productType = "food").isFood)
        assertTrue(ApiProduct().isFood)
        assertFalse(ApiProduct(productType = "beauty").isFood)
        assertFalse(ApiProduct(productType = "petfood").isFood)
    }

    private fun lineOf(code: String): String = lines.single { "\"code\": \"$code\"" in it }

    private fun readSample(): List<String> {
        val resource = checkNotNull(javaClass.classLoader.getResource("openfoodfacts/export_sample.jsonl"))
        return resource.readText().lines().filter { it.isNotBlank() }
    }
}
