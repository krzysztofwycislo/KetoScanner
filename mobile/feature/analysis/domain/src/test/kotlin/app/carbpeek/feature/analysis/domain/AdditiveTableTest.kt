package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.analysis.api.model.AdditiveGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AdditiveTableTest {

    @Test
    fun `when an id is a table code then its group is found`() {
        assertEquals(AdditiveGroup.CARRAGEENAN, groupOf("en:e407"))
        assertEquals(AdditiveGroup.NITRITES, groupOf("EN:E250"))
        assertEquals(AdditiveGroup.NITRATES, groupOf("en:e252"))
        assertEquals(AdditiveGroup.AMMONIA_CARAMEL, groupOf("en:e150c"))
        assertEquals(AdditiveGroup.TITANIUM_DIOXIDE, groupOf("en:e171"))
        assertEquals(AdditiveGroup.RED_2G, groupOf("en:e128"))
        assertEquals(AdditiveGroup.CALCIUM_SORBATE, groupOf("en:e203"))
    }

    @Test
    fun `when an id has a letter suffix without an own entry then the digits are tried`() {
        assertEquals(AdditiveGroup.PHOSPHATES, groupOf("en:e450iii"))
        assertEquals(AdditiveGroup.STEVIOL_GLYCOSIDES, groupOf("en:e960c"))
        assertNull(groupOf("en:e150d"))
    }

    @Test
    fun `when an id is not in the table then there is no group`() {
        listOf("en:e322", "en:e200", "en:e509", "en:e951", "en:e491", "en:e433", "en:sugar", "ro:caragenan")
            .forEach { id ->
                assertNull(groupOf(id), id)
            }
    }

    @Test
    fun `the table holds the 51 verified codes in their groups`() {
        val expected = mapOf(
            AdditiveGroup.BROWN_HT to listOf("e155"),
            AdditiveGroup.BENZOATES to listOf("e210", "e211", "e212", "e213"),
            AdditiveGroup.SULPHITES to listOf("e220", "e221", "e222", "e223", "e224", "e226", "e227", "e228"),
            AdditiveGroup.NITRITES to listOf("e249", "e250"),
            AdditiveGroup.PHOSPHATES to listOf("e338", "e339", "e340", "e341", "e343", "e450", "e451", "e452"),
            AdditiveGroup.CARRAGEENAN to listOf("e407", "e407a"),
            AdditiveGroup.BETA_CYCLODEXTRIN to listOf("e459"),
            AdditiveGroup.SUCROSE_ESTERS to listOf("e473"),
            AdditiveGroup.STEAROYL_LACTYLATES to listOf("e481", "e482"),
            AdditiveGroup.GLUTAMATES to listOf("e620", "e621", "e622", "e623", "e624", "e625"),
            AdditiveGroup.TITANIUM_DIOXIDE to listOf("e171"),
            AdditiveGroup.RED_2G to listOf("e128"),
            AdditiveGroup.CALCIUM_SORBATE to listOf("e203"),
            AdditiveGroup.NITRATES to listOf("e251", "e252"),
            AdditiveGroup.BLUE_GREEN_COLOURS to listOf("e131", "e133", "e142"),
            AdditiveGroup.AMMONIA_CARAMEL to listOf("e150c"),
            AdditiveGroup.STEVIOL_GLYCOSIDES to listOf("e960"),
            AdditiveGroup.WARNING_COLOURS to listOf("e102", "e104", "e110", "e122", "e124", "e129"),
        )
        val expectedTable = expected.flatMap { (group, codes) -> codes.map { code -> code to group } }.toMap()

        assertEquals(51, additiveTable.size)
        assertEquals(expectedTable, additiveTable)
        assertEquals(AdditiveGroup.entries.toSet(), additiveTable.values.toSet())
        expectedTable.forEach { (code, group) ->
            assertEquals(group, groupOf("en:$code"), code)
        }
    }

    private fun groupOf(id: String): AdditiveGroup? = additiveGroupOf(ingredient(id))
}
