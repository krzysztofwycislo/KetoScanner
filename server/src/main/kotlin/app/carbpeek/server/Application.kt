package app.carbpeek.server

import app.carbpeek.server.common.Outcome
import app.carbpeek.server.common.fold
import app.carbpeek.server.config.AppConfig
import app.carbpeek.server.config.HttpConfig
import app.carbpeek.server.config.MetaConfig
import app.carbpeek.server.config.ReportConfig
import app.carbpeek.server.config.configModule
import app.carbpeek.server.db.DatabaseHealthCheck
import app.carbpeek.server.db.Migrations
import app.carbpeek.server.db.databaseModule
import app.carbpeek.server.http.healthRoutes
import app.carbpeek.server.http.installAppVersionGate
import app.carbpeek.server.http.installErrorHandling
import app.carbpeek.server.http.installRateLimiting
import app.carbpeek.server.http.installRequestId
import app.carbpeek.server.http.metaRoutes
import app.carbpeek.server.http.productRoutes
import app.carbpeek.server.http.reportRoutes
import app.carbpeek.server.jobs.runFullImport
import app.carbpeek.server.jobs.runImportUpdate
import app.carbpeek.server.product.LookupStatsLogger
import app.carbpeek.server.product.ProductLookup
import app.carbpeek.server.product.productModule
import app.carbpeek.server.report.ReportCleaner
import app.carbpeek.server.report.ReportService
import app.carbpeek.server.report.reportModule
import app.carbpeek.shared.contract.ApiJson
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.ktor.ext.get
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger
import kotlin.system.exitProcess

private const val IMPORT_FULL = "import-full"
private const val IMPORT_UPDATE = "import-update"
private const val SUCCESS_EXIT_CODE = 0
private const val FAILURE_EXIT_CODE = 1
private const val USAGE_EXIT_CODE = 2

fun main(args: Array<String>) {
    when (args.toList()) {
        emptyList<String>() -> {
            val config = AppConfig.fromEnvironment(System.getenv())
            embeddedServer(
                factory = Netty,
                port = config.port,
                host = "0.0.0.0",
            ) {
                serverModule(config)
            }.start(wait = true)
        }

        listOf(IMPORT_FULL) -> {
            exitProcess(
                exitCodeOf(
                    runFullImport(AppConfig.fromEnvironment(System.getenv())),
                ),
            )
        }

        listOf(IMPORT_UPDATE) -> {
            exitProcess(
                exitCodeOf(
                    runImportUpdate(AppConfig.fromEnvironment(System.getenv())),
                ),
            )
        }

        else -> {
            System.err.println("Usage: carbpeek-server [$IMPORT_FULL | $IMPORT_UPDATE]")
            exitProcess(USAGE_EXIT_CODE)
        }
    }
}

private fun exitCodeOf(outcome: Outcome<*>): Int =
    outcome.fold(
        onSuccess = { SUCCESS_EXIT_CODE },
        onFailure = { FAILURE_EXIT_CODE },
    )

fun Application.serverModule(config: AppConfig) {
    module(listOf(configModule(config), databaseModule, productModule, reportModule))
    get<Migrations>().migrate()
    val statsLogger = get<LookupStatsLogger>()
    val reportCleaner = get<ReportCleaner>()
    val scope = get<CoroutineScope>()
    scope.launch { statsLogger.run() }
    scope.launch { reportCleaner.run() }
}

internal fun Application.module(koinModules: List<Module>) {
    install(Koin) {
        slf4jLogger()
        modules(koinModules)
    }
    installRequestId()
    installErrorHandling()
    install(ContentNegotiation) {
        json(ApiJson)
    }
    val meta = get<MetaConfig>()
    installAppVersionGate(meta)
    val reportConfig = get<ReportConfig>()
    installRateLimiting(http = get<HttpConfig>(), report = reportConfig)
    val healthCheck = get<DatabaseHealthCheck>()
    val productLookup = get<ProductLookup>()
    val reportService = get<ReportService>()
    routing {
        healthRoutes(healthCheck)
        metaRoutes(meta)
        productRoutes(productLookup)
        reportRoutes(service = reportService, uploadTimeLimit = reportConfig.uploadTimeLimit)
    }
}
