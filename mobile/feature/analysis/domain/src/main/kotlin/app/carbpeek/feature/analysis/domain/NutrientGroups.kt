package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.NutrientGroup
import app.carbpeek.feature.product.api.model.Ingredient

private const val MIN_MEMBERS = 2

private val headingGroups = mapOf(
    "en:vitamins" to NutrientGroup.VITAMINS,
    "en:minerals" to NutrientGroup.MINERALS,
    "en:vitamins-and-minerals" to NutrientGroup.VITAMINS_AND_MINERALS,
    "en:vitamin-and-mineral-blend" to NutrientGroup.VITAMINS_AND_MINERALS,
)

private val vitaminIds = setOf(
    "en:vitamin-a",
    "en:retinol",
    "en:retinyl-acetate",
    "en:retinyl-palmitate",
    "en:beta-carotene",
    "en:vitamin-a-and-d",
    "en:vitamin-a-and-d2",
    "en:vitamin-d",
    "en:cholecalciferol",
    "en:ergocalciferol",
    "en:vitamin-e",
    "en:d-alpha-tocopherol",
    "en:d-alpha-tocopheryl-acetate",
    "en:dl-alpha-tocopheryl-acetate",
    "en:d-alpha-tocopheryl-acid-succinate",
    "en:vitamin-k",
    "en:phylloquinone",
    "en:menaquinone",
    "en:vitamin-c",
    "en:l-ascorbic-acid",
    "en:sodium-l-ascorbate",
    "en:calcium-l-ascorbate",
    "en:potassium-l-ascorbate",
    "en:thiamin",
    "en:thiamin-hydrochloride",
    "en:thiamin-mononitrate",
    "en:riboflavin",
    "en:niacin",
    "en:nicotinamide",
    "en:pantothenic-acid",
    "en:calcium-d-pantothenate",
    "en:calcium-pantothenate",
    "en:d-pantothenate-sodium",
    "en:dexpanthenol",
    "en:vitamin-b6",
    "en:pyridoxine",
    "en:pyridoxine-hydrochloride",
    "en:pyridoxine-5-phosphate",
    "en:pyridoxamine",
    "en:pyridoxamine-hydrochloride",
    "en:pyridoxine-dipalmitate",
    "en:biotin",
    "en:d-biotin",
    "en:vitamin-b8",
    "en:folate",
    "en:folic-acid",
    "en:folacin",
    "en:calcium-l-methylfolate",
    "en:vitamin-b12",
    "en:cyanocobalamin",
    "en:hydroxocobalamin",
    "en:methylcobalamin",
)

private val mineralIds = setOf(
    "en:calcium",
    "en:chromium",
    "en:copper",
    "en:fluoride",
    "en:iodine",
    "en:iron",
    "en:magnesium",
    "en:manganese",
    "en:molybdenum",
    "en:phosphor",
    "en:potassium",
    "en:selenium",
    "en:zinc",
    "en:elemental-iron",
    "en:reduced-iron",
    "en:ferrous-sulfate",
    "en:iron-fumarate",
    "en:iron-gluconate",
    "en:ferric-pyrophosphate",
    "en:ferric-diphosphate",
    "en:ferric-orthophosphate",
    "en:ferrous-lactate",
    "en:ferrous-bisglycinate",
    "en:ferrous-carbonate",
    "en:ferrous-citrate",
    "en:zinc-oxide",
    "en:zinc-sulfate",
    "en:zinc-gluconate",
    "en:zinc-citrate",
    "en:zinc-acetate",
    "en:zinc-bisglycinate",
    "en:zinc-carbonate",
    "en:zinc-lactate",
    "en:zinc-chloride",
    "en:copper-sulfate",
    "en:copper-gluconate",
    "en:cupric-carbonate",
    "en:cupric-citrate",
    "en:potassium-iodide",
    "en:potassium-iodate",
    "en:sodium-iodate",
    "en:calcium-iodate",
    "en:sodium-selenite",
    "en:sodium-selenate",
    "en:sodium-hydrogen-selenite",
    "en:selenium-enriched-yeast",
    "en:manganese-sulfate",
    "en:manganese-gluconate",
    "en:manganese-carbonate",
    "en:manganese-citrate",
    "en:manganese-chloride",
    "en:chromium-chloride",
    "en:chromium-picolinate",
    "en:sodium-molybdate",
    "en:ammonium-molybdate",
    "en:sodium-fluoride",
    "en:potassium-fluoride",
)

internal sealed interface ListedEntry {
    data class Single(val ingredient: Ingredient) : ListedEntry

    data class Group(
        val heading: Ingredient,
        val group: NutrientGroup,
        val members: List<Ingredient>,
    ) : ListedEntry
}

internal fun List<Ingredient>.withNutrientGroups(): List<ListedEntry> {
    val builder = NutrientGroupBuilder()
    forEach { ingredient ->
        if (ingredient.isHeading() && ingredient.subIngredients.isNotEmpty()) {
            builder.add(ingredient.copy(subIngredients = emptyList()))
            ingredient.subIngredients.forEach(builder::add)
            builder.closeGroup()
        } else {
            builder.add(ingredient)
        }
    }
    return builder.build()
}

private class NutrientGroupBuilder {
    private val entries = mutableListOf<ListedEntry>()
    private val headings = mutableListOf<Ingredient>()
    private val members = mutableListOf<Ingredient>()

    fun add(ingredient: Ingredient) {
        when {
            ingredient.isHeading() -> headings += ingredient
            headings.isNotEmpty() && ingredient.isMember() -> addMember(ingredient)
            else -> {
                closeGroup()
                addSingle(ingredient)
            }
        }
    }

    fun closeGroup() {
        when {
            members.size >= MIN_MEMBERS -> entries += ListedEntry.Group(
                heading = headings.first(),
                group = groupOf(headings),
                members = members.toList(),
            )
            members.size == 1 -> addSingle(members.single())
            else -> headings.forEach { entries += ListedEntry.Single(it) }
        }
        headings.clear()
        members.clear()
    }

    fun build(): List<ListedEntry> {
        closeGroup()
        return entries.toList()
    }

    private fun addMember(ingredient: Ingredient) {
        if (members.none { it.hasSameIdAs(ingredient) }) {
            members += ingredient
        }
    }

    private fun addSingle(ingredient: Ingredient) {
        val previous = (entries.lastOrNull() as? ListedEntry.Single)?.ingredient
        if (previous == null || !ingredient.isMember() || !previous.hasSameIdAs(ingredient)) {
            entries += ListedEntry.Single(ingredient)
        }
    }

    private fun groupOf(headings: List<Ingredient>): NutrientGroup =
        headings.mapNotNull { headingGroups[it.id.lowercase()] }
            .distinct()
            .singleOrNull()
            ?: NutrientGroup.VITAMINS_AND_MINERALS
}

private fun Ingredient.isHeading(): Boolean = id.lowercase() in headingGroups

private fun Ingredient.isMember(): Boolean {
    val key = id.lowercase()
    return vitaminOf(this) != null || key in vitaminIds || key in mineralIds
}

private fun Ingredient.hasSameIdAs(other: Ingredient): Boolean = id.lowercase() == other.id.lowercase()
