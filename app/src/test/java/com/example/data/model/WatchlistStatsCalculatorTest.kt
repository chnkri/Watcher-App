package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WatchlistStatsCalculatorTest {

    @Test
    fun computeWatchedStats_calculatesWatchTimeSplitAndAverageRatings() {
        val items = listOf(
            WatchlistItem(
                id = "tm1",
                titleId = "tm1",
                title = "Dune",
                mediaType = MediaType.MOVIE.name,
                watched = true,
                userRating = 4.5,
                imdbScore = 8.0,
                genres = listOf("Sci-Fi", "Action")
            ),
            WatchlistItem(
                id = "tm2",
                titleId = "tm2",
                title = "Arrival",
                mediaType = MediaType.MOVIE.name,
                watched = true,
                userRating = 5.0,
                imdbScore = 7.9,
                genres = listOf("Sci-Fi", "Drama")
            ),
            WatchlistItem(
                id = "ts1",
                titleId = "ts1",
                title = "Dark",
                mediaType = MediaType.SERIES.name,
                watched = true,
                userRating = 4.0,
                imdbScore = 8.7,
                genres = listOf("Sci-Fi", "Mystery")
            ),
            WatchlistItem(
                id = "tm3",
                titleId = "tm3",
                title = "Unwatched Film",
                mediaType = MediaType.MOVIE.name,
                watched = false,
                userRating = null,
                imdbScore = 7.5,
                genres = listOf("Comedy")
            )
        )

        val runtimes = mapOf(
            "tm1" to 155,
            "tm2" to 116,
            "ts1" to 1400
        )

        val summary = WatchlistStatsCalculator.compute(
            allItems = items,
            runtimeMinutesByTitleId = runtimes,
            scope = StatsScope.WATCHED
        )

        assertEquals(4, summary.totalItemsInLibrary)
        assertEquals(3, summary.watchedCount)
        assertEquals(1, summary.toWatchCount)
        assertEquals(2, summary.moviesCount)
        assertEquals(1, summary.seriesCount)
        assertEquals(271, summary.movieWatchMinutes)
        assertEquals(1400, summary.seriesWatchMinutes)
        assertEquals(1671, summary.totalWatchMinutes)
        assertEquals("1d 3h", summary.formattedTotalWatchTime)
        assertEquals(3, summary.liveRuntimeResolvedCount)
        assertEquals(0, summary.estimatedRuntimeCount)
        assertEquals(3, summary.ratedCount)
        assertNotNull(summary.averagePersonalRating)
        assertEquals(4.5, summary.averagePersonalRating!!, 0.001)
        assertEquals(4.75, summary.moviesAverageRating!!, 0.001)
        assertEquals(4.0, summary.seriesAverageRating!!, 0.001)
        assertEquals("Sci-Fi", summary.topGenres.first().genre)
        assertEquals(3, summary.topGenres.first().count)
    }

    @Test
    fun computeEmptyList_returnsZeroedSummarySafely() {
        val summary = WatchlistStatsCalculator.compute(
            allItems = emptyList(),
            runtimeMinutesByTitleId = emptyMap(),
            scope = StatsScope.WATCHED
        )
        assertEquals(0, summary.totalWatchMinutes)
        assertEquals("0m", summary.formattedTotalWatchTime)
        assertNull(summary.averagePersonalRating)
        assertEquals(0, summary.moviesCount)
        assertEquals(0, summary.seriesCount)
    }
}
