package app.carbpeek.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val dataStoreModule = module {
    single<DataStore<Preferences>> { createDietPreferencesDataStore(androidContext()) }
    singleOf(::InstallIdPersistenceImpl) bind InstallIdPersistence::class
}
