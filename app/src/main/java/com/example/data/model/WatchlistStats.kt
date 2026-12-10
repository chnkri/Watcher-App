package com.example.data.model

import java.util.Locale
import kotlin.math.roundToInt

enum class StatsScope(val label: String) {
    WATCHED("Watched"),
    ALL_SAVED("Full Watchlist")
}

data class RatingBucket(
    val label: String,
    val shortLabel: String,
    val count: Int,
    val fraction: Float
)

data class GenreStat(
    val genre: String,
    val count: Int,
    val fraction: Float
)

data class WatchlistStatsSummary(
    val scope: StatsScope,
    val totalItemsInLibrary: Int,
    val watchedCount: Int,
    val toWatchCount: Int,
    val scopeItemCount: Int,
    val moviesCount: Int,
    val seriesCount: Int,
    val watchedMoviesCount: Int,
    val watchedSeriesCount: Int,
    val totalWatchMinutes: Int,
    val movieWatchMinutes: Int,
    val seriesWatchMinutes: Int,
    val liveRuntimeResolvedCount: Int,
    val estimatedRuntimeCount: Int,
    val averagePersonalRating: Double?,
    val ratedCount: Int,
    val moviesAverageRating: Double?,
    val moviesRatedCount: Int,
    val seriesAverageRating: Double?,
    val seriesRatedCount: Int,
    val averageImdbScore: Double?,
    val imdbScoredCount: Int,
    val ratingBuckets: List<RatingBucket>,
    val topGenres: List<GenreStat>,
    val topRatedTitles: List<WatchlistItem>
) {
    val moviesFraction: Float
        get() = if (scopeItemCount > 0) moviesCount.toFloat() / scopeItemCount.toFloat() else 0f

    val seriesFraction: Float
        get() = if (scopeItemCount > 0) seriesCount.toFloat() / scopeItemCount.toFloat() else 0f

    val moviesPercent: Int
        get() = if (scopeItemCount > 0) (moviesFraction * 100f).roundToInt() else 0

    val seriesPercent: Int
        get() = if (scopeItemCount > 0) (100 - moviesPercent).coerceAtLeast(0) else 0

    val completionFraction: Float
        get() = if (totalItemsInLibrary > 0) watchedCount.toFloat() / totalItemsInLibrary.toFloat() else 0f

    val completionPercent: Int
        get() = if (totalItemsInLibrary > 0) (completionFraction * 100f).roundToInt() else 0

    val formattedTotalWatchTime: String
        get() = WatchlistStatsCalculator.formatDuration(totalWatchMinutes)

    val formattedMovieWatchTime: String
        get() = WatchlistStatsCalculator.formatDuration(movieWatchMinutes)

    val formattedSeriesWatchTime: String
        get() = WatchlistStatsCalculator.formatDuration(seriesWatchMinutes)

    val formattedTotalHours: String
        get() {
            val hours = totalWatchMinutes / 60.0
            return if (hours >= 10.0) {
                String.format(Locale.US, "%.0f hrs", hours)
            } else {
                String.format(Locale.US, "%.1f hrs", hours)
            }
        }
}

object WatchlistStatsCalculator {
    const val DEFAULT_MOVIE_RUNTIME_MINUTES = 115
    const val DEFAULT_SERIES_RUNTIME_MINUTES = 480

