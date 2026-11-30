package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.IngredientsAnalysis
import app.carbpeek.feature.product.api.model.Ingredient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class RealAdditiveProductsTest {

    @Test
    fun `every real product carries the expected additives in label order`() {
        val expected = mapOf(
            "4056489216162" to listOf("E407"),
            "5900567001746" to listOf("E450", "E451", "E621", "E250"),
            "5908230521508" to listOf("E250"),
            "4056489810803" to listOf("E450", "E407", "E451", "E452", "E621", "E250"),
            "5449000131805" to listOf("E338", "E960c"),
            "3046920022651" to emptyList(),
            "4008400402222" to emptyList(),
        )

        assertEquals(expected.keys, products.keys)
        expected.forEach { (barcode, codes) ->
            assertEquals(codes, codesOf(analyze(barcode)), barcode)
        }
    }

    @Test
    fun `the cordon bleu carries all its additives on the panada`() {
        val ingredients = analyze("4056489810803").ingredients

        assertEquals(
            listOf("E450", "E407", "E451", "E452", "E621", "E250"),
            ingredients[1].additives.map { it.name.eNumber },
        )
        assertEquals(listOf(1), ingredients.indices.filter { ingredients[it].additives.isNotEmpty() })
    }

    private fun analyze(barcode: String): IngredientsAnalysis =
        assertNotNull(IngredientsAnalyzer.analyze(products.getValue(barcode)))

    private fun codesOf(analysis: IngredientsAnalysis): List<String?> =
        analysis.ingredients
            .flatMap { it.additives }
            .map { it.name.eNumber }
            .distinct()

    private companion object {
        fun list(vararg ids: String): List<Ingredient> = ids.map { ingredient(it) }

        val products: Map<String, List<Ingredient>> = mapOf(
            "4056489216162" to listOf(
                ingredient("en:skimmed-milk"),
                ingredient("en:milk-proteins"),
                ingredient("en:cream"),
                ingredient(id = "en:fat-reduced-cocoa-powder", percent = 2.0),
            ) + list(
                "en:modified-starch",
                "en:e407",
                "en:e466",
                "en:natural-flavouring",
                "en:flavouring",
                "en:e950",
                "en:e955",
                "en:lactase",
            ),
            "5900567001746" to listOf(ingredient(id = "en:pork", percent = 71.0)) + list(
                "en:water",
                "en:salt",
                "en:soy-protein",
                "en:modified-starch",
                "en:pork-collagen-protein",
                "en:glucose",
                "en:e450",
                "en:e451",
                "en:e621",
                "en:spice",
                "en:spice-extract",
                "en:e301",
                "en:e250",
            ),
            "5908230521508" to listOf(
                ingredient(id = "en:poultry-meat", sub = list("en:chicken-meat", "en:turkey-meat")),
            ) + list(
                "en:pork-meat",
                "en:pork-fat",
                "en:salt",
                "en:condiment",
                "en:spice-extract",
                "en:pork",
                "en:sugar",
                "en:e301",
                "en:e250",
                "en:casing",
                "en:e401",
                "en:e460",
                "en:e509",
            ),
            "4056489810803" to listOf(
                ingredient(id = "en:chicken-breast", percent = 60.0),
                ingredient(
                    id = "en:panada",
                    percent = 20.0,
                    sub = list("en:wheat-flour", "en:water", "en:starch", "en:salt", "en:yeast") +
                        ingredient(id = "en:condiment", sub = list("en:paprika-powder", "en:turmeric")) +
                        list("en:e412", "en:e450") +
                        ingredient(id = "ro:umplutură", percent = 16.0) +
                        ingredient(id = "en:cheese", percent = 50.0) +
                        ingredient(
                            id = "ro:șuncă fiartă din carne de pui",
                            percent = 50.0,
                            sub = listOf(ingredient(id = "en:chicken-meat", percent = 55.0)) + list(
                                "en:water",
                                "en:starch",
                                "en:salt",
                                "en:pea-fiber",
                                "en:e407",
                                "en:e451",
                                "en:e452",
                                "ro:proteine de soia",
                                "en:flavouring",
                                "en:e621",
                                "en:e621",
                                "en:glucose",
                                "en:e301",
                                "en:maltodextrin",
                                "en:condiment",
                                "ro:proteine de soia hidrolizate",
                                "en:spice-extract",
                                "en:yeast-extract",
                                "en:e250",
                            ),
                        ),
                ),
            ) + list("en:rapeseed-oil", "en:pea-fiber", "en:salt", "en:garlic", "en:e300"),
            "5449000131805" to list(
                "en:carbonated-water",
                "en:e150d",
                "en:e338",
                "en:e951",
                "en:e950",
                "en:e960c",
                "en:natural-flavouring",
                "en:caffeine-flavour",
                "en:e331",
            ),
            "3046920022651" to list("en:cocoa-paste", "en:sugar", "en:cocoa-butter", "en:vanilla"),
            "4008400402222" to list(
                "en:sugar",
                "en:palm-oil",
                "en:hazelnut",
                "en:skimmed-milk-powder",
                "en:fat-reduced-cocoa",
                "en:e322",
                "en:vanillin",
            ),
        )
    }
}
