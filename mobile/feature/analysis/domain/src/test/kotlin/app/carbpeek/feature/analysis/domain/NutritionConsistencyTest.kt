package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.product.api.model.Ingredient
import app.carbpeek.feature.product.api.model.Product
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NutritionConsistencyTest {

    @Test
    fun `when the macros give far more energy than the label then the values are inconsistent`() {
        assertTrue(heinzMayonesa.hasInconsistentValues())
    }

    @Test
    fun `when the label has far more energy than the macros then the values are inconsistent`() {
        assertTrue(product(energy = 62.5, carbs = 1.0).hasInconsistentValues())
    }

    @Test
    fun `when all macros are 0 and the label has energy then the values are inconsistent`() {
        assertTrue(product(energy = 40.0).hasInconsistentValues())
    }

    @Test
    fun `when the values differ by exactly 15 percent then they are consistent`() {
        assertFalse(proteinOnly(energy = 400.0, macroEnergy = 460.0).hasInconsistentValues())
        assertFalse(proteinOnly(energy = 400.0, macroEnergy = 340.0).hasInconsistentValues())
    }

    @Test
    fun `when the values differ by exactly 30 kcal then they are consistent`() {
        assertFalse(proteinOnly(energy = 100.0, macroEnergy = 130.0).hasInconsistentValues())
        assertFalse(proteinOnly(energy = 100.0, macroEnergy = 70.0).hasInconsistentValues())
    }

    @Test
    fun `when the values differ by a little more than both limits then they are inconsistent`() {
        assertTrue(proteinOnly(energy = 400.0, macroEnergy = 464.0).hasInconsistentValues())
        assertTrue(proteinOnly(energy = 400.0, macroEnergy = 336.0).hasInconsistentValues())
        assertTrue(proteinOnly(energy = 100.0, macroEnergy = 134.0).hasInconsistentValues())
        assertTrue(proteinOnly(energy = 100.0, macroEnergy = 66.0).hasInconsistentValues())
    }

    @Test
    fun `when the values differ by more than only one of the limits then they are consistent`() {
        assertFalse(proteinOnly(energy = 20.0, macroEnergy = 40.0).hasInconsistentValues())
        assertFalse(proteinOnly(energy = 600.0, macroEnergy = 640.0).hasInconsistentValues())
    }

    @Test
    fun `when fibre explains the energy then the values are consistent and missing fibre counts as 0`() {
        val withFibre = product(energy = 244.0, protein = 50.0, fibre = 22.0)

        assertFalse(withFibre.hasInconsistentValues())
        listOf(0.0, null).forEach { fibre ->
            val withoutFibre = product(energy = 244.0, protein = 50.0, fibre = fibre)

            assertTrue(withoutFibre.hasInconsistentValues(), "fibre $fibre")
        }
    }

    @Test
    fun `when the label energy looks like kilojoules then the values are consistent`() {
        listOf(370.0, 418.4, 470.0).forEach { energy ->
            assertFalse(proteinOnly(energy = energy, macroEnergy = 100.0).hasInconsistentValues(), "energy $energy")
        }
    }

    @Test
    fun `when the label energy is just outside the kilojoule range then the values are inconsistent`() {
        listOf(360.0, 480.0).forEach { energy ->
            assertTrue(proteinOnly(energy = energy, macroEnergy = 100.0).hasInconsistentValues(), "energy $energy")
        }
    }

    @Test
    fun `when the ingredients name a polyol at any depth then the values are consistent`() {
        val polyol = ingredient(id = "en:e968")
        val sweetener = ingredient(id = "en:sweetener", sub = listOf(ingredient(id = "en:maltitol")))
        val filling = ingredient(id = "en:filling", sub = listOf(ingredient(id = "en:cocoa"), sweetener))

        listOf(polyol, sweetener, filling).forEach { ingredient ->
            val ingredients = listOf(ingredient(id = "en:cocoa"), ingredient)

            assertFalse(inconsistentWith(ingredients).hasInconsistentValues(), ingredient.id)
        }
    }

    @Test
    fun `when the ingredients name no polyol or are unknown then the values are still inconsistent`() {
        val sweetener = ingredient(id = "en:sweetener", sub = listOf(ingredient(id = "en:e955")))

        listOf(null, emptyList(), listOf(ingredient(id = "en:e955")), listOf(sweetener)).forEach { ingredients ->
            assertTrue(inconsistentWith(ingredients).hasInconsistentValues(), "$ingredients")
        }
    }

    @Test
    fun `when the energy is missing or not above 0 then the values are consistent`() {
        listOf(null, 0.0, -1.0).forEach { energy ->
            assertFalse(product(energy = energy, fat = 70.0).hasInconsistentValues(), "energy $energy")
        }
    }

    @Test
    fun `when carbs fat or protein are missing then the values are consistent`() {
        val nutriments = heinzMayonesa.nutriments

        listOf(
            nutriments.copy(carbohydratesPer100g = null),
            nutriments.copy(fatsPer100g = null),
            nutriments.copy(proteinsPer100g = null),
        ).forEach {
            assertFalse(createProduct(it).hasInconsistentValues(), "$it")
        }
    }

    private companion object {
        const val PROTEIN_KCAL_PER_GRAM = 4

        fun product(
            energy: Double?,
            fat: Double = 0.0,
            protein: Double = 0.0,
            carbs: Double = 0.0,
            fibre: Double? = null,
        ): Product = createProduct(
            macroNutriments(
                fatsPer100g = fat,
                proteinsPer100g = protein,
                carbohydratesPer100g = carbs,
                fibrePer100g = fibre,
                energyPer100g = energy,
            ),
        )

        fun proteinOnly(energy: Double, macroEnergy: Double): Product =
            product(energy = energy, protein = macroEnergy / PROTEIN_KCAL_PER_GRAM)

        fun inconsistentWith(ingredients: List<Ingredient>?): Product = heinzMayonesa.copy(ingredients = ingredients)
    }
}
