package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.model.CustomWatchlist
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
import com.example.data.model.WatchlistShareFormatter

fun shareWatchlistViaChooser(
    context: Context,
    listTitle: String,
    subtitle: String? = null,
    items: List<WatchlistItem>
) {
    val body = WatchlistShareFormatter.formatForSharing(
        listTitle = listTitle,
        subtitle = subtitle,
        items = items
    )
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "$listTitle — Watcher")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    val chooser = Intent.createChooser(
        sendIntent,
        context.getString(R.string.watchlist_share_chooser_title)
    )
    try {
        context.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to share this watchlist.", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateWatchlistDialog(
    discoveredGenres: List<String>,
    onCreateGenreList: (name: String, scope: WatchlistMediaScope, genre: String) -> Unit,
    onCreateRatedWatchedList: (name: String, scope: WatchlistMediaScope, minRating: Double?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Genre, 1 = Watched by Rating
    var mediaScope by remember { mutableStateOf(WatchlistMediaScope.MOVIE) }
    val allGenres = remember(discoveredGenres) {
        (discoveredGenres + CustomWatchlist.PRESET_GENRES)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }
    var selectedGenre by remember { mutableStateOf(allGenres.firstOrNull() ?: "Action") }
    var minRating by remember { mutableStateOf<Double?>(4.0) }
    var customName by remember { mutableStateOf("") }

    val suggestedName = remember(selectedTab, mediaScope, selectedGenre, minRating) {
        if (selectedTab == 0) {
            "$selectedGenre ${mediaScope.label}"
        } else {
            val min = minRating
            if (min != null) {
                val formatted = WatchlistItem.formatStarRating(min)
                val suffix = if (min >= 5.0) "★" else "★+"
                "Watched $formatted$suffix ${mediaScope.label}"
            } else {
                "All Watched (${mediaScope.label})"
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = luxuryHairlineBorder(highlighted = true),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.watchlist_create_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Mode toggle: By Genre vs Watched by Rating
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            if (mediaScope == WatchlistMediaScope.ALL) {
                                mediaScope = WatchlistMediaScope.MOVIE
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Category,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.watchlist_create_tab_genre),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("create_list_tab_genre"),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            mediaScope = WatchlistMediaScope.ALL
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.watchlist_create_tab_rated),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("create_list_tab_rated"),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }

                // Media Scope Selector (Movies vs Series separately, or Both)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.watchlist_create_media_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val scopes = if (selectedTab == 0) {
                            listOf(WatchlistMediaScope.MOVIE, WatchlistMediaScope.SERIES, WatchlistMediaScope.ALL)
                        } else {
                            listOf(WatchlistMediaScope.ALL, WatchlistMediaScope.MOVIE, WatchlistMediaScope.SERIES)
                        }
                        scopes.forEach { scopeOption ->
                            val isSelected = mediaScope == scopeOption
                            FilterChip(
                                selected = isSelected,
                                onClick = { mediaScope = scopeOption },
                                leadingIcon = when (scopeOption) {
                                    WatchlistMediaScope.MOVIE -> ({
                                        Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(15.dp))
                                    })
                                    WatchlistMediaScope.SERIES -> ({
                                        Icon(Icons.Rounded.Tv, null, modifier = Modifier.size(15.dp))
                                    })
                                    WatchlistMediaScope.ALL -> null
                                },
                                label = {
                                    Text(
                                        text = when (scopeOption) {
                                            WatchlistMediaScope.ALL -> "Both"
                                            WatchlistMediaScope.MOVIE -> "Movies"
                                            WatchlistMediaScope.SERIES -> "Series"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("create_list_scope_${scopeOption.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                    }
                }

                if (selectedTab == 0) {
                    // Genre Picker
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.watchlist_create_genre_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allGenres.forEach { genre ->
                                val isSelected = selectedGenre.equals(genre, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedGenre = genre },
                                    label = {
                                        Text(text = genre, style = MaterialTheme.typography.labelMedium)
                                    },
                                    modifier = Modifier.testTag("create_list_genre_${genre.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                    }
                } else {
                    // Minimum Personal Star Rating Picker (0-5 half-star increments)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.watchlist_create_min_rating_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val tiers = listOf<Pair<Double?, String>>(
                                null to "All Watched",
                                2.5 to "2.5★+",
                                3.0 to "3.0★+",
                                3.5 to "3.5★+",
                                4.0 to "4.0★+",
                                4.5 to "4.5★+",
                                5.0 to "5.0★"
                            )
                            tiers.forEach { (value, label) ->
                                FilterChip(
                                    selected = minRating == value,
                                    onClick = { minRating = value },
                                    label = {
                                        Text(text = label, style = MaterialTheme.typography.labelMedium)
                                    },
                                    modifier = Modifier.testTag(
                                        "create_list_rating_${value?.toString()?.replace('.', '_') ?: "all"}"
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                    }
                }

                // Custom Name Input
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it.take(60) },
                    label = { Text(stringResource(R.string.watchlist_create_name_label)) },
                    placeholder = { Text(suggestedName) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_list_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(text = stringResource(R.string.dialog_close))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val finalName = customName.trim().ifBlank { suggestedName }
                            if (selectedTab == 0) {
                                onCreateGenreList(finalName, mediaScope, selectedGenre)
                            } else {
                                onCreateRatedWatchedList(finalName, mediaScope, minRating)
                            }
                            onDismiss()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_list_confirm_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(text = stringResource(R.string.watchlist_create_confirm))
                    }
                }
            }
        }
    }
}

@Composable
fun RateTitleDialog(
    titleName: String,
    initialRating: Double?,
    initialWatched: Boolean,
    onSave: (rating: Double?, watched: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val normalizedInitial = remember(initialRating) {
        WatchlistItem.normalizeHalfStarRating(initialRating, allowLegacyScale = true)
    }
    var selectedRating by remember(normalizedInitial) { mutableStateOf(normalizedInitial) }
    var markedWatched by remember(initialWatched, normalizedInitial) {
        mutableStateOf(initialWatched || normalizedInitial != null)
    }

    val applyRating: (Double) -> Unit = { target ->
        selectedRating = WatchlistItem.normalizeHalfStarRating(target)
        markedWatched = true
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = luxuryHairlineBorder(highlighted = true),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.watchlist_rate_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = titleName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = stringResource(R.string.watchlist_rate_dialog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Mark as Watched toggle row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { markedWatched = !markedWatched }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (markedWatched) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.RadioButtonUnchecked
                                },
                                contentDescription = null,
                                tint = if (markedWatched) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = stringResource(R.string.watchlist_rate_mark_watched),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Switch(
                            checked = markedWatched,
                            onCheckedChange = { markedWatched = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.tertiary
                            ),
                            modifier = Modifier.testTag("rate_dialog_watched_switch")
                        )
                    }
                }

                // Interactive 0.00 to 5.00 Half-Star Rating Selector
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 5 Interactive Half-Star Touch Targets
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val currentVal = selectedRating ?: 0.0
                            for (starIndex in 1..5) {
                                val icon = when {
                                    selectedRating != null && currentVal >= starIndex.toDouble() -> Icons.Rounded.Star
                                    selectedRating != null && currentVal >= starIndex - 0.5 -> Icons.AutoMirrored.Rounded.StarHalf
                                    else -> Icons.Rounded.StarBorder
                                }
                                val tint = if (selectedRating != null && currentVal >= starIndex - 0.5) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }

                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = stringResource(
                                            R.string.watchlist_rate_star_cd,
                                            starIndex
                                        ),
                                        tint = tint,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        // Left half -> starIndex - 0.5 (tapping 0.5 again drops to 0.0)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clickable {
                                                    val halfVal = starIndex - 0.5
                                                    if (starIndex == 1 && selectedRating == 0.5) {
                                                        applyRating(0.0)
                                                    } else {
                                                        applyRating(halfVal)
                                                    }
                                                }
                                                .testTag("rate_star_${starIndex}_half")
                                        )
                                        // Right half -> full starIndex
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clickable { applyRating(starIndex.toDouble()) }
                                                .testTag("rate_star_${starIndex}_full")
                                        )
                                    }
                                }
                            }
                        }

                        // Precise -0.50 / Readout / +0.50 Stepper Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = ((selectedRating ?: 0.5) - 0.5).coerceAtLeast(0.0)
                                        applyRating(next)
                                    },
                                    enabled = selectedRating == null || (selectedRating ?: 0.0) > 0.0,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("rate_step_minus")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = stringResource(R.string.watchlist_rate_decrease_cd),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.width(124.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = selectedRating?.let {
                                        "${WatchlistItem.formatStarRatingExact(it)} / 5"
                                    } ?: stringResource(R.string.watchlist_rate_not_rated),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedRating != null) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.testTag("rate_value_readout")
                                )
                                Text(
                                    text = stringResource(R.string.watchlist_rate_step_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = ((selectedRating ?: 0.0) + 0.5).coerceAtMost(5.0)
                                        applyRating(next)
                                    },
                                    enabled = (selectedRating ?: 0.0) < 5.0,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("rate_step_plus")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.watchlist_rate_increase_cd),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedRating != null) {
                        OutlinedButton(
                            onClick = { selectedRating = null },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("rate_clear_button")
                        ) {
                            Text(text = stringResource(R.string.watchlist_rate_clear))
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(text = stringResource(R.string.dialog_close))
                        }
                        Button(
                            onClick = {
                                onSave(selectedRating, markedWatched)
                                onDismiss()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("rate_save_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(text = stringResource(R.string.watchlist_rate_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AssignCustomListsDialog(
    item: WatchlistItem,
    customLists: List<CustomWatchlist>,
    onToggleList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val assignableLists = remember(customLists) {
        customLists.filter { it.resolvedKind() != CustomWatchlistKind.RATED_WATCHED }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = luxuryHairlineBorder(highlighted = true),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.watchlist_assign_lists_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (assignableLists.isEmpty()) {
                        Text(
                            text = stringResource(R.string.watchlist_assign_lists_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        assignableLists.forEach { list ->
                            val isChecked = list.id in item.customListIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleList(list.id) }
                                    .minimumInteractiveComponentSize()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { onToggleList(list.id) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = list.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = list.subtitleDescription(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(text = stringResource(R.string.dialog_close))
                    }
                }
            }
        }
    }
}
