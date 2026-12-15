package app.carbpeek.feature.product.ui

import app.carbpeek.core.common.AppError
import app.carbpeek.core.designsystem.text.UiArg
import app.carbpeek.core.designsystem.text.UiText
import app.carbpeek.core.designsystem.text.label
import app.carbpeek.core.designsystem.text.toUiText
import app.carbpeek.core.model.ProductCategory
import app.carbpeek.feature.analysis.api.model.AdditiveGroup
import app.carbpeek.feature.analysis.api.model.AnalyzedIngredient
import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.analysis.api.model.IngredientKind
import app.carbpeek.feature.analysis.api.model.IngredientName
import app.carbpeek.feature.analysis.api.model.NutrientGroup
import app.carbpeek.feature.analysis.api.model.Vitamin
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.product.api.model.NovaGroup
import app.carbpeek.feature.product.api.model.NutriScoreGrade
import app.carbpeek.feature.product.ui.state.VerdictReason

internal class ProductResources {

    fun productName(name: String): UiText =
        if (name.isBlank()) UiText.Res(R.string.product_unnamed) else UiText.Raw(name)

    fun brand(brand: String): UiText? = if (brand.isBlank()) null else UiText.Raw(brand)

    fun imageDescription(): UiText = UiText.Res(R.string.product_image)

    fun categoryLabel(category: ProductCategory): UiText? =
        category.takeUnless { it == ProductCategory.OTHER }?.label

    fun imagePreviewDescription(): UiText = UiText.Res(R.string.product_image_preview)

    fun ratingSummary(dietRate: DietRate, mode: DietMode): UiText {
        val id = when (dietRate) {
            DietRate.GOOD -> when (mode) {
                DietMode.KETO -> R.string.product_verdict_good_keto
                DietMode.LOW_CARB -> R.string.product_verdict_good_low_carb
            }
            DietRate.NEUTRAL -> R.string.product_verdict_neutral
            DietRate.NOT_ADVISED -> when (mode) {
                DietMode.KETO -> R.string.product_verdict_not_advised_keto
                DietMode.LOW_CARB -> R.string.product_verdict_not_advised_low_carb
            }
        }
        return UiText.Res(id)
    }

    fun verdictReason(reason: VerdictReason, rate: DietRate): UiText? = when (rate) {
        DietRate.GOOD -> null
        DietRate.NEUTRAL -> neutralReason(reason)
        DietRate.NOT_ADVISED -> notAdvisedReason(reason)
    }

    fun insufficientData(): UiText = UiText.Res(R.string.product_verdict_insufficient_data)

    fun insufficientDataDetail(): UiText = UiText.Res(R.string.product_verdict_insufficient_data_detail)

    fun insufficientDataAdvice(): UiText = UiText.Res(R.string.product_verdict_insufficient_data_advice)

    fun inconsistentValues(): UiText = UiText.Res(R.string.product_values_inconsistent)

    fun servingLabel(servingAmount: String?): UiText =
        if (servingAmount.isNullOrBlank()) UiText.Res(R.string.product_basis_serving)
        else UiText.Res(R.string.product_basis_serving_with_value, UiArg.Text(servingAmount))

    fun dataSource(barcode: String): UiText = UiText.Res(R.string.product_data_source, UiArg.Text(barcode))

    fun energy(): UiText = UiText.Res(R.string.product_energy)

    fun fats(): UiText = UiText.Res(R.string.product_fats)

    fun proteins(): UiText = UiText.Res(R.string.product_proteins)

    fun carbs(): UiText = UiText.Res(R.string.product_carbs)

    fun sugars(): UiText = UiText.Res(R.string.product_sugars)

    fun fibre(): UiText = UiText.Res(R.string.product_fibre)

    fun kcal(value: Double?): UiText =
        if (value == null) missingValue() else UiText.Res(R.string.product_value_kcal, UiArg.Numeric.Kcal(value))

    fun grams(value: Double?): UiText =
        if (value == null) missingValue() else UiText.Res(R.string.product_value_grams, UiArg.Numeric.Grams(value))

