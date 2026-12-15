package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.NutriScore
import app.carbpeek.server.product.Nutrients
import app.carbpeek.server.product.ProductCategory
import app.carbpeek.server.product.noNutrients
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val TUC_IMAGE_PATH = "https://images.openfoodfacts.org/images/products/541/004/106/6005"

class OpenFoodFactsMapperTest {

    private val mustard = ApiIngredient(
        id = "en:mustard",
        text = "mustard",
        isInTaxonomy = 1,
        ingredients = listOf(
            ApiIngredient(id = "en:water", text = "water", isInTaxonomy = 1),
            ApiIngredient(id = "en:salt", text = "salt", isInTaxonomy = 1),
        ),
    )

    private val sugar = ApiIngredient(id = "en:sugar", text = "sugar", isInTaxonomy = 1)

    private val riboflavin = ApiIngredient(
        id = "en:e101",
        text = "Riboflavin",
        isInTaxonomy = 1,
        ingredients = listOf(ApiIngredient(id = "en:e101", text = "E101", isInTaxonomy = 1)),
    )

    private val riboflavinWithSugar = riboflavin.copy(ingredients = riboflavin.ingredients.orEmpty() + sugar)

    private val nutriments = ApiNutriments(
        energyPer100g = 512.0,
        energyPerServing = 206.0,
        fatsPer100g = 30.0,
        fatsPerServing = 15.0,
        saturatedFatPer100g = 14.0,
        saturatedFatPerServing = 7.0,
        carbohydratesPer100g = 44.0,
        carbohydratesPerServing = 22.0,
        sugarsPer100g = 10.0,
        sugarsPerServing = 5.0,
        proteinsPer100g = 20.0,
        proteinsPerServing = 10.0,
        saltPer100g = 3.0,
        saltPerServing = 1.5,
        fibrePer100g = 6.0,
        fibrePerServing = 3.0,
    )

    @Test
    fun `when a flat nutriments value is an empty or blank text then it reads as no value`() {
        val json = "{\"nutriments\": {\"carbohydrates_100g\": \"\", \"sugars_100g\": \" \", \"fat_100g\": 5, " +
            "\"proteins_100g\": \"7.5\", \"salt_100g\": null}}"

        val product = openFoodFactsJson.decodeFromString(ApiProduct.serializer(), json).toProduct(barcode = "04963406")

        assertNull(product.nutrientsPer100g.carbohydrates)
        assertNull(product.nutrientsPer100g.sugars)
        assertNull(product.nutrientsPer100g.salt)
        assertEquals(expected = 5.0, actual = product.nutrientsPer100g.fat)
        assertEquals(expected = 7.5, actual = product.nutrientsPer100g.proteins)
    }

    @Test
    fun `when a product is mapped then its texts and category are kept and the barcode is the asked one`() {
        val apiProduct = ApiProduct(
            productName = "test name",
            frontImage = "test url",
            brand = "test brand",
            servingQuantity = "50",
            categoriesTags = listOf("en:dairies", "en:fermented-milk-products", "en:cheeses"),
            ingredientsText = "milk, salt",
            language = "pl",
        )

        val product = apiProduct.toProduct(barcode = "04963406")

        assertEquals(expected = "04963406", actual = product.barcode)
        assertEquals(expected = "test name", actual = product.name)
        assertEquals(expected = "test url", actual = product.imageUrl)
        assertEquals(expected = "test brand", actual = product.brand)
        assertEquals(expected = "50", actual = product.servingQuantity)
        assertEquals(expected = ProductCategory.CHEESE, actual = product.category)
        assertEquals(expected = "milk, salt", actual = product.ingredientsText)
        assertEquals(expected = "pl", actual = product.labelLanguage)
    }

    @Test
    fun `when nutriments are mapped then per 100 g and per serving go to the matching fields`() {
        val product = ApiProduct(nutriments = nutriments).toProduct(barcode = "04963406")

        assertEquals(
            expected = Nutrients(
                energyKcal = 512.0,
                fat = 30.0,
                saturatedFat = 14.0,
                carbohydrates = 44.0,
                sugars = 10.0,
                fibre = 6.0,
                proteins = 20.0,
                salt = 3.0,
            ),
            actual = product.nutrientsPer100g,
        )
        assertEquals(
            expected = Nutrients(
                energyKcal = 206.0,
                fat = 15.0,
                saturatedFat = 7.0,
                carbohydrates = 22.0,
                sugars = 5.0,
                fibre = 3.0,
                proteins = 10.0,
                salt = 1.5,
            ),
            actual = product.nutrientsPerServing,
        )
    }

