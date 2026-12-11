package app.carbpeek.server.product.importer

import kotlin.time.Instant

internal data class DailyFile(
    val name: String,
    val url: String,
    val coversFrom: Instant,
    val coversUntil: Instant,
)
