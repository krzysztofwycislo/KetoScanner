package app.carbpeek.server.jobs

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import app.carbpeek.server.config.AppConfig
import app.carbpeek.server.config.configModule
import app.carbpeek.server.db.Migrations
import app.carbpeek.server.product.importer.ImportCounts
import app.carbpeek.server.product.importer.ImportLock
import app.carbpeek.server.product.importer.ImportRepository
import app.carbpeek.server.product.importer.ProductUpdater
import app.carbpeek.server.product.importer.importModule
import kotlinx.coroutines.runBlocking
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.TimeSource

private val logger = LoggerFactory.getLogger("app.carbpeek.server.jobs.ImportJob")

internal fun runFullImport(config: AppConfig): Outcome<ImportCounts> =
    runImportJob(config = config, name = "Full import") { reload() }

internal fun runImportUpdate(config: AppConfig): Outcome<List<ImportCounts>> =
    runImportJob(config = config, name = "Import update") { update() }

private fun <T> runImportJob(
    config: AppConfig,
    name: String,
    work: suspend ProductUpdater.() -> T,
): Outcome<T> =
    outcomeOf(
        mapError = { e ->
            logger.error("{} failed: {}: {}", name, e::class.java.name, e.message)
            ServerError.Internal
        },
    ) {
        val started = TimeSource.Monotonic.markNow()
        Migrations(config.database).migrate()
        val koin = koinApplication { modules(configModule(config), importModule) }
        try {
            runBlocking { runLocked(koin = koin.koin, work = work) }
                .also { counts -> logger.info("{} succeeded in {}: {}", name, started.elapsedNow(), counts) }
        } finally {
            koin.close()
        }
    }

private suspend fun <T> runLocked(
    koin: Koin,
    work: suspend ProductUpdater.() -> T,
): T =
    koin.get<ImportLock>().withLock {
        abandonRunning(koin)
        koin.get<ProductUpdater>().work()
    }

private suspend fun abandonRunning(koin: Koin) {
    val abandoned = koin.get<ImportRepository>().abandonRunning(finishedAt = koin.get<Clock>().now())
    if (abandoned > 0) {
        logger.warn("Marked {} abandoned import runs as failed", abandoned)
    }
}