    @Test
    fun `when a product has no fields then everything optional is null and the category is other`() {
        val product = ApiProduct().toProduct(barcode = "04963406")

        assertNull(product.name)
        assertNull(product.brand)
        assertNull(product.imageUrl)
        assertNull(product.servingQuantity)
        assertNull(product.labelLanguage)
        assertNull(product.ingredientsText)
        assertNull(product.ingredients)
        assertNull(product.nutriScore)
        assertNull(product.novaGroup)
        assertEquals(expected = ProductCategory.OTHER, actual = product.category)
        assertEquals(expected = noNutrients, actual = product.nutrientsPer100g)
        assertEquals(expected = noNutrients, actual = product.nutrientsPerServing)
    }

    @Test
    fun `when the Nutri-Score is a to e in any case then it is read and anything else is null`() {
        assertEquals(expected = NutriScore.A, actual = nutriScoreOf("A"))
        assertEquals(expected = NutriScore.C, actual = nutriScoreOf("c"))
        assertNull(nutriScoreOf("unknown"))
        assertNull(nutriScoreOf("not-applicable"))
        assertNull(nutriScoreOf(null))
    }

    @Test
    fun `when the NOVA group is 1 to 4 then it is read and anything else is null`() {
        assertEquals(expected = 1, actual = novaGroupOf("1"))
        assertEquals(expected = 4, actual = novaGroupOf("4"))
        assertNull(novaGroupOf("7"))
        assertNull(novaGroupOf("0"))
        assertNull(novaGroupOf("x"))
        assertNull(novaGroupOf(null))
    }

    @Test
    fun `when the ingredient list is empty or textless then it becomes null`() {
        val textless = listOf(ApiIngredient(id = "en:sugar", text = " "))

        assertNull(emptyList<ApiIngredient>().toIngredients(language = "pl", labelText = null))
        assertNull(textless.toIngredients(language = "pl", labelText = null))
    }

    @Test
    fun `when a recognised ingredient is on a foreign label then it gets its English name and keeps the label text`() {
        val chocolate = ApiIngredient(
            id = "en:milk-chocolate",
            text = "czekolada mleczna",
            isInTaxonomy = 1,
            ingredients = listOf(ApiIngredient(id = "en:e322", text = "lecytyny", isInTaxonomy = 1)),
        )

        val ingredient = assertNotNull(
            listOf(chocolate).toIngredients(language = "pl", labelText = "kakao, czekolada mleczna (lecytyny)"),
        ).single()

        assertEquals(expected = "milk chocolate", actual = ingredient.name)
        assertEquals(expected = "czekolada mleczna", actual = ingredient.labelName)
        assertEquals(expected = "E322", actual = ingredient.subIngredients.single().name)
        assertEquals(expected = "lecytyny", actual = ingredient.subIngredients.single().labelName)
    }

    @Test
    fun `when an ingredient is unrecognised or the label is English then it keeps the label text`() {
        val unknown = ApiIngredient(id = "pl:mieszanka-przypraw", text = "mieszanka przypraw", isInTaxonomy = 0)
        val untagged = ApiIngredient(id = "en:spice-mix", text = "przyprawy")
        val english = ApiIngredient(id = "en:e338", text = "phosphoric acid", isInTaxonomy = 1)

        assertEquals(
            expected = listOf("mieszanka przypraw", "przyprawy"),
            actual = listOf(unknown, untagged).toIngredients(language = "pl", labelText = null)?.map { it.name },
        )
        assertEquals(
            expected = "phosphoric acid",
            actual = listOf(english).toIngredients(language = "en", labelText = null)?.single()?.name,
        )
    }

    @Test
    fun `when the label opens a bracket right after the name then nested ingredients are kept`() {
        listOf(
            "canola oil, egg yolk 6,0%, vinegar, mustard (water, salt), sugar",
            "mustard (water, salt)",
            "27% mustard (water, salt), sugar",
            "27,5 % mustard (water, salt), sugar",
            "sugar, (27 %) mustard (water, salt)",
            "sugar, mustard 27% (water, salt)",
            "sugar, mustard (27 %) [water, salt]",
            "sugar, _mustard_* {water, salt}",
            "filling: mustard (water, salt)",
            "sugar, mustard (water, mustard, salt)",
        ).forEach { labelText ->
            assertEquals(
                expected = listOf("water", "salt"),
                actual = nestedNames(ingredient = mustard, labelText = labelText),
                message = labelText,
            )
        }
    }

