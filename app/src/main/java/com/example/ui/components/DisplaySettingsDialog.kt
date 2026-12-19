package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.ContentSafetyFilter
import kotlin.math.roundToInt

/**
 * Lets users adjust Liquid Glass intensity, switch between Minimal and Detailed layouts,
 * toggle individual filters/recommendations, and pin the Watchlist Home Screen Widget.
 */
@Composable
fun DisplaySettingsDialog(
    preferences: AppDisplayPreferences,
    onUpdatePreferences: (AppDisplayPreferences) -> Unit,
    onApplyMinimal: () -> Unit,
    onApplyDetailed: () -> Unit,
    onAddHomeWidget: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val glassIntensity = preferences.clampedGlassIntensity
    val glassPercent = (glassIntensity * 100f).roundToInt()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp)
                .heightIn(max = 680.dp)
                .liquidGlassOverlay(
                    shape = MaterialTheme.shapes.extraLarge,
                    highlighted = true,
                    intensityOverride = glassIntensity
                ),
            shape = MaterialTheme.shapes.extraLarge,
            color = liquidGlassContainerColor(
                baseColor = MaterialTheme.colorScheme.surfaceContainerLow,
                intensityOverride = glassIntensity,
                elevated = true
            ),
            border = luxuryHairlineBorder(highlighted = true, intensityOverride = glassIntensity)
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Color Theme Selector (Pure OLED Black + Accent Palettes)
                    ColorThemePickerCard(
                        selectedTheme = preferences.colorTheme,
                        glassIntensity = glassIntensity,
                        onThemeSelected = { chosen ->
                            onUpdatePreferences(preferences.copy(colorTheme = chosen))
                        }
                    )

                    // Liquid Glass Intensity Control + Live Swatch
                    LiquidGlassIntensityCard(
                        intensity = glassIntensity,
                        percent = glassPercent,
                        onIntensityChanged = { updated ->
                            onUpdatePreferences(
                                preferences.copy(liquidGlassIntensity = updated.coerceIn(0f, 1f))
                            )
                        }
                    )

                    // Home Screen Widget shortcut card
                    if (onAddHomeWidget != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassOverlay(
                                    shape = RoundedCornerShape(16.dp),
                                    highlighted = false,
                                    intensityOverride = glassIntensity
                                ),
                            shape = RoundedCornerShape(16.dp),
                            color = liquidGlassContainerColor(
                                baseColor = MaterialTheme.colorScheme.surfaceContainer,
                                intensityOverride = glassIntensity
                            ),
                            border = luxuryHairlineBorder(intensityOverride = glassIntensity)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onAddHomeWidget)
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("add_home_widget_button"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.widget_settings_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.widget_settings_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.widget_settings_cta),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (preferences.aiAssistantEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
                        } else {
                            liquidGlassContainerColor(
                                baseColor = MaterialTheme.colorScheme.surfaceContainer,
                                intensityOverride = glassIntensity
                            )
                        },
                        border = luxuryHairlineBorder(
                            highlighted = preferences.aiAssistantEnabled,
                            intensityOverride = glassIntensity
                        )
                    ) {
                        PreferenceToggleRow(
                            title = stringResource(R.string.pref_ai_assistant_title),
                            subtitle = stringResource(R.string.pref_ai_assistant_desc),
                            checked = preferences.aiAssistantEnabled,
                            onCheckedChange = { enabled ->
                                onUpdatePreferences(preferences.copy(aiAssistantEnabled = enabled))
                            },
                            testTagName = "toggle_ai_assistant",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_hide_18_plus_title),
                        subtitle = stringResource(R.string.pref_hide_18_plus_desc),
                        checked = preferences.contentSafetyFilter == ContentSafetyFilter.HIDE_18_PLUS,
                        onCheckedChange = { hide18Plus ->
                            onUpdatePreferences(
                                preferences.copy(
                                    contentSafetyFilter = if (hide18Plus) {
                                        ContentSafetyFilter.HIDE_18_PLUS
                                    } else {
                                        ContentSafetyFilter.ALL
                                    }
                                )
                            )
                        },
                        testTagName = "toggle_hide_18_plus"
                    )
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
                        checked = preferences.effectiveNextWatchSuggestions,
                        enabled = preferences.aiAssistantEnabled,
                        onCheckedChange = {
                            onUpdatePreferences(preferences.copy(showNextWatchSuggestions = it))
                        },
                        testTagName = "toggle_next_watch"
                    )
                    PreferenceToggleRow(
                        title = stringResource(R.string.pref_watchlist_recs_title),
                        subtitle = stringResource(R.string.pref_watchlist_recs_desc),
                        checked = preferences.effectiveWatchlistRecommendations,
                        enabled = preferences.aiAssistantEnabled,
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
private fun ColorThemePickerCard(
    selectedTheme: AppColorTheme,
    glassIntensity: Float,
    onThemeSelected: (AppColorTheme) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassOverlay(
                shape = RoundedCornerShape(18.dp),
                highlighted = true,
                intensityOverride = glassIntensity
            ),
        shape = RoundedCornerShape(18.dp),
        color = liquidGlassContainerColor(
            baseColor = MaterialTheme.colorScheme.surfaceContainer,
            intensityOverride = glassIntensity,
            elevated = true
        ),
        border = luxuryHairlineBorder(highlighted = true, intensityOverride = glassIntensity)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.pref_color_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(
                        0.7.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        text = selectedTheme.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.pref_color_theme_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppColorTheme.entries.chunked(2).forEach { rowThemes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowThemes.forEach { theme ->
                            ColorThemeTile(
                                theme = theme,
                                selected = theme == selectedTheme,
                                onClick = { onThemeSelected(theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowThemes.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorThemeTile(
    theme: AppColorTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canvasDot = Color(theme.canvasPreviewHex)
    val primaryDot = Color(theme.primaryPreviewHex)
    val secondaryDot = Color(theme.secondaryPreviewHex)

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("color_theme_${theme.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
        },
        border = BorderStroke(
            width = if (selected) 1.3.dp else 0.75.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(canvasDot)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                shape = CircleShape
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(primaryDot)
                    )
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(secondaryDot)
                    )
                }

                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.color_theme_selected_cd),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                } else if (theme.isPureBlack) {
                    Text(
                        text = stringResource(R.string.color_theme_pure_black_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        letterSpacing = 0.4.sp
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = theme.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = theme.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassIntensityCard(
    intensity: Float,
    percent: Int,
    onIntensityChanged: (Float) -> Unit
) {
    val tierLabel = when {
        intensity <= 0.02f -> stringResource(R.string.liquid_glass_tier_off)
        intensity < 0.45f -> stringResource(R.string.liquid_glass_tier_subtle)
        intensity < 0.80f -> stringResource(R.string.liquid_glass_tier_balanced)
        else -> stringResource(R.string.liquid_glass_tier_rich)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f * intensity + 0.04f),
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f * intensity + 0.03f)
                    )
                )
            )
            .padding(1.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassOverlay(
                    shape = RoundedCornerShape(17.dp),
                    highlighted = true,
                    intensityOverride = intensity
                ),
            shape = RoundedCornerShape(17.dp),
            color = liquidGlassContainerColor(
                baseColor = MaterialTheme.colorScheme.surfaceContainer,
                intensityOverride = intensity,
                elevated = true
            ),
            border = luxuryHairlineBorder(highlighted = true, intensityOverride = intensity)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BlurOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.pref_liquid_glass_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(
                            0.7.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                        )
                    ) {
                        Text(
                            text = "$tierLabel • $percent%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.pref_liquid_glass_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Slider(
                    value = intensity,
                    onValueChange = onIntensityChanged,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.secondary,
                        activeTrackColor = MaterialTheme.colorScheme.secondary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("liquid_glass_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        stringResource(R.string.liquid_glass_tier_off) to 0f,
                        stringResource(R.string.liquid_glass_tier_subtle) to 0.35f,
                        stringResource(R.string.liquid_glass_tier_balanced) to 0.65f,
                        stringResource(R.string.liquid_glass_tier_rich) to 1.0f
                    )
                    presets.forEach { (label, presetVal) ->
                        val isSelected = kotlin.math.abs(intensity - presetVal) < 0.08f
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onIntensityChanged(presetVal) }
                                .testTag("liquid_glass_preset_${label.lowercase()}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.dp else 0.7.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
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
    testTagName: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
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
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                }
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                checkedTrackColor = MaterialTheme.colorScheme.secondary
            ),
            modifier = Modifier.testTag(testTagName)
        )
    }
}
