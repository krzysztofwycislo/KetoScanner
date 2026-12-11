package app.carbpeek.server.product.importer

internal interface ProductDumps {
    fun full(): ProductDump

    fun daily(file: DailyFile): ProductDump

    suspend fun dailyFiles(): List<DailyFile>
}