    fun ratingsTitle(hasDiet: Boolean): UiText =
        if (hasDiet) {
            UiText.Res(R.string.product_other_ratings)
        } else {
            UiText.Res(R.string.product_ratings)
        }

    fun ratingsNote(hasDiet: Boolean): UiText? =
        if (hasDiet) {
            UiText.Res(R.string.product_other_ratings_note)
        } else {
            null
        }

    fun nutriScoreBadge(grade: NutriScoreGrade): UiText = UiText.Raw(grade.name)

    fun nutriScoreTitle(): UiText = UiText.Res(R.string.product_nutri_score)

    fun nutriScoreNote(grade: NutriScoreGrade): UiText {
        val id = when (grade) {
            NutriScoreGrade.A -> R.string.product_nutri_score_a
            NutriScoreGrade.B -> R.string.product_nutri_score_b
            NutriScoreGrade.C -> R.string.product_nutri_score_c
            NutriScoreGrade.D -> R.string.product_nutri_score_d
            NutriScoreGrade.E -> R.string.product_nutri_score_e
        }
        return UiText.Res(id)
    }

    fun processingBadge(group: NovaGroup): UiText =
        UiText.Res(R.string.product_processing_badge, UiArg.Numeric.WholeNumber(group.number.toDouble()))

    fun processingTitle(): UiText = UiText.Res(R.string.product_processing)

    fun processingNote(group: NovaGroup): UiText {
        val id = when (group) {
            NovaGroup.UNPROCESSED -> R.string.product_processing_1
            NovaGroup.CULINARY_INGREDIENT -> R.string.product_processing_2
            NovaGroup.PROCESSED -> R.string.product_processing_3
            NovaGroup.ULTRA_PROCESSED -> R.string.product_processing_4
        }
        return UiText.Res(id)
    }

    fun ingredientName(name: IngredientName): UiText {
        name.group?.let { return groupName(it) }
        name.vitamin?.let { return vitaminName(it) }
        val eNumber = name.eNumber ?: return UiText.Raw(name.name.displayed())
        val knownName = name.knownENumberName()
        return when {
            knownName != null -> UiText.Res(
                R.string.product_ingredient_name_with_e_number,
                UiArg.Nested(knownName),
                UiArg.Text(eNumber),
            )
            name.hasCodeAsLabelName() -> UiText.Raw(eNumber)
            name.labelName.holdsCode(eNumber) -> UiText.Raw(name.labelName.displayed())
            else -> UiText.Res(
                R.string.product_ingredient_name_with_e_number,
                UiArg.Text(name.labelName.displayed()),
                UiArg.Text(eNumber),
            )
        }
    }

    fun ingredientRowLabel(ingredient: AnalyzedIngredient): UiText {
        val name = ingredientName(ingredient.name)
        val percent = ingredient.declaredPercent ?: return name
        return UiText.Res(
            R.string.product_ingredient_with_percent,
            UiArg.Nested(name),
            UiArg.Numeric.LabelPercent(percent / PERCENT),
        )
    }

    fun ingredientContentsCount(ingredient: AnalyzedIngredient): UiText? {
        val count = ingredient.contains.size
        return if (count == 0) {
            null
        } else {
            UiText.Plural(R.plurals.product_ingredient_inside, count, UiArg.Numeric.Count(count.toLong()))
        }
    }

    fun ingredientRowDescription(ingredient: AnalyzedIngredient): UiText =
        listOfNotNull(ingredientTag(ingredient.kind), ingredientContentsCount(ingredient))
            .fold(ingredientRowLabel(ingredient)) { description, detail ->
                UiText.Res(
                    R.string.product_ingredient_description,
                    UiArg.Nested(description),
                    UiArg.Nested(detail),
                )
            }

