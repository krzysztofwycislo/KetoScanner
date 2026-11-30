package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.AdditiveGroup
import app.carbpeek.feature.product.api.model.Ingredient

private val additiveIdPattern = Regex("^en:e(\\d{3,4})([a-z]*)$")

internal val additiveTable: Map<String, AdditiveGroup> = mapOf(
    "e155" to AdditiveGroup.BROWN_HT,
    "e210" to AdditiveGroup.BENZOATES,
    "e211" to AdditiveGroup.BENZOATES,
    "e212" to AdditiveGroup.BENZOATES,
    "e213" to AdditiveGroup.BENZOATES,
    "e220" to AdditiveGroup.SULPHITES,
    "e221" to AdditiveGroup.SULPHITES,
    "e222" to AdditiveGroup.SULPHITES,
    "e223" to AdditiveGroup.SULPHITES,
    "e224" to AdditiveGroup.SULPHITES,
    "e226" to AdditiveGroup.SULPHITES,
    "e227" to AdditiveGroup.SULPHITES,
    "e228" to AdditiveGroup.SULPHITES,
    "e249" to AdditiveGroup.NITRITES,
    "e250" to AdditiveGroup.NITRITES,
    "e338" to AdditiveGroup.PHOSPHATES,
    "e339" to AdditiveGroup.PHOSPHATES,
    "e340" to AdditiveGroup.PHOSPHATES,
    "e341" to AdditiveGroup.PHOSPHATES,
    "e343" to AdditiveGroup.PHOSPHATES,
    "e450" to AdditiveGroup.PHOSPHATES,
    "e451" to AdditiveGroup.PHOSPHATES,
    "e452" to AdditiveGroup.PHOSPHATES,
    "e407" to AdditiveGroup.CARRAGEENAN,
    "e407a" to AdditiveGroup.CARRAGEENAN,
    "e459" to AdditiveGroup.BETA_CYCLODEXTRIN,
    "e473" to AdditiveGroup.SUCROSE_ESTERS,
    "e481" to AdditiveGroup.STEAROYL_LACTYLATES,
    "e482" to AdditiveGroup.STEAROYL_LACTYLATES,
    "e620" to AdditiveGroup.GLUTAMATES,
    "e621" to AdditiveGroup.GLUTAMATES,
    "e622" to AdditiveGroup.GLUTAMATES,
    "e623" to AdditiveGroup.GLUTAMATES,
    "e624" to AdditiveGroup.GLUTAMATES,
    "e625" to AdditiveGroup.GLUTAMATES,
    "e171" to AdditiveGroup.TITANIUM_DIOXIDE,
    "e128" to AdditiveGroup.RED_2G,
    "e203" to AdditiveGroup.CALCIUM_SORBATE,
    "e251" to AdditiveGroup.NITRATES,
    "e252" to AdditiveGroup.NITRATES,
    "e131" to AdditiveGroup.BLUE_GREEN_COLOURS,
    "e133" to AdditiveGroup.BLUE_GREEN_COLOURS,
    "e142" to AdditiveGroup.BLUE_GREEN_COLOURS,
    "e150c" to AdditiveGroup.AMMONIA_CARAMEL,
    "e960" to AdditiveGroup.STEVIOL_GLYCOSIDES,
    "e102" to AdditiveGroup.WARNING_COLOURS,
    "e104" to AdditiveGroup.WARNING_COLOURS,
    "e110" to AdditiveGroup.WARNING_COLOURS,
    "e122" to AdditiveGroup.WARNING_COLOURS,
    "e124" to AdditiveGroup.WARNING_COLOURS,
    "e129" to AdditiveGroup.WARNING_COLOURS,
)

internal fun additiveGroupOf(ingredient: Ingredient): AdditiveGroup? {
    val match = additiveIdPattern.find(ingredient.id.lowercase()) ?: return null
    val digits = "e" + match.groupValues[1]
    return additiveTable[digits + match.groupValues[2]] ?: additiveTable[digits]
}
