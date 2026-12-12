package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.NetflixCountry
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.ProviderSeasonSummary
import com.example.data.model.SeasonStreamingInfo
import com.example.ui.viewmodel.SeasonsUiState

@Composable
fun SeriesSeasonsSection(
    seasonsState: SeasonsUiState,
    selectedCountryCode: String,
    homeCountry: NetflixCountry,
    availableCountries: List<NetflixCountry>,
    onCountrySelected: (String) -> Unit,
    onWatchClick: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    fallbackSeasons: List<SeasonStreamingInfo> = emptyList()
) {
    val selectedCountry = remember(selectedCountryCode) {
        NetflixCountryCatalog.findByCode(selectedCountryCode)
    }

    val countryChoices = remember(homeCountry, availableCountries, selectedCountry) {
        buildList {
            add(homeCountry)
            if (selectedCountry.code != homeCountry.code) add(selectedCountry)
            availableCountries.forEach { country ->
                if (none { it.code == country.code }) add(country)
            }
        }
    }

    var countryMenuExpanded by remember { mutableStateOf(false) }
    var showSeasonTable by remember(selectedCountryCode) { mutableStateOf(true) }

    val loadedReport = (seasonsState as? SeasonsUiState.Loaded)?.report
    val headerSeasons = loadedReport?.seasons?.takeIf { it.isNotEmpty() } ?: fallbackSeasons
    val seasonCount = headerSeasons.size
    val totalEpisodes = headerSeasons.mapNotNull { it.episodeCount?.takeIf { c -> c > 0 } }
        .takeIf { it.isNotEmpty() }
        ?.sum()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("series_seasons_section"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Minimal Header: Title + Season/Episode Count on Left, Single Country Dropdown Pill on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.seasons_section_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (seasonCount > 0) {
                        Text(
                            text = if (totalEpisodes != null && totalEpisodes > 0) {
                                stringResource(
                                    R.string.seasons_count_with_episodes,
                                    seasonCount,
                                    totalEpisodes
                                )
                            } else {
                                stringResource(R.string.seasons_count_short, seasonCount)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(enabled = countryChoices.size > 1) {
                                countryMenuExpanded = true
                            }
                            .testTag("season_country_dropdown_trigger")
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${selectedCountry.flag} ${selectedCountry.code}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (countryChoices.size > 1) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.seasons_switch_country_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        countryChoices.forEach { country ->
                            val isSelected = country.code.equals(selectedCountryCode, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${country.flag}  ${country.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    countryMenuExpanded = false
                                    onCountrySelected(country.code)
                                },
                                modifier = Modifier.testTag("season_country_option_${country.code}")
                            )
                        }
                    }
                }
            }

            when (seasonsState) {
                is SeasonsUiState.Idle, is SeasonsUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 1.75.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = stringResource(R.string.seasons_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is SeasonsUiState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = seasonsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.error_retry))
                        }
                    }
                }

                is SeasonsUiState.Loaded -> {
                    val report = seasonsState.report
                    val summaries = remember(report) { report.providerSummaries }

                    if (report.seasons.isEmpty()) {
                        Text(
                            text = stringResource(R.string.seasons_empty, selectedCountry.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        if (summaries.isEmpty()) {
                            Text(
                                text = stringResource(R.string.seasons_not_streaming_in, selectedCountry.name),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            // Platform -> Season Range + Episode Total Rows
                            Column(modifier = Modifier.fillMaxWidth()) {
                                summaries.forEachIndexed { index, summary ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                        )
                                    }
                                    MinimalPlatformSeasonRow(
                                        summary = summary,
                                        onWatchClick = onWatchClick
                                    )
                                }
                            }
                        }

                        // Season-by-Season Episode & Platform Breakdown (Expanded by Default)
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                        if (report.seasons.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showSeasonTable = !showSeasonTable }
                                    .minimumInteractiveComponentSize()
                                    .padding(vertical = 4.dp)
                                    .testTag("seasons_expand_toggle"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        if (showSeasonTable) {
                                            R.string.seasons_hide_breakdown
                                        } else {
                                            R.string.seasons_show_breakdown
                                        },
                                        report.seasons.size
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (showSeasonTable) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = report.seasons.size == 1 || showSeasonTable) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp)
                            ) {
                                report.seasons.forEachIndexed { index, season ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                        )
                                    }
                                    MinimalSingleSeasonLine(
                                        season = season,
                                        onWatchClick = onWatchClick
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

@Composable
private fun MinimalPlatformSeasonRow(
    summary: ProviderSeasonSummary,
    onWatchClick: (String) -> Unit
) {
    val clickableUrl = summary.watchUrl?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = clickableUrl != null) {
                clickableUrl?.let(onWatchClick)
            }
            .heightIn(min = 48.dp)
            .padding(vertical = 10.dp)
            .testTag("season_provider_row_${summary.providerKey}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (!summary.iconUrl.isNullOrBlank()) {
                AsyncImage(
                    model = summary.iconUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            }
            Text(
                text = summary.providerName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = summary.formattedRange,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                summary.episodeCount?.takeIf { it > 0 }?.let { eps ->
                    Text(
                        text = if (eps == 1) {
                            stringResource(R.string.seasons_single_episode)
                        } else {
                            stringResource(R.string.seasons_episodes_format, eps)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (clickableUrl != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalSingleSeasonLine(
    season: SeasonStreamingInfo,
    onWatchClick: (String) -> Unit
) {
    val firstUrl = season.offers.firstOrNull { !it.watchUrl.isNullOrBlank() }?.watchUrl
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = firstUrl != null) {
                firstUrl?.let(onWatchClick)
            }
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp)
            .testTag("season_row_${season.seasonNumber}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = "S${season.seasonNumber}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(30.dp)
            )
            season.episodeCount?.takeIf { it > 0 }?.let { eps ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
                    border = BorderStroke(
                        width = 0.65.dp,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("season_episodes_${season.seasonNumber}")
                ) {
                    Text(
                        text = if (eps == 1) {
                            stringResource(R.string.seasons_single_episode)
                        } else {
                            stringResource(R.string.seasons_episodes_format, eps)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            season.releaseYear?.let { yr ->
                Text(
                    text = yr.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (season.offers.isEmpty()) {
            Text(
                text = "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    season.offers.take(3).forEach { offer ->
                        if (!offer.iconUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = offer.iconUrl,
                                contentDescription = offer.providerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = season.offers.joinToString(", ") { it.providerName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
