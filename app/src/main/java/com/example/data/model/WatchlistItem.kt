package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import kotlin.math.round

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val titleId: String = "",
    val title: String = "",
    val mediaType: String = "MOVIE",
    val releaseYear: Long? = null,
    val posterUrl: String? = null,
    val shortDescription: String? = null,
    val imdbScore: Double? = null,
    val justWatchPath: String? = null,
    val genres: List<String> = emptyList(),
    val userRating: Double? = null,
    val customListIds: List<String> = emptyList(),
    val alertEnabled: Boolean = true,
    val watched: Boolean = false,
    val availableCountryCodes: List<String> = emptyList(),
    val newlyAvailableCountryCodes: List<String> = emptyList(),
    @ServerTimestamp val lastCheckedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMediaType(): MediaType =
        MediaType.entries.firstOrNull { it.name == mediaType } ?: MediaType.MOVIE

    /**
     * Returns the user's personal rating on the 0.0..5.0 half-star scale.
     * Transparently converts any legacy 6..10 Firestore scores by halving them to 3.0..5.0.
     */
    fun resolvedUserRating(): Double? = normalizeHalfStarRating(userRating, allowLegacyScale = true)

    fun toStreamingTitle(): StreamingTitle = StreamingTitle(
        id = titleId.ifBlank { id },
        title = title,
        mediaType = resolvedMediaType(),
        releaseYear = releaseYear?.toInt(),
        posterUrl = posterUrl,
        shortDescription = shortDescription,
        imdbScore = imdbScore,
        runtimeMinutes = null,
        genres = genres,
        justWatchPath = justWatchPath
    )

    companion object {
        private val INVALID_ID_CHARS = Regex("[^a-zA-Z0-9_\\-]")

        fun sanitizeDocId(rawTitleId: String): String {
            val cleaned = rawTitleId.trim().replace(INVALID_ID_CHARS, "_").take(128)
            return cleaned.ifBlank { "title_${rawTitleId.hashCode().toUInt()}" }
        }

        /**
         * Snaps a rating to the nearest 0.50 increment within [0.0, 5.0].
         * When [allowLegacyScale] is true, values > 5.0 (legacy 1-10 ratings) are divided by 2 first.
         */
        fun normalizeHalfStarRating(raw: Double?, allowLegacyScale: Boolean = false): Double? {
            if (raw == null || raw.isNaN() || raw.isInfinite()) return null
            val scaled = if (allowLegacyScale && raw > 5.0) raw / 2.0 else raw
            val snapped = round(scaled * 2.0) / 2.0
            return snapped.coerceIn(0.0, 5.0)
        }

        /** Formats a 0.0..5.0 half-star rating concisely (e.g. "0.0", "2.5", "4.5", "5.0"). */
        fun formatStarRating(rating: Double): String {
            val normalized = normalizeHalfStarRating(rating, allowLegacyScale = true) ?: 0.0
            return String.format(Locale.US, "%.1f", normalized)
        }

        /** Formats a 0.0..5.0 half-star rating with 2 decimal places (e.g. "4.50", "0.50"). */
        fun formatStarRatingExact(rating: Double): String {
            val normalized = normalizeHalfStarRating(rating, allowLegacyScale = true) ?: 0.0
            return String.format(Locale.US, "%.2f", normalized)
        }
    }
}

enum class CustomWatchlistKind {
    GENRE,
    RATED_WATCHED,
    CUSTOM
}

enum class WatchlistMediaScope(val label: String) {
    ALL("Movies & Series"),
    MOVIE("Movies"),
    SERIES("Series")
}

