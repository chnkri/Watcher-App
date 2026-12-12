package com.example.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.data.model.AppColorTheme
import com.example.data.model.CustomWatchlist
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.MediaType
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class WidgetViewMode(
    val label: String,
    val subtitle: String
) {
    LIST(
        label = "Scrollable List",
        subtitle = "Vertical scrolling list with ratings and streaming counts"
    ),
    CARD_SCROLL(
        label = "Card Scroll",
        subtitle = "Large focus cards with Next / Prev deck controls"
    ),
    GRID(
        label = "Compact Grid",
        subtitle = "2-column tile grid to scan more titles at a glance"
    );

    companion object {
        fun fromStored(raw: String?): WidgetViewMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LIST
    }
}

data class WatchlistWidgetConfig(
    val appWidgetId: Int,
    val sourceKey: String = WatchlistWidgetStore.SOURCE_ALL,
    val sourceLabel: String = "To Watch",
    val viewMode: WidgetViewMode = WidgetViewMode.LIST
)

data class WidgetTitleSnapshot(
    val id: String,
    val titleId: String,
    val title: String,
    val mediaType: String,
    val releaseYear: Int?,
    val imdbScore: Double?,
    val userRating: Double?,
    val watched: Boolean,
    val availableCountriesCount: Int,
    val genres: List<String>,
    val customListIds: List<String>
) {
    fun isSeries(): Boolean =
        mediaType.equals(MediaType.SERIES.name, ignoreCase = true) ||
            mediaType.equals("SHOW", ignoreCase = true)

    fun toWatchlistItem(): WatchlistItem = WatchlistItem(
        id = id,
        titleId = titleId,
        title = title,
        mediaType = mediaType,
        releaseYear = releaseYear?.toLong(),
        imdbScore = imdbScore,
        watched = watched,
        userRating = userRating,
        genres = genres,
        customListIds = customListIds
    )

    fun ratingDisplay(): String? = when {
        userRating != null -> "★ ${WatchlistItem.formatStarRating(userRating)}"
        imdbScore != null -> String.format(Locale.US, "IMDb %.1f", imdbScore)
        else -> null
    }

    fun statusBadge(): String = when {
        watched -> "WATCHED"
        availableCountriesCount > 0 -> "$availableCountriesCount CTY"
        else -> if (isSeries()) "SERIES" else "MOVIE"
    }

    fun metaLine(): String {
        val parts = mutableListOf<String>()
        parts.add(if (isSeries()) "Series" else "Movie")
        releaseYear?.let { parts.add(it.toString()) }
        ratingDisplay()?.let { parts.add(it) }
        genres.firstOrNull()?.let { parts.add(it) }
        return parts.joinToString(" • ")
    }

    fun statusDetailLine(): String = when {
        watched && userRating != null -> "Watched • Rated ★ ${WatchlistItem.formatStarRating(userRating)}/5"
        watched -> "Checked off as watched"
        availableCountriesCount > 0 -> "Streaming in $availableCountriesCount countries"
        else -> "Watching 36 countries for streaming alerts"
    }
}

data class WidgetCustomListSnapshot(
    val id: String,
    val name: String,
    val listKind: String,
    val mediaScope: String,
    val genreFilter: String?,
    val minUserRating: Double?,
    val watchedOnly: Boolean
) {
    fun toCustomWatchlist(): CustomWatchlist = CustomWatchlist(
        id = id,
        name = name,
        listKind = listKind,
        mediaScope = mediaScope,
        genreFilter = genreFilter,
        minUserRating = minUserRating,
        watchedOnly = watchedOnly
    )
}

data class WidgetWatchlistOption(
    val sourceKey: String,
    val label: String,
    val subtitle: String,
    val itemCount: Int,
    val isCustom: Boolean = false
)

object WatchlistWidgetStore {
    private const val PREFS_CONFIG = "watcher_widget_configs_v1"
    private const val PREFS_SNAPSHOT = "watcher_widget_snapshot_v1"

    private const val KEY_ITEMS_JSON = "items_json"
    private const val KEY_CUSTOM_LISTS_JSON = "custom_lists_json"
    private const val KEY_COLOR_THEME = "color_theme"

