package app.carbpeek.server.product

import app.carbpeek.server.db.generated.products.tables.records.ProductRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jooq.JSONB
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.time.Instant
import kotlin.time.toJavaInstant

internal fun Product.toRecord(fetchedAt: Instant): ProductRecord =
    ProductRecord(
        barcode = barcode,
        name = name,
        brand = brand,
        imageUrl = imageUrl,
        servingQuantity = servingQuantity,
        category = category.name,
        labelLanguage = labelLanguage,
        ingredientsText = ingredientsText,
        ingredients = ingredients?.toJsonb(),
        nutriScore = nutriScore?.name,
        novaGroup = novaGroup?.toShort(),
        energyKcalPer_100g = nutrientsPer100g.energyKcal,
        energyKcalPerServing = nutrientsPerServing.energyKcal,
        fatPer_100g = nutrientsPer100g.fat,
        fatPerServing = nutrientsPerServing.fat,
        saturatedFatPer_100g = nutrientsPer100g.saturatedFat,
        saturatedFatPerServing = nutrientsPerServing.saturatedFat,
        carbohydratesPer_100g = nutrientsPer100g.carbohydrates,
        carbohydratesPerServing = nutrientsPerServing.carbohydrates,
        sugarsPer_100g = nutrientsPer100g.sugars,
        sugarsPerServing = nutrientsPerServing.sugars,
        fibrePer_100g = nutrientsPer100g.fibre,
        fibrePerServing = nutrientsPerServing.fibre,
        proteinsPer_100g = nutrientsPer100g.proteins,
        proteinsPerServing = nutrientsPerServing.proteins,
        saltPer_100g = nutrientsPer100g.salt,
        saltPerServing = nutrientsPerServing.salt,
        fetchedAt = fetchedAt.toOffsetDateTime(),
    )

internal fun ProductRecord.toProduct(): Product =
    Product(
        barcode = checkNotNull(barcode),
        name = name,
        brand = brand,
        imageUrl = imageUrl,
        servingQuantity = servingQuantity,
        category = ProductCategory.entries.firstOrNull { it.name == category } ?: ProductCategory.OTHER,
        labelLanguage = labelLanguage,
        ingredientsText = ingredientsText,
        ingredients = ingredients?.toIngredients(),
        nutriScore = NutriScore.entries.firstOrNull { it.name == nutriScore },
        novaGroup = novaGroup?.toInt(),
        nutrientsPer100g = Nutrients(
            energyKcal = energyKcalPer_100g,
            fat = fatPer_100g,
            saturatedFat = saturatedFatPer_100g,
            carbohydrates = carbohydratesPer_100g,
            sugars = sugarsPer_100g,
            fibre = fibrePer_100g,
            proteins = proteinsPer_100g,
            salt = saltPer_100g,
        ),
        nutrientsPerServing = Nutrients(
            energyKcal = energyKcalPerServing,
            fat = fatPerServing,
            saturatedFat = saturatedFatPerServing,
            carbohydrates = carbohydratesPerServing,
            sugars = sugarsPerServing,
            fibre = fibrePerServing,
            proteins = proteinsPerServing,
            salt = saltPerServing,
        ),
    )

internal fun Instant.toOffsetDateTime(): OffsetDateTime = toJavaInstant().atOffset(ZoneOffset.UTC)

@Serializable
internal data class StoredIngredient(
    val id: String,
    val name: String,
    val labelName: String,
    val declaredPercent: Double? = null,
    val subIngredients: List<StoredIngredient> = emptyList(),
)

private val storageJson = Json { ignoreUnknownKeys = true }

internal fun List<Ingredient>.toJsonb(): JSONB =
    JSONB.valueOf(
        storageJson.encodeToString(
            serializer = ListSerializer(StoredIngredient.serializer()),
            value = map(Ingredient::toStored),
        ),
    )

internal fun JSONB.toIngredients(): List<Ingredient> =
    storageJson
        .decodeFromString(
            deserializer = ListSerializer(StoredIngredient.serializer()),
            string = data(),
        ).map(StoredIngredient::toIngredient)

internal fun Ingredient.toStored(): StoredIngredient =
    StoredIngredient(
        id = id,
        name = name,
        labelName = labelName,
        declaredPercent = declaredPercent,
        subIngredients = subIngredients.map(Ingredient::toStored),
    )

internal fun StoredIngredient.toIngredient(): Ingredient =
    Ingredient(
        id = id,
        name = name,
        labelName = labelName,
        declaredPercent = declaredPercent,
        subIngredients = subIngredients.map(StoredIngredient::toIngredient),
    )