    @Test
    fun `when the label does not clearly open a bracket after the name then nested ingredients are dropped`() {
        listOf(
            null,
            "",
            "sugar, cream and mustard (water, salt)",
            "crème acidulée et mustard (water, salt)",
            "crème et 27,5% mustard (water, salt)",
            "sugar, mustard: water, salt",
            "sugar, mustard (27%): water, salt",
            "sugar, hot mustard (water, salt)",
            "mustard (water, salt), cream and mustard (pepper)",
        ).forEach { labelText ->
            assertEquals(
                expected = emptyList(),
                actual = nestedNames(ingredient = mustard, labelText = labelText),
                message = labelText,
            )
        }
    }

    @Test
    fun `when one nested ingredient is not in the English taxonomy then all nested ingredients are dropped`() {
        val labelText = "mustard (water, salt)"
        val water = ApiIngredient(id = "en:water", text = "water", isInTaxonomy = 1)

        listOf(
            ApiIngredient(id = "en:salt", text = "salt", isInTaxonomy = 0),
            ApiIngredient(id = "en:salt", text = "salt"),
            ApiIngredient(id = "pl:sól", text = "salt", isInTaxonomy = 1),
            ApiIngredient(text = "salt", isInTaxonomy = 1),
        ).forEach { salt ->
            assertEquals(
                expected = emptyList(),
                actual = nestedNames(
                    ingredient = mustard.copy(ingredients = listOf(water, salt)),
                    labelText = labelText,
                ),
                message = "$salt",
            )
        }
    }

    @Test
    fun `when nested ingredients have nested ingredients then the second level is dropped`() {
        val sauce = ApiIngredient(id = "en:sauce", text = "sauce", isInTaxonomy = 1, ingredients = listOf(mustard))

        val ingredient = assertNotNull(
            listOf(sauce).toIngredients(language = "en", labelText = "sauce (mustard (water, salt))"),
        ).single()

        assertEquals(expected = emptyList(), actual = ingredient.subIngredients.single().subIngredients)
    }

    @Test
    fun `when a nested entry has the id of its parent then it is kept whether the nesting is trusted or not`() {
        listOf(
            "Farbstoff Riboflavin E101",
            "colour: Riboflavin (E101)",
        ).forEach { labelText ->
            assertEquals(
                expected = listOf("E101"),
                actual = nestedNames(ingredient = riboflavin, labelText = labelText),
                message = labelText,
            )
        }
    }

    @Test
    fun `when a nested entry under an untrusted parent has another id then it is still dropped`() {
        assertEquals(
            expected = listOf("E101"),
            actual = nestedNames(ingredient = riboflavinWithSugar, labelText = "Farbstoff Riboflavin E101 sugar"),
        )
    }

    @Test
    fun `when a second level entry has nested entries then only those with its own id are kept`() {
        val icing = ApiIngredient(
            id = "en:icing",
            text = "icing",
            isInTaxonomy = 1,
            ingredients = listOf(riboflavinWithSugar, sugar),
        )

        val ingredient = assertNotNull(
            listOf(icing).toIngredients(language = "en", labelText = "icing (Riboflavin (E101, sugar), sugar)"),
        ).single()

        assertEquals(expected = listOf("Riboflavin", "sugar"), actual = ingredient.subIngredients.map { it.name })
        assertEquals(expected = listOf("E101"), actual = ingredient.subIngredients[0].subIngredients.map { it.name })
        assertEquals(expected = emptyList(), actual = ingredient.subIngredients[1].subIngredients)
    }

    @Test
    fun `when a tag is English then its name has spaces and E-numbers are capitalised`() {
        assertEquals(expected = "soluble corn fiber", actual = englishIngredientNameOf("en:soluble-corn-fiber"))
        assertEquals(expected = "E150d", actual = englishIngredientNameOf("en:e150d"))
        assertNull(englishIngredientNameOf("pl:cukier"))
        assertNull(englishIngredientNameOf("en:"))
    }

