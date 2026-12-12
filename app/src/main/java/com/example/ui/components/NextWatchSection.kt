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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.ui.viewmodel.NextWatchUiState

import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Curated "Similar Movies / Series & Universe" or "Suggested Next Watch" row tailored to a
 * specific movie or TV series (including franchise installments, shared cinematic universes,
 * same-author adaptations, and period pieces). Supports collapsible expand/collapse on detail screens.
 */
@Composable
fun NextWatchSection(
    state: NextWatchUiState,
    selectedSourceName: String,
    isCompletedContext: Boolean = true,
    isSeriesSource: Boolean = false,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    watchedChoices: List<WatchlistItem> = emptyList(),
    savedTitleIds: Set<String> = emptySet(),
    onSelectWatchedSource: ((WatchlistItem) -> Unit)? = null,
    onRefresh: () -> Unit,
    onPickClick: (StreamingTitle) -> Unit,
    onSavePick: (StreamingTitle) -> Unit,
    modifier: Modifier = Modifier
) {
    var pickerExpanded by remember { mutableStateOf(false) }
    var isExpanded by rememberSaveable(selectedSourceName, collapsible) {
        mutableStateOf(initiallyExpanded)
    }

    val eyebrowText = when {
        isCompletedContext -> stringResource(R.string.next_watch_eyebrow)
        isSeriesSource -> stringResource(R.string.similar_series_eyebrow)
        else -> stringResource(R.string.similar_movies_eyebrow)
    }
    val headlineText = when {
        isCompletedContext -> stringResource(R.string.next_watch_after_format, selectedSourceName)
        isSeriesSource -> stringResource(R.string.similar_series_header, selectedSourceName)
        else -> stringResource(R.string.similar_movies_header, selectedSourceName)
    }
    val picksCount = (state as? NextWatchUiState.Success)?.picks?.size

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .liquidGlassOverlay(shape = MaterialTheme.shapes.large, highlighted = true)
            .testTag("next_watch_section"),
        shape = MaterialTheme.shapes.large,
        color = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow, elevated = true),
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: Eyebrow + Source Title Picker + Refresh + Optional Collapse Chevron
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (collapsible) {
                            Modifier
                                .clickable { isExpanded = !isExpanded }
                                .testTag("next_watch_collapse_toggle")
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (!isExpanded && picksCount != null && picksCount > 0) {
                                "$eyebrowText ($picksCount)"
                            } else {
                                eyebrowText
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 1.4.sp
                        )
                    }

                    if (watchedChoices.size > 1 && onSelectWatchedSource != null) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { pickerExpanded = true }
                                    .minimumInteractiveComponentSize()
                                    .padding(vertical = 2.dp)
                                    .testTag("next_watch_source_picker"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = headlineText,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = stringResource(R.string.next_watch_switch_source_cd),
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = pickerExpanded,
                                onDismissRequest = { pickerExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                watchedChoices.forEach { item ->
                                    DropdownMenuItem(
                                        text = {
                                            val ratingTag = item.resolvedUserRating()?.let {
                                                " • ★ ${WatchlistItem.formatStarRating(it)}"
                                            }.orEmpty()
                                            Text(
                                                text = "${item.title}$ratingTag",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            pickerExpanded = false
                                            onSelectWatchedSource(item)
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = headlineText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isExpanded) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = state !is NextWatchUiState.Loading,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("next_watch_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.recs_refresh_cd),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (collapsible) {
                        IconButton(
                            onClick = { isExpanded = !isExpanded },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = stringResource(
                                    if (isExpanded) R.string.section_collapse_cd else R.string.section_expand_cd
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                when (state) {
                    is NextWatchUiState.Idle,
                    is NextWatchUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.secondary,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(
                                    if (isCompletedContext) R.string.next_watch_loading else R.string.similar_titles_loading,
                                    selectedSourceName
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    is NextWatchUiState.Error -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("next_watch_retry_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.error_retry),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    is NextWatchUiState.Success -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.picks, key = { it.title.id }) { pick ->
                                val isSaved = pick.title.id in savedTitleIds ||
                                    WatchlistItem.sanitizeDocId(pick.title.id) in savedTitleIds
                                NextWatchPickCard(
                                    pick = pick,
                                    isSaved = isSaved,
                                    onClick = { onPickClick(pick.title) },
                                    onSaveClick = { onSavePick(pick.title) }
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
private fun NextWatchPickCard(
    pick: RecommendedTitle,
    isSaved: Boolean,
    onClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val title = pick.title
    Surface(
        modifier = Modifier
            .width(232.dp)
            .liquidGlassOverlay(shape = MaterialTheme.shapes.medium, highlighted = false)
            .clickable(onClick = onClick)
            .testTag("next_watch_pick_${title.id}"),
        shape = MaterialTheme.shapes.medium,
        color = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainer),
        border = luxuryHairlineBorder()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            TitlePosterThumbnail(
                posterUrl = title.posterUrl,
                title = title.title,
                mediaType = title.mediaType,
                modifier = Modifier
                    .width(58.dp)
                    .aspectRatio(2f / 3f)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = title.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onSaveClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("next_watch_save_${title.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSaved) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                0.6.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                                    contentDescription = stringResource(
                                        if (isSaved) R.string.recs_saved_cd else R.string.recs_save_cd
                                    ),
                                    tint = if (isSaved) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    title.imdbScore?.let { score ->
                        ImdbRatingPill(score = score)
                    }
                    Text(
                        text = pick.matchTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = pick.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
