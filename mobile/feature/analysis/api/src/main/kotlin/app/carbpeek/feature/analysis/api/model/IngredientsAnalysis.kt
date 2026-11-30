package app.carbpeek.feature.analysis.api.model

enum class IngredientKind {
    ADDED_SUGAR,
    POLYOL,
    STARCH,
    SWEETENER,
    MILK,
    ADDITIVE,
    PLAIN,
    COMPOUND,
}

enum class Vitamin {
    RIBOFLAVIN,
    NIACIN,
}

enum class NutrientGroup {
    VITAMINS,
    MINERALS,
    VITAMINS_AND_MINERALS,
}

enum class AdditiveGroup {
    BROWN_HT,
    BENZOATES,
    SULPHITES,
    NITRITES,
    PHOSPHATES,
    CARRAGEENAN,
    BETA_CYCLODEXTRIN,
    SUCROSE_ESTERS,
    STEAROYL_LACTYLATES,
    GLUTAMATES,
    TITANIUM_DIOXIDE,
    RED_2G,
    CALCIUM_SORBATE,
    NITRATES,
    BLUE_GREEN_COLOURS,
    AMMONIA_CARAMEL,
    STEVIOL_GLYCOSIDES,
    WARNING_COLOURS,
}

data class IngredientName(
    val name: String,
    val labelName: String,
    val eNumber: String?,
    val vitamin: Vitamin?,
    val group: NutrientGroup?,
)

data class AnalyzedIngredient(
    val id: String,
    val name: IngredientName,
    val declaredPercent: Double?,
    val kind: IngredientKind,
    val contains: List<AnalyzedIngredient>,
    val additives: List<FlaggedAdditive>,
)

data class FlaggedAdditive(
    val name: IngredientName,
    val group: AdditiveGroup,
)

data class IngredientsAnalysis(
    val ingredients: List<AnalyzedIngredient>,
)
