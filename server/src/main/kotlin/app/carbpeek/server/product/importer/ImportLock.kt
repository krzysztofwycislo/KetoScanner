package app.carbpeek.server.product.importer

internal interface ImportLock {
    suspend fun <T> withLock(block: suspend () -> T): T
}
