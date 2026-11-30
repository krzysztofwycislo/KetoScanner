package app.carbpeek.server.product.openfoodfacts

private const val FOOD = "food"
private const val JSON_INPUT_MARKER = "JSON input:"

internal val EU_COUNTRY_TAGS = setOf(
    "en:austria",
    "en:belgium",
    "en:bulgaria",
    "en:croatia",
    "en:cyprus",
    "en:czech-republic",
    "en:denmark",
    "en:estonia",
    "en:finland",
    "en:france",
    "en:germany",
    "en:greece",
    "en:hungary",
    "en:ireland",
    "en:italy",
    "en:latvia",
    "en:lithuania",
    "en:luxembourg",
    "en:malta",
    "en:netherlands",
    "en:poland",
    "en:portugal",
    "en:romania",
    "en:slovakia",
    "en:slovenia",
    "en:spain",
    "en:sweden",
    "en:european-union",
)

internal val ApiProduct.isFood: Boolean
    get() = productType == null || productType == FOOD

internal val ApiProduct.isSoldInEu: Boolean
    get() = countriesTags.orEmpty().any { it in EU_COUNTRY_TAGS }

internal fun parseExportLine(
    line: String,
    onMalformed: (String) -> Unit = {},
): ApiProduct? =
    try {
        openFoodFactsJson.decodeFromString(ApiProduct.serializer(), line)
    } catch (e: IllegalArgumentException) {
        onMalformed(e.reasonWithoutInput())
        null
    }

private fun Exception.reasonWithoutInput(): String {
    val reason = message
        ?.substringBefore(JSON_INPUT_MARKER)
        ?.trim()
        .orEmpty()
    return "${this::class.java.name}: $reason"
}
