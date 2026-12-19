package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.GlobalAvailabilityReport
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
import com.example.data.model.WatchlistItem
import com.example.data.model.WorldRegion
import com.example.ui.components.AgeCertificationBadge
import com.example.ui.components.CountryAvailabilityRow
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ImdbRatingPill
import com.example.ui.components.MediaTypeBadge
import com.example.ui.components.NextWatchSection
import com.example.ui.components.RateTitleDialog
import com.example.ui.components.RatingsShowcaseCard
import com.example.ui.components.RegionalCoverageCard
import com.example.ui.components.RottenTomatoesPill
import com.example.ui.components.SeriesSeasonsSection
import com.example.ui.components.StreamingAppsFilterBar
import com.example.ui.components.TitlePosterThumbnail
import com.example.ui.components.liquidGlassContainerColor
import com.example.ui.components.liquidGlassOverlay
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.AvailabilityUiState
import com.example.ui.viewmodel.NextWatchUiState
import com.example.ui.viewmodel.SeasonsUiState
import com.example.ui.viewmodel.TitleDetailState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleDetailScreen(
    state: TitleDetailState,
    homeCountry: NetflixCountry,
    displayPreferences: AppDisplayPreferences,
    nextWatchState: NextWatchUiState,
    savedTitleIds: Set<String>,
    isInWatchlist: Boolean,
    isAlertEnabled: Boolean,
    isWatched: Boolean,
    userRating: Double?,
    onToggleWatchlist: (StreamingTitle, List<String>, Boolean) -> Unit,
    onToggleAlert: () -> Unit,
    onSaveWatchedAndRating: (StreamingTitle, List<String>, Boolean, Boolean, Double?) -> Unit,
    onSyncLoadedAvailability: (String, List<String>) -> Unit,
    onEnsureNextWatch: (StreamingTitle, Double?) -> Unit,
    onRefreshNextWatch: (StreamingTitle, Double?) -> Unit,
    onNextWatchTitleClick: (StreamingTitle) -> Unit,
    onSaveNextWatchTitle: (StreamingTitle) -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onSeasonCountrySelected: (String) -> Unit,
    onRetrySeasons: () -> Unit,
    onBackClick: () -> Unit,
    onProviderSelected: (String?) -> Unit,
    onRegionSelected: (WorldRegion) -> Unit,
    onCountrySearchChanged: (String) -> Unit,
    onToggleAvailableCountries: () -> Unit,
    onToggleUnavailable: () -> Unit,
    onRetryScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val title = state.title
    var showRateDialog by remember { mutableStateOf(false) }

    if (title == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.no_results_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val openWatchUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
        }
    }

    val activeReport: GlobalAvailabilityReport? = when (val av = state.availabilityState) {
        is AvailabilityUiState.Scanning -> av.report
        is AvailabilityUiState.Loaded -> av.report
        else -> null
    }

    LaunchedEffect(state.availabilityState, title.id, isInWatchlist) {
        val loaded = state.availabilityState as? AvailabilityUiState.Loaded
        if (loaded != null && isInWatchlist) {
            onSyncLoadedAvailability(
                title.id,
                loaded.report.availableCountries.map { it.country.code }
            )
        }
    }

    LaunchedEffect(title.id, isWatched, displayPreferences.effectiveNextWatchSuggestions) {
        if (displayPreferences.effectiveNextWatchSuggestions) {
            onEnsureNextWatch(title, userRating)
        }
    }

    val allProviders = remember(activeReport) {
        activeReport?.allProviders.orEmpty()
    }
    val selectedProviderName = remember(allProviders, state.selectedProviderKey) {
        allProviders.firstOrNull { it.providerKey == state.selectedProviderKey }?.providerName
    }

    val filteredAvailable = remember(
        activeReport,
        state.selectedProviderKey,
        state.selectedRegion,
        state.countrySearchQuery,
        homeCountry.code
    ) {
        val list = activeReport?.availableCountriesForProvider(state.selectedProviderKey).orEmpty()
        val regionFiltered = if (state.selectedRegion == WorldRegion.ALL) {
            list
        } else {
            list.filter { it.country.region == state.selectedRegion }
        }
        val queryFiltered = if (state.countrySearchQuery.isBlank()) {
            regionFiltered
        } else {
            val q = state.countrySearchQuery.trim().lowercase()
            regionFiltered.filter { item ->
                item.country.name.lowercase().contains(q) ||
                    item.country.code.lowercase().contains(q) ||
                    item.offers.any { offer -> offer.providerName.lowercase().contains(q) }
            }
        }
        queryFiltered.sortedWith(
            compareByDescending<com.example.data.model.CountryAvailability> {
                it.country.code == homeCountry.code
            }.thenByDescending { it.offers.size }
                .thenByDescending { it.bestQuality?.rank ?: 0 }
                .thenBy { it.country.name }
        )
    }

    val filteredUnavailable = remember(
        activeReport,
        state.selectedProviderKey,
        state.selectedRegion,
        state.countrySearchQuery
    ) {
        val list = activeReport?.unavailableCountriesForProvider(state.selectedProviderKey).orEmpty()
        val regionFiltered = if (state.selectedRegion == WorldRegion.ALL) {
            list
        } else {
            list.filter { it.country.region == state.selectedRegion }
        }
        if (state.countrySearchQuery.isBlank()) {
            regionFiltered
        } else {
            val q = state.countrySearchQuery.trim().lowercase()
            regionFiltered.filter {
                it.country.name.lowercase().contains(q) || it.country.code.lowercase().contains(q)
            }
        }.sortedBy { it.country.name }
    }

    val loadedSeasonReport = (state.seasonsState as? SeasonsUiState.Loaded)?.report
    val loadedSeasons = loadedSeasonReport?.seasons.orEmpty()
    val episodeReferenceSeasons = remember(loadedSeasons, state.lastKnownSeasons) {
        if (loadedSeasons.isNotEmpty()) loadedSeasons else state.lastKnownSeasons
    }
    val compactEpisodeBreakdown = remember(episodeReferenceSeasons) {
        episodeReferenceSeasons.mapNotNull { season ->
            val eps = season.episodeCount?.takeIf { it > 0 } ?: return@mapNotNull null
            val unit = if (eps == 1) "ep" else "eps"
            "S${season.seasonNumber}: $eps $unit"
        }.joinToString(" • ").takeIf { it.isNotBlank() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Backdrop Hero + Poster + Metadata
            item(key = "detail_hero") {
                TitleHeroSection(
                    title = title,
                    onBackClick = onBackClick,
                    onRefreshClick = onRetryScan,
                    onOpenDisplaySettings = onOpenDisplaySettings
                )
            }

            // Watchlist & Alert CTA Bar
            item(key = "watchlist_action_bar") {
                val loadedCodes = activeReport?.availableCountries?.map { it.country.code }.orEmpty()
                val hasScanned = state.availabilityState is AvailabilityUiState.Loaded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isInWatchlist) {
                        OutlinedButton(
                            onClick = { onToggleWatchlist(title, loadedCodes, hasScanned) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
                                .testTag("detail_watchlist_toggle"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                0.9.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.watchlist_saved_cta),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Button(
                            onClick = onToggleAlert,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
                                .testTag("detail_alert_toggle"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAlertEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (isAlertEnabled) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        ) {
                            Icon(
                                imageVector = if (isAlertEnabled) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.NotificationsOff
                                },
                                contentDescription = stringResource(R.string.watchlist_toggle_alert_cd),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isAlertEnabled) R.string.watchlist_alerts_on else R.string.watchlist_alerts_paused
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    } else {
                        Button(
                            onClick = { onToggleWatchlist(title, loadedCodes, hasScanned) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
                                .testTag("detail_watchlist_toggle"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.watchlist_add_cta),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            // Watched Check-off + Personal 1-10 Rating Bar
            item(key = "watched_and_rating_bar") {
                val loadedCodes = activeReport?.availableCountries?.map { it.country.code }.orEmpty()
                val hasScanned = state.availabilityState is AvailabilityUiState.Loaded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!isWatched) {
                                onSaveWatchedAndRating(title, loadedCodes, hasScanned, true, userRating)
                                showRateDialog = true
                            } else {
                                onSaveWatchedAndRating(title, loadedCodes, hasScanned, false, userRating)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_watched_toggle"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isWatched) {
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isWatched) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            contentColor = if (isWatched) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    ) {
                        Icon(
                            imageVector = if (isWatched) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isWatched) R.string.detail_watched_checked else R.string.detail_mark_watched_cta
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = { showRateDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_rate_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (userRating != null) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (userRating != null) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            contentColor = if (userRating != null) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = userRating?.let {
                                stringResource(
                                    R.string.detail_your_rating_value,
                                    WatchlistItem.formatStarRating(it)
                                )
                            } ?: stringResource(R.string.detail_your_rating_cta),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Related Universe, Franchise & Next Watch Recommendations (shown for any clicked title when enabled)
            if (displayPreferences.effectiveNextWatchSuggestions) {
                item(key = "detail_next_watch") {
                    val scopedState = when (nextWatchState) {
                        is NextWatchUiState.Loading -> if (nextWatchState.sourceTitleId == title.id) nextWatchState else NextWatchUiState.Loading(title.id, title.title)
                        is NextWatchUiState.Success -> if (nextWatchState.sourceTitleId == title.id) nextWatchState else NextWatchUiState.Loading(title.id, title.title)
                        is NextWatchUiState.Error -> if (nextWatchState.sourceTitleId == title.id) nextWatchState else NextWatchUiState.Loading(title.id, title.title)
                        NextWatchUiState.Idle -> NextWatchUiState.Loading(title.id, title.title)
                    }
                    NextWatchSection(
                        state = scopedState,
                        selectedSourceName = title.title,
                        isCompletedContext = isWatched,
                        isSeriesSource = title.mediaType == MediaType.SERIES,
                        collapsible = true,
                        initiallyExpanded = true,
                        savedTitleIds = savedTitleIds,
                        onRefresh = { onRefreshNextWatch(title, userRating) },
                        onPickClick = onNextWatchTitleClick,
                        onSavePick = onSaveNextWatchTitle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // IMDb & Rotten Tomatoes Critic + Audience Ratings Showcase
            if (displayPreferences.showCriticRatings && (
                title.imdbScore != null ||
                    title.rottenTomatoesScore != null ||
                    title.rottenTomatoesAudienceScore != null ||
                    state.isLoadingRottenTomatoes
                )
            ) {
                item(key = "ratings_showcase") {
                    RatingsShowcaseCard(
                        imdbScore = title.imdbScore,
                        imdbVotes = title.imdbVotes,
                        tomatometerPercent = title.rottenTomatoesScore,
                        audiencePercent = title.rottenTomatoesAudienceScore,
                        isCertifiedFresh = title.rottenTomatoesCertifiedFresh,
                        isLoadingRottenTomatoes = state.isLoadingRottenTomatoes,
                        onOpenRottenTomatoes = title.rottenTomatoesUrl?.let { url ->
                            { openWatchUrl(url) }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Synopsis
            if (!title.shortDescription.isNullOrBlank()) {
                item(key = "detail_synopsis") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.detail_synopsis_header),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = title.shortDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Live Global Scan Progress or Result Summary
            when (val avState = state.availabilityState) {
                is AvailabilityUiState.Idle -> {
                    item(key = "scan_idle") {
                        ScanningProgressCard(
                            scanned = 0,
                            total = 36,
                            foundSoFar = 0,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is AvailabilityUiState.Scanning -> {
                    item(key = "scan_progress") {
                        ScanningProgressCard(
                            scanned = avState.report.totalScanned,
                            total = avState.report.totalTarget,
                            foundSoFar = avState.report.availableCountries.size,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is AvailabilityUiState.Error -> {
                    item(key = "scan_error") {
                        ErrorStateCard(
                            message = avState.message,
                            onRetry = onRetryScan,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is AvailabilityUiState.Loaded -> {
                    val report = avState.report
                    val homeStatus = report.countries.find { it.country.code == homeCountry.code }

                    // Home Region Callout Banner
                    if (homeStatus != null) {
                        item(key = "home_status_callout") {
                            HomeRegionStatusBanner(
                                homeCountry = homeCountry,
                                homeOffers = homeStatus.offers,
                                otherAvailableCount = report.availableCountries.count {
                                    it.country.code != homeCountry.code
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    // Regional Coverage Breakdown Card
                    item(key = "coverage_summary") {
                        RegionalCoverageCard(
                            report = report,
                            selectedProviderKey = state.selectedProviderKey,
                            selectedProviderName = selectedProviderName,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            // Series Season-by-Season Streaming Platform Breakdown
            if (title.mediaType == MediaType.SERIES && displayPreferences.showSeriesSeasons) {
                item(key = "series_seasons_breakdown") {
                    SeriesSeasonsSection(
                        seasonsState = state.seasonsState,
                        fallbackSeasons = state.lastKnownSeasons,
                        selectedCountryCode = state.selectedSeasonCountryCode,
                        homeCountry = homeCountry,
                        availableCountries = activeReport?.availableCountries?.map { it.country }.orEmpty(),
                        onCountrySelected = onSeasonCountrySelected,
                        onWatchClick = openWatchUrl,
                        onRetry = onRetrySeasons,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Streaming Apps Filter Bar (live & loaded)
            if (allProviders.isNotEmpty()) {
                item(key = "streaming_apps_filter") {
                    StreamingAppsFilterBar(
                        providers = allProviders,
                        selectedProviderKey = state.selectedProviderKey,
                        onSelectProvider = onProviderSelected
                    )
                }
            }

            // Filter Controls once any results are present
            if (activeReport != null && activeReport.countries.isNotEmpty()) {
                item(key = "country_filters") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = state.countrySearchQuery,
                            onValueChange = onCountrySearchChanged,
                            placeholder = {
                                Text(text = stringResource(R.string.detail_filter_countries_placeholder))
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            trailingIcon = {
                                if (state.countrySearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onCountrySearchChanged("") },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("detail_country_filter_clear")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.search_clear_cd)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                cursorColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("detail_country_search_input")
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(WorldRegion.entries, key = { it.name }) { region ->
                                val isSelected = region == state.selectedRegion
                                val count = if (region == WorldRegion.ALL) {
                                    activeReport.availableCountriesForProvider(state.selectedProviderKey).size
                                } else {
                                    activeReport.countByRegion(region, state.selectedProviderKey)
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onRegionSelected(region) },
                                    label = {
                                        Text(
                                            text = "${region.label} ($count)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .sPenHoverGlow(shape = RoundedCornerShape(14.dp))
                                        .testTag("region_chip_${region.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                    )
                                )
                            }
                        }
                    }
                }

                // Available Libraries Section (Collapsible)
                if (filteredAvailable.isNotEmpty()) {
                    item(key = "available_header") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .liquidGlassOverlay(
                                        shape = MaterialTheme.shapes.medium,
                                        highlighted = state.showAvailableCountriesSection
                                    ),
                                shape = MaterialTheme.shapes.medium,
                                color = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow),
                                border = luxuryHairlineBorder(highlighted = state.showAvailableCountriesSection)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onToggleAvailableCountries)
                                        .minimumInteractiveComponentSize()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("toggle_available_countries"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.detail_available_countries)} (${filteredAvailable.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = if (state.showAvailableCountriesSection) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = stringResource(
                                            if (state.showAvailableCountriesSection) {
                                                R.string.section_collapse_cd
                                            } else {
                                                R.string.section_expand_cd
                                            }
                                        ),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }

                            if (state.showAvailableCountriesSection &&
                                title.mediaType == MediaType.SERIES &&
                                episodeReferenceSeasons.any { (it.episodeCount ?: 0) > 0 }
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.testTag("detail_country_episodes_strip")
                                ) {
                                    items(episodeReferenceSeasons, key = { "ep_pill_${it.seasonNumber}" }) { season ->
                                        val eps = season.episodeCount ?: return@items
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                                            border = BorderStroke(
                                                0.7.dp,
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                            )
                                        ) {
                                            Text(
                                                text = if (eps == 1) {
                                                    "S${season.seasonNumber} • ${stringResource(R.string.seasons_single_episode)}"
                                                } else {
                                                    "S${season.seasonNumber} • ${stringResource(R.string.seasons_episodes_format, eps)}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.showAvailableCountriesSection) {
                        items(
                            items = filteredAvailable,
                            key = { "avail_${it.country.code}" }
                        ) { availability ->
                            val isSeries = title.mediaType == MediaType.SERIES
                            val isSelectedCountry = isSeries &&
                                loadedSeasonReport != null &&
                                loadedSeasonReport.countryCode.equals(availability.country.code, ignoreCase = true)
                            val isLoadingThisCountry = isSeries &&
                                state.seasonsState is SeasonsUiState.Loading &&
                                state.selectedSeasonCountryCode.equals(availability.country.code, ignoreCase = true)
                            CountryAvailabilityRow(
                                item = availability,
                                isHomeCountry = availability.country.code == homeCountry.code,
                                onWatchClick = openWatchUrl,
                                seasonEpisodeSummaryText = if (isSeries) compactEpisodeBreakdown else null,
                                countrySeasons = if (isSelectedCountry) loadedSeasons else emptyList(),
                                isSelectedSeasonCountry = isSelectedCountry,
                                isLoadingCountrySeasons = isLoadingThisCountry,
                                onInspectCountrySeasons = if (isSeries) {
                                    { onSeasonCountrySelected(availability.country.code) }
                                } else {
                                    null
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                } else if (state.availabilityState is AvailabilityUiState.Loaded) {
                    item(key = "not_on_netflix_card") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = luxuryHairlineBorder()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PublicOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.detail_not_on_netflix_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.detail_not_on_netflix_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Collapsible Not Available Section
                if (filteredUnavailable.isNotEmpty()) {
                    item(key = "unavailable_section") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .animateContentSize(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = luxuryHairlineBorder()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onToggleUnavailable)
                                        .minimumInteractiveComponentSize()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("toggle_unavailable_countries"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.detail_unavailable_countries,
                                            filteredUnavailable.size
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = if (state.showUnavailableSection) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                AnimatedVisibility(visible = state.showUnavailableSection) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        filteredUnavailable.forEach { item ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(
                                                        horizontal = 10.dp,
                                                        vertical = 6.dp
                                                    ),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(text = item.country.flag, fontSize = 14.sp)
                                                    Text(
                                                        text = item.country.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Data attribution footer
                item(key = "attribution_footer") {
                    Text(
                        text = stringResource(R.string.detail_attribution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    if (showRateDialog) {
        val loadedCodes = activeReport?.availableCountries?.map { it.country.code }.orEmpty()
        val hasScanned = state.availabilityState is AvailabilityUiState.Loaded
        RateTitleDialog(
            titleName = title.title,
            initialRating = userRating,
            initialWatched = isWatched,
            onSave = { rating, watched ->
                onSaveWatchedAndRating(title, loadedCodes, hasScanned, watched, rating)
            },
            onDismiss = { showRateDialog = false }
        )
    }
}

@Composable
private fun TitleHeroSection(
    title: StreamingTitle,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onOpenDisplaySettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(316.dp)
    ) {
        if (title.posterUrl != null) {
            AsyncImage(
                model = title.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.62f),
                        0.45f to Color.Black.copy(alpha = 0.68f),
                        0.85f to Color.Black.copy(alpha = 0.94f),
                        1.0f to Color.Black
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top App Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    border = luxuryHairlineBorder(highlighted = true),
                    modifier = Modifier.sPenHoverGlow(shape = CircleShape)
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.detail_back_cd),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        border = luxuryHairlineBorder(),
                        modifier = Modifier.sPenHoverGlow(shape = CircleShape)
                    ) {
                        IconButton(
                            onClick = onOpenDisplaySettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_display_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.display_settings_cd),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        border = luxuryHairlineBorder(highlighted = true),
                        modifier = Modifier.sPenHoverGlow(shape = CircleShape)
                    ) {
                        IconButton(
                            onClick = onRefreshClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.error_retry),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            // Poster + Title Meta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = luxuryHairlineBorder(highlighted = true),
                    color = Color.Black
                ) {
                    TitlePosterThumbnail(
                        posterUrl = title.posterUrl,
                        title = title.title,
                        mediaType = title.mediaType,
                        modifier = Modifier
                            .width(114.dp)
                            .aspectRatio(2f / 3f),
                        rounded = false
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaTypeBadge(mediaType = title.mediaType)
                        val isAdult = TitleMaturityClassifier.is18PlusOrAdult(title)
                        if (isAdult || !title.ageCertification.isNullOrBlank()) {
                            AgeCertificationBadge(
                                certification = title.ageCertification,
                                is18Plus = isAdult
                            )
                        }
                        title.imdbScore?.let { score ->
                            ImdbRatingPill(score = score, showBrandLabel = true)
                        }
                        title.rottenTomatoesScore?.let { rtScore ->
                            RottenTomatoesPill(
                                scorePercent = rtScore,
                                isCertifiedFresh = title.rottenTomatoesCertifiedFresh
                            )
                        }
                    }

                    Text(
                        text = title.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        title.releaseYear?.let { year ->
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        title.runtimeMinutes?.let { mins ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (title.genres.isNotEmpty()) {
                        Text(
                            text = title.genres.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanningProgressCard(
    scanned: Int,
    total: Int,
    foundSoFar: Int,
    modifier: Modifier = Modifier
) {
    val fraction = if (total > 0) (scanned.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_scanning_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$scanned/$total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (scanned == 0) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            } else {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            Text(
                text = if (foundSoFar > 0) {
                    stringResource(R.string.detail_scanning_found_so_far, foundSoFar)
                } else {
                    stringResource(R.string.detail_scanning_subtitle)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HomeRegionStatusBanner(
    homeCountry: NetflixCountry,
    homeOffers: List<com.example.data.model.StreamingServiceOffer>,
    otherAvailableCount: Int,
    modifier: Modifier = Modifier
) {
    val isAvailableInHome = homeOffers.isNotEmpty()
    val appNamesSummary = remember(homeOffers) {
        val topNames = homeOffers.take(3).joinToString(", ") { it.providerName }
        val extra = homeOffers.size - 3
        if (extra > 0) "$topNames +$extra more" else topNames
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isAvailableInHome) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isAvailableInHome) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isAvailableInHome) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                contentDescription = null,
                tint = if (isAvailableInHome) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isAvailableInHome) {
                    stringResource(
                        R.string.detail_your_region_available,
                        "${homeCountry.flag} ${homeCountry.name}",
                        appNamesSummary
                    )
                } else {
                    stringResource(
                        R.string.detail_your_region_unavailable,
                        "${homeCountry.flag} ${homeCountry.name}",
                        otherAvailableCount
                    )
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (isAvailableInHome) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
            )
        }
    }
}
