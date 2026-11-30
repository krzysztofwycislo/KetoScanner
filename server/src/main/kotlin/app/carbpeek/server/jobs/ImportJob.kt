package app.carbpeek.server.jobs

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.ServerError
import app.carbpeek.server.common.outcomeOf
import app.carbpeek.server.config.AppConfig
import app.carbpeek.server.config.configModule
import app.carbpeek.server.db.Migrations
import app.carbpeek.server.product.importer.ImportCounts
import app.carbpeek.server.product.importer.ProductImporter
import app.carbpeek.server.product.importer.importModule
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication
import org.slf4j.LoggerFactory
import kotlin.time.TimeSource

private val logger = LoggerFactory.getLogger("app.carbpeek.server.jobs.ImportJob")

internal fun runFullImport(config: AppConfig): Outcome<ImportCounts> =
    outcomeOf(
        mapError = { e ->
            logger.error("Full import failed: {}: {}", e::class.java.name, e.message)
            ServerError.Internal
        },
    ) {
        val started = TimeSource.Monotonic.markNow()
        Migrations(config.database).migrate()
        val koin = koinApplication { modules(configModule(config), importModule) }
        try {
            runBlocking { koin.koin.get<ProductImporter>().run() }
                .also { counts -> logger.info("Full import succeeded in {}: {}", started.elapsedNow(), counts) }
        } finally {
            koin.close()
        }
    }
