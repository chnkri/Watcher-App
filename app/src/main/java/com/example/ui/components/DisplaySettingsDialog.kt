package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AppDisplayPreferences

/**
 * Lets users switch between a whisper-quiet Minimal layout and a full Detailed layout,
 * or toggle individual filters, auto-sort controls, and recommendation sections on/off.
 */
@Composable
fun DisplaySettingsDialog(
    preferences: AppDisplayPreferences,
    onUpdatePreferences: (AppDisplayPreferences) -> Unit,
    onApplyMinimal: () -> Unit,
    onApplyDetailed: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 620.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = luxuryHairlineBorder(highlighted = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.display_settings_eyebrow),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = stringResource(R.string.display_settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.display_settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Quick Preset Buttons: Minimal vs Detailed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PresetModeButton(
                        label = stringResource(R.string.display_preset_minimal),
                        selected = preferences.isMinimalMode,
                        icon = Icons.Rounded.VisibilityOff,
                        onClick = onApplyMinimal,
                        testTagName = "preset_minimal_button",
                        modifier = Modifier.weight(1f)
                    )
                    PresetModeButton(
                        label = stringResource(R.string.display_preset_detailed),
                        selected = preferences.isDetailedMode,
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = onApplyDetailed,
                        testTagName = "preset_detailed_button",
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_discovery_filters_title),
                        subtitle = stringResource(R.string.pref_discovery_filters_desc),
                        checked = preferences.showDiscoveryFilters,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showDiscoveryFilters = it))
                        },
                        testTagName = "toggle_discovery_filters"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_watchlist_sort_title),
                        subtitle = stringResource(R.string.pref_watchlist_sort_desc),
                        checked = preferences.showWatchlistAutoSort,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showWatchlistAutoSort = it))
                        },
                        testTagName = "toggle_watchlist_sort"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_next_watch_title),
                        subtitle = stringResource(R.string.pref_next_watch_desc),
                        checked = preferences.showNextWatchSuggestions,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showNextWatchSuggestions = it))
                        },
                        testTagName = "toggle_next_watch"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_watchlist_recs_title),
                        subtitle = stringResource(R.string.pref_watchlist_recs_desc),
                        checked = preferences.showWatchlistRecommendations,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showWatchlistRecommendations = it))
                        },
                        testTagName = "toggle_watchlist_recs"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_series_seasons_title),
                        subtitle = stringResource(R.string.pref_series_seasons_desc),
                        checked = preferences.showSeriesSeasons,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showSeriesSeasons = it))
                        },
                        testTagName = "toggle_series_seasons"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_critic_ratings_title),
                        subtitle = stringResource(R.string.pref_critic_ratings_desc),
                        checked = preferences.showCriticRatings,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showCriticRatings = it))
                        },
                        testTagName = "toggle_critic_ratings"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("display_settings_done")
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_done),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetModeButton(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(
            width = if (selected) 1.dp else 0.75.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            contentColor = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTagName: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                checkedTrackColor = MaterialTheme.colorScheme.secondary
            ),
            modifier = Modifier.testTag(testTagName)
        )
    }
}
