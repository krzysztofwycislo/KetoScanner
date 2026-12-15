package app.carbpeek.server.report

import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.onClose
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.withOptions
import org.koin.dsl.module

val reportModule =
    module {
        singleOf(::createS3Client) withOptions {
            onClose { it?.close() }
        }
        singleOf(::S3ReportPhotoStorage) { bind<ReportPhotoStorage>() }
        singleOf(::JooqReportRepository) { bind<ReportRepository>() }
        singleOf(::ReportServiceImpl) { bind<ReportService>() }
        singleOf(::ReportCleaner)
    }