    fun ingredientTag(kind: IngredientKind): UiText? = when (kind) {
        IngredientKind.ADDED_SUGAR -> UiText.Res(R.string.product_ingredient_tag_added_sugar)
        IngredientKind.POLYOL,
        IngredientKind.SWEETENER,
        -> UiText.Res(R.string.product_ingredient_tag_sweetener)
        IngredientKind.STARCH -> UiText.Res(R.string.product_ingredient_tag_starch)
        IngredientKind.MILK -> UiText.Res(R.string.product_ingredient_tag_milk)
        IngredientKind.ADDITIVE -> UiText.Res(R.string.product_ingredient_tag_additive)
        IngredientKind.PLAIN,
        IngredientKind.COMPOUND,
        -> null
    }

    fun ingredientDescription(ingredient: AnalyzedIngredient): IngredientDescription? =
        if (ingredient.name.vitamin == null) {
            descriptionsById[ingredient.id]
        } else {
            null
        }

    fun ingredientWhatHeading(): UiText = UiText.Res(R.string.product_ingredient_what)

    fun ingredientWhat(ingredient: AnalyzedIngredient): UiText? =
        ingredientDescription(ingredient)?.what?.let { UiText.Res(it) }

    fun ingredientDoesHeading(): UiText = UiText.Res(R.string.product_ingredient_does)

    fun ingredientDoes(ingredient: AnalyzedIngredient): UiText? =
        ingredientDescription(ingredient)?.does?.let { UiText.Res(it) }

    fun ingredientGoodToKnowHeading(): UiText = UiText.Res(R.string.product_ingredient_good_to_know)

    fun additiveDisclaimer(): UiText = UiText.Res(R.string.product_additive_disclaimer)

    fun additiveNote(group: AdditiveGroup): UiText {
        val id = when (group) {
            AdditiveGroup.BROWN_HT -> R.string.product_additive_note_brown_ht
            AdditiveGroup.BENZOATES -> R.string.product_additive_note_benzoates
            AdditiveGroup.SULPHITES -> R.string.product_additive_note_sulphites
            AdditiveGroup.NITRITES -> R.string.product_additive_note_nitrites
            AdditiveGroup.PHOSPHATES -> R.string.product_additive_note_phosphates
            AdditiveGroup.CARRAGEENAN -> R.string.product_additive_note_carrageenan
            AdditiveGroup.BETA_CYCLODEXTRIN -> R.string.product_additive_note_beta_cyclodextrin
            AdditiveGroup.SUCROSE_ESTERS -> R.string.product_additive_note_sucrose_esters
            AdditiveGroup.STEAROYL_LACTYLATES -> R.string.product_additive_note_stearoyl_lactylates
            AdditiveGroup.GLUTAMATES -> R.string.product_additive_note_glutamates
            AdditiveGroup.TITANIUM_DIOXIDE -> R.string.product_additive_note_titanium_dioxide
            AdditiveGroup.RED_2G -> R.string.product_additive_note_red_2g
            AdditiveGroup.CALCIUM_SORBATE -> R.string.product_additive_note_calcium_sorbate
            AdditiveGroup.NITRATES -> R.string.product_additive_note_nitrates
            AdditiveGroup.BLUE_GREEN_COLOURS -> R.string.product_additive_note_blue_green_colours
            AdditiveGroup.AMMONIA_CARAMEL -> R.string.product_additive_note_ammonia_caramel
            AdditiveGroup.STEVIOL_GLYCOSIDES -> R.string.product_additive_note_steviol_glycosides
            AdditiveGroup.WARNING_COLOURS -> R.string.product_additive_note_warning_colours
        }
        return UiText.Res(id)
    }

