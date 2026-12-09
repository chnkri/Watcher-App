package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "stream_atlas_prefs"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val HOME_COUNTRY_CODE = stringPreferencesKey("home_country_code")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches_delimited")
        val USE_LOCAL_WATCHLIST = booleanPreferencesKey("use_local_watchlist")
    }

    private val defaultCountryCode: String
        get() = Locale.getDefault().country.uppercase().takeIf { it.length == 2 } ?: "US"

    val homeCountryCode: Flow<String> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.HOME_COUNTRY_CODE] ?: defaultCountryCode
    }

    val recentSearches: Flow<List<String>> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.RECENT_SEARCHES]
            ?.split(DELIMITER)
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    val useLocalWatchlist: Flow<Boolean> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.USE_LOCAL_WATCHLIST] ?: false
    }

    suspend fun setHomeCountryCode(code: String) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.HOME_COUNTRY_CODE] = code.uppercase()
        }
    }

    suspend fun setUseLocalWatchlist(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.USE_LOCAL_WATCHLIST] = enabled
        }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim().replace(DELIMITER, " ")
        if (cleaned.length < 2) return
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                ?.split(DELIMITER)
                ?.filter { it.isNotBlank() }
                .orEmpty()
            val updated = (listOf(cleaned) + current.filterNot { it.equals(cleaned, ignoreCase = true) })
                .take(MAX_RECENT)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString(DELIMITER)
        }
    }

    suspend fun clearRecentSearches() {
        context.userPreferencesDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_SEARCHES)
        }
    }

    companion object {
        private const val DELIMITER = "\u001F"
        private const val MAX_RECENT = 8
    }
}
