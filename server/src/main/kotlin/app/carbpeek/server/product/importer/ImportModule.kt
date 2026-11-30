package app.carbpeek.server.product.importer

import app.carbpeek.server.config.MetaConfig
import app.carbpeek.server.db.Database
import app.carbpeek.server.db.createImportDataSource
import app.carbpeek.server.product.openfoodfacts.OpenFoodFactsDump
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.onClose
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.withOptions
import org.koin.dsl.module
import javax.sql.DataSource
import kotlin.time.Clock

val importModule =
    module {
        singleOf(::createImportDataSource) withOptions {
            bind<DataSource>()
            onClose { it?.close() }
        }
        singleOf(::Database)
        single<ProductDump> {
            OpenFoodFactsDump(
                config = get(),
                serverVersion = get<MetaConfig>().serverVersion,
            )
        }
        singleOf(::JooqImportRepository) { bind<ImportRepository>() }
        single<Clock> { Clock.System }
        singleOf(::ImportRunRecorder)
        singleOf(::ProductImporter)
    }
