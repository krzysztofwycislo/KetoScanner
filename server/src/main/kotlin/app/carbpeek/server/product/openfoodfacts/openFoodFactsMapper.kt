package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.product.Ingredient
import app.carbpeek.server.product.NutriScore
import app.carbpeek.server.product.Nutrients
import app.carbpeek.server.product.Product
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val ENGLISH = "en"
private const val NUL = "\u0000"
internal const val ENGLISH_TAG_PREFIX = "en:"
internal const val IN_TAXONOMY = 1
private const val E_NUMBER_PREFIX = "E"
private val E_NUMBER = Regex("e\\d+[a-z]*")
private val NOVA_GROUPS = 1..4
private const val SELECTED = "selected"
private const val FRONT = "front"
private const val OLD_FRONT_PREFIX = "front_"
private const val REVISION = "rev"
private const val IMAGE_BASE_URL = "https://images.openfoodfacts.org/images/products"
private const val IMAGE_SIZE = 400
private const val IMAGE_PATH_DIGITS = 13
private const val AS_SOLD = "as_sold"
private val PER_100 = setOf("100g", "100ml")
private const val ESTIMATE = "estimate"
private const val GRAMS = "g"
private const val KILOCALORIES = "kcal"
private const val ZERO_DECIMAL = ".0"
private val PER_SERVING_PRECISION = MathContext(3, RoundingMode.HALF_EVEN)
private val NO_NUTRIENTS = ApiNutriments().toNutrientsPer100g()

internal fun ApiProduct.toProduct(barcode: String): Product {
    val flatNutriments = nutriments?.takeIf { it.hasAnyValue }
    val nutrientsPer100g = flatNutriments?.toNutrientsPer100g()
        ?: nutrition?.aggregatedSet?.toNutrientsPer100g()
        ?: NO_NUTRIENTS
    return Product(
        barcode = barcode,
        name = productName?.withoutNul(),
        brand = brand?.withoutNul(),
        imageUrl = (frontImage ?: frontImageUrlOf(barcode))?.withoutNul(),
        servingQuantity = servingQuantity?.withoutNul()?.removeSuffix(ZERO_DECIMAL),
        category = productCategoryOf(categoriesTags),
        labelLanguage = language?.withoutNul(),
        ingredientsText = ingredientsText?.withoutNul(),
        ingredients = ingredients?.toIngredients(language = language, labelText = ingredientsText),
        nutriScore = nutriScoreOf(nutriScoreGrade),
        novaGroup = novaGroupOf(novaGroup),
        nutrientsPer100g = nutrientsPer100g,
        nutrientsPerServing = flatNutriments?.toNutrientsPerServing() ?: nutrientsPer100g.perServing(servingQuantity),
    )
}

private fun ApiProduct.frontImageUrlOf(barcode: String): String? {
    val image = selectedFrontImage() ?: oldShapeFrontImage() ?: return null
    return "$IMAGE_BASE_URL/${imagePathOf(barcode)}/${FRONT}_${image.language}.${image.revision}.$IMAGE_SIZE.jpg"
}

private fun ApiProduct.selectedFrontImage(): FrontImage? {
    val fronts = images?.objectAt(SELECTED)?.objectAt(FRONT) ?: return null
    return frontImageIn(languages = fronts.keys) { fronts.objectAt(it) }
}

private fun ApiProduct.oldShapeFrontImage(): FrontImage? {
    val all = images ?: return null
    val languages = all.keys
        .filter { it.startsWith(OLD_FRONT_PREFIX) }
        .map { it.removePrefix(OLD_FRONT_PREFIX) }
        .toSet()
    return frontImageIn(languages = languages) { all.objectAt(OLD_FRONT_PREFIX + it) }
}

private fun ApiProduct.frontImageIn(
    languages: Set<String>,
    imageOf: (String) -> JsonObject?,
): FrontImage? =
    imageLanguageOrder(languages).firstNotNullOfOrNull { candidate ->
        imageOf(candidate)
            ?.get(REVISION)
            ?.let { it as? JsonPrimitive }
            ?.contentOrNull
            ?.takeIf { revision -> revision.isNotEmpty() && revision.all(Char::isDigit) }
            ?.let { revision -> FrontImage(language = candidate, revision = revision) }
    }

private fun ApiProduct.imageLanguageOrder(available: Set<String>): List<String> {
    val preferred = listOfNotNull(PRODUCT_LANGUAGE, language ?: languageCode, ENGLISH)
    return (preferred + available.sorted()).distinct().filter { it in available }
}

private fun JsonObject.objectAt(key: String): JsonObject? = get(key) as? JsonObject

private fun imagePathOf(barcode: String): String {
    val padded = barcode.trimStart('0').padStart(length = IMAGE_PATH_DIGITS, padChar = '0')
    return listOf(
        padded.substring(0, 3),
        padded.substring(3, 6),
        padded.substring(6, 9),
        padded.substring(9),
    ).joinToString(separator = "/")
}

private data class FrontImage(
    val language: String,
    val revision: String,
)

