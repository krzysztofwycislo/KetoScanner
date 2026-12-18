package app.carbpeek.feature.report.data

import androidx.core.net.toUri
import app.carbpeek.core.common.StartupTask
import app.carbpeek.feature.report.api.ReportPhotoStore
import app.carbpeek.feature.report.api.ReportRepository
import app.carbpeek.feature.report.data.delivery.ReportDelivery
import app.carbpeek.feature.report.data.delivery.ReportScheduler
import app.carbpeek.feature.report.data.delivery.WorkManagerReportScheduler
import app.carbpeek.feature.report.data.delivery.createWorkManagerConfiguration
import app.carbpeek.feature.report.data.photo.CoilPhotoEncoder
import app.carbpeek.feature.report.data.photo.PhotoEncoder
import app.carbpeek.feature.report.data.photo.ReportPhotoStoreImpl
import app.carbpeek.feature.report.data.waiting.WaitingReportStore
import app.carbpeek.feature.report.data.waiting.WaitingReportStoreImpl
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module
import java.io.File

val reportDataModule = module {
    singleOf(::ReportRepositoryImpl) bind ReportRepository::class
    singleOf(::ReportDelivery)
    factoryOf(::ResumeWaitingReportsTask) bind StartupTask::class
    single { createWorkManagerConfiguration(errorReporter = get()) }
    single<ReportScheduler> {
        WorkManagerReportScheduler(
            context = androidContext(),
            dispatchers = get(),
        )
    }
    single<WaitingReportStore> {
        WaitingReportStoreImpl(
            directory = File(androidContext().filesDir, "waiting-reports"),
            dispatchers = get(),
        )
    }
    single<PhotoEncoder> {
        CoilPhotoEncoder(
            context = androidContext(),
            imageLoader = get(),
            dispatchers = get(),
        )
    }
    single<ReportPhotoStore> {
        val context = androidContext()
        ReportPhotoStoreImpl(
            directory = File(context.filesDir, "report-photos"),
            openSource = { uri -> context.contentResolver.openInputStream(uri.toUri()) },
            dispatchers = get(),
        )
    }
}