    fun additiveSource(group: AdditiveGroup): UiText {
        val id = when (group) {
            AdditiveGroup.BROWN_HT -> R.string.product_additive_source_brown_ht
            AdditiveGroup.BENZOATES -> R.string.product_additive_source_benzoates
            AdditiveGroup.SULPHITES -> R.string.product_additive_source_sulphites
            AdditiveGroup.NITRITES -> R.string.product_additive_source_nitrites
            AdditiveGroup.PHOSPHATES -> R.string.product_additive_source_phosphates
            AdditiveGroup.CARRAGEENAN -> R.string.product_additive_source_carrageenan
            AdditiveGroup.BETA_CYCLODEXTRIN -> R.string.product_additive_source_beta_cyclodextrin
            AdditiveGroup.SUCROSE_ESTERS -> R.string.product_additive_source_sucrose_esters
            AdditiveGroup.STEAROYL_LACTYLATES -> R.string.product_additive_source_stearoyl_lactylates
            AdditiveGroup.GLUTAMATES -> R.string.product_additive_source_glutamates
            AdditiveGroup.TITANIUM_DIOXIDE -> R.string.product_additive_source_titanium_dioxide
            AdditiveGroup.RED_2G -> R.string.product_additive_source_red_2g
            AdditiveGroup.CALCIUM_SORBATE -> R.string.product_additive_source_calcium_sorbate
            AdditiveGroup.NITRATES -> R.string.product_additive_source_nitrates
            AdditiveGroup.BLUE_GREEN_COLOURS -> R.string.product_additive_source_blue_green_colours
            AdditiveGroup.AMMONIA_CARAMEL -> R.string.product_additive_source_ammonia_caramel
            AdditiveGroup.STEVIOL_GLYCOSIDES -> R.string.product_additive_source_steviol_glycosides
            AdditiveGroup.WARNING_COLOURS -> R.string.product_additive_source_warning_colours
        }
        return UiText.Res(R.string.product_additive_source, UiArg.Nested(UiText.Res(id)))
    }

    fun additiveNames(names: List<IngredientName>): UiText =
        names.map(::ingredientName).reduce { joined, name ->
            UiText.Res(
                R.string.product_additive_names,
                UiArg.Nested(joined),
                UiArg.Nested(name),
            )
        }

    fun ingredientBackDescription(name: IngredientName): UiText =
        UiText.Res(R.string.product_ingredient_back, UiArg.Nested(ingredientName(name)))

    fun ingredientIntro(name: IngredientName): UiText? = when (name.group) {
        NutrientGroup.VITAMINS -> UiText.Res(R.string.product_ingredient_group_vitamins_intro)
        NutrientGroup.MINERALS -> UiText.Res(R.string.product_ingredient_group_minerals_intro)
        NutrientGroup.VITAMINS_AND_MINERALS -> UiText.Res(R.string.product_ingredient_group_vitamins_and_minerals_intro)
        null -> null
    }

    fun ingredientLabelName(name: IngredientName): UiText? {
        if (name.group != null) {
            return null
        }
        val isRenamed = name.vitamin != null || !name.name.equals(name.labelName, ignoreCase = true)
        val isReplacedInTitle = name.eNumber == null ||
            (name.knownENumberName() != null && !name.hasCodeAsLabelName())
        return if (isRenamed && isReplacedInTitle) {
            UiText.Res(R.string.product_ingredient_label_name, UiArg.Text(name.labelName))
        } else {
            null
        }
    }

    fun favouriteDescription(isFavourite: Boolean): UiText =
        if (isFavourite) UiText.Res(R.string.product_remove_from_favourites)
        else UiText.Res(R.string.product_add_to_favourites)

    fun addedToFavourites(): UiText = UiText.Res(R.string.product_added_to_favourites)

    fun removedFromFavourites(): UiText = UiText.Res(R.string.product_removed_from_favourites)

    fun error(error: AppError): UiText = error.toUiText()

    private fun neutralReason(reason: VerdictReason): UiText {
        val id = when (reason) {
            VerdictReason.CARBS_AND_SUGAR -> R.string.product_reason_neutral_carbs_and_sugar
            VerdictReason.SUGAR -> R.string.product_reason_neutral_sugar
            VerdictReason.CARBS -> R.string.product_reason_neutral_carbs
            VerdictReason.CARBS_PER_SERVING -> R.string.product_reason_neutral_carbs_per_serving
            VerdictReason.CARB_ENERGY -> R.string.product_reason_neutral_carb_energy
        }
        return UiText.Res(id)
    }

