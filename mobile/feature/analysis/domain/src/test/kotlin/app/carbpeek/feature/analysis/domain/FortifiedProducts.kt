package app.carbpeek.feature.analysis.domain

import app.carbpeek.feature.product.api.model.Ingredient

internal object FortifiedProducts {

    val cornflakes = listOf(
        listed(id = "en:corn", name = "corn"),
        listed(id = "en:sugar", name = "sugar"),
        listed(id = "en:aroma of malt of barley", name = "aroma of malt of barley"),
        listed(id = "en:salt", name = "salt"),
        listed(id = "en:vitamins", name = "vitamins"),
        listed(id = "en:minerals", name = "minerals"),
        listed(id = "en:e375", name = "vitamin b3"),
        listed(id = "en:e375", name = "vitamin pp"),
        listed(id = "en:vitamin-b6", name = "vitamin b6"),
        listed(id = "en:e101i", name = "vitamin b2"),
        listed(id = "en:thiamin", name = "vitamin b1"),
        listed(id = "en:vitamins", name = "vitamins"),
        listed(id = "en:folic-acid", name = "vitamin b9"),
        listed(id = "en:vitamin-d", name = "vitamin d"),
        listed(id = "en:vitamin-b12", name = "vitamin b12"),
        listed(id = "en:iron", name = "iron"),
    )

    val alproAlmond = listOf(
        listed(id = "en:water", name = "water", labelName = "Wasser"),
        listed(id = "en:almond", name = "almond", labelName = "Mandeln", percent = 2.3),
        listed(
            id = "en:calcium",
            name = "calcium",
            labelName = "Calcium",
            nested = listOf(listed(id = "en:e170i", name = "E170i", labelName = "Calciumcarbonat")),
        ),
        listed(id = "en:sea-salt", name = "sea salt", labelName = "Meersalz"),
        listed(id = "en:e412", name = "E412", labelName = "Guarkernmehl"),
        listed(id = "en:e418", name = "E418", labelName = "Gellan"),
        listed(id = "en:e322", name = "E322", labelName = "Lecithine"),
        listed(id = "en:natural-flavouring", name = "natural flavouring", labelName = "natürliches Aroma"),
        listed(id = "en:vitamins", name = "vitamins", labelName = "vitamine"),
        listed(id = "en:vitamin-b12", name = "vitamin b12", labelName = "vitamin B12"),
        listed(id = "en:ergocalciferol", name = "ergocalciferol", labelName = "vitamin D2"),
        listed(id = "en:vitamin-e", name = "vitamin e", labelName = "vitamin E"),
    )

    val alproOat = listOf(
        listed(
            id = "en:oat-base",
            name = "oat base",
            labelName = "Haverbasis",
            percent = 97.0,
            nested = listOf(
                listed(id = "en:water", name = "water", labelName = "water"),
                listed(id = "en:oat", name = "oat", labelName = "haver", percent = 8.3),
            ),
        ),
        listed(id = "en:soluble-corn-fiber", name = "soluble corn fiber", labelName = "oplosbare maïsvezel"),
        listed(id = "en:sunflower-oil", name = "sunflower oil", labelName = "zonnebloemolie"),
        listed(
            id = "en:calcium",
            name = "calcium",
            labelName = "calcium",
            nested = listOf(listed(id = "en:e170i", name = "E170i", labelName = "calciumcarbonaat")),
        ),
        listed(id = "en:sea-salt", name = "sea salt", labelName = "zeezout"),
        listed(id = "en:e418", name = "E418", labelName = "gellangom"),
        listed(id = "en:vitamins", name = "vitamins", labelName = "vitaminen"),
        listed(id = "en:e101i", name = "E101i", labelName = "vitamine B2"),
        listed(id = "en:vitamin-b12", name = "vitamin b12", labelName = "vitamine B12"),
        listed(id = "en:ergocalciferol", name = "ergocalciferol", labelName = "vitamine D2"),
    )

    val monsterUltraWhite = listOf(
        listed(id = "en:carbonated-water", name = "carbonated water", labelName = "Eau gazéifiée"),
        listed(id = "en:e330", name = "E330", labelName = "acide citrique"),
        listed(id = "en:taurine", name = "taurine", labelName = "taurine", percent = 0.4),
        listed(id = "en:sodium-citrate", name = "sodium citrate", labelName = "citrate de sodium"),
        listed(id = "en:flavouring", name = "flavouring", labelName = "arômes"),
        listed(
            id = "en:ginseng-root-extract",
            name = "ginseng root extract",
            labelName = "extrait de racine de ginseng",
            percent = 0.08,
        ),
        listed(id = "en:e955", name = "E955", labelName = "sucralose"),
        listed(id = "en:e950", name = "E950", labelName = "acésulfame-k"),
        listed(id = "en:e200", name = "E200", labelName = "acide sorbique"),
        listed(id = "en:e210", name = "E210", labelName = "acide benzoïque"),
        listed(id = "en:caffeine", name = "caffeine", labelName = "caféine", percent = 0.02),
        listed(
            id = "fr:l-tartrate de l-carnitine",
            name = "l-tartrate de l-carnitine",
            labelName = "l-tartrate de l-carnitine",
            percent = 0.015,
        ),
        listed(id = "en:vitamins", name = "vitamins", labelName = "vitamines"),
        listed(id = "en:e375", name = "E375", labelName = "vitamine b3"),
        listed(id = "en:pantothenic-acid", name = "pantothenic acid", labelName = "vitamine b5"),
        listed(id = "en:vitamin-b6", name = "vitamin b6", labelName = "vitamine b6"),
        listed(id = "en:vitamin-b12", name = "vitamin b12", labelName = "vitamine b12"),
        listed(id = "en:sodium-chloride", name = "sodium chloride", labelName = "chlorure de sodium"),
        listed(id = "en:glucuronolactone", name = "glucuronolactone", labelName = "d-glucuronolactone"),
        listed(
            id = "en:guarana-seed-extract",
            name = "guarana seed extract",
            labelName = "extrait de graine de guarana",
            percent = 0.002,
        ),
        listed(id = "en:inositol", name = "inositol", labelName = "inositol"),
    )

    private fun listed(
        id: String,
        name: String,
        labelName: String = name,
        percent: Double? = null,
        nested: List<Ingredient> = emptyList(),
    ) = Ingredient(
        id = id,
        name = name,
        labelName = labelName,
        declaredPercent = percent,
        subIngredients = nested,
    )
}
