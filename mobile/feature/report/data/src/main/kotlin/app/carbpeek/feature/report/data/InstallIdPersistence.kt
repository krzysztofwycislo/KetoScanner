package app.carbpeek.feature.report.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlin.uuid.Uuid

internal interface InstallIdPersistence {
    suspend fun getOrCreate(): Uuid
}

internal class InstallIdPersistenceImpl(
    private val dataStore: DataStore<Preferences>,
) : InstallIdPersistence {

    override suspend fun getOrCreate(): Uuid {
        val preferences = dataStore.edit {
            if (INSTALL_ID !in it) {
                it[INSTALL_ID] = Uuid.random().toString()
            }
        }
        return Uuid.parse(checkNotNull(preferences[INSTALL_ID]))
    }

    private companion object {
        val INSTALL_ID = stringPreferencesKey("reportInstallId")
    }
}