    private fun notAdvisedReason(reason: VerdictReason): UiText {
        val id = when (reason) {
            VerdictReason.CARBS_AND_SUGAR -> R.string.product_reason_not_advised_carbs_and_sugar
            VerdictReason.SUGAR -> R.string.product_reason_not_advised_sugar
            VerdictReason.CARBS -> R.string.product_reason_not_advised_carbs
            VerdictReason.CARBS_PER_SERVING -> R.string.product_reason_not_advised_carbs_per_serving
            VerdictReason.CARB_ENERGY -> R.string.product_reason_not_advised_carb_energy
        }
        return UiText.Res(id)
    }

    private fun missingValue(): UiText = UiText.Res(R.string.product_value_missing)

    private fun vitaminName(vitamin: Vitamin): UiText = when (vitamin) {
        Vitamin.RIBOFLAVIN -> UiText.Res(R.string.product_ingredient_vitamin_b2)
        Vitamin.NIACIN -> UiText.Res(R.string.product_ingredient_vitamin_b3)
    }

    private fun groupName(group: NutrientGroup): UiText = when (group) {
        NutrientGroup.VITAMINS -> UiText.Res(R.string.product_ingredient_group_vitamins)
        NutrientGroup.MINERALS -> UiText.Res(R.string.product_ingredient_group_minerals)
        NutrientGroup.VITAMINS_AND_MINERALS -> UiText.Res(R.string.product_ingredient_group_vitamins_and_minerals)
    }

    private fun String.displayed(): String =
        replace(vitaminLetterPattern) { match ->
            match.groupValues[1] + match.groupValues[2].uppercase() + match.groupValues[3]
        }.upperCased()

    private fun String.upperCased(): String = replaceFirstChar(Char::uppercase)

    private fun IngredientName.hasCodeAsLabelName(): Boolean = labelName.trim().matches(eNumberCodePattern)

    private fun String.holdsCode(eNumber: String): Boolean =
        filter(Char::isLetterOrDigit).contains(eNumber, ignoreCase = true)

    private fun IngredientName.knownENumberName(): UiText? = when (eNumber?.filter(Char::isDigit)) {
        "420" -> UiText.Res(R.string.product_ingredient_e420)
        "421" -> UiText.Res(R.string.product_ingredient_e421)
        "950" -> UiText.Res(R.string.product_ingredient_e950)
        "951" -> UiText.Res(R.string.product_ingredient_e951)
        "952" -> UiText.Res(R.string.product_ingredient_e952)
        "953" -> UiText.Res(R.string.product_ingredient_e953)
        "954" -> UiText.Res(R.string.product_ingredient_e954)
        "955" -> UiText.Res(R.string.product_ingredient_e955)
        "957" -> UiText.Res(R.string.product_ingredient_e957)
        "959" -> UiText.Res(R.string.product_ingredient_e959)
        "960" -> UiText.Res(R.string.product_ingredient_e960)
        "961" -> UiText.Res(R.string.product_ingredient_e961)
        "962" -> UiText.Res(R.string.product_ingredient_e962)
        "964" -> UiText.Res(R.string.product_ingredient_e964)
        "965" -> UiText.Res(R.string.product_ingredient_e965)
        "966" -> UiText.Res(R.string.product_ingredient_e966)
        "967" -> UiText.Res(R.string.product_ingredient_e967)
        "968" -> UiText.Res(R.string.product_ingredient_e968)
        "969" -> UiText.Res(R.string.product_ingredient_e969)
        else -> null
    }

    private companion object {
        const val PERCENT = 100.0
        val descriptionsById = ingredientDescriptions
            .flatMap { description -> description.ids.map { id -> id to description } }
            .toMap()
        val eNumberCodePattern = Regex("e[\\s-]*\\d{3,4}\\s*\\(?[a-z]*\\)?", RegexOption.IGNORE_CASE)
        val vitaminLetterPattern = Regex("\\b(vitamin\\s+)([a-z])(\\d*)\\b", RegexOption.IGNORE_CASE)
    }
}