private fun ApiNutrientSet.toNutrientsPer100g(): Nutrients? {
    if ((preparation != null && preparation != AS_SOLD) || per !in PER_100) {
        return null
    }
    return Nutrients(
        energyKcal = declaredValue(name = "energy-kcal", unit = KILOCALORIES),
        fat = declaredValue(name = "fat", unit = GRAMS),
        saturatedFat = declaredValue(name = "saturated-fat", unit = GRAMS),
        carbohydrates = declaredValue(name = "carbohydrates", unit = GRAMS),
        sugars = declaredValue(name = "sugars", unit = GRAMS),
        fibre = declaredValue(name = "fiber", unit = GRAMS),
        proteins = declaredValue(name = "proteins", unit = GRAMS),
        salt = declaredValue(name = "salt", unit = GRAMS),
    )
}

private fun ApiNutrientSet.declaredValue(
    name: String,
    unit: String,
): Double? = nutrients[name]?.takeIf { it.unit == unit && it.source != ESTIMATE }?.value

private fun Nutrients.perServing(servingQuantity: String?): Nutrients {
    val quantity = servingQuantity?.trim()?.toDoubleOrNull()?.takeIf { it > 0 } ?: return NO_NUTRIENTS

    fun Double.scaled(): Double? =
        (this / 100 * quantity)
            .takeIf { it.isFinite() }
            ?.let { BigDecimal(it).round(PER_SERVING_PRECISION).toDouble() }

    return Nutrients(
        energyKcal = energyKcal?.scaled(),
        fat = fat?.scaled(),
        saturatedFat = saturatedFat?.scaled(),
        carbohydrates = carbohydrates?.scaled(),
        sugars = sugars?.scaled(),
        fibre = fibre?.scaled(),
        proteins = proteins?.scaled(),
        salt = salt?.scaled(),
    )
}

internal fun List<ApiIngredient>.toIngredients(
    language: String?,
    labelText: String?,
): List<Ingredient>? =
    this
        .mapNotNull { ingredient ->
            val isTrusted = isNestingTrusted(ingredient = ingredient, labelText = labelText)
            val keptNested = ingredient.ingredients
                .orEmpty()
                .filter { isTrusted || it.hasSameIdAs(ingredient) }
            ingredient.toIngredient(
                language = language,
                subIngredients = keptNested.mapNotNull { it.toNestedIngredient(language) },
            )
        }.takeIf { it.isNotEmpty() }

private fun ApiIngredient.toNestedIngredient(language: String?): Ingredient? =
    toIngredient(
        language = language,
        subIngredients = ingredients
            .orEmpty()
            .filter { it.hasSameIdAs(this) }
            .mapNotNull { it.toIngredient(language = language, subIngredients = emptyList()) },
    )

private fun ApiIngredient.hasSameIdAs(other: ApiIngredient): Boolean = id != null && id == other.id

private fun ApiIngredient.toIngredient(
    language: String?,
    subIngredients: List<Ingredient>,
): Ingredient? {
    val labelName = text?.withoutNul()?.trim()
    val cleanId = id?.withoutNul()
    if (labelName.isNullOrBlank()) {
        return null
    }
    val englishName = cleanId
        ?.let(::englishIngredientNameOf)
        ?.takeIf { language != ENGLISH && isInTaxonomy == IN_TAXONOMY }
    return Ingredient(
        id = cleanId ?: "",
        name = englishName ?: labelName,
        labelName = labelName,
        declaredPercent = percent?.trim()?.toDoubleOrNull(),
        subIngredients = subIngredients,
    )
}

internal fun englishIngredientNameOf(id: String): String? {
    if (!id.startsWith(ENGLISH_TAG_PREFIX)) {
        return null
    }
    val tag = id.removePrefix(ENGLISH_TAG_PREFIX).trim()
    return when {
        tag.isBlank() -> null
        tag.matches(E_NUMBER) -> E_NUMBER_PREFIX + tag.drop(1)
        else -> tag.replace(oldChar = '-', newChar = ' ')
    }
}

internal fun nutriScoreOf(value: String?): NutriScore? =
    NutriScore.entries.firstOrNull { it.name.equals(other = value?.trim(), ignoreCase = true) }

internal fun novaGroupOf(value: String?): Int? = value?.trim()?.toIntOrNull()?.takeIf { it in NOVA_GROUPS }

internal fun ApiNutriments.toNutrientsPer100g(): Nutrients =
    Nutrients(
        energyKcal = energyPer100g,
        fat = fatsPer100g,
        saturatedFat = saturatedFatPer100g,
        carbohydrates = carbohydratesPer100g,
        sugars = sugarsPer100g,
        fibre = fibrePer100g,
        proteins = proteinsPer100g,
        salt = saltPer100g,
    )

internal fun ApiNutriments.toNutrientsPerServing(): Nutrients =
    Nutrients(
        energyKcal = energyPerServing,
        fat = fatsPerServing,
        saturatedFat = saturatedFatPerServing,
        carbohydrates = carbohydratesPerServing,
        sugars = sugarsPerServing,
        fibre = fibrePerServing,
        proteins = proteinsPerServing,
        salt = saltPerServing,
    )

private fun String.withoutNul(): String = replace(oldValue = NUL, newValue = "")