@Keep
@IgnoreExtraProperties
data class CustomWatchlist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val listKind: String = CustomWatchlistKind.GENRE.name,
    val mediaScope: String = WatchlistMediaScope.MOVIE.name,
    val genreFilter: String? = null,
    val minUserRating: Double? = null,
    val watchedOnly: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedKind(): CustomWatchlistKind =
        CustomWatchlistKind.entries.firstOrNull { it.name == listKind } ?: CustomWatchlistKind.GENRE

    fun resolvedMediaScope(): WatchlistMediaScope =
        WatchlistMediaScope.entries.firstOrNull { it.name == mediaScope } ?: WatchlistMediaScope.ALL

    fun resolvedMinUserRating(): Double? {
        val raw = minUserRating ?: return null
        if (raw <= 0.0) return null
        return WatchlistItem.normalizeHalfStarRating(raw, allowLegacyScale = true)
    }

    fun matches(item: WatchlistItem): Boolean {
        val isExplicitlyPinned = id.isNotBlank() && id in item.customListIds
        val scope = resolvedMediaScope()
        val mediaMatches = when (scope) {
            WatchlistMediaScope.ALL -> true
            WatchlistMediaScope.MOVIE -> item.resolvedMediaType() == MediaType.MOVIE
            WatchlistMediaScope.SERIES -> item.resolvedMediaType() == MediaType.SERIES
        }

        return when (resolvedKind()) {
            CustomWatchlistKind.CUSTOM -> isExplicitlyPinned
            CustomWatchlistKind.GENRE -> {
                if (isExplicitlyPinned) return true
                if (!mediaMatches) return false
                val targetGenre = genreFilter?.trim().orEmpty()
                if (targetGenre.isBlank()) true
                else item.genres.any { genre ->
                    genre.equals(targetGenre, ignoreCase = true) ||
                        genre.contains(targetGenre, ignoreCase = true) ||
                        targetGenre.contains(genre, ignoreCase = true)
                }
            }
            CustomWatchlistKind.RATED_WATCHED -> {
                if (!mediaMatches || !item.watched) return false
                val minRating = resolvedMinUserRating()
                if (minRating == null) true
                else (item.resolvedUserRating() ?: -1.0) >= minRating
            }
        }
    }

    fun subtitleDescription(): String {
        val scopeLabel = resolvedMediaScope().label
        return when (resolvedKind()) {
            CustomWatchlistKind.GENRE -> {
                val genre = genreFilter?.takeIf { it.isNotBlank() } ?: "All Genres"
                "$genre • $scopeLabel"
            }
            CustomWatchlistKind.RATED_WATCHED -> {
                val minR = resolvedMinUserRating()
                if (minR != null) {
                    val formatted = WatchlistItem.formatStarRating(minR)
                    val suffix = if (minR >= 5.0) "★" else "★+"
                    "Watched • $formatted$suffix • $scopeLabel"
                } else {
                    "All Watched • Sorted by Rating • $scopeLabel"
                }
            }
            CustomWatchlistKind.CUSTOM -> "Custom Collection • $scopeLabel"
        }
    }

    companion object {
        val PRESET_GENRES: List<String> = listOf(
            "Action",
            "Sci-Fi",
            "Thriller",
            "Drama",
            "Comedy",
            "Crime",
            "Horror",
            "Romance",
            "Fantasy",
            "Animation",
            "Mystery",
            "Documentary"
        )

        fun generateListId(name: String, seed: Long = System.currentTimeMillis()): String {
            val slug = name.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(40)
                .ifBlank { "list" }
            return "wl_${slug}_${(seed % 100000L)}"
        }
    }
}

object WatchlistShareFormatter {
    fun formatForSharing(
        listTitle: String,
        subtitle: String? = null,
        items: List<WatchlistItem>
    ): String = buildString {
        append("🎬 ").append(listTitle)
        if (!subtitle.isNullOrBlank()) {
            append(" (").append(subtitle).append(")")
        }
        append("\n")
        append(items.size).append(if (items.size == 1) " title" else " titles")
        append(" • Shared from Watcher\n")
        append("────────────────────\n")

        if (items.isEmpty()) {
            append("No titles added to this watchlist yet.")
        } else {
            items.forEachIndexed { index, item ->
                val typeTag = if (item.resolvedMediaType() == MediaType.SERIES) "Series" else "Movie"
                append(index + 1).append(". ").append(item.title)
                item.releaseYear?.let { append(" (").append(it).append(")") }
                append(" [").append(typeTag).append("]")

                val metaParts = mutableListOf<String>()
                if (item.watched) metaParts.add("✓ Watched")
                item.resolvedUserRating()?.let {
                    metaParts.add("My Rating: ★ ${WatchlistItem.formatStarRating(it)}/5")
                }
                item.imdbScore?.let { metaParts.add("IMDb ${"%.1f".format(it)}") }
                if (item.genres.isNotEmpty()) metaParts.add(item.genres.take(2).joinToString(", "))
                if (item.availableCountryCodes.isNotEmpty()) {
                    metaParts.add("Streaming in ${item.availableCountryCodes.size} countries")
                }

                if (metaParts.isNotEmpty()) {
                    append("\n   ").append(metaParts.joinToString(" • "))
                }
                item.justWatchPath?.takeIf { it.isNotBlank() }?.let { path ->
                    val url = if (path.startsWith("http")) path else "https://www.justwatch.com$path"
                    append("\n   ").append(url)
                }
                if (index < items.lastIndex) append("\n\n")
            }
        }
    }
}