    @Test
    fun `when texts contain the character U+0000 then it is removed from every text of the product`() {
        val apiProduct = ApiProduct(
            productName = "Tuc\u0000 Paprika",
            frontImage = "https://images.openfoodfacts.org/x\u0000.jpg",
            brand = "\u0000Tuc",
            servingQuantity = "100\u0000",
            ingredientsText = "Tarwebloem\u0000, zout",
            language = "nl\u0000",
            ingredients = listOf(
                ApiIngredient(id = "en:wheat\u0000-flour", text = "Tarwe\u0000bloem", isInTaxonomy = 1),
                ApiIngredient(id = "nl:zout\u0000", text = "\u0000zout", isInTaxonomy = 0),
            ),
        )

        val product = apiProduct.toProduct(barcode = "5410041066005")

        assertEquals(expected = "Tuc Paprika", actual = product.name)
        assertEquals(expected = "https://images.openfoodfacts.org/x.jpg", actual = product.imageUrl)
        assertEquals(expected = "Tuc", actual = product.brand)
        assertEquals(expected = "100", actual = product.servingQuantity)
        assertEquals(expected = "Tarwebloem, zout", actual = product.ingredientsText)
        assertEquals(expected = "nl", actual = product.labelLanguage)
        assertEquals(
            expected = listOf(
                Triple("en:wheat-flour", "wheat flour", "Tarwebloem"),
                Triple("nl:zout", "zout", "zout"),
            ),
            actual = product.ingredients?.map { Triple(it.id, it.name, it.labelName) },
        )
    }

    @Test
    fun `when an image is built from a language key with U+0000 then the URL has none`() {
        val images = buildJsonObject {
            putJsonObject("selected") {
                putJsonObject("front") {
                    putJsonObject("nl\u0000") { put("rev", "101") }
                }
            }
        }

        val product = ApiProduct(images = images).toProduct(barcode = "5410041066005")

        assertEquals(expected = "$TUC_IMAGE_PATH/front_nl.101.400.jpg", actual = product.imageUrl)
    }

    @Test
    fun `when values are only in the new nutrition data then per 100 g and per serving are read from it`() {
        val product = ApiProduct(
            nutriments = ApiNutriments(),
            servingQuantity = "50",
            nutrition = ApiNutrition(aggregatedSet = asSoldSet(declaredNutrients)),
        ).toProduct(barcode = "5410041066005")

        assertEquals(
            expected = Nutrients(
                energyKcal = 495.0,
                fat = 23.0,
                saturatedFat = 10.0,
                carbohydrates = 63.0,
                sugars = 4.5,
                fibre = 2.5,
                proteins = 7.5,
                salt = 2.0,
            ),
            actual = product.nutrientsPer100g,
        )
        assertEquals(
            expected = Nutrients(
                energyKcal = 248.0,
                fat = 11.5,
                saturatedFat = 5.0,
                carbohydrates = 31.5,
                sugars = 2.25,
                fibre = 1.25,
                proteins = 3.75,
                salt = 1.0,
            ),
            actual = product.nutrientsPerServing,
        )
    }

    @Test
    fun `when the serving quantity is a whole number with a decimal zero then the zero is removed`() {
        listOf("500.0" to "500", "37.5" to "37.5", "45" to "45").forEach { (servingQuantity, expected) ->
            val product = ApiProduct(servingQuantity = servingQuantity).toProduct(barcode = "5410041066005")

            assertEquals(expected = expected, actual = product.servingQuantity)
        }
    }

    @Test
    fun `when per serving values are calculated then they are rounded to 3 significant digits like in the API`() {
        assertEquals(expected = 6.65, actual = energyPerServing(energyPer100g = 12.1, servingQuantity = "55"))
        assertEquals(expected = 244.0, actual = energyPerServing(energyPer100g = 489.0, servingQuantity = "50"))
        assertEquals(expected = 2070.0, actual = energyPerServing(energyPer100g = 414.7, servingQuantity = "500.0"))
    }

    @Test
    fun `when the serving quantity is too large for a number then there are no per serving values`() {
        assertNull(energyPerServing(energyPer100g = 489.0, servingQuantity = "1e999"))
    }

    @Test
    fun `when the serving quantity is missing or not above 0 then the new nutrition data has no per serving values`() {
        listOf(null, "0", "x").forEach { servingQuantity ->
            val product = ApiProduct(
                servingQuantity = servingQuantity,
                nutrition = ApiNutrition(aggregatedSet = asSoldSet(declaredNutrients)),
            ).toProduct(barcode = "5410041066005")

            assertEquals(expected = 63.0, actual = product.nutrientsPer100g.carbohydrates, message = servingQuantity)
            assertEquals(expected = noNutrients, actual = product.nutrientsPerServing, message = servingQuantity)
        }
    }

