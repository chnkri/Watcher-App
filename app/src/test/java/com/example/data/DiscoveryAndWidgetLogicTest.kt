package com.example.data

import com.example.data.ai.WatchlistRecommendationService
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.DiscoveryGenre
import com.example.data.model.MaturityTier
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
import com.example.data.model.WatchlistMediaScope
import com.example.widget.WatchlistWidgetConfig
import com.example.widget.WatchlistWidgetStore
import com.example.widget.WidgetCustomListSnapshot
import com.example.widget.WidgetTitleSnapshot
import com.example.widget.WidgetViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryAndWidgetLogicTest {

    @Test
    fun discoveryGenreMatchesHyphenatedAndShortCodeGenres() {
        assertTrue(DiscoveryGenre.SCI_FI.matchesGenres(listOf("Science-Fiction", "Adventure")))
        assertTrue(DiscoveryGenre.SCI_FI.matchesGenres(listOf("SCF")))
        assertTrue(DiscoveryGenre.MYSTERY.matchesGenres(listOf("Mystery & Thriller")))
        assertTrue(DiscoveryGenre.MYSTERY.matchesGenres(listOf("TRL")))
        assertTrue(DiscoveryGenre.ACTION.matchesGenres(listOf("Action & Adventure")))
        assertTrue(DiscoveryGenre.HISTORY.matchesGenres(listOf("History", "Drama")))
        assertFalse(DiscoveryGenre.HORROR.matchesGenres(listOf("Comedy", "Romance")))
    }

    @Test
    fun parseSearchQueryDetectsGenreTagsAndPreservesRealTitles() {
        val horror = DiscoveryGenre.parseSearchQuery("horror")
        assertNotNull(horror)
        assertEquals(DiscoveryGenre.HORROR, horror?.genre)
        assertNull(horror?.mediaFilterOverride)

        val sciFiMovies = DiscoveryGenre.parseSearchQuery("#sci-fi movies")
        assertNotNull(sciFiMovies)
        assertEquals(DiscoveryGenre.SCI_FI, sciFiMovies?.genre)
        assertEquals(MediaFilter.MOVIES, sciFiMovies?.mediaFilterOverride)

        val animeSeries = DiscoveryGenre.parseSearchQuery("best anime series")
        assertNotNull(animeSeries)
        assertEquals(DiscoveryGenre.ANIMATION, animeSeries?.genre)
        assertEquals(MediaFilter.SERIES, animeSeries?.mediaFilterOverride)

        val periodPieces = DiscoveryGenre.parseSearchQuery("period pieces")
        assertNotNull(periodPieces)
        assertEquals(DiscoveryGenre.HISTORY, periodPieces?.genre)

        // Real movie / series titles must NOT be hijacked as genre queries
        assertNull(DiscoveryGenre.parseSearchQuery("American Horror Story"))
        assertNull(DiscoveryGenre.parseSearchQuery("Avengers: Endgame"))
        assertNull(DiscoveryGenre.parseSearchQuery("Pride and Prejudice"))
    }

    @Test
    fun relatedCatalogQueriesExtractFranchiseUniverseAndAuthorHints() {
        val endgameHints = WatchlistRecommendationService.extractRelatedCatalogQueries("Avengers: Endgame")
        assertTrue(endgameHints.any { it.query.equals("Avengers", ignoreCase = true) && it.matchTag == "Marvel / MCU" })
        assertTrue(endgameHints.any { it.query.contains("Captain America", ignoreCase = true) })

        val austenHints = WatchlistRecommendationService.extractRelatedCatalogQueries("Pride & Prejudice")
        assertTrue(austenHints.any { it.query.contains("Sense and Sensibility", ignoreCase = true) && it.matchTag == "Jane Austen" })
        assertTrue(austenHints.any { it.query.contains("Emma", ignoreCase = true) })
        assertTrue(austenHints.any { it.matchTag == "Period Piece" })

        val duneHints = WatchlistRecommendationService.extractRelatedCatalogQueries("Dune: Part Two")
        assertTrue(duneHints.any { it.query.equals("Dune", ignoreCase = true) && it.matchTag == "Same Franchise" })

        val numberedHints = WatchlistRecommendationService.extractRelatedCatalogQueries("John Wick 3")
        assertTrue(numberedHints.any { it.query.equals("John Wick", ignoreCase = true) })
    }

    @Test
    fun liquidGlassIntensityClampsWithinZeroToOne() {
        assertEquals(0f, AppDisplayPreferences(liquidGlassIntensity = -0.5f).clampedGlassIntensity, 0.001f)
        assertEquals(0.65f, AppDisplayPreferences(liquidGlassIntensity = 0.65f).clampedGlassIntensity, 0.001f)
        assertEquals(1f, AppDisplayPreferences(liquidGlassIntensity = 2.4f).clampedGlassIntensity, 0.001f)
    }

    @Test
    fun widgetStoreFiltersBuiltInAndCustomWatchlistsCorrectly() {
        val items = listOf(
            WidgetTitleSnapshot(
                id = "1",
                titleId = "tm1",
                title = "Avengers: Endgame",
                mediaType = MediaType.MOVIE.name,
                releaseYear = 2019,
                imdbScore = 8.4,
                userRating = 5.0,
                watched = true,
                availableCountriesCount = 12,
                genres = listOf("Action", "Sci-Fi"),
                customListIds = listOf("mcu_list")
            ),
            WidgetTitleSnapshot(
                id = "2",
                titleId = "tm2",
                title = "Pride & Prejudice",
                mediaType = MediaType.MOVIE.name,
                releaseYear = 2005,
                imdbScore = 7.8,
                userRating = null,
                watched = false,
                availableCountriesCount = 4,
                genres = listOf("Romance", "Drama"),
                customListIds = listOf("austen_list")
            ),
            WidgetTitleSnapshot(
                id = "3",
                titleId = "ts3",
                title = "Severance",
                mediaType = MediaType.SERIES.name,
                releaseYear = 2022,
                imdbScore = 8.7,
                userRating = null,
                watched = false,
                availableCountriesCount = 0,
                genres = listOf("Sci-Fi", "Thriller"),
                customListIds = emptyList()
            )
        )
        val customLists = listOf(
            WidgetCustomListSnapshot(
                id = "mcu_list",
                name = "Marvel Marathon",
                listKind = CustomWatchlistKind.CUSTOM.name,
                mediaScope = WatchlistMediaScope.ALL.name,
                genreFilter = null,
                minUserRating = null,
                watchedOnly = false
            ),
            WidgetCustomListSnapshot(
                id = "scifi_smart",
                name = "Sci-Fi Vault",
                listKind = CustomWatchlistKind.GENRE.name,
                mediaScope = WatchlistMediaScope.ALL.name,
                genreFilter = "Sci-Fi",
                minUserRating = null,
                watchedOnly = false
            )
        )

        // Unwatched-only lists exclude watched titles ("Avengers: Endgame") and move them to Already Watched
        assertEquals(2, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_ALL).size)
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_MOVIES).size)
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_SERIES).size)
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_STREAMING).size)
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_WAITING).size)
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_WATCHED).size)
        assertEquals(
            listOf("Avengers: Endgame"),
            WatchlistWidgetStore.filterItemsForSource(items, customLists, WatchlistWidgetStore.SOURCE_WATCHED).map { it.title }
        )

        // Manual non-watchedOnly custom list excludes already-watched "Avengers: Endgame"
        val customManual = WatchlistWidgetStore.filterItemsForSource(items, customLists, "${WatchlistWidgetStore.CUSTOM_PREFIX}mcu_list")
        assertTrue(customManual.isEmpty())

        // Smart genre list shows only unwatched Sci-Fi titles ("Severance")
        val customSmart = WatchlistWidgetStore.filterItemsForSource(items, customLists, "${WatchlistWidgetStore.CUSTOM_PREFIX}scifi_smart")
        assertEquals(listOf("Severance"), customSmart.map { it.title })

        // Marking "Pride & Prejudice" as watched moves it immediately from To Watch into Already Watched
        val afterMarkingWatched = items.map { if (it.id == "2") it.copy(watched = true) else it }
        assertEquals(1, WatchlistWidgetStore.filterItemsForSource(afterMarkingWatched, customLists, WatchlistWidgetStore.SOURCE_ALL).size)
        assertEquals(2, WatchlistWidgetStore.filterItemsForSource(afterMarkingWatched, customLists, WatchlistWidgetStore.SOURCE_WATCHED).size)

        val options = WatchlistWidgetStore.buildAvailableOptions(items, customLists)
        assertEquals(8, options.size)
        assertEquals(
            "Marvel Marathon",
            WatchlistWidgetStore.resolveSourceLabel(
                WatchlistWidgetConfig(appWidgetId = 7, sourceKey = "${WatchlistWidgetStore.CUSTOM_PREFIX}mcu_list", viewMode = WidgetViewMode.CARD_SCROLL),
                customLists
            )
        )
        assertEquals("Already Watched", WatchlistWidgetStore.resolveSourceLabel(WatchlistWidgetConfig(appWidgetId = 8, sourceKey = WatchlistWidgetStore.SOURCE_WATCHED), customLists))
        assertEquals(WidgetViewMode.CARD_SCROLL, WidgetViewMode.fromStored("CARD_SCROLL"))
        assertEquals(WidgetViewMode.LIST, WidgetViewMode.fromStored("UNKNOWN"))
    }

    @Test
    fun appColorThemeDefaultsToStealthBlackAndParsesStoredValues() {
        assertEquals(8, AppColorTheme.entries.size)
        assertEquals(AppColorTheme.STEALTH_BLACK, AppColorTheme.DEFAULT)
        assertEquals(AppColorTheme.STEALTH_BLACK, AppDisplayPreferences().colorTheme)
        assertTrue(AppColorTheme.STEALTH_BLACK.isPureBlack)

        assertEquals(AppColorTheme.OBSIDIAN_COBALT, AppColorTheme.fromStored("OBSIDIAN_COBALT"))
        assertEquals(AppColorTheme.OBSIDIAN_EMERALD, AppColorTheme.fromStored("obsidian_emerald"))
        assertEquals(AppColorTheme.MIDNIGHT_SLATE, AppColorTheme.fromStored("MIDNIGHT_SLATE"))
        assertEquals(AppColorTheme.OBSIDIAN_RUBY, AppColorTheme.fromStored("OBSIDIAN_RUBY"))
        assertEquals(AppColorTheme.STEALTH_BLACK, AppColorTheme.fromStored(null))
        assertEquals(AppColorTheme.STEALTH_BLACK, AppColorTheme.fromStored("NON_EXISTENT"))
    }

    @Test
    fun contentSafetyFilterSorts18PlusAndAdultTitlesAccurately() {
        assertTrue(TitleMaturityClassifier.is18PlusCertification("A"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("18+"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("18"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("NC-17"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("TV-MA"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("R18+"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("FSK 18"))
        assertTrue(TitleMaturityClassifier.is18PlusCertification("XXX"))

        assertFalse(TitleMaturityClassifier.is18PlusCertification("U"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification("UA13+"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification("UA16+"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification("PG-13"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification("TV-14"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification("TV-PG"))
        assertFalse(TitleMaturityClassifier.is18PlusCertification(""))
        assertFalse(TitleMaturityClassifier.is18PlusCertification(null))

        val familyShow = StreamingTitle(
            id = "s1",
            title = "Panchayat",
            mediaType = MediaType.SERIES,
            releaseYear = 2020,
            posterUrl = null,
            shortDescription = "An engineering graduate takes a job in a remote village.",
            imdbScore = 9.0,
            runtimeMinutes = 35,
            genres = listOf("Comedy", "Drama"),
            justWatchPath = null,
            ageCertification = "UA16+"
        )
        val adultCertifiedSeries = StreamingTitle(
            id = "s2",
            title = "365 dni",
            mediaType = MediaType.MOVIE,
            releaseYear = 2020,
            posterUrl = null,
            shortDescription = "Crime romantic drama.",
            imdbScore = 3.3,
            runtimeMinutes = 114,
            genres = listOf("Drama", "Romance"),
            justWatchPath = null,
            ageCertification = "A"
        )
        val uncertifiedEroticTitle = StreamingTitle(
            id = "s3",
            title = "Erotic Stories",
            mediaType = MediaType.SERIES,
            releaseYear = 2023,
            posterUrl = null,
            shortDescription = "An anthology series exploring sex and intimacy.",
            imdbScore = 6.2,
            runtimeMinutes = 40,
            genres = listOf("Drama"),
            justWatchPath = null,
            ageCertification = null
        )
        val uncertifiedKamasutraTitle = StreamingTitle(
            id = "s4",
            title = "The Kamasutra Garden",
            mediaType = MediaType.MOVIE,
            releaseYear = 2020,
            posterUrl = null,
            shortDescription = "He visits a brothel for the first time.",
            imdbScore = 5.5,
            runtimeMinutes = 90,
            genres = listOf("Romance"),
            justWatchPath = null,
            ageCertification = null
        )

        val uncertifiedBadGuy = StreamingTitle(
            id = "s5",
            title = "Bad Guy",
            mediaType = MediaType.MOVIE,
            releaseYear = 2002,
            posterUrl = null,
            shortDescription = "A ruthless pimp tricks a college student into prostitution.",
            imdbScore = 6.9,
            runtimeMinutes = 100,
            genres = listOf("Drama"),
            justWatchPath = null,
            ageCertification = "null"
        )
        val uncertifiedSwingers = StreamingTitle(
            id = "s6",
            title = "Swingers",
            mediaType = MediaType.MOVIE,
            releaseYear = 2002,
            posterUrl = null,
            shortDescription = "Two couples decide to sexually experiment with each other.",
            imdbScore = 5.4,
            runtimeMinutes = 95,
            genres = listOf("Comedy"),
            justWatchPath = null,
            ageCertification = null
        )
        val uncertifiedTokyo = StreamingTitle(
            id = "s7",
            title = "Tokyo Decadence",
            mediaType = MediaType.MOVIE,
            releaseYear = 1992,
            posterUrl = null,
            shortDescription = "A young hooker serves sadomasochists in Tokyo.",
            imdbScore = 6.3,
            runtimeMinutes = 112,
            genres = listOf("Drama"),
            justWatchPath = null,
            ageCertification = null
        )
        val uncertifiedLawyersWife = StreamingTitle(
            id = "s8",
            title = "A Good Lawyer's Wife",
            mediaType = MediaType.MOVIE,
            releaseYear = 2003,
            posterUrl = null,
            shortDescription = "While her husband has an extramarital affair, she starts a secret relationship with a teenage boy.",
            imdbScore = 6.5,
            runtimeMinutes = 104,
            genres = listOf("Drama"),
            justWatchPath = null,
            ageCertification = null
        )
        val certifiedUa16Show = StreamingTitle(
            id = "s9",
            title = "She",
            mediaType = MediaType.SERIES,
            releaseYear = 2020,
            posterUrl = null,
            shortDescription = "An undercover mission awakens her dormant sexuality.",
            imdbScore = 6.4,
            runtimeMinutes = 40,
            genres = listOf("Crime", "Drama"),
            justWatchPath = null,
            ageCertification = "UA16+"
        )

        val catalog = listOf(
            familyShow,
            adultCertifiedSeries,
            uncertifiedEroticTitle,
            uncertifiedKamasutraTitle,
            uncertifiedBadGuy,
            uncertifiedSwingers,
            uncertifiedTokyo,
            uncertifiedLawyersWife,
            certifiedUa16Show
        )

        val hidden18 = catalog.filter { ContentSafetyFilter.HIDE_18_PLUS.matches(it) }
        assertEquals(listOf("Panchayat", "She"), hidden18.map { it.title })

        val only18 = catalog.filter { ContentSafetyFilter.ONLY_18_PLUS.matches(it) }
        assertEquals(
            listOf(
                "365 dni",
                "Erotic Stories",
                "The Kamasutra Garden",
                "Bad Guy",
                "Swingers",
                "Tokyo Decadence",
                "A Good Lawyer's Wife"
            ),
            only18.map { it.title }
        )

        val allTitles = catalog.filter { ContentSafetyFilter.ALL.matches(it) }
        assertEquals(9, allTitles.size)

        assertEquals("A • 18+", TitleMaturityClassifier.formatBadgeLabel("A", is18Plus = true))
        assertEquals("TV-MA", TitleMaturityClassifier.formatBadgeLabel("TV-MA", is18Plus = true))
        assertEquals("UA16+", TitleMaturityClassifier.formatBadgeLabel("UA16+", is18Plus = false))
        assertEquals("18+", TitleMaturityClassifier.formatBadgeLabel(null, is18Plus = true))
        assertEquals("18+", TitleMaturityClassifier.formatBadgeLabel("null", is18Plus = true))
        assertNull(TitleMaturityClassifier.formatBadgeLabel("null", is18Plus = false))
        assertEquals(MaturityTier.ADULT_18_PLUS, TitleMaturityClassifier.maturityTier("A", is18Plus = true))
        assertEquals(MaturityTier.TEEN_MATURE, TitleMaturityClassifier.maturityTier("UA16+", is18Plus = false))
        assertEquals(MaturityTier.GENERAL, TitleMaturityClassifier.maturityTier("U", is18Plus = false))

        assertEquals(ContentSafetyFilter.HIDE_18_PLUS, ContentSafetyFilter.DEFAULT)
        assertEquals(ContentSafetyFilter.ONLY_18_PLUS, ContentSafetyFilter.fromStored("only_18_plus"))
        assertEquals(ContentSafetyFilter.HIDE_18_PLUS, ContentSafetyFilter.fromStored("invalid"))
    }
}