    fun compute(
        allItems: List<WatchlistItem>,
        runtimeMinutesByTitleId: Map<String, Int>,
        scope: StatsScope
    ): WatchlistStatsSummary {
        val watchedItems = allItems.filter { it.watched }
        val toWatchCount = allItems.size - watchedItems.size
        val watchedMoviesCount = watchedItems.count { it.resolvedMediaType() == MediaType.MOVIE }
        val watchedSeriesCount = watchedItems.size - watchedMoviesCount

        val scopedItems = when (scope) {
            StatsScope.WATCHED -> watchedItems
            StatsScope.ALL_SAVED -> allItems
        }

        val movies = scopedItems.filter { it.resolvedMediaType() == MediaType.MOVIE }
        val series = scopedItems.filter { it.resolvedMediaType() == MediaType.SERIES }

        var movieMinutes = 0
        var seriesMinutes = 0
        var liveResolved = 0
        var estimated = 0

        scopedItems.forEach { item ->
            val key = item.titleId.ifBlank { item.id }
            val liveRuntime = runtimeMinutesByTitleId[key]
                ?: runtimeMinutesByTitleId[item.id]
            val mediaType = item.resolvedMediaType()
            val resolvedMinutes = if (liveRuntime != null && liveRuntime > 0) {
                liveResolved++
                liveRuntime
            } else {
                estimated++
                if (mediaType == MediaType.SERIES) {
                    DEFAULT_SERIES_RUNTIME_MINUTES
                } else {
                    DEFAULT_MOVIE_RUNTIME_MINUTES
                }
            }
            if (mediaType == MediaType.SERIES) {
                seriesMinutes += resolvedMinutes
            } else {
                movieMinutes += resolvedMinutes
            }
        }

        // Ratings: compute personal ratings across scoped items (with fallback to all rated items if scope=WATCHED and a user rated before marking watched)
        val ratedPairs = scopedItems.mapNotNull { item ->
            item.resolvedUserRating()?.let { rating -> item to rating }
        }
        val movieRatings = ratedPairs
            .filter { it.first.resolvedMediaType() == MediaType.MOVIE }
            .map { it.second }
        val seriesRatings = ratedPairs
            .filter { it.first.resolvedMediaType() == MediaType.SERIES }
            .map { it.second }

        val avgPersonal = ratedPairs
            .takeIf { it.isNotEmpty() }
            ?.map { it.second }
            ?.average()
        val avgMovieRating = movieRatings.takeIf { it.isNotEmpty() }?.average()
        val avgSeriesRating = seriesRatings.takeIf { it.isNotEmpty() }?.average()

        val imdbScores = scopedItems.mapNotNull { it.imdbScore?.takeIf { score -> score > 0.0 } }
        val avgImdb = imdbScores.takeIf { it.isNotEmpty() }?.average()

        val bucketDefs = listOf(
            Triple("4.5 – 5.0 ★", "5★", 4.5 to 5.01),
            Triple("3.5 – 4.0 ★", "4★", 3.5 to 4.49),
            Triple("2.5 – 3.0 ★", "3★", 2.5 to 3.49),
            Triple("1.5 – 2.0 ★", "2★", 1.5 to 2.49),
            Triple("0.0 – 1.0 ★", "1★", 0.0 to 1.49)
        )
        val maxBucketCount = bucketDefs.maxOfOrNull { (_, _, range) ->
            ratedPairs.count { (_, r) -> r >= range.first && r <= range.second }
        }?.coerceAtLeast(1) ?: 1

        val buckets = bucketDefs.map { (label, shortLabel, range) ->
            val count = ratedPairs.count { (_, r) -> r >= range.first && r <= range.second }
            RatingBucket(
                label = label,
                shortLabel = shortLabel,
                count = count,
                fraction = if (ratedPairs.isEmpty()) 0f else count.toFloat() / maxBucketCount.toFloat()
            )
        }

        val genreCounts = linkedMapOf<String, Int>()
        scopedItems.forEach { item ->
            item.genres
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.US) }
                .forEach { genre ->
                    val canonicalKey = genreCounts.keys.firstOrNull { it.equals(genre, ignoreCase = true) } ?: genre
                    genreCounts[canonicalKey] = (genreCounts[canonicalKey] ?: 0) + 1
                }
        }
        val sortedGenres = genreCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase(Locale.US) })
            .take(5)
        val maxGenreCount = sortedGenres.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
        val topGenres = sortedGenres.map { (genre, count) ->
            GenreStat(
                genre = genre,
                count = count,
                fraction = count.toFloat() / maxGenreCount.toFloat()
            )
        }

        val topRatedTitles = ratedPairs
            .sortedWith(
                compareByDescending<Pair<WatchlistItem, Double>> { it.second }
                    .thenByDescending { it.first.imdbScore ?: 0.0 }
                    .thenBy { it.first.title.lowercase(Locale.US) }
            )
            .take(6)
            .map { it.first }

        return WatchlistStatsSummary(
            scope = scope,
            totalItemsInLibrary = allItems.size,
            watchedCount = watchedItems.size,
            toWatchCount = toWatchCount,
            scopeItemCount = scopedItems.size,
            moviesCount = movies.size,
            seriesCount = series.size,
            watchedMoviesCount = watchedMoviesCount,
            watchedSeriesCount = watchedSeriesCount,
            totalWatchMinutes = movieMinutes + seriesMinutes,
            movieWatchMinutes = movieMinutes,
            seriesWatchMinutes = seriesMinutes,
            liveRuntimeResolvedCount = liveResolved,
            estimatedRuntimeCount = estimated,
            averagePersonalRating = avgPersonal,
            ratedCount = ratedPairs.size,
            moviesAverageRating = avgMovieRating,
            moviesRatedCount = movieRatings.size,
            seriesAverageRating = avgSeriesRating,
            seriesRatedCount = seriesRatings.size,
            averageImdbScore = avgImdb,
            imdbScoredCount = imdbScores.size,
            ratingBuckets = buckets,
            topGenres = topGenres,
            topRatedTitles = topRatedTitles
        )
    }

    fun formatDuration(totalMinutes: Int): String {
        val safeMinutes = totalMinutes.coerceAtLeast(0)
        if (safeMinutes == 0) return "0m"
        val days = safeMinutes / (24 * 60)
        val hours = (safeMinutes % (24 * 60)) / 60
        val minutes = safeMinutes % 60
        return when {
            days > 0 && hours > 0 -> "${days}d ${hours}h"
            days > 0 -> "${days}d"
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatAverageRating(rating: Double?): String {
        if (rating == null || rating.isNaN() || rating.isInfinite()) return "—"
        return String.format(Locale.US, "%.2f", rating)
    }
}
