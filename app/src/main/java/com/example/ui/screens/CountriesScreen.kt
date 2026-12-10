package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.NetflixCountry
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.MediaFilterRow
import com.example.ui.components.TitleListSkeleton
import com.example.ui.components.TitlePosterGridCard
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.LibrariesTabState
import com.example.ui.viewmodel.TitlesUiState

@Composable
fun CountriesScreen(
    state: LibrariesTabState,
    homeCountry: NetflixCountry,
    savedTitleIds: Set<String>,
    onCountrySelected: (NetflixCountry) -> Unit,
    onCountryFilterQueryChanged: (String) -> Unit,
    onMediaFilterChanged: (MediaFilter) -> Unit,
    onServiceFilterChanged: (LibraryServiceFilter) -> Unit,
    onOpenHomeRegionPicker: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onTitleClick: (StreamingTitle) -> Unit,
    onToggleWatchlist: (StreamingTitle) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredCountries = remember(state.countryFilterQuery, homeCountry.code) {
        val base = NetflixCountryCatalog.allCountries.sortedByDescending { it.code == homeCountry.code }
        if (state.countryFilterQuery.isBlank()) {
            base
        } else {
            val q = state.countryFilterQuery.trim().lowercase()
            base.filter {
                it.name.lowercase().contains(q) ||
                    it.code.lowercase().contains(q) ||
                    it.region.label.lowercase().contains(q)
            }
        }
    }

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
            item(key = "libraries_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "36 CURATED CATALOGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        letterSpacing = 1.8.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = stringResource(R.string.libraries_header),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onOpenDisplaySettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("libraries_display_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.display_settings_cd),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.libraries_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.libraries_home_region_label,
                                    "${homeCountry.flag} ${homeCountry.name}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        TextButton(
                            onClick = onOpenHomeRegionPicker,
                            modifier = Modifier.testTag("libraries_change_home_button")
                        ) {
                            Text(
                                text = stringResource(R.string.libraries_set_home),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.countryFilterQuery,
                        onValueChange = onCountryFilterQueryChanged,
                        placeholder = {
                            Text(text = stringResource(R.string.libraries_search_country))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        trailingIcon = {
                            if (state.countryFilterQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onCountryFilterQueryChanged("") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("libraries_country_filter_clear")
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
                            .testTag("libraries_country_search_input")
                    )
                }
            }

            // Horizontal Country Selector Pills
            item(key = "country_pills") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredCountries, key = { it.code }) { country ->
                        val isSelected = country.code == state.selectedCountry.code
                        val isHome = country.code == homeCountry.code
                        val pillShape = RoundedCornerShape(16.dp)
                        Surface(
                            modifier = Modifier
                                .sPenHoverGlow(shape = pillShape)
                                .clip(pillShape)
                                .clickable { onCountrySelected(country) }
                                .minimumInteractiveComponentSize()
                                .testTag("library_country_pill_${country.code}"),
                            shape = pillShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = when {
                                isSelected -> BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                )
                                isHome -> BorderStroke(
                                    0.85.dp,
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                )
                                else -> luxuryHairlineBorder()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = country.flag, fontSize = 18.sp)
                                Column {
                                    Text(
                                        text = country.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = if (isHome) "${country.code} • HOME" else country.code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Country Banner + Streaming Service & Media Filters
            item(key = "selected_country_controls") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.selectedCountry.flag} ${state.selectedCountry.name} • ${state.serviceFilter.label}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = state.selectedCountry.region.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    val orderedServices = remember(state.selectedCountry.code) {
                        LibraryServiceFilter.orderedForCountry(state.selectedCountry.code)
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("library_service_filter_row")
                    ) {
                        items(orderedServices, key = { it.name }) { service ->
                            val isSelected = service == state.serviceFilter
                            FilterChip(
                                selected = isSelected,
                                onClick = { onServiceFilterChanged(service) },
                                label = {
                                    Text(
                                        text = service.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sPenHoverGlow(shape = RoundedCornerShape(14.dp))
                                    .testTag("library_service_${service.name.lowercase()}"),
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

                    MediaFilterRow(
                        selected = state.mediaFilter,
                        onSelected = onMediaFilterChanged,
                        testTagPrefix = "library_filter",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Country Catalog Grid
            when (val titlesState = state.titlesState) {
                is TitlesUiState.Loading -> {
                    item(key = "library_loading") {
                        TitleListSkeleton(
                            count = 5,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is TitlesUiState.Error -> {
                    item(key = "library_error") {
                        ErrorStateCard(
                            message = titlesState.message,
                            onRetry = onRetry,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is TitlesUiState.Success -> {
                    if (titlesState.titles.isEmpty()) {
                        item(key = "library_empty") {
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
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SearchOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.libraries_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.libraries_empty_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        val rows = titlesState.titles.chunked(gridColumns)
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
