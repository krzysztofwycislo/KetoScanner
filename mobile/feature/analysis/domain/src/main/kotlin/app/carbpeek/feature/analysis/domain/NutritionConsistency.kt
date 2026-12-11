package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.IngredientKind
import app.carbpeek.feature.product.api.model.Ingredient
import app.carbpeek.feature.product.api.model.Product
import kotlin.math.abs

private const val FIBRE_KCAL_PER_GRAM = 2
private const val MAX_DIFFERENCE_SHARE = 0.15
private const val MAX_DIFFERENCE_KCAL = 30.0
private const val MIN_KILOJOULE_RATIO = 3.7
private const val MAX_KILOJOULE_RATIO = 4.7

internal fun Product.hasInconsistentValues(): Boolean {
    val profile = toNutritionProfile() ?: return false
    val labelEnergy = nutriments.energyPer100g ?: return false
    val macroEnergy = profile.energyWithFibre()
    return when {
        labelEnergy <= 0 -> false
        hasPolyol() -> false
        isLabelInKilojoules(labelEnergy = labelEnergy, macroEnergy = macroEnergy) -> false
        else -> differsTooMuch(labelEnergy = labelEnergy, macroEnergy = macroEnergy)
    }
}

private fun NutritionProfile.energyWithFibre(): Double = energy + FIBRE_KCAL_PER_GRAM * (fibre ?: 0.0)

private fun Product.hasPolyol(): Boolean = ingredients?.any { it.containsPolyol() } == true

private fun Ingredient.containsPolyol(): Boolean =
    ingredientKindOf(this) == IngredientKind.POLYOL || subIngredients.any { it.containsPolyol() }

private fun isLabelInKilojoules(labelEnergy: Double, macroEnergy: Double): Boolean =
    labelEnergy in MIN_KILOJOULE_RATIO * macroEnergy..MAX_KILOJOULE_RATIO * macroEnergy

private fun differsTooMuch(labelEnergy: Double, macroEnergy: Double): Boolean {
    val difference = abs(macroEnergy - labelEnergy)
    return difference > MAX_DIFFERENCE_SHARE * labelEnergy && difference > MAX_DIFFERENCE_KCAL
}
