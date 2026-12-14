package app.carbpeek.feature.preferences.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey

internal interface ReviewPromptPersistence {
    suspend fun recordSuccessfulLookup()
    suspend fun resetSuccessfulLookups()
    suspend fun claimReviewRequest(requiredSuccesses: Int): Boolean
}

internal class ReviewPromptPersistenceImpl(
    private val dataStore: DataStore<Preferences>,
) : ReviewPromptPersistence {

    override suspend fun recordSuccessfulLookup() {
        dataStore.edit {
            it[SUCCESSFUL_LOOKUPS_IN_A_ROW] = (it[SUCCESSFUL_LOOKUPS_IN_A_ROW] ?: 0) + 1
        }
    }

    override suspend fun resetSuccessfulLookups() {
        dataStore.edit {
            it[SUCCESSFUL_LOOKUPS_IN_A_ROW] = 0
        }
    }

    override suspend fun claimReviewRequest(requiredSuccesses: Int): Boolean {
        var isClaimed = false
        dataStore.edit {
            isClaimed = it[REVIEW_REQUESTED] != true && (it[SUCCESSFUL_LOOKUPS_IN_A_ROW] ?: 0) >= requiredSuccesses
            if (isClaimed) it[REVIEW_REQUESTED] = true
        }
        return isClaimed
    }

    private companion object {
        val SUCCESSFUL_LOOKUPS_IN_A_ROW = intPreferencesKey("successfulLookupsInARow")
        val REVIEW_REQUESTED = booleanPreferencesKey("reviewRequested")
    }
}
