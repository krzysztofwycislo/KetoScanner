package app.carbpeek.server.product.openfoodfacts

import app.carbpeek.server.config.ProductImportConfig
import app.carbpeek.server.product.importer.DailyFile
import app.carbpeek.server.product.importer.ImportKind
import app.carbpeek.server.product.importer.ProductDump
import app.carbpeek.server.product.importer.ProductDumps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration

internal class OpenFoodFactsDumps(
    private val config: ProductImportConfig,
    private val serverVersion: String,
    private val indexTimeout: Duration = OpenFoodFactsFileClient.DEFAULT_TIMEOUT,
) : ProductDumps {
    override fun full(): ProductDump =
        OpenFoodFactsDump(
            url = config.dumpUrl,
            kind = ImportKind.FULL,
            coversUntil = null,
            serverVersion = serverVersion,
        )

    override fun daily(file: DailyFile): ProductDump =
        OpenFoodFactsDump(
            url = file.url,
            kind = ImportKind.DAILY,
            coversUntil = file.coversUntil,
            serverVersion = serverVersion,
        )

    override suspend fun dailyFiles(): List<DailyFile> =
        parseDailyIndex(index = fetchIndex(), indexUrl = config.dailyIndexUrl)

    private suspend fun fetchIndex(): String =
        withContext(Dispatchers.IO) {
            OpenFoodFactsFileClient(serverVersion = serverVersion, timeout = indexTimeout).use { files ->
                files.text(config.dailyIndexUrl)
            }
        }
}
