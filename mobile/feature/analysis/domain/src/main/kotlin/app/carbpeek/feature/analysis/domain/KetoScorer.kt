package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.RatingReason

internal object KetoScorer : DietScorer {

    private const val CARBS_GOOD_LIMIT_DIVISOR = 4.0
    private const val CARBS_NEUTRAL_LIMIT_DIVISOR = 2.0
    private const val CARB_SHARE_GOOD = 0.10
    private const val CARB_SHARE_NEUTRAL = 0.25
    private const val SUGARS_GOOD = 5.0
    private const val SUGARS_NEUTRAL = 10.0
    private const val SERVING_GOOD_LIMIT_DIVISOR = 4.0
    private const val SERVING_NEUTRAL_LIMIT_DIVISOR = 2.0

    override fun reasons(profile: NutritionProfile, dailyCarbs: Int): List<RatingReason> = with(profile) {
        val lightCarbs = hasLightCarbs(portionCarbsGood = dailyCarbs / SERVING_GOOD_LIMIT_DIVISOR)
        listOfNotNull(
            carbsReason(
                goodLimit = dailyCarbs / CARBS_GOOD_LIMIT_DIVISOR,
                neutralLimit = dailyCarbs / CARBS_NEUTRAL_LIMIT_DIVISOR,
            ),
            carbEnergyShareReason(
                good = if (lightCarbs) CARB_SHARE_NEUTRAL else CARB_SHARE_GOOD,
                neutral = CARB_SHARE_NEUTRAL,
                capAtNeutral = lightCarbs || isWholePlantFood(),
            ),
            sugarsReason(
                good = SUGARS_GOOD,
                neutral = SUGARS_NEUTRAL,
            ),
            carbsPerServingReason(
                goodLimit = dailyCarbs / SERVING_GOOD_LIMIT_DIVISOR,
                neutralLimit = dailyCarbs / SERVING_NEUTRAL_LIMIT_DIVISOR,
            ),
        )
    }
}
