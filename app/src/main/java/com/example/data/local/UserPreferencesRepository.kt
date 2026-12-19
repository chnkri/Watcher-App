package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.WatchlistSortMode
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
        val WATCHLIST_SORT_MODE = stringPreferencesKey("watchlist_sort_mode")
        val AI_ASSISTANT_ENABLED = booleanPreferencesKey("pref_ai_assistant_enabled")
        val SHOW_DISCOVERY_FILTERS = booleanPreferencesKey("pref_show_discovery_filters")
        val SHOW_WATCHLIST_AUTO_SORT = booleanPreferencesKey("pref_show_watchlist_auto_sort")
        val SHOW_WATCHLIST_RECOMMENDATIONS = booleanPreferencesKey("pref_show_watchlist_recs")
        val SHOW_NEXT_WATCH_SUGGESTIONS = booleanPreferencesKey("pref_show_next_watch")
        val SHOW_SERIES_SEASONS = booleanPreferencesKey("pref_show_series_seasons")
        val SHOW_CRITIC_RATINGS = booleanPreferencesKey("pref_show_critic_ratings")
        val LIQUID_GLASS_INTENSITY = floatPreferencesKey("pref_liquid_glass_intensity")
        val COLOR_THEME = stringPreferencesKey("pref_color_theme")
        val CONTENT_SAFETY_FILTER = stringPreferencesKey("pref_content_safety_filter")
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

    val watchlistSortMode: Flow<WatchlistSortMode> = context.userPreferencesDataStore.data.map { prefs ->
        WatchlistSortMode.fromStored(prefs[Keys.WATCHLIST_SORT_MODE])
    }

    val displayPreferences: Flow<AppDisplayPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        AppDisplayPreferences(
            aiAssistantEnabled = prefs[Keys.AI_ASSISTANT_ENABLED] ?: true,
            showDiscoveryFilters = prefs[Keys.SHOW_DISCOVERY_FILTERS] ?: true,
            showWatchlistAutoSort = prefs[Keys.SHOW_WATCHLIST_AUTO_SORT] ?: true,
            showWatchlistRecommendations = prefs[Keys.SHOW_WATCHLIST_RECOMMENDATIONS] ?: true,
            showNextWatchSuggestions = prefs[Keys.SHOW_NEXT_WATCH_SUGGESTIONS] ?: true,
            showSeriesSeasons = prefs[Keys.SHOW_SERIES_SEASONS] ?: true,
            showCriticRatings = prefs[Keys.SHOW_CRITIC_RATINGS] ?: true,
            liquidGlassIntensity = (prefs[Keys.LIQUID_GLASS_INTENSITY]
                ?: AppDisplayPreferences.DEFAULT_LIQUID_GLASS_INTENSITY).coerceIn(0f, 1f),
            colorTheme = AppColorTheme.fromStored(prefs[Keys.COLOR_THEME]),
            contentSafetyFilter = ContentSafetyFilter.fromStored(prefs[Keys.CONTENT_SAFETY_FILTER])
        )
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

    suspend fun setWatchlistSortMode(mode: WatchlistSortMode) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.WATCHLIST_SORT_MODE] = mode.name
        }
    }

    suspend fun setDisplayPreferences(updated: AppDisplayPreferences) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AI_ASSISTANT_ENABLED] = updated.aiAssistantEnabled
            prefs[Keys.SHOW_DISCOVERY_FILTERS] = updated.showDiscoveryFilters
            prefs[Keys.SHOW_WATCHLIST_AUTO_SORT] = updated.showWatchlistAutoSort
            prefs[Keys.SHOW_WATCHLIST_RECOMMENDATIONS] = updated.showWatchlistRecommendations
            prefs[Keys.SHOW_NEXT_WATCH_SUGGESTIONS] = updated.showNextWatchSuggestions
            prefs[Keys.SHOW_SERIES_SEASONS] = updated.showSeriesSeasons
            prefs[Keys.SHOW_CRITIC_RATINGS] = updated.showCriticRatings
            prefs[Keys.LIQUID_GLASS_INTENSITY] = updated.clampedGlassIntensity
            prefs[Keys.COLOR_THEME] = updated.colorTheme.name
            prefs[Keys.CONTENT_SAFETY_FILTER] = updated.contentSafetyFilter.name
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