    @Test
    fun `when a new nutrition value is an estimate or in another unit then it is skipped`() {
        val nutrients = declaredNutrients + mapOf(
            "carbohydrates" to ApiNutrient(value = 63.0, unit = "g", source = "estimate"),
            "salt" to ApiNutrient(value = 2000.0, unit = "mg", source = "packaging"),
            "energy-kcal" to ApiNutrient(value = 2073.0, unit = "kJ", source = "packaging"),
        )

        val product = ApiProduct(
            nutrition = ApiNutrition(aggregatedSet = asSoldSet(nutrients)),
        ).toProduct(barcode = "5410041066005")

        assertNull(product.nutrientsPer100g.carbohydrates)
        assertNull(product.nutrientsPer100g.salt)
        assertNull(product.nutrientsPer100g.energyKcal)
        assertEquals(expected = 23.0, actual = product.nutrientsPer100g.fat)
    }

    @Test
    fun `when the new nutrition data is prepared or not per 100 then it is skipped`() {
        listOf(
            ApiNutrientSet(per = "100g", preparation = "prepared", nutrients = declaredNutrients),
            ApiNutrientSet(per = "serving", preparation = "as_sold", nutrients = declaredNutrients),
            ApiNutrientSet(per = null, preparation = "as_sold", nutrients = declaredNutrients),
        ).forEach { set ->
            val product = ApiProduct(
                servingQuantity = "50",
                nutrition = ApiNutrition(aggregatedSet = set),
            ).toProduct(barcode = "5410041066005")

            assertEquals(expected = noNutrients, actual = product.nutrientsPer100g, message = "$set")
            assertEquals(expected = noNutrients, actual = product.nutrientsPerServing, message = "$set")
        }
    }

    @Test
    fun `when the new nutrition data has no preparation or is per 100 ml then it is read`() {
        listOf(
            ApiNutrientSet(per = "100g", preparation = null, nutrients = declaredNutrients),
            ApiNutrientSet(per = "100ml", preparation = "as_sold", nutrients = declaredNutrients),
        ).forEach { set ->
            val product = ApiProduct(
                nutrition = ApiNutrition(aggregatedSet = set),
            ).toProduct(barcode = "5410041066005")

            assertEquals(expected = 63.0, actual = product.nutrientsPer100g.carbohydrates, message = "$set")
        }
    }

    @Test
    fun `when the flat nutriments have a value then they win over the new nutrition data`() {
        val product = ApiProduct(
            nutriments = nutriments,
            servingQuantity = "50",
            nutrition = ApiNutrition(aggregatedSet = asSoldSet(declaredNutrients)),
        ).toProduct(barcode = "5410041066005")

        assertEquals(expected = 44.0, actual = product.nutrientsPer100g.carbohydrates)
        assertEquals(expected = 22.0, actual = product.nutrientsPerServing.carbohydrates)
    }

    @Test
    fun `when selected front images exist then the order is pl, the product language, en, then alphabetical`() {
        val cases = listOf(
            Triple(listOf("de", "en", "fr", "pl"), "fr", "pl"),
            Triple(listOf("de", "en", "fr"), "fr", "fr"),
            Triple(listOf("de", "en", "nl"), "fr", "en"),
            Triple(listOf("nl", "de"), "fr", "de"),
        )

        cases.forEach { (languages, productLanguage, expected) ->
            val product = ApiProduct(
                language = productLanguage,
                images = selectedFrontImages(languages.associateWith { "12" }),
            ).toProduct(barcode = "5410041066005")

            assertEquals(
                expected = "$TUC_IMAGE_PATH/front_$expected.12.400.jpg",
                actual = product.imageUrl,
                message = "$languages",
            )
        }
    }

