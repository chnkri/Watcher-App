package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.DiscoveryGenre
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.NetflixCountry
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.MediaFilterRow
import com.example.ui.components.TitleListCard
import com.example.ui.components.TitleListSkeleton
import com.example.ui.components.TitlePosterGridCard
import com.example.ui.components.liquidGlassContainerColor
import com.example.ui.components.liquidGlassOverlay
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.SearchTabState
import com.example.ui.viewmodel.TitlesUiState
import java.util.Locale

private val MIN_IMDB_RATING_OPTIONS = listOf<Double?>(null, 6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0)

@Composable
fun SearchScreen(
    state: SearchTabState,
    homeCountry: NetflixCountry,
    recentSearches: List<String>,
    displayPreferences: AppDisplayPreferences,
    savedTitleIds: Set<String>,
    onQueryChanged: (String) -> Unit,
    onSearchSubmitted: (String?) -> Unit,
    onClearSearch: () -> Unit,
    onMediaFilterChanged: (MediaFilter) -> Unit,
    onGenreChanged: (DiscoveryGenre) -> Unit,
    onMinRatingChanged: (Double?) -> Unit,
    onServiceChanged: (LibraryServiceFilter) -> Unit,
    onContentSafetyFilterChanged: (ContentSafetyFilter) -> Unit = {},
    onClearDiscoveryFilters: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onOpenHomeRegionPicker: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onOpenAiChat: () -> Unit,
    onTitleClick: (StreamingTitle) -> Unit,
    onToggleWatchlist: (StreamingTitle) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var forceShowFiltersInMinimal by rememberSaveable { mutableStateOf(false) }
    val showFilters = displayPreferences.showDiscoveryFilters ||
        forceShowFiltersInMinimal ||
        state.hasActiveDiscoveryFilters

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        val gridColumns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Cinematic Atlas Hero Header + Brand Bar
            item(key = "hero_header") {
                AtlasHeroHeader(
                    homeCountry = homeCountry,
                    aiAssistantEnabled = displayPreferences.aiAssistantEnabled,
                    onOpenHomeRegionPicker = onOpenHomeRegionPicker,
                    onOpenDisplaySettings = onOpenDisplaySettings,
                    onOpenAiChat = onOpenAiChat
                )
            }

            // Primary Search Field
            item(key = "search_bar") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChanged,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search_icon_cd),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        onClearSearch()
                                        focusManager.clearFocus()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("search_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.search_clear_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                onSearchSubmitted(null)
                            }
                        ),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.secondary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = liquidGlassContainerColor(
                                MaterialTheme.colorScheme.surfaceContainerLow,
                                elevated = true
                            ),
                            unfocusedContainerColor = liquidGlassContainerColor(
                                MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            cursorColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassOverlay(shape = RoundedCornerShape(22.dp), highlighted = false)
                            .testTag("title_search_input")
                    )

                    MediaFilterRow(
                        selected = state.mediaFilter,
                        onSelected = onMediaFilterChanged,
                        testTagPrefix = "search_filter"
                    )
                }
            }

            // Genre, IMDb Rating, 18+ Filter, and Streaming App Discovery Filters
            if (showFilters) {
                item(key = "discovery_filters_bar") {
                    DiscoveryFiltersStrip(
                        selectedGenre = state.selectedGenre,
                        minImdbScore = state.minImdbScore,
                        selectedService = state.selectedService,
                        contentSafetyFilter = state.contentSafetyFilter,
                        homeCountryCode = homeCountry.code,
                        hasActiveFilters = state.hasActiveDiscoveryFilters,
                        onGenreChanged = onGenreChanged,
                        onMinRatingChanged = onMinRatingChanged,
                        onServiceChanged = onServiceChanged,
                        onContentSafetyFilterChanged = onContentSafetyFilterChanged,
                        onClearFilters = onClearDiscoveryFilters
                    )
                }
            } else {
                item(key = "minimal_filters_expand_chip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ContentSafetyDropdownPill(
                            selected = state.contentSafetyFilter,
                            onSelected = onContentSafetyFilterChanged
                        )
                        CompactFilterDropdownPill(
                            label = stringResource(R.string.search_filters_toggle_cta),
                            active = false,
                            leadingIcon = Icons.Rounded.MovieFilter,
                            onClick = { forceShowFiltersInMinimal = true },
                            testTagName = "search_expand_discovery_filters"
                        )
                    }
                }
            }

            // Conversational Watcher AI Concierge Banner
            if (!state.isSearchActive && displayPreferences.aiAssistantEnabled) {
                item(key = "ask_watcher_ai_banner") {
                    AskWatcherAiBanner(
                        onClick = {
                            focusManager.clearFocus()
                            onOpenAiChat()
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Recent Searches (when idle and history exists)
            if (!state.isSearchActive && recentSearches.isNotEmpty()) {
                item(key = "recent_searches") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.recent_searches),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onClearRecentSearches,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_recent_searches_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.clear_recent),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(recentSearches, key = { it }) { term ->
                                AssistChip(
                                    onClick = {
                                        focusManager.clearFocus()
                                        onSearchSubmitted(term)
                                    },
                                    label = {
                                        Text(
                                            text = term,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .sPenHoverGlow(shape = RoundedCornerShape(12.dp))
                                        .testTag("recent_chip_$term")
                                )
                            }
                        }
                    }
                }
            }

            // Results OR Trending/Filtered Discovery Catalog
            if (state.isSearchActive) {
                item(key = "search_results_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.detectedGenre?.let { genre ->
                                    stringResource(R.string.search_genre_results_header, genre.label)
                                } ?: stringResource(R.string.search_results_header),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val count = (state.searchState as? TitlesUiState.Success)?.titles?.size ?: 0
                            if (count > 0) {
                                Text(
                                    text = stringResource(R.string.search_results_count_format, count),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.search_quick_add_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                when (val searchState = state.searchState) {
                    is TitlesUiState.Loading -> {
                        item(key = "search_loading") {
                            TitleListSkeleton(
                                count = 5,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    is TitlesUiState.Error -> {
                        item(key = "search_error") {
                            ErrorStateCard(
                                message = searchState.message,
                                onRetry = onRetry,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    is TitlesUiState.Success -> {
                        if (searchState.titles.isEmpty()) {
                            item(key = "search_empty") {
                                EmptySearchState(
                                    hasActiveFilters = state.hasActiveDiscoveryFilters,
                                    hidden18PlusCount = state.hidden18PlusCount,
                                    contentSafetyFilter = state.contentSafetyFilter,
                                    onClearFilters = onClearDiscoveryFilters,
                                    onInclude18Plus = {
                                        onContentSafetyFilterChanged(ContentSafetyFilter.ALL)
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else {
                            items(
                                items = searchState.titles,
                                key = { it.id }
                            ) { title ->
                                val isSaved = title.id in savedTitleIds ||
                                    WatchlistItem.sanitizeDocId(title.id) in savedTitleIds
                                TitleListCard(
                                    title = title,
                                    isInWatchlist = isSaved,
                                    onToggleWatchlist = { onToggleWatchlist(title) },
                                    onClick = {
                                        focusManager.clearFocus()
                                        onTitleClick(title)
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // Trending / Filtered Discovery section
                item(key = "trending_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.hasActiveDiscoveryFilters) {
                                        Icons.Rounded.Star
                                    } else {
                                        Icons.Rounded.LocalFireDepartment
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                val sectionTitle = if (state.hasActiveDiscoveryFilters) {
                                    buildList {
                                        if (state.selectedGenre != DiscoveryGenre.ALL) {
                                            add(state.selectedGenre.label)
                                        }
                                        state.minImdbScore?.let {
                                            add("IMDb ${String.format(Locale.US, "%.1f", it)}+")
                                        }
                                        if (state.selectedService != LibraryServiceFilter.ALL) {
                                            add(state.selectedService.label)
                                        }
                                    }.joinToString(" • ").ifBlank {
                                        stringResource(R.string.discover_recommendations_header)
                                    }
                                } else {
                                    "${stringResource(R.string.trending_title)} ${homeCountry.flag}"
                                }
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = luxuryHairlineBorder()
                            ) {
                                Text(
                                    text = homeCountry.code,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.search_quick_add_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.hidden18PlusCount > 0 &&
                                state.contentSafetyFilter == ContentSafetyFilter.HIDE_18_PLUS
                            ) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        R.string.search_hidden_18_plus_count,
                                        state.hidden18PlusCount
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.testTag("trending_hidden_18_plus_badge")
                                )
                            }
                        }
                    }
                }

                when (val trendingState = state.trendingState) {
                    is TitlesUiState.Loading -> {
                        item(key = "trending_loading") {
                            TitleListSkeleton(
                                count = 4,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    is TitlesUiState.Error -> {
                        item(key = "trending_error") {
                            ErrorStateCard(
                                message = trendingState.message,
                                onRetry = onRetry,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    is TitlesUiState.Success -> {
                        if (trendingState.titles.isEmpty()) {
                            item(key = "discover_empty") {
                                EmptySearchState(
                                    hasActiveFilters = state.hasActiveDiscoveryFilters,
                                    hidden18PlusCount = state.hidden18PlusCount,
                                    contentSafetyFilter = state.contentSafetyFilter,
                                    onClearFilters = onClearDiscoveryFilters,
                                    onInclude18Plus = {
                                        onContentSafetyFilterChanged(ContentSafetyFilter.ALL)
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else {
                            val rows = trendingState.titles.chunked(gridColumns)
                            items(
                                items = rows,
                                key = { row -> row.joinToString("_") { it.id } }
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    rowItems.forEach { title ->
                                        val isSaved = title.id in savedTitleIds ||
                                            WatchlistItem.sanitizeDocId(title.id) in savedTitleIds
                                        TitlePosterGridCard(
                                            title = title,
                                            isInWatchlist = isSaved,
                                            onToggleWatchlist = { onToggleWatchlist(title) },
                                            onClick = { onTitleClick(title) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(gridColumns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryFiltersStrip(
    selectedGenre: DiscoveryGenre,
    minImdbScore: Double?,
    selectedService: LibraryServiceFilter,
    contentSafetyFilter: ContentSafetyFilter,
    homeCountryCode: String,
    hasActiveFilters: Boolean,
    onGenreChanged: (DiscoveryGenre) -> Unit,
    onMinRatingChanged: (Double?) -> Unit,
    onServiceChanged: (LibraryServiceFilter) -> Unit,
    onContentSafetyFilterChanged: (ContentSafetyFilter) -> Unit,
    onClearFilters: () -> Unit
) {
    var genreMenuExpanded by remember { mutableStateOf(false) }
    var ratingMenuExpanded by remember { mutableStateOf(false) }
    var serviceMenuExpanded by remember { mutableStateOf(false) }
    val orderedServices = remember(homeCountryCode) {
        LibraryServiceFilter.orderedForCountry(homeCountryCode)
    }
    val quickGenres = remember {
        DiscoveryGenre.entries.filter { it != DiscoveryGenre.ALL }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("search_discovery_filters_row")
        ) {
            item(key = "filter_content_safety") {
                ContentSafetyDropdownPill(
                    selected = contentSafetyFilter,
                    onSelected = onContentSafetyFilterChanged
                )
            }

            item(key = "filter_genre") {
                Box {
                    CompactFilterDropdownPill(
                        label = selectedGenre.label,
                        active = selectedGenre != DiscoveryGenre.ALL,
                        leadingIcon = Icons.Rounded.MovieFilter,
                        onClick = { genreMenuExpanded = true },
                        testTagName = "search_genre_dropdown"
                    )
                    DropdownMenu(
                        expanded = genreMenuExpanded,
                        onDismissRequest = { genreMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DiscoveryGenre.entries.forEach { genre ->
                            DropdownMenuItem(
                                text = { Text(text = genre.label) },
                                onClick = {
                                    genreMenuExpanded = false
                                    onGenreChanged(genre)
                                }
                            )
                        }
                    }
                }
            }

            item(key = "filter_rating") {
                val ratingLabel = if (minImdbScore == null) {
                    stringResource(R.string.discover_any_rating)
                } else {
                    stringResource(
                        R.string.discover_rating_format,
                        String.format(Locale.US, "%.1f", minImdbScore)
                    )
                }
                Box {
                    CompactFilterDropdownPill(
                        label = ratingLabel,
                        active = minImdbScore != null,
                        leadingIcon = Icons.Rounded.Star,
                        onClick = { ratingMenuExpanded = true },
                        testTagName = "search_rating_dropdown"
                    )
                    DropdownMenu(
                        expanded = ratingMenuExpanded,
                        onDismissRequest = { ratingMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        MIN_IMDB_RATING_OPTIONS.forEach { score ->
                            val itemText = if (score == null) {
                                stringResource(R.string.discover_any_rating)
                            } else {
                                stringResource(
                                    R.string.discover_rating_format,
                                    String.format(Locale.US, "%.1f", score)
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(text = itemText) },
                                onClick = {
                                    ratingMenuExpanded = false
                                    onMinRatingChanged(score)
                                }
                            )
                        }
                    }
                }
            }

            item(key = "filter_service") {
                Box {
                    CompactFilterDropdownPill(
                        label = selectedService.label,
                        active = selectedService != LibraryServiceFilter.ALL,
                        onClick = { serviceMenuExpanded = true },
                        testTagName = "search_service_dropdown"
                    )
                    DropdownMenu(
                        expanded = serviceMenuExpanded,
                        onDismissRequest = { serviceMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        orderedServices.forEach { service ->
                            DropdownMenuItem(
                                text = { Text(text = service.label) },
                                onClick = {
                                    serviceMenuExpanded = false
                                    onServiceChanged(service)
                                }
                            )
                        }
                    }
                }
            }

            if (hasActiveFilters) {
                item(key = "filter_reset") {
                    TextButton(
                        onClick = onClearFilters,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("search_reset_discovery_filters")
                    ) {
                        Text(
                            text = stringResource(R.string.discover_reset_filters),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // One-tap Genre Quick-Browse Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("search_quick_genres_row")
        ) {
            items(quickGenres, key = { it.name }) { genre ->
                val isSelected = genre == selectedGenre
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onGenreChanged(if (isSelected) DiscoveryGenre.ALL else genre)
                    },
                    label = {
                        Text(
                            text = genre.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("search_quick_genre_${genre.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
                    )
                )
            }
        }
    }
}

@Composable
private fun ContentSafetyDropdownPill(
    selected: ContentSafetyFilter,
    onSelected: (ContentSafetyFilter) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val labelRes = when (selected) {
        ContentSafetyFilter.HIDE_18_PLUS -> R.string.filter_safety_hide_18
        ContentSafetyFilter.ALL -> R.string.filter_safety_all
        ContentSafetyFilter.ONLY_18_PLUS -> R.string.filter_safety_only_18
    }
    Box {
        CompactFilterDropdownPill(
            label = stringResource(labelRes),
            active = selected != ContentSafetyFilter.ALL,
            leadingIcon = Icons.Rounded.Shield,
            onClick = { menuExpanded = true },
            testTagName = "search_content_safety_dropdown"
        )
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            ContentSafetyFilter.entries.forEach { option ->
                val optionLabelRes = when (option) {
                    ContentSafetyFilter.HIDE_18_PLUS -> R.string.filter_safety_hide_18
                    ContentSafetyFilter.ALL -> R.string.filter_safety_all
                    ContentSafetyFilter.ONLY_18_PLUS -> R.string.filter_safety_only_18
                }
                val optionDescRes = when (option) {
                    ContentSafetyFilter.HIDE_18_PLUS -> R.string.filter_safety_hide_18_desc
                    ContentSafetyFilter.ALL -> R.string.filter_safety_all_desc
                    ContentSafetyFilter.ONLY_18_PLUS -> R.string.filter_safety_only_18_desc
                }
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(optionLabelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (option == selected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = stringResource(optionDescRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        menuExpanded = false
                        onSelected(option)
                    },
                    modifier = Modifier.testTag("search_safety_option_${option.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun CompactFilterDropdownPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTagName: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName),
        shape = shape,
        color = if (active) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (active) 0.9.dp else 0.75.dp,
            color = if (active) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (active) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = if (active) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun AskWatcherAiBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .sPenHoverGlow(shape = cardShape)
            .liquidGlassOverlay(shape = cardShape, highlighted = true)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("search_ai_chat_banner"),
        shape = cardShape,
        color = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow, elevated = true),
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(
                    0.85.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.search_ask_ai_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.search_ask_ai_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(11.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_ask_ai_cta),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.search_ask_ai_cd),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AtlasHeroHeader(
    homeCountry: NetflixCountry,
    aiAssistantEnabled: Boolean,
    onOpenHomeRegionPicker: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onOpenAiChat: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 268.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_atlas_hero_1796351580585),
            contentDescription = stringResource(R.string.hero_banner_cd),
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.80f),
                        0.42f to Color.Black.copy(alpha = 0.44f),
                        0.82f to Color.Black.copy(alpha = 0.88f),
                        1.0f to Color.Black
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 268.dp)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(
                            0.85.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (aiAssistantEnabled) {
                        val aiShape = RoundedCornerShape(14.dp)
                        Surface(
                            modifier = Modifier
                                .sPenHoverGlow(shape = aiShape)
                                .clip(aiShape)
                                .clickable(onClick = onOpenAiChat)
                                .minimumInteractiveComponentSize()
                                .testTag("search_header_ai_chat_button"),
                            shape = aiShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                            border = luxuryHairlineBorder(highlighted = true)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = stringResource(R.string.search_ask_ai_cd),
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    val tuneShape = RoundedCornerShape(14.dp)
                    Surface(
                        modifier = Modifier
                            .sPenHoverGlow(shape = tuneShape)
                            .clip(tuneShape)
                            .clickable(onClick = onOpenDisplaySettings)
                            .minimumInteractiveComponentSize()
                            .testTag("search_display_settings_button"),
                        shape = tuneShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        border = luxuryHairlineBorder()
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.display_settings_cd),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Home Country Quick Selector Chip
                    val chipShape = RoundedCornerShape(14.dp)
                    Surface(
                        modifier = Modifier
                            .sPenHoverGlow(shape = chipShape)
                            .clip(chipShape)
                            .clickable(onClick = onOpenHomeRegionPicker)
                            .minimumInteractiveComponentSize()
                            .testTag("home_region_chip"),
                        shape = chipShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        border = luxuryHairlineBorder(highlighted = true)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = homeCountry.flag, fontSize = 15.sp)
                            Text(
                                text = homeCountry.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.hero_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 1.8.sp
                )
                Text(
                    text = stringResource(R.string.hero_headline),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun EmptySearchState(
    hasActiveFilters: Boolean = false,
    hidden18PlusCount: Int = 0,
    contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.DEFAULT,
    onClearFilters: () -> Unit = {},
    onInclude18Plus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hiddenBy18Plus = hidden18PlusCount > 0 && contentSafetyFilter == ContentSafetyFilter.HIDE_18_PLUS
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(R.string.no_results_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hiddenBy18Plus) {
                    stringResource(R.string.search_empty_filtered_18_subtitle, hidden18PlusCount)
                } else {
                    stringResource(R.string.no_results_subtitle)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hiddenBy18Plus) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onInclude18Plus,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("empty_search_show_all_18_plus_button")
                ) {
                    Text(text = stringResource(R.string.search_show_all_18_plus_cta))
                }
            }
            if (hasActiveFilters) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("empty_search_reset_filters_button")
                ) {
                    Text(text = stringResource(R.string.discover_reset_filters))
                }
            }
        }
    }
}
