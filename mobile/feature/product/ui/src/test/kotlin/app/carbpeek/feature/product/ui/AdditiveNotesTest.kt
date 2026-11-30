package app.carbpeek.feature.product.ui

import app.carbpeek.core.designsystem.text.UiArg
import app.carbpeek.core.designsystem.text.UiText
import app.carbpeek.feature.analysis.api.model.AdditiveGroup
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class AdditiveNotesTest {

    private val resources = ProductResources()
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    private val texts = readTexts()
    private val forbiddenWords = listOf("carcinogen", "cancer", "toxic", "dangerous", "poison", "iarc")

    @Test
    fun `the notes sources and disclaimer are the accepted ones row by row`() {
        val built = AdditiveGroup.entries.map { group ->
            listOf(
                group.name,
                text(resources.additiveNote(group)),
                text(sourceOf(resources.additiveSource(group))),
            ).joinToString("\t")
        } + listOf("DISCLAIMER", text(resources.additiveDisclaimer()), "-").joinToString("\t")

        assertEquals(readAccepted(), built)
    }

    @Test
    fun `every group has its own note and source string and there are no others`() {
        val notes = AdditiveGroup.entries.map { names[res(resources.additiveNote(it)).id] }
        val sources = AdditiveGroup.entries.map { names[res(sourceOf(resources.additiveSource(it))).id] }

        assertEquals(18, notes.toSet().size)
        assertEquals(18, sources.toSet().size)
        assertEquals(texts.keys.filter { it.startsWith("product_additive_note_") }.toSet(), notes.toSet())
        assertEquals(texts.keys.filter { it.startsWith("product_additive_source_") }.toSet(), sources.toSet())
    }

    @Test
    fun `the source line names the source`() {
        val source = res(resources.additiveSource(AdditiveGroup.CARRAGEENAN))

        assertEquals("product_additive_source", names[source.id])
        assertEquals("Source: %1\$s", texts["product_additive_source"])
    }

    @Test
    fun `no text has a word that judges or a long dash`() {
        texts.filterKeys { it.startsWith("product_additive_") || it == "product_ingredient_good_to_know" }
            .forEach { (name, text) ->
                forbiddenWords.forEach { word ->
                    assertFalse(text.contains(word, ignoreCase = true), "$name: $word")
                }
                assertFalse('–' in text || '—' in text, name)
            }
    }

    private fun res(text: UiText): UiText.Res = assertIs<UiText.Res>(text)

    private fun sourceOf(line: UiText): UiText = assertIs<UiArg.Nested>(res(line).args.single()).text

    private fun text(uiText: UiText): String {
        val name = names[res(uiText).id]
        return assertNotNull(texts[name], name)
    }

    private fun readAccepted(): List<String> =
        assertNotNull(javaClass.getResourceAsStream("/additive-notes.tsv"))
            .bufferedReader()
            .use { it.readLines() }

    private fun readTexts(): Map<String, String> {
        val strings = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
            .getElementsByTagName("string")
        return (0 until strings.length)
            .map { strings.item(it) as Element }
            .filter { it.getAttribute("name").startsWith("product_") }
            .associate { it.getAttribute("name") to it.textContent.replace("\\'", "'").replace("\\\"", "\"") }
    }
}
