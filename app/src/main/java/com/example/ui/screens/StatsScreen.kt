package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalMovies
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GenreStat
import com.example.data.model.MediaType
import com.example.data.model.RatingBucket
import com.example.data.model.StatsScope
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistStatsCalculator
import com.example.data.model.WatchlistStatsSummary
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.WatchlistUiState
import java.util.Locale

@Composable
fun StatsScreen(
    uiState: WatchlistUiState,
    watchlistRuntimes: Map<String, Int>,
    isEnrichingRuntimes: Boolean,
    onTitleClick: (WatchlistItem) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToWatchlist: () -> Unit
) {
    var selectedScope by rememberSaveable { mutableStateOf(StatsScope.WATCHED) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        when (uiState) {
            is WatchlistUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary,
                        strokeWidth = 2.5.dp
                    )
                }
            }

            is WatchlistUiState.Error -> {
                StatsEmptyCard(
                    icon = Icons.Rounded.Insights,
                    title = stringResource(R.string.stats_header),
                    subtitle = uiState.message,
                    primaryCta = stringResource(R.string.stats_open_watchlist_cta),
                    onPrimaryClick = onNavigateToWatchlist,
                    modifier = Modifier
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(20.dp)
                )
            }

            is WatchlistUiState.Success -> {
                val stats = remember(uiState.items, watchlistRuntimes, selectedScope) {
                    WatchlistStatsCalculator.compute(
                        allItems = uiState.items,
                        runtimeMinutesByTitleId = watchlistRuntimes,
                        scope = selectedScope
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .testTag("stats_dashboard_list"),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 16.dp,
                        bottom = 124.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "stats_header") {
                        StatsHeaderSection(
                            stats = stats,
                            selectedScope = selectedScope,
                            onScopeSelected = { selectedScope = it }
                        )
                    }

                    if (stats.totalItemsInLibrary == 0) {
                        item(key = "stats_empty_library") {
                            StatsEmptyCard(
                                icon = Icons.Rounded.Insights,
                                title = stringResource(R.string.stats_empty_library_title),
                                subtitle = stringResource(R.string.stats_empty_library_subtitle),
                                primaryCta = stringResource(R.string.stats_empty_explore_cta),
                                onPrimaryClick = onNavigateToSearch,
                                primaryIcon = Icons.Rounded.Search
                            )
                        }
                    } else if (selectedScope == StatsScope.WATCHED && stats.watchedCount == 0) {
                        item(key = "stats_empty_watched") {
                            StatsEmptyCard(
                                icon = Icons.Rounded.CheckCircle,
                                title = stringResource(R.string.stats_empty_watched_title),
                                subtitle = stringResource(
                                    R.string.stats_empty_watched_subtitle,
                                    stats.totalItemsInLibrary
                                ),
                                primaryCta = stringResource(R.string.stats_switch_to_full_cta),
                                onPrimaryClick = { selectedScope = StatsScope.ALL_SAVED },
                                secondaryCta = stringResource(R.string.stats_open_watchlist_cta),
                                onSecondaryClick = onNavigateToWatchlist,
                                primaryIcon = Icons.Rounded.AutoGraph
                            )
                        }
                    } else {
                        item(key = "stats_hero_watch_time") {
                            HeroWatchTimeCard(
                                stats = stats,
                                isEnrichingRuntimes = isEnrichingRuntimes
                            )
                        }

                        item(key = "stats_movies_vs_series") {
                            MoviesVsSeriesCard(stats = stats)
                        }

                        item(key = "stats_average_ratings") {
                            AverageRatingsCard(stats = stats)
                        }

                        if (stats.topGenres.isNotEmpty()) {
                            item(key = "stats_top_genres") {
                                TopGenresCard(genres = stats.topGenres)
                            }
                        }

                        if (stats.topRatedTitles.isNotEmpty()) {
                            item(key = "stats_top_rated") {
                                TopRatedHighlightsSection(
                                    titles = stats.topRatedTitles,
                                    onTitleClick = onTitleClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsHeaderSection(
    stats: WatchlistStatsSummary,
    selectedScope: StatsScope,
    onScopeSelected: (StatsScope) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.stats_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.stats_header),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (stats.totalItemsInLibrary > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(
                        0.75.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${stats.watchedCount}/${stats.totalItemsInLibrary}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        if (stats.totalItemsInLibrary > 0) {
            StatsScopeToggle(
                selectedScope = selectedScope,
                watchedCount = stats.watchedCount,
                totalCount = stats.totalItemsInLibrary,
                onScopeSelected = onScopeSelected
            )
        }
    }
}

@Composable
private fun StatsScopeToggle(
    selectedScope: StatsScope,
    watchedCount: Int,
    totalCount: Int,
    onScopeSelected: (StatsScope) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = false),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatsScopeTab(
                label = "${stringResource(R.string.stats_scope_watched)} ($watchedCount)",
                selected = selectedScope == StatsScope.WATCHED,
                testTag = "stats_scope_watched",
                onClick = { onScopeSelected(StatsScope.WATCHED) },
                modifier = Modifier.weight(1f)
            )
            StatsScopeTab(
                label = "${stringResource(R.string.stats_scope_all)} ($totalCount)",
                selected = selectedScope == StatsScope.ALL_SAVED,
                testTag = "stats_scope_all",
                onClick = { onScopeSelected(StatsScope.ALL_SAVED) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatsScopeTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        } else {
            Color.Transparent
        },
        border = if (selected) {
            BorderStroke(0.85.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        } else {
            null
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroWatchTimeCard(
    stats: WatchlistStatsSummary,
    isEnrichingRuntimes: Boolean
) {
    val movieTimeFraction = if (stats.totalWatchMinutes > 0) {
        stats.movieWatchMinutes.toFloat() / stats.totalWatchMinutes.toFloat()
    } else {
        0.5f
    }
    val animatedMovieFraction by animateFloatAsState(
        targetValue = movieTimeFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "watch_time_movie_fraction"
    )

    val cardShape = RoundedCornerShape(24.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_hero_watch_time_card"),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(18.dp)
                            )
                        }
                        Text(
                            text = if (stats.scope == StatsScope.WATCHED) {
                                stringResource(R.string.stats_watch_time_label)
                            } else {
                                stringResource(R.string.stats_watch_time_planned_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = stats.formattedTotalHours,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stats.formattedTotalWatchTime,
                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("stats_total_watch_time_value")
                    )
                    Text(
                        text = stringResource(
                            R.string.stats_watch_time_minutes_format,
                            stats.totalWatchMinutes
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Stacked time bar: Movies (Ruby) vs Series (Champagne Gold)
                if (stats.totalWatchMinutes > 0) {
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val secondaryColor = MaterialTheme.colorScheme.secondary
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (animatedMovieFraction > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .weight(animatedMovieFraction)
                                        .fillMaxSize()
                                        .background(primaryColor)
                                )
                            }
                            val seriesWeight = (1f - animatedMovieFraction).coerceAtLeast(0f)
                            if (seriesWeight > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .weight(seriesWeight)
                                        .fillMaxSize()
                                        .background(secondaryColor)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WatchTimeBreakdownPill(
                        label = stringResource(R.string.stats_movies_label),
                        duration = stats.formattedMovieWatchTime,
                        countLabel = "${stats.moviesCount}",
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.LocalMovies,
                        modifier = Modifier.weight(1f)
                    )
                    WatchTimeBreakdownPill(
                        label = stringResource(R.string.stats_series_label),
                        duration = stats.formattedSeriesWatchTime,
                        countLabel = "${stats.seriesCount}",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        icon = Icons.Rounded.Tv,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Runtime accuracy caption
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEnrichingRuntimes) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = stringResource(R.string.stats_runtime_loading),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val runtimeNote = when {
                            stats.scopeItemCount > 0 && stats.estimatedRuntimeCount == 0 ->
                                stringResource(R.string.stats_runtime_exact)
                            stats.liveRuntimeResolvedCount > 0 ->
                                stringResource(
                                    R.string.stats_runtime_mixed,
                                    stats.liveRuntimeResolvedCount,
                                    stats.estimatedRuntimeCount
                                )
                            else -> stringResource(R.string.stats_runtime_estimated)
                        }
                        Text(
                            text = runtimeNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchTimeBreakdownPill(
    label: String,
    duration: String,
    countLabel: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
        border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "$label ($countLabel)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = duration,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MoviesVsSeriesCard(
    stats: WatchlistStatsSummary
) {
    val animatedMoviesSweep by animateFloatAsState(
        targetValue = stats.moviesFraction * 360f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "donut_movies_sweep"
    )
    val animatedSeriesSweep by animateFloatAsState(
        targetValue = stats.seriesFraction * 360f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "donut_series_sweep"
    )

    val moviesColor = MaterialTheme.colorScheme.primary
    val seriesColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_movies_vs_series_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = false)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.stats_split_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.stats_split_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Donut Ring Chart
                Box(
                    modifier = Modifier.size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 16.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val topLeft = Offset(inset, inset)
                        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

                        // Background ring
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = stroke
                        )

                        val gapDegrees = if (stats.moviesCount > 0 && stats.seriesCount > 0) 4f else 0f

                        if (animatedMoviesSweep > 0.5f) {
                            drawArc(
                                color = moviesColor,
                                startAngle = -90f,
                                sweepAngle = (animatedMoviesSweep - gapDegrees).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = stroke
                            )
                        }
                        if (animatedSeriesSweep > 0.5f) {
                            drawArc(
                                color = seriesColor,
                                startAngle = -90f + animatedMoviesSweep,
                                sweepAngle = (animatedSeriesSweep - gapDegrees).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = stroke
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stats.scopeItemCount.toString(),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.stats_donut_center_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Side Legend Counts
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SplitMetricRow(
                        label = stringResource(R.string.stats_movies_label),
                        count = stats.moviesCount,
                        percent = stats.moviesPercent,
                        accentColor = moviesColor,
                        testTag = "stats_movies_count"
                    )
                    SplitMetricRow(
                        label = stringResource(R.string.stats_series_label),
                        count = stats.seriesCount,
                        percent = stats.seriesPercent,
                        accentColor = seriesColor,
                        testTag = "stats_series_count"
                    )
                }
            }

            // Watchlist Completion Bar
            if (stats.totalItemsInLibrary > 0) {
                val animatedCompletion by animateFloatAsState(
                    targetValue = stats.completionFraction.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                    label = "completion_bar"
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.stats_completion_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.stats_completion_value,
                                stats.watchedCount,
                                stats.totalItemsInLibrary,
                                stats.completionPercent
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedCompletion)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.tertiary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitMetricRow(
    label: String,
    count: Int,
    percent: Int,
    accentColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

@Composable
private fun AverageRatingsCard(
    stats: WatchlistStatsSummary
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_average_ratings_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = stats.averagePersonalRating != null)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.stats_ratings_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.stats_ratings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (stats.ratedCount == 0) {
                Text(
                    text = stringResource(R.string.stats_ratings_none_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Hero Rating Value
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .size(34.dp)
                        )
                        Text(
                            text = WatchlistStatsCalculator.formatAverageRating(stats.averagePersonalRating),
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("stats_average_rating_value")
                        )
                        Text(
                            text = stringResource(R.string.stats_ratings_out_of),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    Text(
                        text = if (stats.ratedCount == 1) {
                            stringResource(R.string.stats_ratings_count_single)
                        } else {
                            stringResource(R.string.stats_ratings_count_plural, stats.ratedCount)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.End
                    )
                }

                // 3-Column Rating Comparison (Movies Avg, Series Avg, IMDb Avg)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniRatingStatTile(
                        label = stringResource(R.string.stats_avg_movies),
                        value = stats.moviesAverageRating?.let {
                            "★ ${WatchlistStatsCalculator.formatAverageRating(it)}"
                        } ?: "—",
                        caption = "${stats.moviesRatedCount} rated",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MiniRatingStatTile(
                        label = stringResource(R.string.stats_avg_series),
                        value = stats.seriesAverageRating?.let {
                            "★ ${WatchlistStatsCalculator.formatAverageRating(it)}"
                        } ?: "—",
                        caption = "${stats.seriesRatedCount} rated",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    MiniRatingStatTile(
                        label = stringResource(R.string.stats_avg_imdb),
                        value = stats.averageImdbScore?.let {
                            String.format(Locale.US, "%.1f/10", it)
                        } ?: "—",
                        caption = "${stats.imdbScoredCount} titles",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Star Distribution Horizontal Bars
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.stats_distribution_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    stats.ratingBuckets.forEach { bucket ->
                        RatingBucketRow(bucket = bucket)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniRatingStatTile(
    label: String,
    value: String,
    caption: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RatingBucketRow(bucket: RatingBucket) {
    val animatedWidth by animateFloatAsState(
        targetValue = bucket.fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "rating_bucket_bar"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = bucket.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(9.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (animatedWidth > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedWidth)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.primary
                                )
                            )
                        )
                )
            }
        }
        Text(
            text = bucket.count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = if (bucket.count > 0) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            },
            textAlign = TextAlign.End,
            modifier = Modifier.width(26.dp)
        )
    }
}

@Composable
private fun TopGenresCard(genres: List<GenreStat>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_top_genres_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = false)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.stats_genres_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.stats_genres_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            genres.forEach { stat ->
                val animatedWidth by animateFloatAsState(
                    targetValue = stat.fraction.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                    label = "genre_bar_${stat.genre}"
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stat.genre,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (stat.count == 1) "1 title" else "${stat.count} titles",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedWidth)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopRatedHighlightsSection(
    titles: List<WatchlistItem>,
    onTitleClick: (WatchlistItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_top_rated_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = stringResource(R.string.stats_top_rated_eyebrow),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = stringResource(R.string.stats_top_rated_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = titles,
                key = { it.id.ifBlank { it.titleId } }
            ) { item ->
                TopRatedPosterCard(
                    item = item,
                    onClick = { onTitleClick(item) }
                )
            }
        }
    }
}

@Composable
private fun TopRatedPosterCard(
    item: WatchlistItem,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .width(126.dp)
            .sPenHoverGlow(shape = shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("stats_top_rated_${item.id.ifBlank { item.titleId }}"),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = false)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (!item.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = stringResource(R.string.poster_cd, item.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (item.resolvedMediaType() == MediaType.SERIES) {
                                Icons.Rounded.Tv
                            } else {
                                Icons.Rounded.LocalMovies
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                item.resolvedUserRating()?.let { rating ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.86f),
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = WatchlistItem.formatStarRating(rating),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.resolvedMediaType() == MediaType.SERIES) {
                        stringResource(R.string.stats_series_label)
                    } else {
                        stringResource(R.string.stats_movies_label)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatsEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    primaryCta: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    secondaryCta: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_empty_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onPrimaryClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stats_empty_primary_cta")
            ) {
                if (primaryIcon != null) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = primaryCta)
            }
            if (secondaryCta != null && onSecondaryClick != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("stats_empty_secondary_cta")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = secondaryCta)
                }
            }
        }
    }
}
