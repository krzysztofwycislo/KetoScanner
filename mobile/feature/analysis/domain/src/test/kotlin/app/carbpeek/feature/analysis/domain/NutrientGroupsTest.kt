package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.AnalyzedIngredient
import app.carbpeek.feature.analysis.api.model.IngredientKind
import app.carbpeek.feature.analysis.api.model.NutrientGroup
import app.carbpeek.feature.product.api.model.Ingredient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NutrientGroupsTest {

    @Test
    fun `cornflakes show one group of vitamins and minerals without headings or doubles`() {
        val entries = analyze(FortifiedProducts.cornflakes)

        assertEquals(
            listOf("en:corn", "en:sugar", "en:aroma of malt of barley", "en:salt", "en:vitamins"),
            entries.map { it.id },
        )
        val group = entries.last()
        assertEquals(NutrientGroup.VITAMINS_AND_MINERALS, group.name.group)
        assertEquals(IngredientKind.COMPOUND, group.kind)
        assertEquals(
            listOf(
                "en:e375",
                "en:vitamin-b6",
                "en:e101i",
                "en:thiamin",
                "en:folic-acid",
                "en:vitamin-d",
                "en:vitamin-b12",
                "en:iron",
            ),
            group.contains.map { it.id },
        )
        assertEquals("vitamin b3", group.contains.first().name.labelName)
        assertNoHeadingOutsideAGroup(entries)
    }

    @Test
    fun `alpro almond keeps calcium single and groups the vitamins at the end`() {
        val entries = analyze(FortifiedProducts.alproAlmond)

        assertEquals(9, entries.size)
        assertEquals("en:calcium", entries[2].id)
        assertNull(entries[2].name.group)
        assertGroup(
            entry = entries.last(),
            group = NutrientGroup.VITAMINS,
            members = listOf("en:vitamin-b12", "en:ergocalciferol", "en:vitamin-e"),
        )
        assertNoHeadingOutsideAGroup(entries)
    }

    @Test
    fun `alpro oat groups the vitamins at the end`() {
        val entries = analyze(FortifiedProducts.alproOat)

        assertEquals(7, entries.size)
        assertGroup(
            entry = entries.last(),
            group = NutrientGroup.VITAMINS,
            members = listOf("en:e101i", "en:vitamin-b12", "en:ergocalciferol"),
        )
        assertNoHeadingOutsideAGroup(entries)
    }

    @Test
    fun `monster ultra white groups the vitamins in the middle and salt follows`() {
        val entries = analyze(FortifiedProducts.monsterUltraWhite)

        assertEquals(17, entries.size)
        assertGroup(
            entry = entries[12],
            group = NutrientGroup.VITAMINS,
            members = listOf("en:e375", "en:pantothenic-acid", "en:vitamin-b6", "en:vitamin-b12"),
        )
        assertEquals("en:sodium-chloride", entries[13].id)
        assertNoHeadingOutsideAGroup(entries)
    }

    @Test
    fun `a heading without vitamins after it stays a single entry`() {
        listOf(
            listOf(ingredient("en:vitamins")),
            listOf(ingredient("en:vitamins"), ingredient("en:sugar")),
        ).forEach { ingredients ->
            val entries = analyze(ingredients)

            assertEquals(ingredients.map { it.id }, entries.map { it.id })
            assertTrue(entries.all { it.name.group == null && it.contains.isEmpty() })
        }
    }

    @Test
    fun `a heading with one vitamin disappears and the vitamin stays single`() {
        val entries = analyze(listOf(ingredient("en:sugar"), ingredient("en:vitamins"), ingredient("en:vitamin-d")))

        assertEquals(listOf("en:sugar", "en:vitamin-d"), entries.map { it.id })
        assertTrue(entries.all { it.name.group == null })
    }

    @Test
    fun `only mineral headings name the group minerals`() {
        val entries = analyze(
            listOf(ingredient("en:minerals"), ingredient("en:iron"), ingredient("en:minerals"), ingredient("en:zinc")),
        )

        assertGroup(entry = entries.single(), group = NutrientGroup.MINERALS, members = listOf("en:iron", "en:zinc"))
    }

    @Test
    fun `riboflavin that prints its e number ends the group and stays an additive`() {
        val entries = analyze(
            listOf(
                ingredient("en:vitamins"),
                ingredient("en:vitamin-d"),
                ingredient("en:vitamin-e"),
                ingredient("en:e101").copy(labelName = "E101"),
            ),
        )

        assertEquals(2, entries.size)
        assertGroup(
            entry = entries[0],
            group = NutrientGroup.VITAMINS,
            members = listOf("en:vitamin-d", "en:vitamin-e"),
        )
        assertEquals(IngredientKind.ADDITIVE, entries[1].kind)
        assertEquals("E101", entries[1].name.eNumber)
    }

    @Test
    fun `a heading with nested vitamins holds only those and the next entry follows on its own`() {
        val vitamins = ingredient(
            id = "en:vitamins",
            sub = listOf(ingredient("en:vitamin-b6"), ingredient("en:vitamin-b12")),
        )

        val entries = analyze(listOf(vitamins, ingredient("en:iron")))

        assertEquals(2, entries.size)
        assertGroup(
            entry = entries[0],
            group = NutrientGroup.VITAMINS,
            members = listOf("en:vitamin-b6", "en:vitamin-b12"),
        )
        assertEquals("en:iron", entries[1].id)
        assertNull(entries[1].name.group)
    }

    @Test
    fun `the same vitamin twice in a row without a heading is listed once but other doubles stay`() {
        val vitamins = analyze(listOf(ingredient("en:vitamin-d"), ingredient("en:vitamin-d")))
        val sugars = analyze(listOf(ingredient("en:sugar"), ingredient("en:sugar")))

        assertEquals(listOf("en:vitamin-d"), vitamins.map { it.id })
        assertEquals(listOf("en:sugar", "en:sugar"), sugars.map { it.id })
    }

    private fun analyze(ingredients: List<Ingredient>): List<AnalyzedIngredient> =
        assertNotNull(IngredientsAnalyzer.analyze(ingredients)).ingredients

    private fun assertGroup(entry: AnalyzedIngredient, group: NutrientGroup, members: List<String>) {
        assertEquals(group, entry.name.group)
        assertEquals(IngredientKind.COMPOUND, entry.kind)
        assertEquals(members, entry.contains.map { it.id })
    }

    private fun assertNoHeadingOutsideAGroup(entries: List<AnalyzedIngredient>) {
        assertTrue(entries.none { it.name.group == null && it.id in setOf("en:vitamins", "en:minerals") })
    }
}
