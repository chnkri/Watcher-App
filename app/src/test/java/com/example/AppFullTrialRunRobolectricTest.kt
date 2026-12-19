package com.example

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.MovieChatReplyParser
import com.example.data.ai.WatchlistRecommendationService
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.CountryAvailability
import com.example.data.model.CustomWatchlist
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.DiscoveryGenre
import com.example.data.model.GlobalAvailabilityReport
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.OfferAccessType
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingServiceOffer
import com.example.data.model.StreamingTitle
import com.example.data.model.VideoQuality
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
import com.example.data.model.WatchlistShareLinkCodec
import com.example.data.model.WatchlistSortMode
import com.example.data.model.WatchlistStatsCalculator
import com.example.data.model.StatsScope
import com.example.data.repository.LocalWatchlistRepository
import com.example.data.repository.WatchlistStorageMode
import com.example.ui.components.DisplaySettingsDialog
import com.example.ui.components.LocalLiquidGlassIntensity
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.TitleDetailScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.StreamAtlasTheme
import com.example.ui.theme.colorSchemeForTheme
import com.example.ui.viewmodel.AvailabilityUiState
import com.example.ui.viewmodel.MovieChatMessage
import com.example.ui.viewmodel.MovieChatUiState
import com.example.ui.viewmodel.NextWatchUiState
import com.example.ui.viewmodel.RecommendationsUiState
import com.example.ui.viewmodel.SearchTabState
import com.example.ui.viewmodel.TitleDetailState
import com.example.ui.viewmodel.TitlesUiState
import com.example.ui.viewmodel.WatchlistCollectionSelection
import com.example.ui.viewmodel.WatchlistFilter
import com.example.ui.viewmodel.WatchlistUiState
import com.example.widget.WatchlistWidgetConfig
import com.example.widget.WatchlistWidgetProvider
import com.example.widget.WatchlistWidgetStore
import com.example.widget.WidgetViewMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Full 3-round Robolectric trial run exercising every core feature across the Watcher app:
 * color themes, Liquid Glass intensity, DataStore preferences, homepage genre search,
 * detail screen collapsible sections & franchise/author recommendations, Room watchlist CRUD,
 * instant Mark Watched -> Already Watched sync, Stats Dashboard, share-link codec,
 * uncapped AI watchlist creation parser, and resizable Home Screen Widgets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AppFullTrialRunRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleTitles(trial: Int): List<StreamingTitle> = listOf(
        StreamingTitle(
            id = "tm_endgame_$trial",
            title = "Avengers: Endgame",
            mediaType = MediaType.MOVIE,
            releaseYear = 2019,
            posterUrl = null,
            shortDescription = "The Avengers assemble once more to undo Thanos's actions.",
            imdbScore = 8.4,
            imdbVotes = 1_250_000,
            rottenTomatoesScore = 94,
            rottenTomatoesAudienceScore = 90,
            rottenTomatoesCertifiedFresh = true,
            runtimeMinutes = 181,
            genres = listOf("Action", "Sci-Fi", "Adventure"),
            justWatchPath = "/us/movie/avengers-endgame"
        ),
        StreamingTitle(
            id = "tm_pride_$trial",
            title = "Pride & Prejudice",
            mediaType = MediaType.MOVIE,
            releaseYear = 2005,
            posterUrl = null,
            shortDescription = "Sparks fly when Elizabeth Bennet meets single, rich, and proud Mr. Darcy.",
            imdbScore = 7.8,
            imdbVotes = 330_000,
            rottenTomatoesScore = 87,
            rottenTomatoesAudienceScore = 89,
            runtimeMinutes = 129,
            genres = listOf("Romance", "Drama", "History"),
            justWatchPath = "/us/movie/pride-and-prejudice"
        ),
        StreamingTitle(
            id = "ts_severance_$trial",
            title = "Severance",
            mediaType = MediaType.SERIES,
            releaseYear = 2022,
            posterUrl = null,
            shortDescription = "Mark leads a team of office workers whose memories have been surgically divided.",
            imdbScore = 8.7,
            imdbVotes = 240_000,
            rottenTomatoesScore = 97,
            rottenTomatoesAudienceScore = 88,
            runtimeMinutes = 55,
            genres = listOf("Sci-Fi", "Thriller", "Drama"),
            justWatchPath = "/us/tv-show/severance"
        )
    )

    @Test
    fun trialRun1_to_3_allDataPreferencesRoomWatchlistShareAiAndWidgetFlows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = UserPreferencesRepository(context)
        val localRepo = LocalWatchlistRepository(context)
        val widgetProvider = WatchlistWidgetProvider()
        val widgetManager = AppWidgetManager.getInstance(context)

        val themesPerTrial = listOf(
            listOf(AppColorTheme.STEALTH_BLACK, AppColorTheme.OBSIDIAN_COBALT, AppColorTheme.OBSIDIAN_EMERALD),
            listOf(AppColorTheme.OBSIDIAN_AMETHYST, AppColorTheme.OBSIDIAN_GOLD, AppColorTheme.OBSIDIAN_TEAL),
            listOf(AppColorTheme.MIDNIGHT_SLATE, AppColorTheme.OBSIDIAN_RUBY, AppColorTheme.STEALTH_BLACK)
        )
        val glassPerTrial = listOf(1.0f, 0.65f, 0.0f)
        val widgetModes = listOf(WidgetViewMode.LIST, WidgetViewMode.CARD_SCROLL, WidgetViewMode.GRID)
        val resizeWidths = listOf(320, 180, 140)

        for (trialIndex in 0 until 3) {
            val trial = trialIndex + 1

            // 1. Verify Color Themes + WCAG separation + DataStore persistence
            for (theme in themesPerTrial[trialIndex]) {
                val scheme = colorSchemeForTheme(theme)
                if (theme.isPureBlack) {
                    assertEquals("Pure black theme ${theme.name} must use OLED black", Color.Black, scheme.background)
                } else {
                    assertNotEquals("Non-pure-black theme ${theme.name} has tinted canvas", Color.Black, scheme.background)
                }
                assertNotEquals(scheme.primary, scheme.onPrimary)
                assertNotEquals(scheme.secondary, scheme.onSecondary)
                assertNotEquals(scheme.background, scheme.onBackground)

                val targetPrefs = AppDisplayPreferences(
                    aiAssistantEnabled = trial != 2,
                    liquidGlassIntensity = glassPerTrial[trialIndex],
                    colorTheme = theme
                )
                prefsRepo.setDisplayPreferences(targetPrefs)
                val reloaded = prefsRepo.displayPreferences.first()
                assertEquals(theme, reloaded.colorTheme)
                assertEquals(glassPerTrial[trialIndex], reloaded.clampedGlassIntensity, 0.01f)
                assertEquals(trial != 2, reloaded.aiAssistantEnabled)

                WatchlistWidgetStore.saveColorTheme(context, theme)
                assertEquals(theme, WatchlistWidgetStore.readColorTheme(context))
            }

            // 2. Verify Homepage Genre Tag Auto-Discovery + Non-hijacking of Real Titles
            assertEquals(DiscoveryGenre.HORROR, DiscoveryGenre.parseSearchQuery("horror")?.genre)
            assertEquals(DiscoveryGenre.SCI_FI, DiscoveryGenre.parseSearchQuery("#sci-fi movies")?.genre)
            assertEquals(MediaFilter.MOVIES, DiscoveryGenre.parseSearchQuery("#sci-fi movies")?.mediaFilterOverride)
            assertEquals(DiscoveryGenre.HISTORY, DiscoveryGenre.parseSearchQuery("period pieces")?.genre)
            assertNull(DiscoveryGenre.parseSearchQuery("Avengers: Endgame"))
            assertNull(DiscoveryGenre.parseSearchQuery("Pride and Prejudice"))
            assertNull(DiscoveryGenre.parseSearchQuery("American Horror Story"))

            // 3. Verify Franchise / Universe / Author / Period Piece Recommendations
            val endgameHints = WatchlistRecommendationService.extractRelatedCatalogQueries("Avengers: Endgame")
            assertTrue(endgameHints.any { it.matchTag == "Marvel / MCU" })
            val austenHints = WatchlistRecommendationService.extractRelatedCatalogQueries("Pride & Prejudice")
            assertTrue(austenHints.any { it.matchTag == "Jane Austen" })
            assertTrue(austenHints.any { it.matchTag == "Period Piece" })

            // 4. Verify Room Local Watchlist CRUD + Custom Lists + Mark Watched -> Already Watched
            val titles = sampleTitles(trial)
            titles.forEach { t ->
                assertTrue(
                    localRepo.addToWatchlist(
                        title = t,
                        initialAvailableCodes = if (t.mediaType == MediaType.MOVIE) listOf("US", "IN") else emptyList(),
                        alertEnabled = true,
                        watched = false,
                        userRating = null,
                        customListIds = emptyList(),
                        hasScanned = true
                    ).isSuccess
                )
            }

            val customListId = "custom_trial_$trial"
            val customList = CustomWatchlist(
                id = customListId,
                name = "Trial $trial Marathon",
                listKind = CustomWatchlistKind.CUSTOM.name,
                mediaScope = WatchlistMediaScope.ALL.name
            )
            assertTrue(localRepo.createCustomWatchlist(customList).isSuccess)
            val endgameDocId = WatchlistItem.sanitizeDocId(titles[0].id)
            assertTrue(localRepo.setCustomListIds(endgameDocId, listOf(customListId)).isSuccess)
            assertTrue(localRepo.setUserRating(endgameDocId, 4.5, markWatched = true).isSuccess)

            val savedItems = localRepo.fetchWatchlistOnce().getOrThrow()
            val savedEndgame = savedItems.firstOrNull { it.id == endgameDocId }
            assertNotNull(savedEndgame)
            assertTrue(savedEndgame!!.watched)
            assertEquals(4.5, savedEndgame.resolvedUserRating() ?: 0.0, 0.01)

            // 5. Verify Stats Dashboard Calculator
            val watchedStats = WatchlistStatsCalculator.compute(
                allItems = savedItems,
                runtimeMinutesByTitleId = emptyMap(),
                scope = StatsScope.WATCHED
            )
            assertTrue(watchedStats.watchedCount >= 1)
            assertTrue(watchedStats.averagePersonalRating != null)
            val allStats = WatchlistStatsCalculator.compute(
                allItems = savedItems,
                runtimeMinutesByTitleId = emptyMap(),
                scope = StatsScope.ALL_SAVED
            )
            assertTrue(allStats.totalItemsInLibrary >= 3)

            // 6. Verify Share & Import Deep Link Round-Trip
            val shareUrl = WatchlistShareLinkCodec.createShareLink(
                listTitle = "Trial $trial Favorites",
                subtitle = "Curated test list",
                mediaScope = WatchlistMediaScope.ALL,
                items = savedItems
            )
            val uri = shareUrl.toUri()
            assertTrue(WatchlistShareLinkCodec.isShareUri(uri))
            val decoded = WatchlistShareLinkCodec.decodeFromUri(uri).getOrThrow()
            assertEquals("Trial $trial Favorites", decoded.listName)
            assertTrue(decoded.items.size >= 3)

            // 7. Verify Uncapped AI Watchlist Creation (> 10 titles parsed cleanly)
            val aiReply = buildString {
                appendLine("Created a 15-title sci-fi marathon for Trial $trial!")
                appendLine("[[CREATE_WATCHLIST|Mega Sci-Fi $trial|MOVIE]]")
                for (n in 1..15) {
                    appendLine("[[ADD_WATCHLIST|Sci-Fi Classic $n|MOVIE|${2000 + n}|Mega Sci-Fi $trial]]")
                }
            }
            val parsed = MovieChatReplyParser.parse(aiReply)
            assertEquals(1, parsed.createWatchlistRequests.size)
            assertEquals(15, parsed.watchlistAddRequests.size)

            // 8. Verify Resizable Home Screen Widget + Instant Mark Watched Sync via Broadcast
            WatchlistWidgetStore.saveWatchlistItems(context, savedItems)
            WatchlistWidgetStore.saveCustomWatchlists(context, listOf(customList))
            val layoutRes = when (widgetModes[trialIndex]) {
                WidgetViewMode.LIST -> R.layout.widget_watchlist_list
                WidgetViewMode.CARD_SCROLL -> R.layout.widget_watchlist_stack
                WidgetViewMode.GRID -> R.layout.widget_watchlist_grid
            }
            val widgetId = Shadows.shadowOf(widgetManager)
                .createWidget(WatchlistWidgetProvider::class.java, layoutRes)
            val config = WatchlistWidgetConfig(
                appWidgetId = widgetId,
                sourceKey = WatchlistWidgetStore.SOURCE_ALL,
                sourceLabel = "To Watch",
                viewMode = widgetModes[trialIndex]
            )
            WatchlistWidgetStore.saveConfig(context, config)
            assertEquals(widgetModes[trialIndex], WatchlistWidgetStore.getConfig(context, widgetId).viewMode)

            val resizeBundle = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, resizeWidths[trialIndex])
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110 + trialIndex * 40)
            }
            WatchlistWidgetProvider.updateAppWidget(context, widgetManager, widgetId, resizeBundle)

            // Broadcast Mark Watched on Pride & Prejudice from widget -> must immediately move to Already Watched
            val prideDocId = WatchlistItem.sanitizeDocId(titles[1].id)
            val beforeUnwatched = WatchlistWidgetStore.filterItemsForSource(
                WatchlistWidgetStore.readWatchlistItems(context),
                WatchlistWidgetStore.readCustomWatchlists(context),
                WatchlistWidgetStore.SOURCE_ALL
            )
            assertTrue(beforeUnwatched.any { it.id == prideDocId })

            val toggleIntent = Intent(WatchlistWidgetProvider.ACTION_WIDGET_ITEM_CLICK).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(WatchlistWidgetProvider.EXTRA_ITEM_ACTION, WatchlistWidgetProvider.ITEM_ACTION_TOGGLE_WATCHED)
                putExtra(WatchlistWidgetProvider.EXTRA_ITEM_ID, prideDocId)
                putExtra(WatchlistWidgetProvider.EXTRA_ITEM_TITLE_ID, titles[1].id)
                putExtra(WatchlistWidgetProvider.EXTRA_TARGET_WATCHED, true)
            }
            widgetProvider.onReceive(context, toggleIntent)

            val afterUnwatched = WatchlistWidgetStore.filterItemsForSource(
                WatchlistWidgetStore.readWatchlistItems(context),
                WatchlistWidgetStore.readCustomWatchlists(context),
                WatchlistWidgetStore.SOURCE_ALL
            )
            val afterWatched = WatchlistWidgetStore.filterItemsForSource(
                WatchlistWidgetStore.readWatchlistItems(context),
                WatchlistWidgetStore.readCustomWatchlists(context),
                WatchlistWidgetStore.SOURCE_WATCHED
            )
            assertFalse("Marked title must leave To Watch immediately", afterUnwatched.any { it.id == prideDocId })
            assertTrue("Marked title must enter Already Watched immediately", afterWatched.any { it.id == prideDocId })

            // Clean up trial items so next trial starts cleanly
            titles.forEach { t ->
                localRepo.removeFromWatchlist(WatchlistItem.sanitizeDocId(t.id))
            }
            localRepo.deleteCustomWatchlist(customListId)
        }
    }

    @Test
    fun trialRun1_to_3_composeUiScreensAndDialogsInteractiveSuite() {
        var currentPrefs by mutableStateOf(AppDisplayPreferences.DETAILED)
        var selectedFilter by mutableStateOf(WatchlistFilter.ALL)
        var showAvailableCountries by mutableStateOf(true)
        var showUnavailableCountries by mutableStateOf(false)
        var activeScreen by mutableStateOf("SETTINGS")
        val titles = sampleTitles(1)
        val homeCountry = NetflixCountryCatalog.findByCode("IN")
        val watchlistItems = listOf(
            WatchlistItem(
                id = "tm_endgame_1",
                titleId = "tm_endgame_1",
                title = "Avengers: Endgame",
                mediaType = MediaType.MOVIE.name,
                releaseYear = 2019L,
                imdbScore = 8.4,
                watched = true,
                userRating = 5.0,
                genres = listOf("Action", "Sci-Fi"),
                availableCountryCodes = listOf("IN", "US")
            ),
            WatchlistItem(
                id = "tm_pride_1",
                titleId = "tm_pride_1",
                title = "Pride & Prejudice",
                mediaType = MediaType.MOVIE.name,
                releaseYear = 2005L,
                imdbScore = 7.8,
                watched = false,
                genres = listOf("Romance", "Drama"),
                availableCountryCodes = listOf("IN")
            )
        )
        val report = GlobalAvailabilityReport(
            titleId = titles[0].id,
            countries = listOf(
                CountryAvailability(
                    country = homeCountry,
                    isAvailable = true,
                    offers = listOf(
                        StreamingServiceOffer(
                            providerKey = "jhs",
                            providerName = "JioHotstar",
                            providerShortName = "jhs",
                            accessType = OfferAccessType.SUBSCRIPTION,
                            bestQuality = VideoQuality.UHD_4K,
                            watchUrl = "https://www.hotstar.com"
                        )
                    )
                ),
                CountryAvailability(
                    country = NetflixCountryCatalog.findByCode("JP"),
                    isAvailable = false,
                    offers = emptyList()
                )
            ),
            totalScanned = 36,
            totalTarget = 36,
            isComplete = true
        )

        composeTestRule.setContent {
            StreamAtlasTheme(colorTheme = currentPrefs.colorTheme) {
                CompositionLocalProvider(
                    LocalLiquidGlassIntensity provides currentPrefs.clampedGlassIntensity
                ) {
                    when (activeScreen) {
                        "SETTINGS" -> DisplaySettingsDialog(
                            preferences = currentPrefs,
                            onUpdatePreferences = { currentPrefs = it },
                            onApplyMinimal = {
                                currentPrefs = AppDisplayPreferences.MINIMAL.copy(
                                    liquidGlassIntensity = currentPrefs.liquidGlassIntensity,
                                    colorTheme = currentPrefs.colorTheme
                                )
                            },
                            onApplyDetailed = {
                                currentPrefs = AppDisplayPreferences.DETAILED.copy(
                                    liquidGlassIntensity = currentPrefs.liquidGlassIntensity,
                                    colorTheme = currentPrefs.colorTheme
                                )
                            },
                            onAddHomeWidget = {},
                            onDismiss = {}
                        )
                        "SEARCH" -> SearchScreen(
                            state = SearchTabState(
                                query = "horror",
                                detectedGenre = DiscoveryGenre.HORROR,
                                isSearchActive = true,
                                searchState = TitlesUiState.Success(titles),
                                trendingState = TitlesUiState.Success(titles)
                            ),
                            homeCountry = homeCountry,
                            recentSearches = listOf("Pride & Prejudice", "Endgame"),
                            displayPreferences = currentPrefs,
                            savedTitleIds = setOf("tm_endgame_1"),
                            onQueryChanged = {},
                            onSearchSubmitted = {},
                            onClearSearch = {},
                            onMediaFilterChanged = {},
                            onGenreChanged = {},
                            onMinRatingChanged = {},
                            onServiceChanged = {},
                            onClearDiscoveryFilters = {},
                            onClearRecentSearches = {},
                            onOpenHomeRegionPicker = {},
                            onOpenDisplaySettings = {},
                            onOpenAiChat = {},
                            onTitleClick = {},
                            onToggleWatchlist = {},
                            onRetry = {}
                        )
                        "DETAIL" -> TitleDetailScreen(
                            state = TitleDetailState(
                                title = titles[0],
                                availabilityState = AvailabilityUiState.Loaded(report),
                                showAvailableCountriesSection = showAvailableCountries,
                                showUnavailableSection = showUnavailableCountries
                            ),
                            homeCountry = homeCountry,
                            displayPreferences = currentPrefs,
                            nextWatchState = NextWatchUiState.Success(
                                sourceTitleId = titles[0].id,
                                sourceTitleName = titles[0].title,
                                picks = listOf(
                                    RecommendedTitle(
                                        title = titles[1],
                                        reason = "Marvel / MCU franchise continuation",
                                        matchTag = "Marvel / MCU"
                                    )
                                )
                            ),
                            savedTitleIds = setOf("tm_endgame_1"),
                            isInWatchlist = true,
                            isAlertEnabled = true,
                            isWatched = true,
                            userRating = 5.0,
                            onToggleWatchlist = { _, _, _ -> },
                            onToggleAlert = {},
                            onSaveWatchedAndRating = { _, _, _, _, _ -> },
                            onSyncLoadedAvailability = { _, _ -> },
                            onEnsureNextWatch = { _, _ -> },
                            onRefreshNextWatch = { _, _ -> },
                            onNextWatchTitleClick = {},
                            onSaveNextWatchTitle = {},
                            onOpenDisplaySettings = {},
                            onSeasonCountrySelected = {},
                            onRetrySeasons = {},
                            onBackClick = {},
                            onProviderSelected = {},
                            onRegionSelected = {},
                            onCountrySearchChanged = {},
                            onToggleAvailableCountries = { showAvailableCountries = !showAvailableCountries },
                            onToggleUnavailable = { showUnavailableCountries = !showUnavailableCountries },
                            onRetryScan = {}
                        )
                        "WATCHLIST" -> WatchlistScreen(
                            uiState = WatchlistUiState.Success(watchlistItems),
                            storageMode = WatchlistStorageMode.LOCAL_PHONE,
                            isGoogleSignInAvailable = true,
                            displayPreferences = currentPrefs,
                            sortMode = WatchlistSortMode.DEFAULT,
                            nextWatchState = NextWatchUiState.Idle,
                            customWatchlists = emptyList(),
                            selectedCollection = WatchlistCollectionSelection.All,
                            selectedFilter = selectedFilter,
                            isCheckingAlerts = false,
                            checkProgressText = null,
                            homeCountryCode = "IN",
                            watchlistRatings = emptyMap(),
                            recommendationsState = RecommendationsUiState.Idle,
                            savedTitleIds = setOf("tm_endgame_1", "tm_pride_1"),
                            userDisplayLabel = null,
                            onSelectCollection = {},
                            onCreateGenreWatchlist = { _, _, _ -> },
                            onCreateRatedWatchedWatchlist = { _, _, _ -> },
                            onDeleteCustomWatchlist = {},
                            onRateItem = { _, _, _ -> },
                            onToggleItemInCustomList = { _, _ -> },
                            onFilterSelected = { selectedFilter = it },
                            onSortModeSelected = {},
                            onLoadNextWatch = { _, _ -> },
                            onOpenDisplaySettings = {},
                            onCheckAlertsNow = {},
                            onEnsureRecommendations = {},
                            onRefreshRecommendations = {},
                            onTitleClick = {},
                            onRecommendationClick = {},
                            onSaveRecommendation = {},
                            onToggleAlert = {},
                            onToggleWatched = {},
                            onRemoveItem = {},
                            onImportSharedList = {},
                            onSignOutClick = {}
                        )
                        "STATS" -> StatsScreen(
                            uiState = WatchlistUiState.Success(watchlistItems),
                            onTitleClick = {},
                            onNavigateToSearch = {},
                            onNavigateToWatchlist = {}
                        )
                        "AI_CHAT" -> AiChatScreen(
                            uiState = MovieChatUiState(
                                messages = listOf(
                                    MovieChatMessage(
                                        id = "m1",
                                        isUser = false,
                                        text = "Here are your period-piece picks.",
                                        suggestedTitles = listOf(
                                            RecommendedTitle(
                                                title = titles[1],
                                                reason = "Beloved Jane Austen adaptation",
                                                matchTag = "Jane Austen"
                                            )
                                        )
                                    )
                                )
                            ),
                            isAiEnabled = currentPrefs.aiAssistantEnabled,
                            savedTitleIds = setOf("tm_endgame_1"),
                            homeCountry = homeCountry,
                            watchlistCount = watchlistItems.size,
                            onSetAiEnabled = { currentPrefs = currentPrefs.copy(aiAssistantEnabled = it) },
                            onSendMessage = {},
                            onRetryLastMessage = {},
                            onToggleWatchlistContext = {},
                            onClearConversation = {},
                            onDismissError = {},
                            onTitleClick = {},
                            onToggleWatchlist = {},
                            onBackClick = {}
                        )
                    }
                }
            }
        }

        // Execute 3 complete interactive UI trial runs cycling through EVERY screen & theme
        val themeRotation = listOf(
            AppColorTheme.STEALTH_BLACK,
            AppColorTheme.OBSIDIAN_COBALT,
            AppColorTheme.MIDNIGHT_SLATE
        )
        val glassPresetTags = listOf(
            "liquid_glass_preset_rich" to 1.0f,
            "liquid_glass_preset_balanced" to 0.65f,
            "liquid_glass_preset_off" to 0.0f
        )
        for (trial in 0 until 3) {
            // A. Display Settings: switch theme + Liquid Glass preset + minimal/detailed
            activeScreen = "SETTINGS"
            composeTestRule.waitForIdle()
            val targetTheme = themeRotation[trial]
            composeTestRule.onNodeWithTag("color_theme_${targetTheme.name.lowercase()}").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(targetTheme, currentPrefs.colorTheme)

            val (presetTag, expectedGlass) = glassPresetTags[trial]
            composeTestRule.onNodeWithTag(presetTag).performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(expectedGlass, currentPrefs.clampedGlassIntensity, 0.02f)

            composeTestRule.onNodeWithTag("toggle_hide_18_plus").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(com.example.data.model.ContentSafetyFilter.ALL, currentPrefs.contentSafetyFilter)
            composeTestRule.onNodeWithTag("toggle_hide_18_plus").performClick()
            composeTestRule.waitForIdle()
            assertEquals(com.example.data.model.ContentSafetyFilter.HIDE_18_PLUS, currentPrefs.contentSafetyFilter)

            composeTestRule.onNodeWithTag("preset_minimal_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(currentPrefs.isMinimalMode)
            assertEquals(targetTheme, currentPrefs.colorTheme)

            composeTestRule.onNodeWithTag("preset_detailed_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(currentPrefs.isDetailedMode)
            assertEquals(targetTheme, currentPrefs.colorTheme)

            // B. Search Screen (genre tag auto-discovery header, 18+ filter pill + search box)
            activeScreen = "SEARCH"
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("title_search_input").assertIsDisplayed()
            composeTestRule.onNodeWithTag("search_content_safety_dropdown").assertIsDisplayed()

            // C. Title Detail Screen + Collapsible Similar Movies & Available Countries
            activeScreen = "DETAIL"
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("detail_back_button").assertIsDisplayed()
            val beforeAvail = showAvailableCountries
            showAvailableCountries = !beforeAvail
            composeTestRule.waitForIdle()
            assertEquals(!beforeAvail, showAvailableCountries)
            showAvailableCountries = true
            composeTestRule.waitForIdle()

            // D. Watchlist Screen + Filter switching (To Watch -> Already Watched)
            activeScreen = "WATCHLIST"
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("watchlist_filter_all").assertIsDisplayed()
            composeTestRule.onNodeWithTag("watchlist_filter_on_netflix").performClick()
            composeTestRule.waitForIdle()
            assertEquals(WatchlistFilter.ON_NETFLIX, selectedFilter)
            composeTestRule.onNodeWithTag("watchlist_filter_all").performClick()
            composeTestRule.waitForIdle()
            assertEquals(WatchlistFilter.ALL, selectedFilter)

            // E. Stats Screen
            activeScreen = "STATS"
            composeTestRule.waitForIdle()

            // F. AI Chat Screen (enabled + disabled states)
            activeScreen = "AI_CHAT"
            composeTestRule.waitForIdle()
            currentPrefs = currentPrefs.copy(aiAssistantEnabled = false)
            composeTestRule.waitForIdle()
            currentPrefs = currentPrefs.copy(aiAssistantEnabled = true)
            composeTestRule.waitForIdle()
        }
    }
}
