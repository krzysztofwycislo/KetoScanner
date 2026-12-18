package app.carbpeek

import android.app.Application
import androidx.work.Configuration
import app.carbpeek.core.common.StartupTaskRunner
import app.carbpeek.core.database.databaseModule
import app.carbpeek.core.datastore.dataStoreModule
import app.carbpeek.di.appModules
import app.carbpeek.feature.about.ui.aboutUiModule
import app.carbpeek.feature.analysis.domain.analysisDomainModule
import app.carbpeek.feature.favourites.data.favouritesDataModule
import app.carbpeek.feature.favourites.ui.favouritesUiModule
import app.carbpeek.feature.history.data.historyDataModule
import app.carbpeek.feature.history.ui.historyUiModule
import app.carbpeek.feature.home.ui.homeUiModule
import app.carbpeek.feature.onboarding.ui.onboardingUiModule
import app.carbpeek.feature.preferences.data.preferencesDataModule
import app.carbpeek.feature.preferences.ui.preferencesUiModule
import app.carbpeek.feature.product.data.productDataModule
import app.carbpeek.feature.product.ui.productUiModule
import app.carbpeek.feature.report.data.reportDataModule
import app.carbpeek.feature.report.ui.reportUiModule
import app.carbpeek.feature.scanner.ui.scannerUiModule
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin


@Suppress("unused")
class CarbPeekApplication : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration by inject()

    override fun onCreate(){
        super.onCreate()

        startKoin {
            androidContext(this@CarbPeekApplication)
            modules(
                appModules,
                analysisDomainModule,
                databaseModule,
                dataStoreModule,
                historyDataModule,
                historyUiModule,
                homeUiModule,
                productDataModule,
                productUiModule,
                scannerUiModule,
                preferencesDataModule,
                preferencesUiModule,
                favouritesDataModule,
                favouritesUiModule,
                aboutUiModule,
                onboardingUiModule,
                reportDataModule,
                reportUiModule,
            )
        }
        get<StartupTaskRunner>().start()
    }
}
