package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
import com.example.data.model.WatchlistItem
import com.example.ui.viewmodel.RecommendationsUiState

@Composable
fun PersonalizedRecommendationsSection(
    state: RecommendationsUiState,
    hasWatchlistItems: Boolean,
    savedTitleIds: Set<String>,
    onRefresh: () -> Unit,
    onRecommendationClick: (StreamingTitle) -> Unit,
    onSaveRecommendation: (StreamingTitle) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watchlist_recommendations_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Editorial Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.recs_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        letterSpacing = 1.6.sp
                    )
                }
                Text(
                    text = stringResource(R.string.recs_header),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (hasWatchlistItems) {
                val isLoading = state is RecommendationsUiState.Loading
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sPenHoverGlow(shape = RoundedCornerShape(12.dp))
                        .testTag("recommendations_refresh_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(
                        0.75.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.36f)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.recs_refresh_cd),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.recs_refresh_cta),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        if (!hasWatchlistItems) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = luxuryHairlineBorder()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.recs_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        when (state) {
            is RecommendationsUiState.Idle,
            is RecommendationsUiState.Loading -> {
                Text(
                    text = stringResource(R.string.recs_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                RecommendationsLoadingRow()
            }

            is RecommendationsUiState.Error -> {
                ErrorStateCard(
                    message = state.message.ifBlank { stringResource(R.string.recs_error_title) },
                    onRetry = onRefresh,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            is RecommendationsUiState.Success -> {
                if (state.tasteSummary.isNotBlank()) {
                    Text(
                        text = state.tasteSummary,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.testTag("recommendations_carousel")
                ) {
                    items(
                        items = state.recommendations,
                        key = { "rec_${it.title.id}" }
                    ) { rec ->
                        val sanitizedId = WatchlistItem.sanitizeDocId(rec.title.id)
                        val isSaved = rec.title.id in savedTitleIds || sanitizedId in savedTitleIds
                        RecommendationCard(
                            recommendation = rec,
                            isSaved = isSaved,
                            onClick = { onRecommendationClick(rec.title) },
                            onSaveToggle = { onSaveRecommendation(rec.title) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationCard(
    recommendation: RecommendedTitle,
    isSaved: Boolean,
    onClick: () -> Unit,
    onSaveToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = recommendation.title
    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        modifier = modifier
            .width(268.dp)
            .sPenHoverGlow(shape = MaterialTheme.shapes.large)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("recommendation_card_${title.id}"),
        shape = MaterialTheme.shapes.large,
        color = surfaceLow,
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero Poster Top Strip with Ratings + Save Action
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                TitlePosterThumbnail(
                    posterUrl = title.posterUrl,
                    title = title.title,
                    mediaType = title.mediaType,
                    modifier = Modifier.fillMaxSize(),
                    rounded = false
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.56f),
                                0.35f to Color.Black.copy(alpha = 0.14f),
                                0.72f to Color.Black.copy(alpha = 0.64f),
                                1.0f to surfaceLow
                            )
                        )
                )

                // Top Row: Media Type Badge + 1-Tap Watchlist Bookmark Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaTypeBadge(mediaType = title.mediaType)
                        val isAdult = TitleMaturityClassifier.is18PlusOrAdult(title)
                        if (isAdult || !title.ageCertification.isNullOrBlank()) {
                            AgeCertificationBadge(
                                certification = title.ageCertification,
                                is18Plus = isAdult,
                                modifier = Modifier.testTag("maturity_badge_rec_${title.id}")
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isSaved) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                        } else {
                            Color.Black.copy(alpha = 0.72f)
                        },
                        border = BorderStroke(
                            0.75.dp,
                            if (isSaved) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        IconButton(
                            onClick = onSaveToggle,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("rec_save_${title.id}")
                        ) {
                            Icon(
                                imageVector = if (isSaved) {
                                    Icons.Rounded.Bookmark
                                } else {
                                    Icons.Rounded.BookmarkAdd
                                },
                                contentDescription = stringResource(
                                    if (isSaved) R.string.recs_saved_cd else R.string.recs_save_cd
                                ),
                                tint = if (isSaved) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Bottom Overlay: IMDb + Rotten Tomatoes Pills
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    title.imdbScore?.let { score ->
                        ImdbRatingPill(score = score)
                    }
                    title.rottenTomatoesScore?.let { rtScore ->
                        RottenTomatoesPill(
                            scorePercent = rtScore,
                            isCertifiedFresh = title.rottenTomatoesCertifiedFresh
                        )
                    }
                }
            }

            // Card Copy Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Match Tag Pill
                if (recommendation.matchTag.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(
                            0.65.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
                        )
                    ) {
                        Text(
                            text = recommendation.matchTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val meta = buildList {
                    title.releaseYear?.let { add(it.toString()) }
                    if (title.genres.isNotEmpty()) add(title.genres.take(2).joinToString(" • "))
                }.joinToString(" • ")

                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = recommendation.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecommendationsLoadingRow() {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false
    ) {
        items(3) {
            Surface(
                modifier = Modifier.width(268.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = luxuryHairlineBorder()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                    )
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(110.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                    }
                }
            }
        }
    }
}