    const val SOURCE_ALL = "ALL"
    const val SOURCE_MOVIES = "MOVIES"
    const val SOURCE_SERIES = "SERIES"
    const val SOURCE_STREAMING = "STREAMING"
    const val SOURCE_WAITING = "WAITING"
    const val SOURCE_WATCHED = "WATCHED"
    const val CUSTOM_PREFIX = "CUSTOM:"

    private fun configPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE)

    private fun snapshotPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_SNAPSHOT, Context.MODE_PRIVATE)

    fun saveConfig(context: Context, config: WatchlistWidgetConfig) {
        val json = JSONObject().apply {
            put("sourceKey", config.sourceKey)
            put("sourceLabel", config.sourceLabel)
            put("viewMode", config.viewMode.name)
        }
        configPrefs(context).edit {
            putString("widget_${config.appWidgetId}", json.toString())
        }
    }

    fun getConfig(context: Context, appWidgetId: Int): WatchlistWidgetConfig {
        val raw = configPrefs(context).getString("widget_$appWidgetId", null)
            ?: return WatchlistWidgetConfig(appWidgetId = appWidgetId)
        return runCatching {
            val obj = JSONObject(raw)
            WatchlistWidgetConfig(
                appWidgetId = appWidgetId,
                sourceKey = obj.optString("sourceKey", SOURCE_ALL).ifBlank { SOURCE_ALL },
                sourceLabel = obj.optString("sourceLabel", "All Watchlist").ifBlank { "All Watchlist" },
                viewMode = WidgetViewMode.fromStored(obj.optString("viewMode"))
            )
        }.getOrElse { WatchlistWidgetConfig(appWidgetId = appWidgetId) }
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        configPrefs(context).edit {
            remove("widget_$appWidgetId")
        }
    }

    fun saveWatchlistItems(context: Context, items: List<WatchlistItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("titleId", item.titleId)
                    put("title", item.title)
                    put("mediaType", item.mediaType)
                    item.releaseYear?.let { put("releaseYear", it.toInt()) }
                    item.imdbScore?.let { put("imdbScore", it) }
                    item.resolvedUserRating()?.let { put("userRating", it) }
                    put("watched", item.watched)
                    put("availableCount", item.availableCountryCodes.size)
                    put("genres", JSONArray(item.genres))
                    put("customListIds", JSONArray(item.customListIds))
                }
            )
        }
        snapshotPrefs(context).edit(commit = true) {
            putString(KEY_ITEMS_JSON, arr.toString())
        }
    }

    /**
     * Synchronously flips the watched state of a title inside the widget snapshot so all active
     * home screen widgets immediately move the title into or out of "Already Watched".
     */
    fun updateItemWatched(
        context: Context,
        itemId: String,
        titleId: String,
        watched: Boolean
    ): Boolean {
        val raw = snapshotPrefs(context).getString(KEY_ITEMS_JSON, null) ?: return false
        val targetDocId = WatchlistItem.sanitizeDocId(itemId.ifBlank { titleId })
        val targetTitleId = titleId.trim()
        return runCatching {
            val arr = JSONArray(raw)
            var changed = false
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val tId = obj.optString("titleId")
                val matches = (id.isNotBlank() && (id == itemId || WatchlistItem.sanitizeDocId(id) == targetDocId)) ||
                    (tId.isNotBlank() && (tId == targetTitleId || WatchlistItem.sanitizeDocId(tId) == targetDocId))
                if (matches) {
                    obj.put("watched", watched)
                    changed = true
                }
            }
            if (changed) {
                snapshotPrefs(context).edit(commit = true) {
                    putString(KEY_ITEMS_JSON, arr.toString())
                }
            }
            changed
        }.getOrDefault(false)
    }

    fun saveCustomWatchlists(context: Context, lists: List<CustomWatchlist>) {
        val arr = JSONArray()
        lists.forEach { list ->
            arr.put(
                JSONObject().apply {
                    put("id", list.id)
                    put("name", list.name)
                    put("listKind", list.listKind)
                    put("mediaScope", list.mediaScope)
                    list.genreFilter?.let { put("genreFilter", it) }
                    list.minUserRating?.let { put("minUserRating", it) }
                    put("watchedOnly", list.watchedOnly)
                }
            )
        }
        snapshotPrefs(context).edit(commit = true) {
            putString(KEY_CUSTOM_LISTS_JSON, arr.toString())
        }
    }

    fun saveColorTheme(context: Context, theme: AppColorTheme) {
        snapshotPrefs(context).edit(commit = true) {
            putString(KEY_COLOR_THEME, theme.name)
        }
    }

    fun readColorTheme(context: Context): AppColorTheme =
        AppColorTheme.fromStored(snapshotPrefs(context).getString(KEY_COLOR_THEME, null))

    fun readWatchlistItems(context: Context): List<WidgetTitleSnapshot> {
        val raw = snapshotPrefs(context).getString(KEY_ITEMS_JSON, null) ?: return emptyList()
        return parseWatchlistItemsJson(raw)
    }

    fun readCustomWatchlists(context: Context): List<WidgetCustomListSnapshot> {
        val raw = snapshotPrefs(context).getString(KEY_CUSTOM_LISTS_JSON, null) ?: return emptyList()
        return parseCustomWatchlistsJson(raw)
    }

    fun parseWatchlistItemsJson(raw: String): List<WidgetTitleSnapshot> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank()) continue
                    val genresArr = obj.optJSONArray("genres")
                    val genres = buildList {
                        if (genresArr != null) {
                            for (g in 0 until genresArr.length()) {
                                genresArr.optString(g).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    val listIdsArr = obj.optJSONArray("customListIds")
                    val listIds = buildList {
                        if (listIdsArr != null) {
                            for (l in 0 until listIdsArr.length()) {
                                listIdsArr.optString(l).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    add(
                        WidgetTitleSnapshot(
                            id = obj.optString("id"),
                            titleId = obj.optString("titleId"),
                            title = title,
                            mediaType = obj.optString("mediaType", MediaType.MOVIE.name),
                            releaseYear = if (obj.has("releaseYear") && !obj.isNull("releaseYear")) obj.optInt("releaseYear") else null,
                            imdbScore = if (obj.has("imdbScore") && !obj.isNull("imdbScore")) obj.optDouble("imdbScore").takeIf { !it.isNaN() } else null,
                            userRating = if (obj.has("userRating") && !obj.isNull("userRating")) obj.optDouble("userRating").takeIf { !it.isNaN() } else null,
                            watched = obj.optBoolean("watched", false),
                            availableCountriesCount = obj.optInt("availableCount", 0),
                            genres = genres,
                            customListIds = listIds
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun parseCustomWatchlistsJson(raw: String): List<WidgetCustomListSnapshot> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isBlank() || name.isBlank()) continue
                    add(
                        WidgetCustomListSnapshot(
                            id = id,
                            name = name,
                            listKind = obj.optString("listKind", CustomWatchlistKind.CUSTOM.name),
                            mediaScope = obj.optString("mediaScope", WatchlistMediaScope.ALL.name),
                            genreFilter = obj.optString("genreFilter").takeIf { it.isNotBlank() && !obj.isNull("genreFilter") },
                            minUserRating = if (obj.has("minUserRating") && !obj.isNull("minUserRating")) {
                                obj.optDouble("minUserRating").takeIf { !it.isNaN() }
                            } else {
                                null
                            },
                            watchedOnly = obj.optBoolean("watchedOnly", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun filterItemsForSource(
        items: List<WidgetTitleSnapshot>,
        customLists: List<WidgetCustomListSnapshot>,
        sourceKey: String
    ): List<WidgetTitleSnapshot> {
        return when {
            sourceKey == SOURCE_ALL -> items.filter { !it.watched }
            sourceKey == SOURCE_MOVIES -> items.filter { !it.watched && !it.isSeries() }
            sourceKey == SOURCE_SERIES -> items.filter { !it.watched && it.isSeries() }
            sourceKey == SOURCE_STREAMING -> items.filter { !it.watched && it.availableCountriesCount > 0 }
            sourceKey == SOURCE_WAITING -> items.filter { !it.watched && it.availableCountriesCount == 0 }
            sourceKey == SOURCE_WATCHED -> items.filter { it.watched }
            sourceKey.startsWith(CUSTOM_PREFIX) -> {
                val listId = sourceKey.removePrefix(CUSTOM_PREFIX)
                val targetList = customLists.firstOrNull { it.id == listId }?.toCustomWatchlist()
                if (targetList != null) {
                    val keepWatchedOnly = targetList.watchedOnly ||
                        targetList.resolvedKind() == CustomWatchlistKind.RATED_WATCHED
                    items.filter { item ->
                        val matchesRule = targetList.matches(item.toWatchlistItem())
                        if (keepWatchedOnly) matchesRule else (!item.watched && matchesRule)
                    }
                } else {
                    items.filter { !it.watched && listId in it.customListIds }
                }
            }
            else -> items.filter { !it.watched }
        }
    }

    fun resolveSourceLabel(
        config: WatchlistWidgetConfig,
        customLists: List<WidgetCustomListSnapshot>
    ): String {
        if (config.sourceKey.startsWith(CUSTOM_PREFIX)) {
            val listId = config.sourceKey.removePrefix(CUSTOM_PREFIX)
            val customName = customLists.firstOrNull { it.id == listId }?.name
            if (!customName.isNullOrBlank()) return customName
        }
        return when (config.sourceKey) {
            SOURCE_ALL -> "To Watch"
            SOURCE_MOVIES -> "Movies"
            SOURCE_SERIES -> "Series"
            SOURCE_STREAMING -> "Streaming Now"
            SOURCE_WAITING -> "Waiting to Stream"
            SOURCE_WATCHED -> "Already Watched"
            else -> config.sourceLabel
        }
    }

    fun buildAvailableOptions(
        items: List<WidgetTitleSnapshot>,
        customLists: List<WidgetCustomListSnapshot>
    ): List<WidgetWatchlistOption> {
        val builtIns = listOf(
            WidgetWatchlistOption(
                sourceKey = SOURCE_ALL,
                label = "To Watch",
                subtitle = "Unwatched movies & series (checked-off titles move to Already Watched)",
                itemCount = filterItemsForSource(items, customLists, SOURCE_ALL).size
            ),
            WidgetWatchlistOption(
                sourceKey = SOURCE_MOVIES,
                label = "Movies",
                subtitle = "Unwatched movies in your watchlist",
                itemCount = filterItemsForSource(items, customLists, SOURCE_MOVIES).size
            ),
            WidgetWatchlistOption(
                sourceKey = SOURCE_SERIES,
                label = "Series",
                subtitle = "Unwatched TV series in your watchlist",
                itemCount = filterItemsForSource(items, customLists, SOURCE_SERIES).size
            ),
            WidgetWatchlistOption(
                sourceKey = SOURCE_STREAMING,
                label = "Streaming Now",
                subtitle = "Unwatched titles currently streaming",
                itemCount = filterItemsForSource(items, customLists, SOURCE_STREAMING).size
            ),
            WidgetWatchlistOption(
                sourceKey = SOURCE_WAITING,
                label = "Waiting",
                subtitle = "Unwatched titles waiting for streaming",
                itemCount = filterItemsForSource(items, customLists, SOURCE_WAITING).size
            ),
            WidgetWatchlistOption(
                sourceKey = SOURCE_WATCHED,
                label = "Already Watched",
                subtitle = "Completed movies & series checked off in app or widget",
                itemCount = filterItemsForSource(items, customLists, SOURCE_WATCHED).size
            )
        )
        val customs = customLists.map { list ->
            val key = "$CUSTOM_PREFIX${list.id}"
            WidgetWatchlistOption(
                sourceKey = key,
                label = list.name,
                subtitle = "Custom Watchlist",
                itemCount = filterItemsForSource(items, customLists, key).size,
                isCustom = true
            )
        }
        return builtIns + customs
    }
}
