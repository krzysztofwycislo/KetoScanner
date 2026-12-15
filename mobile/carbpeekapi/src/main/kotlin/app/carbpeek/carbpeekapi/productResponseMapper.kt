package app.carbpeek.carbpeekapi

import app.carbpeek.core.model.ProductCategory
import app.carbpeek.feature.product.api.model.Ingredient
import app.carbpeek.feature.product.api.model.NovaGroup
import app.carbpeek.feature.product.api.model.NutriScoreGrade
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.feature.product.api.model.ProductNutriments
import app.carbpeek.shared.contract.ProductIngredient
import app.carbpeek.shared.contract.ProductNutrients
import app.carbpeek.shared.contract.ProductResponse

internal fun ProductResponse.toProduct(): Product =
    Product(
        name = name ?: "",
        barcode = barcode,
        brand = brand ?: "",
        nutriments = nutrients.toNutriments(),
        imageUrl = imageUrl,
        servingAmount = servingQuantity,
        category = ProductCategory.fromName(category.name),
        ingredients = ingredients?.map(ProductIngredient::toIngredient)?.takeIf { it.isNotEmpty() },
        nutriScore = NutriScoreGrade.entries.firstOrNull { it.name == nutriScore?.name },
        novaGroup = NovaGroup.fromNumber(novaGroup),
    )

private fun ProductNutrients.toNutriments(): ProductNutriments =
    ProductNutriments(
        energyPerServing = perServing.energyKcal,
        energyPer100g = per100g.energyKcal,
        fatsPerServing = perServing.fat,
        fatsPer100g = per100g.fat,
        proteinsPerServing = perServing.proteins,
        proteinsPer100g = per100g.proteins,
        carbohydratesPerServing = perServing.carbohydrates,
        carbohydratesPer100g = per100g.carbohydrates,
        saltPerServing = perServing.salt,
        saltPer100g = per100g.salt,
        sugarsPerServing = perServing.sugars,
        sugarsPer100g = per100g.sugars,
        fibrePerServing = perServing.fibre,
        fibrePer100g = per100g.fibre,
    )

private fun ProductIngredient.toIngredient(): Ingredient =
    Ingredient(
        id = id,
        name = name,
        labelName = labelName,
        declaredPercent = declaredPercent,
        subIngredients = subIngredients.map(ProductIngredient::toIngredient),
    )
