package app.carbpeek.server.product.importer

import kotlinx.coroutines.flow.Flow

internal interface ProductDump {
    val source: String

    suspend fun <T> read(block: suspend (version: String?, lines: Flow<String>) -> T): T
}
