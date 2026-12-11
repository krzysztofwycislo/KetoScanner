package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.analysis.api.model.MacronutrientAnalysisResult
import app.carbpeek.feature.analysis.api.model.ProductAnalysis
import app.carbpeek.feature.analysis.api.model.RatingReason
import app.carbpeek.feature.preferences.api.model.DietPreferences
import app.carbpeek.feature.product.api.model.Product

internal class DietAnalysisEngine {

    fun analyze(preferences: DietPreferences, product: Product): ProductAnalysis {
        val ingredients = IngredientsAnalyzer.analyze(product.ingredients)

        val profile = product.toNutritionProfile()
            ?: return ProductAnalysis.InsufficientData(
                product = product,
                ingredients = ingredients,
                hasDiet = preferences.dietMode != null,
            )

        val mode = preferences.dietMode
            ?: return ProductAnalysis.Unrated(
                product = product,
                ingredients = ingredients,
                hasInconsistentValues = product.hasInconsistentValues(),
            )

        val dailyCarbs = preferences.maxDailyCarbsAmount

        val reasons = scorerFor(mode)
            .reasons(profile = profile, dailyCarbs = dailyCarbs)
            .sortedByDescending(RatingReason::rate)

        val rate = reasons.firstOrNull()?.rate ?: DietRate.GOOD

        return ProductAnalysis.Rated(
            product = product,
            macronutrients = MacronutrientAnalysisResult(
                dietMode = mode,
                rate = rate,
                reasons = reasons,
                carbsPer100g = profile.carbs,
                dailyCarbConsumption = dailyCarbs,
            ),
            ingredients = ingredients,
            hasInconsistentValues = product.hasInconsistentValues(),
        )
    }
}
