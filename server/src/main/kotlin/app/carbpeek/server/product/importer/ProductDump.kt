package app.carbpeek.server.product.importer

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

internal interface ProductDump {
    val source: String
    val kind: ImportKind
    val coversUntil: Instant?

    suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T
}