    @Test
    fun `when the product language is missing then the label language code is used for the image`() {
        val product = ApiProduct(
            languageCode = "fr",
            images = selectedFrontImages(mapOf("en" to "3", "fr" to "4")),
        ).toProduct(barcode = "5410041066005")

        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_fr.4.400.jpg",
            actual = product.imageUrl,
        )
    }

    @Test
    fun `when the revision is a number then the image uses it`() {
        val images = buildJsonObject {
            putJsonObject("selected") {
                putJsonObject("front") {
                    putJsonObject("de") { put("rev", 122) }
                }
            }
        }

        val product = ApiProduct(images = images).toProduct(barcode = "5410041066005")

        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_de.122.400.jpg",
            actual = product.imageUrl,
        )
    }

    @Test
    fun `when only the old image shape exists then the front image is read from it`() {
        val images = buildJsonObject {
            putJsonObject("front_fr") { put("rev", "4") }
            putJsonObject("ingredients_fr") { put("rev", "7") }
            putJsonObject("1") { put("uploaded_t", 1682726347) }
        }

        val product = ApiProduct(language = "fr", images = images).toProduct(barcode = "0000140323687")

        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/000/014/032/3687/front_fr.4.400.jpg",
            actual = product.imageUrl,
        )
    }

    @Test
    fun `when the barcode is short or long then the image path is padded to 13 digits and split 3, 3, 3, rest`() {
        val images = selectedFrontImages(mapOf("en" to "5"))

        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/000/000/000/1373/front_en.5.400.jpg",
            actual = ApiProduct(images = images).toProduct(barcode = "00001373").imageUrl,
        )
        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/338/703/983/31850/front_en.5.400.jpg",
            actual = ApiProduct(images = images).toProduct(barcode = "33870398331850").imageUrl,
        )
    }

    @Test
    fun `when there is no front image then the image is null`() {
        val images = buildJsonObject {
            putJsonObject("selected") {
                putJsonObject("ingredients") {
                    putJsonObject("en") { put("rev", "3") }
                }
            }
        }

        assertNull(ApiProduct(images = images).toProduct(barcode = "5410041066005").imageUrl)
    }

    @Test
    fun `when the API gives an image URL then it wins over the images`() {
        val product = ApiProduct(
            frontImage = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_nl.101.400.jpg",
            images = selectedFrontImages(mapOf("pl" to "1")),
        ).toProduct(barcode = "5410041066005")

        assertEquals(
            expected = "https://images.openfoodfacts.org/images/products/541/004/106/6005/front_nl.101.400.jpg",
            actual = product.imageUrl,
        )
    }

    private val declaredNutrients = mapOf(
        "energy-kcal" to ApiNutrient(value = 495.0, unit = "kcal", source = "packaging"),
        "fat" to ApiNutrient(value = 23.0, unit = "g", source = "packaging"),
        "saturated-fat" to ApiNutrient(value = 10.0, unit = "g", source = "packaging"),
        "carbohydrates" to ApiNutrient(value = 63.0, unit = "g", source = "packaging"),
        "sugars" to ApiNutrient(value = 4.5, unit = "g", source = "packaging"),
        "fiber" to ApiNutrient(value = 2.5, unit = "g", source = "manufacturer"),
        "proteins" to ApiNutrient(value = 7.5, unit = "g", source = "packaging"),
        "salt" to ApiNutrient(value = 2.0, unit = "g", source = "packaging"),
        "added-sugars" to ApiNutrient(value = 0.0, unit = "g", source = "estimate"),
    )

    private fun asSoldSet(nutrients: Map<String, ApiNutrient>): ApiNutrientSet =
        ApiNutrientSet(per = "100g", preparation = "as_sold", nutrients = nutrients)

    private fun energyPerServing(
        energyPer100g: Double,
        servingQuantity: String,
    ): Double? {
        val energy = ApiNutrient(value = energyPer100g, unit = "kcal", source = "packaging")
        return ApiProduct(
            servingQuantity = servingQuantity,
            nutrition = ApiNutrition(aggregatedSet = asSoldSet(mapOf("energy-kcal" to energy))),
        ).toProduct(barcode = "5410041066005").nutrientsPerServing.energyKcal
    }

    private fun selectedFrontImages(revisions: Map<String, String>): JsonObject =
        buildJsonObject {
            putJsonObject("selected") {
                putJsonObject("front") {
                    revisions.forEach { (language, revision) ->
                        putJsonObject(language) {
                            put("rev", revision)
                            put("imgid", "1")
                        }
                    }
                }
            }
        }

    private fun nestedNames(
        ingredient: ApiIngredient,
        labelText: String?,
    ): List<String> =
        assertNotNull(listOf(ingredient).toIngredients(language = "en", labelText = labelText))
            .single()
            .subIngredients
            .map { it.name }
}
