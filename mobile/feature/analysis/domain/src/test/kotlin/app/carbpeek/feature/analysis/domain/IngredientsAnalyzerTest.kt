package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.AdditiveGroup
import app.carbpeek.feature.analysis.api.model.IngredientKind
import app.carbpeek.feature.analysis.api.model.IngredientName
import app.carbpeek.feature.analysis.api.model.IngredientsAnalysis
import app.carbpeek.feature.analysis.api.model.NutrientGroup
import app.carbpeek.feature.analysis.api.model.Vitamin
import app.carbpeek.feature.product.api.model.Ingredient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IngredientsAnalyzerTest {

    @Test
    fun `when there is no ingredient list then there is no analysis`() {
        assertNull(IngredientsAnalyzer.analyze(null))
        assertNull(IngredientsAnalyzer.analyze(emptyList()))
    }

    @Test
    fun `when only label notes are listed then there is no analysis`() {
        val note = ingredient("en:may-contain-nuts").copy(labelName = "May contain nuts")

        assertNull(IngredientsAnalyzer.analyze(listOf(note)))
    }

    @Test
    fun `when ingredients are listed then label order percent and own kind are kept`() {
        val analysis = analyze(
            ingredient(id = "en:hazelnut", percent = 13.0),
            ingredient("en:sugar"),
            ingredient("en:erythritol"),
            ingredient("en:milk"),
        )

        assertEquals(listOf("hazelnut", "sugar", "erythritol", "milk"), analysis.ingredients.map { it.name.name })
        assertEquals(listOf(13.0, null, null, null), analysis.ingredients.map { it.declaredPercent })
        assertEquals(
            listOf(
                IngredientKind.PLAIN,
                IngredientKind.ADDED_SUGAR,
                IngredientKind.POLYOL,
                IngredientKind.MILK,
            ),
            analysis.ingredients.map { it.kind },
        )
    }

    @Test
    fun `when a compound ingredient contains sugar then it is a compound and lists its contents`() {
        val mustard = ingredient(
            id = "en:mustard",
            sub = listOf(
                ingredient("en:water"),
                ingredient("en:mustard"),
                ingredient("en:vinegar"),
                ingredient("en:sugar"),
            ),
        )

        val analyzed = analyze(mustard).ingredients.single()

        assertEquals(IngredientKind.COMPOUND, analyzed.kind)
        assertEquals(listOf("water", "mustard", "vinegar", "sugar"), analyzed.contains.map { it.name.name })
    }

    @Test
    fun `when a compound is listed then its contents keep label order percent and own kind`() {
        val coating = ingredient(
            id = "en:coating",
            percent = 34.0,
            sub = listOf(
                ingredient("en:salt"),
                ingredient(id = "en:sugar", percent = 5.0),
                ingredient("en:wheat-flour"),
                ingredient("en:e500"),
                ingredient("en:e101").copy(labelName = "ryboflawina"),
            ),
        )

        val analyzed = analyze(coating).ingredients.single()

        assertEquals(IngredientKind.COMPOUND, analyzed.kind)
        assertEquals(34.0, analyzed.declaredPercent)
        assertEquals(
            listOf("salt", "sugar", "wheat-flour", "e500", "e101"),
            analyzed.contains.map { it.name.name },
        )
        assertEquals(listOf(null, 5.0, null, null, null), analyzed.contains.map { it.declaredPercent })
        assertEquals(
            listOf(
                IngredientKind.PLAIN,
                IngredientKind.ADDED_SUGAR,
                IngredientKind.STARCH,
                IngredientKind.ADDITIVE,
                IngredientKind.PLAIN,
            ),
            analyzed.contains.map { it.kind },
        )
        assertEquals(listOf(null, null, null, null, Vitamin.RIBOFLAVIN), analyzed.contains.map { it.name.vitamin })
    }

    @Test
    fun `when a content has contents of its own then they are not listed`() {
        val mustard = ingredient(
            id = "en:mustard",
            sub = listOf(ingredient("en:water"), ingredient("en:sugar")),
        )
        val sauce = ingredient(id = "en:sauce", sub = listOf(mustard, ingredient("en:salt")))

        val contents = analyze(sauce).ingredients.single().contains

        assertEquals(listOf("mustard", "salt"), contents.map { it.name.name })
        assertEquals(listOf(emptyList(), emptyList()), contents.map { it.contains })
        assertEquals(listOf(IngredientKind.PLAIN, IngredientKind.PLAIN), contents.map { it.kind })
        assertEquals(2, analyze(mustard).ingredients.single().contains.size)
    }

    @Test
    fun `when a typed ingredient has contents then it is a compound and its contents keep their own kinds`() {
        val flour = ingredient(
            id = "en:wheat-flour",
            sub = listOf(ingredient("en:salt"), ingredient("en:sugar"), ingredient("en:e965")),
        )

        val analyzed = analyze(flour).ingredients.single()

        assertEquals(IngredientKind.COMPOUND, analyzed.kind)
        assertEquals(
            listOf(IngredientKind.PLAIN, IngredientKind.ADDED_SUGAR, IngredientKind.POLYOL),
            analyzed.contains.map { it.kind },
        )
    }

    @Test
    fun `when a typed ingredient has nested ingredients but no contents then it keeps its own kind`() {
        val analysis = analyze(
            ingredient(id = "en:sugar", sub = listOf(ingredient("en:e150a"))),
            ingredient(id = "en:wheat-flour", sub = listOf(ingredient("en:corn"), ingredient("en:wheat"))),
        )

        assertEquals(
            listOf(IngredientKind.ADDED_SUGAR, IngredientKind.STARCH),
            analysis.ingredients.map { it.kind },
        )
        assertEquals(listOf(emptyList(), emptyList()), analysis.ingredients.map { it.contains })
    }

    @Test
    fun `when the parent id is not known then its contents are still listed`() {
        val coating = ingredient(
            id = "fr:chocolat au LAIT avec édulcorant",
            sub = listOf(ingredient("en:e965"), ingredient("en:cocoa-butter")),
        )

        val analyzed = analyze(coating).ingredients.single()

        assertEquals(IngredientKind.COMPOUND, analyzed.kind)
        assertEquals(listOf("E965", null), analyzed.contains.map { it.name.eNumber })
    }

    @Test
    fun `when water is nested next to a flour then the contents are listed`() {
        val sourdough = ingredient(
            id = "en:sourdough",
            sub = listOf(ingredient("en:water"), ingredient("en:wheat-flour")),
        )

        assertEquals(
            listOf("water", "wheat-flour"),
            analyze(sourdough).ingredients.single().contains.map { it.name.name },
        )
    }

    @Test
    fun `when salt is nested next to a flour then the contents are listed`() {
        val breadcrumbs = ingredient(
            id = "en:breadcrumbs",
            sub = listOf(ingredient("en:wheat-flour"), ingredient("en:salt")),
        )

        assertEquals(
            listOf("wheat-flour", "salt"),
            analyze(breadcrumbs).ingredients.single().contains.map { it.name.name },
        )
    }

    @Test
    fun `when an ingredient has one nested ingredient then it contains nothing`() {
        val preservative = ingredient(id = "en:preservative", sub = listOf(ingredient("en:e202")))

        assertEquals(emptyList(), analyze(preservative).ingredients.single().contains)
    }

    @Test
    fun `when an oil or fat lists its sources then it contains nothing`() {
        val sources = listOf(ingredient("en:sunflower-oil"), ingredient("en:corn"), ingredient("en:e306"))

        listOf("en:vegetable-oil", "en:vegetable-oils", "en:palm-fat", "en:vegetable-fats").forEach { id ->
            assertEquals(
                emptyList(),
                analyze(ingredient(id = id, sub = sources)).ingredients.single().contains,
                id,
            )
        }
    }

    @Test
    fun `when the nested ingredients are sources only then it contains nothing`() {
        val fibre = ingredient(id = "en:fiber", sub = listOf(ingredient("en:corn"), ingredient("en:wheat")))

        assertEquals(emptyList(), analyze(fibre).ingredients.single().contains)
    }

    @Test
    fun `the id is kept in lower case also for contents`() {
        val coating = ingredient(
            id = "FR:Enrobage",
            sub = listOf(ingredient("en:E500ii"), ingredient("en:cocoa-butter")),
        )

        val analyzed = analyze(coating).ingredients.single()

        assertEquals("fr:enrobage", analyzed.id)
        assertEquals(listOf("en:e500ii", "en:cocoa-butter"), analyzed.contains.map { it.id })
    }

    @Test
    fun `when an ingredient has an e number id then the name carries the e number and the label name`() {
        val analysis = analyze(
            ingredient("en:e968").copy(name = "E968", labelName = "eritritol"),
            ingredient("en:e500ii"),
            ingredient("en:salt"),
        )

        assertEquals(
            IngredientName(name = "E968", labelName = "eritritol", eNumber = "E968", vitamin = null, group = null),
            analysis.ingredients[0].name,
        )
        assertEquals("E500ii", analysis.ingredients[1].name.eNumber)
        assertNull(analysis.ingredients[2].name.eNumber)
    }

    @Test
    fun `when an ingredient is a vitamin then it is plain and its name has no e number`() {
        val analyzed = analyze(ingredient("en:e375").copy(name = "E375", labelName = "niacyna")).ingredients.single()

        assertEquals(IngredientKind.PLAIN, analyzed.kind)
        assertEquals(
            IngredientName(
                name = "E375",
                labelName = "niacyna",
                eNumber = null,
                vitamin = Vitamin.NIACIN,
                group = null,
            ),
            analyzed.name,
        )
    }

    @Test
    fun `when vitamins are nested then they form the vitamins group and are named as vitamins`() {
        listOf(
            ingredient("en:e375").copy(labelName = "niacyna") to Vitamin.NIACIN,
            ingredient("en:e101i").copy(labelName = "ryboflawina") to Vitamin.RIBOFLAVIN,
        ).forEach { (nested, vitamin) ->
            val vitamins = ingredient(id = "en:vitamins", sub = listOf(ingredient("en:vitamin-b6"), nested))

            val analyzed = analyze(vitamins).ingredients.single()

            assertEquals(IngredientKind.COMPOUND, analyzed.kind)
            assertEquals(NutrientGroup.VITAMINS, analyzed.name.group)
            assertEquals(listOf(null, vitamin), analyzed.contains.map { it.name.vitamin })
            assertEquals(listOf(null, null), analyzed.contains.map { it.name.eNumber })
        }
    }

    @Test
    fun `when nested riboflavin prints its e number then it is named as an additive`() {
        val icing = ingredient(
            id = "en:icing",
            sub = listOf(ingredient("en:e101").copy(labelName = "E 101"), ingredient("en:cocoa-butter")),
        )

        val contents = analyze(icing).ingredients.single().contains

        assertEquals(listOf("E101", null), contents.map { it.name.eNumber })
        assertEquals(listOf(null, null), contents.map { it.name.vitamin })
    }

    @Test
    fun `when riboflavin keeps its printed e number as a nested entry then it is an additive at both levels`() {
        val riboflavin = ingredient(id = "en:e101", sub = listOf(ingredient("en:e101").copy(labelName = "E101")))
            .copy(labelName = "Riboflavin")
        val icing = ingredient(id = "en:icing", sub = listOf(riboflavin, ingredient("en:cocoa-butter")))

        val analysis = analyze(riboflavin, icing)

        assertEquals(IngredientKind.ADDITIVE, analysis.ingredients[0].kind)
        assertEquals(IngredientKind.ADDITIVE, analysis.ingredients[1].contains[0].kind)
    }

    @Test
    fun `when an ingredient is a table additive then it carries itself as its additive`() {
        val analyzed = analyze(ingredient("en:e407")).ingredients.single()

        assertEquals(listOf("E407"), analyzed.additives.map { it.name.eNumber })
        assertEquals(listOf(AdditiveGroup.CARRAGEENAN), analyzed.additives.map { it.group })
        assertEquals(IngredientKind.ADDITIVE, analyzed.kind)
    }

    @Test
    fun `when an additive is two levels deep then it is on the top level ingredient`() {
        val ham = ingredient(id = "en:ham", sub = listOf(ingredient("en:chicken-meat"), ingredient("en:e250")))
        val filling = ingredient(id = "en:filling", sub = listOf(ham, ingredient("en:cheese")))
        val coating = ingredient(id = "en:coating", sub = listOf(filling, ingredient("en:salt")))

        val analyzed = analyze(coating).ingredients.single()

        assertEquals(listOf("E250"), analyzed.additives.map { it.name.eNumber })
        assertEquals(listOf("E250"), analyzed.contains.first().additives.map { it.name.eNumber })
    }

    @Test
    fun `when the contents of an ingredient are not listed then their additives are still on it`() {
        val ham = ingredient(id = "en:ham", sub = listOf(ingredient("en:e451")))

        val analyzed = analyze(ham).ingredients.single()

        assertEquals(emptyList(), analyzed.contains)
        assertEquals(listOf("E451"), analyzed.additives.map { it.name.eNumber })
    }

    @Test
    fun `when an additive is listed twice then it is carried once in label order`() {
        val sausage = ingredient(
            id = "en:sausage",
            sub = listOf(
                ingredient("en:e252"),
                ingredient("en:e621"),
                ingredient("en:salt"),
                ingredient("en:e621"),
                ingredient("en:e250"),
            ),
        )

        val analyzed = analyze(sausage).ingredients.single()

        assertEquals(listOf("E252", "E621", "E250"), analyzed.additives.map { it.name.eNumber })
        assertEquals(
            listOf(AdditiveGroup.NITRATES, AdditiveGroup.GLUTAMATES, AdditiveGroup.NITRITES),
            analyzed.additives.map { it.group },
        )
        assertEquals(IngredientKind.COMPOUND, analyzed.kind)
    }

    @Test
    fun `when an additive is not in the table then nothing is carried`() {
        val analyzed = analyze(ingredient("en:e322"), ingredient("en:sugar")).ingredients

        assertEquals(listOf(emptyList(), emptyList()), analyzed.map { it.additives })
    }

    @Test
    fun `when an additive sits in a vitamin group then the group has no additives`() {
        val vitamins = ingredient(
            id = "en:vitamins",
            sub = listOf(ingredient("en:vitamin-b6"), ingredient("en:e101").copy(labelName = "ryboflawina")),
        )

        val analyzed = analyze(vitamins).ingredients.single()

        assertEquals(NutrientGroup.VITAMINS, analyzed.name.group)
        assertEquals(emptyList(), analyzed.additives)
    }

    private fun analyze(vararg ingredients: Ingredient): IngredientsAnalysis =
        assertNotNull(IngredientsAnalyzer.analyze(ingredients.toList()))
}

internal fun ingredient(
    id: String,
    percent: Double? = null,
    sub: List<Ingredient> = emptyList(),
): Ingredient =
    Ingredient(
        id = id,
        name = id.substringAfter(":"),
        labelName = id.substringAfter(":"),
        declaredPercent = percent,
        subIngredients = sub,
    )
