package app.carbpeek.server.product.openfoodfacts

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class GetProductResponse(
    @SerialName("status") val status: Int? = null,
    @SerialName("product") val product: ApiProduct? = null,
)

@Serializable
internal data class ApiProduct(
    @SerialName("nutriments") val nutriments: ApiNutriments? = null,
    @SerialName("product_name") val productName: String? = null,
    @SerialName("image_url") val frontImage: String? = null,
    @SerialName("brands") val brand: String? = null,
    @SerialName("serving_quantity") val servingQuantity: String? = null,
    @SerialName("categories_tags") val categoriesTags: List<String>? = null,
    @SerialName("ingredients") val ingredients: List<ApiIngredient>? = null,
    @SerialName("ingredients_text") val ingredientsText: String? = null,
    @SerialName("nutriscore_grade") val nutriScoreGrade: String? = null,
    @SerialName("nova_group") val novaGroup: String? = null,
    @SerialName("lang") val language: String? = null,
    @SerialName("code") val code: String? = null,
    @SerialName("countries_tags") val countriesTags: List<String>? = null,
    @SerialName("product_type") val productType: String? = null,
    @SerialName("last_modified_t") val lastModifiedSeconds: Long? = null,
    @SerialName("lc") val languageCode: String? = null,
    @SerialName("images") val images: JsonObject? = null,
    @SerialName("nutrition") val nutrition: ApiNutrition? = null,
)

@Serializable
internal data class ApiIngredient(
    @SerialName("id") val id: String? = null,
    @SerialName("text") val text: String? = null,
    @SerialName("percent") val percent: String? = null,
    @SerialName("is_in_taxonomy") val isInTaxonomy: Int? = null,
    @SerialName("ingredients") val ingredients: List<ApiIngredient>? = null,
)

@Serializable
internal data class ApiNutriments(
    @SerialName("energy-kcal_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val energyPer100g: Double? = null,
    @SerialName("energy-kcal_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val energyPerServing: Double? = null,
    @SerialName("fat_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val fatsPer100g: Double? = null,
    @SerialName("fat_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val fatsPerServing: Double? = null,
    @SerialName("saturated-fat_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val saturatedFatPer100g: Double? = null,
    @SerialName("saturated-fat_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val saturatedFatPerServing: Double? = null,
    @SerialName("carbohydrates_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val carbohydratesPer100g: Double? = null,
    @SerialName("carbohydrates_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val carbohydratesPerServing: Double? = null,
    @SerialName("sugars_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val sugarsPer100g: Double? = null,
    @SerialName("sugars_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val sugarsPerServing: Double? = null,
    @SerialName("proteins_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val proteinsPer100g: Double? = null,
    @SerialName("proteins_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val proteinsPerServing: Double? = null,
    @SerialName("salt_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val saltPer100g: Double? = null,
    @SerialName("salt_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val saltPerServing: Double? = null,
    @SerialName("fiber_100g")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val fibrePer100g: Double? = null,
    @SerialName("fiber_serving")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val fibrePerServing: Double? = null,
) {
    val hasAnyValue: Boolean
        get() = this != ApiNutriments()
}

@Serializable
internal data class ApiNutrition(
    @SerialName("aggregated_set") val aggregatedSet: ApiNutrientSet? = null,
)

@Serializable
internal data class ApiNutrientSet(
    @SerialName("per") val per: String? = null,
    @SerialName("preparation") val preparation: String? = null,
    @SerialName("nutrients") val nutrients: Map<String, ApiNutrient> = emptyMap(),
)

@Serializable
internal data class ApiNutrient(
    @SerialName("value")
    @Serializable(with = BlankAsNullDoubleSerializer::class)
    val value: Double? = null,
    @SerialName("unit") val unit: String? = null,
    @SerialName("source") val source: String? = null,
)
