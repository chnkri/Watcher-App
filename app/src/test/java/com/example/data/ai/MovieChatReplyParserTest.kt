package com.example.data.ai

import com.example.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieChatReplyParserTest {

    @Test
    fun parse_extractsStructuredPicksAndCleanProse() {
        val raw = """
            If you want a taut mind-bender, these two are essential viewing tonight:

            Arrival blends emotional depth with a brilliant linguistic puzzle, while Severance builds relentless office-thriller suspense.

            [[PICK|Arrival|MOVIE|2016|A deeply moving sci-fi mystery about language and time.]]
            [[PICK|Severance|SERIES|2022|A razor-sharp workplace thriller with unforgettable twists.]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)

        assertTrue(parsed.visibleMessage.startsWith("If you want a taut mind-bender"))
        assertTrue(!parsed.visibleMessage.contains("[[PICK"))
        assertEquals(2, parsed.picks.size)

        assertEquals("Arrival", parsed.picks[0].title)
        assertEquals(MediaType.MOVIE, parsed.picks[0].mediaType)
        assertEquals(2016, parsed.picks[0].releaseYear)
        assertEquals(
            "A deeply moving sci-fi mystery about language and time.",
            parsed.picks[0].pitch
        )

        assertEquals("Severance", parsed.picks[1].title)
        assertEquals(MediaType.SERIES, parsed.picks[1].mediaType)
        assertEquals(2022, parsed.picks[1].releaseYear)
    }

    @Test
    fun parse_deduplicatesAndHandlesMissingYearAndTvAliases() {
        val raw = """
            Here you go:
            [[PICK|Dark|TV||A labyrinthine German time-travel mystery.]]
            [[PICK|dark|SERIES|2017|Duplicate that should be ignored.]]
            [[PICK|Andhadhun|MOVIE|2018|A wildly inventive black-comedy thriller.]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)

        assertEquals(2, parsed.picks.size)
        assertEquals("Dark", parsed.picks[0].title)
        assertEquals(MediaType.SERIES, parsed.picks[0].mediaType)
        assertNull(parsed.picks[0].releaseYear)
        assertEquals("Andhadhun", parsed.picks[1].title)
        assertEquals(MediaType.MOVIE, parsed.picks[1].mediaType)
        assertEquals(2018, parsed.picks[1].releaseYear)
    }

    @Test
    fun stripPickMarkersForStreaming_hidesPartialAndCompleteMarkers() {
        val midStreamPartialBracket = "Try these two thrillers tonight.\n[["
        assertEquals(
            "Try these two thrillers tonight.",
            MovieChatReplyParser.stripPickMarkersForStreaming(midStreamPartialBracket)
        )

        val midStreamPickToken = "Try these two thrillers tonight.\n[[PICK|Prisoners|MOVIE|2013"
        assertEquals(
            "Try these two thrillers tonight.",
            MovieChatReplyParser.stripPickMarkersForStreaming(midStreamPickToken)
        )
    }

    @Test
    fun parse_handlesPureChatReplyWithoutPicks() {
        val raw = "Are you in the mood for something light and funny, or dark and suspenseful?"
        val parsed = MovieChatReplyParser.parse(raw)
        assertEquals(raw, parsed.visibleMessage)
        assertTrue(parsed.picks.isEmpty())
    }

    @Test
    fun buildContextualUserPrompt_includesSeriesMoviesGenresAndRatings() {
        val service = MovieChatService()
        val india = com.example.data.model.NetflixCountry("IN", "India", "🇮🇳", com.example.data.model.WorldRegion.ASIA_PACIFIC)
        val items = listOf(
            com.example.data.model.WatchlistItem(
                id = "1",
                title = "Dark",
                mediaType = "SERIES",
                genres = listOf("Sci-Fi", "Thriller"),
                watched = true,
                userRating = 5.0
            ),
            com.example.data.model.WatchlistItem(
                id = "2",
                title = "Inception",
                mediaType = "MOVIE",
                genres = listOf("Sci-Fi", "Action"),
                watched = true,
                userRating = 4.5
            ),
            com.example.data.model.WatchlistItem(
                id = "3",
                title = "Mediocre Flick",
                mediaType = "MOVIE",
                genres = listOf("Horror"),
                watched = true,
                userRating = 2.0
            )
        )

        val prompt = service.buildContextualUserPrompt(
            userMessage = "Recommend a high-rated sci-fi series like Dark",
            homeCountry = india,
            watchlistItems = items,
            includeWatchlistContext = true,
            includeContextHeader = true
        )

        assertTrue(prompt.contains("Dark (Series, Sci-Fi/Thriller, 5.0/5★)"))
        assertTrue(prompt.contains("Inception (Movie, Sci-Fi/Action, 4.5/5★)"))
        assertTrue(prompt.contains("Lower-rated titles"))
        assertTrue(prompt.contains("Mediocre Flick (Movie, Horror, 2.0/5★)"))
        assertTrue(prompt.contains("Favorite genres: Sci-Fi"))
        assertTrue(prompt.contains("India (IN)"))
    }

    @Test
    fun parse_extractsWatchlistAddRequestsAndCustomLists() {
        val raw = """
            Done! I've added Severance and Arrival to your Watchlist.

            [[ADD_WATCHLIST|Severance|SERIES|2022|]]
            [[ADD_WATCHLIST|Arrival|MOVIE|2016|Sci-Fi Nights]]
            [[ADD_WATCHLIST|severance|TV|2022|]]
            [[PICK|Dark|SERIES|2017|Another mind-bending series if you want more.]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)

        assertTrue(!parsed.visibleMessage.contains("[[ADD_WATCHLIST"))
        assertTrue(!parsed.visibleMessage.contains("[[PICK"))
        assertEquals(2, parsed.watchlistAddRequests.size)
        assertEquals("Severance", parsed.watchlistAddRequests[0].title)
        assertEquals(MediaType.SERIES, parsed.watchlistAddRequests[0].mediaType)
        assertEquals(2022, parsed.watchlistAddRequests[0].releaseYear)
        assertNull(parsed.watchlistAddRequests[0].customListName)

        assertEquals("Arrival", parsed.watchlistAddRequests[1].title)
        assertEquals(MediaType.MOVIE, parsed.watchlistAddRequests[1].mediaType)
        assertEquals(2016, parsed.watchlistAddRequests[1].releaseYear)
        assertEquals("Sci-Fi Nights", parsed.watchlistAddRequests[1].customListName)

        assertEquals(1, parsed.picks.size)
        assertEquals("Dark", parsed.picks[0].title)
    }

    @Test
    fun stripPickMarkersForStreaming_hidesPartialAndCompleteWatchlistAddMarkers() {
        val midStreamAdd = "Adding that to your Watchlist now!\n[[ADD_WATCHLIST|Severance|SERIES|2022"
        assertEquals(
            "Adding that to your Watchlist now!",
            MovieChatReplyParser.stripPickMarkersForStreaming(midStreamAdd)
        )
    }

    @Test
    fun buildContextualUserPrompt_includesSyncedCustomListsAndEmptyState() {
        val service = MovieChatService()
        val india = com.example.data.model.NetflixCountry("IN", "India", "🇮🇳", com.example.data.model.WorldRegion.ASIA_PACIFIC)
        val customLists = listOf(
            com.example.data.model.CustomWatchlist(id = "c1", name = "Sci-Fi Nights"),
            com.example.data.model.CustomWatchlist(id = "c2", name = "Weekend Thrillers")
        )

        val prompt = service.buildContextualUserPrompt(
            userMessage = "Add Dark to Sci-Fi Nights",
            homeCountry = india,
            watchlistItems = emptyList(),
            customWatchlists = customLists,
            includeWatchlistContext = true,
            includeContextHeader = true
        )

        assertTrue(prompt.contains("0 titles saved"))
        assertTrue(prompt.contains("Sci-Fi Nights"))
        assertTrue(prompt.contains("Weekend Thrillers"))
    }

    @Test
    fun seriesSeasonReport_computesTotalAndPerProviderEpisodeCounts() {
        val netflix = com.example.data.model.StreamingServiceOffer(
            providerKey = "netflix",
            providerName = "Netflix",
            providerShortName = "nfx"
        )
        val prime = com.example.data.model.StreamingServiceOffer(
            providerKey = "prime_video",
            providerName = "Prime Video",
            providerShortName = "amp"
        )
        val report = com.example.data.model.SeriesSeasonReport(
            titleId = "ts123",
            countryCode = "IN",
            seasons = listOf(
                com.example.data.model.SeasonStreamingInfo(
                    seasonNumber = 1,
                    episodeCount = 10,
                    offers = listOf(netflix, prime)
                ),
                com.example.data.model.SeasonStreamingInfo(
                    seasonNumber = 2,
                    episodeCount = 8,
                    offers = listOf(netflix)
                ),
                com.example.data.model.SeasonStreamingInfo(
                    seasonNumber = 3,
                    episodeCount = 1,
                    offers = listOf(netflix)
                )
            )
        )

        assertEquals(19, report.totalEpisodes)
        assertEquals("S1: 10 eps • S2: 8 eps • S3: 1 ep", report.compactEpisodeBreakdown())

        val summaries = report.providerSummaries
        assertEquals(2, summaries.size)
        assertEquals("Netflix", summaries[0].providerName)
        assertEquals(19, summaries[0].episodeCount)
        assertEquals("Prime Video", summaries[1].providerName)
        assertEquals(10, summaries[1].episodeCount)
    }

    @Test
    fun parse_extractsRemoveWatchlistRequestsAndOptionalCustomList() {
        val raw = """
            Got it — I've removed Inception from your Watchlist and taken Dark off your German Thrillers list.

            [[REMOVE_WATCHLIST|Inception|]]
            [[REMOVE_WATCHLIST|Dark|German Thrillers]]
            [[REMOVE_WATCHLIST|Interstellar|MOVIE|2014|Sci-Fi Nights]]
            [[REMOVE_WATCHLIST|Tenet]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)

        assertTrue(!parsed.visibleMessage.contains("[[REMOVE_WATCHLIST"))
        assertTrue(parsed.hasWatchlistMutations)
        assertEquals(4, parsed.watchlistRemoveRequests.size)

        assertEquals("Inception", parsed.watchlistRemoveRequests[0].title)
        assertNull(parsed.watchlistRemoveRequests[0].customListName)

        assertEquals("Dark", parsed.watchlistRemoveRequests[1].title)
        assertEquals("German Thrillers", parsed.watchlistRemoveRequests[1].customListName)

        assertEquals("Interstellar", parsed.watchlistRemoveRequests[2].title)
        assertEquals("Sci-Fi Nights", parsed.watchlistRemoveRequests[2].customListName)

        assertEquals("Tenet", parsed.watchlistRemoveRequests[3].title)
        assertNull(parsed.watchlistRemoveRequests[3].customListName)
    }

    @Test
    fun parse_extractsCreateCustomWatchlistWithPopulatedSuggestions() {
        val raw = """
            I've prepared your "Weekend Sci-Fi" custom watchlist with three top-rated mind-benders!

            [[CREATE_WATCHLIST|Weekend Sci-Fi|SERIES]]
            [[ADD_WATCHLIST|Severance|SERIES|2022|Weekend Sci-Fi]]
            [[ADD_WATCHLIST|Dark|SERIES|2017|Weekend Sci-Fi]]
            [[ADD_WATCHLIST|Silo|SERIES|2023|Weekend Sci-Fi]]
            [[PICK|Severance|SERIES|2022|A razor-sharp workplace sci-fi thriller.]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)

        assertTrue(!parsed.visibleMessage.contains("[[CREATE_WATCHLIST"))
        assertTrue(!parsed.visibleMessage.contains("[[ADD_WATCHLIST"))
        assertTrue(parsed.hasWatchlistMutations)
        assertEquals(1, parsed.createWatchlistRequests.size)
        assertEquals("Weekend Sci-Fi", parsed.createWatchlistRequests[0].name)
        assertEquals(
            com.example.data.model.WatchlistMediaScope.SERIES,
            parsed.createWatchlistRequests[0].mediaScope
        )
        assertEquals(3, parsed.watchlistAddRequests.size)
        assertTrue(parsed.watchlistAddRequests.all { it.customListName == "Weekend Sci-Fi" })
        assertEquals(1, parsed.picks.size)
    }

    @Test
    fun stripPickMarkersForStreaming_hidesRemoveAndCreateWatchlistMarkers() {
        val midStreamCreate = "Building your list now!\n[[CREATE_WATCHLIST|Mind-Bending"
        assertEquals(
            "Building your list now!",
            MovieChatReplyParser.stripPickMarkersForStreaming(midStreamCreate)
        )

        val midStreamRemove = "Removed that for you.\n[[REMOVE_WATCHLIST|Inception"
        assertEquals(
            "Removed that for you.",
            MovieChatReplyParser.stripPickMarkersForStreaming(midStreamRemove)
        )

        val partialCreatePrefix = "On it.\n[[CREATE_WATCH"
        assertEquals(
            "On it.",
            MovieChatReplyParser.stripPickMarkersForStreaming(partialCreatePrefix)
        )
    }

    @Test
    fun parse_preservesSameTitleTargetedToMultipleCustomLists() {
        val raw = """
            Added Arrival to both lists!
            [[ADD_WATCHLIST|Arrival|MOVIE|2016|Sci-Fi Nights]]
            [[ADD_WATCHLIST|Arrival|MOVIE|2016|Date Night]]
            [[ADD_WATCHLIST|arrival|MOVIE|2016|sci-fi nights]]
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)
        assertEquals(2, parsed.watchlistAddRequests.size)
        assertEquals("Sci-Fi Nights", parsed.watchlistAddRequests[0].customListName)
        assertEquals("Date Night", parsed.watchlistAddRequests[1].customListName)
    }

    @Test
    fun customWatchlistMatches_respectsPinnedItemsAndAutoRatedScope() {
        val customMovieScopedList = com.example.data.model.CustomWatchlist(
            id = "custom_1",
            name = "Weekend Picks",
            listKind = com.example.data.model.CustomWatchlistKind.CUSTOM.name,
            mediaScope = com.example.data.model.WatchlistMediaScope.MOVIE.name
        )
        val pinnedSeries = com.example.data.model.WatchlistItem(
            id = "s1",
            title = "Severance",
            mediaType = "SERIES",
            customListIds = listOf("custom_1")
        )
        assertTrue(customMovieScopedList.matches(pinnedSeries))

        val ratedWatchedList = com.example.data.model.CustomWatchlist(
            id = "rated_1",
            name = "Top Rated",
            listKind = com.example.data.model.CustomWatchlistKind.RATED_WATCHED.name,
            mediaScope = com.example.data.model.WatchlistMediaScope.ALL.name,
            minUserRating = 4.0,
            watchedOnly = true
        )
        val unwatchedPinned = com.example.data.model.WatchlistItem(
            id = "m1",
            title = "Arrival",
            mediaType = "MOVIE",
            watched = false,
            customListIds = listOf("rated_1")
        )
        val watchedHighRated = unwatchedPinned.copy(watched = true, userRating = 4.5)
        assertTrue(!ratedWatchedList.matches(unwatchedPinned))
        assertTrue(ratedWatchedList.matches(watchedHighRated))
    }

    @Test
    fun parse_allowsCreatingWatchlistsWithMoreThanTenTitles() {
        val addLines = (1..18).joinToString("\n") { i ->
            "[[ADD_WATCHLIST|Sci-Fi Classic $i|MOVIE|${2000 + i}|Ultimate Sci-Fi Marathon]]"
        }
        val raw = """
            I've prepared your 18-title Ultimate Sci-Fi Marathon watchlist!

            [[CREATE_WATCHLIST|Ultimate Sci-Fi Marathon|MOVIE]]
            $addLines
        """.trimIndent()

        val parsed = MovieChatReplyParser.parse(raw)
        assertEquals(1, parsed.createWatchlistRequests.size)
        assertEquals(18, parsed.watchlistAddRequests.size)
        assertTrue(parsed.watchlistAddRequests.all { it.customListName == "Ultimate Sci-Fi Marathon" })
    }

    @Test
    fun movieChatViewModel_hasNoArgConstructorForDefaultViewModelFactory() {
        val instance = com.example.ui.viewmodel.MovieChatViewModel::class.java
            .getDeclaredConstructor()
            .newInstance()
        assertTrue(instance.uiState.value.messages.isEmpty())
    }
}
