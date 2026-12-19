package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MaturityTier
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
import com.example.ui.theme.PopcornGold
import com.example.ui.theme.TomatoFreshLeaf
import com.example.ui.theme.TomatoFreshRed
import com.example.ui.theme.TomatoRottenGreen
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleListCard(
    title: StreamingTitle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isInWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
            .liquidGlassOverlay(shape = MaterialTheme.shapes.medium, highlighted = isInWatchlist)
            .clickable(onClick = onClick)
            .testTag("title_card_${title.id}"),
        shape = MaterialTheme.shapes.medium,
        color = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow),
        border = luxuryHairlineBorder(highlighted = isInWatchlist)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TitlePosterThumbnail(
                posterUrl = title.posterUrl,
                title = title.title,
                mediaType = title.mediaType,
                modifier = Modifier
                    .width(76.dp)
                    .aspectRatio(2f / 3f)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MediaTypeBadge(mediaType = title.mediaType)
                        val isAdult = TitleMaturityClassifier.is18PlusOrAdult(title)
                        if (isAdult || !title.ageCertification.isNullOrBlank()) {
                            AgeCertificationBadge(
                                certification = title.ageCertification,
                                is18Plus = isAdult,
                                modifier = Modifier.testTag("maturity_badge_list_${title.id}")
                            )
                        }
                        title.releaseYear?.let { year ->
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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

                    if (onToggleWatchlist != null) {
                        QuickWatchlistBookmarkButton(
                            isInWatchlist = isInWatchlist,
                            titleName = title.title,
                            onClick = onToggleWatchlist,
                            testTagName = "quick_watchlist_list_${title.id}"
                        )
                    }
                }

                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (title.genres.isNotEmpty()) {
                    Text(
                        text = title.genres.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                title.shortDescription?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (title.homeStreamingOffers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val shown = title.homeStreamingOffers.take(3)
                        shown.forEach { offer ->
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    0.65.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StreamingAppIcon(
                                        iconUrl = offer.iconUrl,
                                        providerName = offer.providerName,
                                        size = 14.dp
                                    )
                                    Text(
                                        text = offer.providerName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        val extraCount = title.homeStreamingOffers.size - shown.size
                        if (extraCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = "+$extraCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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
fun TitlePosterGridCard(
    title: StreamingTitle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isInWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null
) {
    val surfaceLow = liquidGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
            .liquidGlassOverlay(shape = MaterialTheme.shapes.medium, highlighted = isInWatchlist)
            .clickable(onClick = onClick)
            .testTag("poster_grid_card_${title.id}"),
        shape = MaterialTheme.shapes.medium,
        color = surfaceLow,
        border = luxuryHairlineBorder(highlighted = isInWatchlist)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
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
                                0.0f to Color.Black.copy(alpha = 0.54f),
                                0.28f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.0f to surfaceLow
                            )
                        )
                )

                MediaTypeBadge(
                    mediaType = title.mediaType,
                    modifier = Modifier
                        .padding(9.dp)
                        .align(Alignment.TopStart)
                )

                if (title.homeStreamingOffers.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        title.homeStreamingOffers.take(2).forEach { offer ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.78f),
                                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                StreamingAppIcon(
                                    iconUrl = offer.iconUrl,
                                    providerName = offer.providerName,
                                    size = 20.dp
                                )
                            }
                        }
                    }
                }

                if (title.imdbScore != null || title.rottenTomatoesScore != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = 9.dp,
                                end = if (onToggleWatchlist != null) 48.dp else 9.dp,
                                top = 7.dp,
                                bottom = 7.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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

                if (onToggleWatchlist != null) {
                    QuickWatchlistBookmarkButton(
                        isInWatchlist = isInWatchlist,
                        titleName = title.title,
                        onClick = onToggleWatchlist,
                        testTagName = "quick_watchlist_grid_${title.id}",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    title.releaseYear?.let { add(it.toString()) }
                    if (title.genres.isNotEmpty()) add(title.genres.first())
                }.joinToString(" • ")
                val isAdult = TitleMaturityClassifier.is18PlusOrAdult(title)
                val hasMaturityBadge = isAdult || !title.ageCertification.isNullOrBlank()
                if (meta.isNotEmpty() || hasMaturityBadge) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasMaturityBadge) {
                            AgeCertificationBadge(
                                certification = title.ageCertification,
                                is18Plus = isAdult,
                                modifier = Modifier.testTag("maturity_badge_grid_${title.id}")
                            )
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuickWatchlistBookmarkButton(
    isInWatchlist: Boolean,
    titleName: String,
    onClick: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val cd = if (isInWatchlist) {
        stringResource(R.string.search_remove_watchlist_cd, titleName)
    } else {
        stringResource(R.string.search_add_watchlist_cd, titleName)
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = if (isInWatchlist) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
            } else {
                Color.Black.copy(alpha = 0.78f)
            },
            border = BorderStroke(
                width = 0.85.dp,
                color = if (isInWatchlist) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.outline
                }
            )
        ) {
            Icon(
                imageVector = if (isInWatchlist) {
                    Icons.Rounded.BookmarkAdded
                } else {
                    Icons.Rounded.BookmarkAdd
                },
                contentDescription = cd,
                tint = if (isInWatchlist) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .padding(7.dp)
                    .size(18.dp)
            )
        }
    }
}

@Composable
fun TitlePosterThumbnail(
    posterUrl: String?,
    title: String,
    mediaType: MediaType,
    modifier: Modifier = Modifier,
    rounded: Boolean = true
) {
    val shape = if (rounded) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)
    var loadFailed by remember(posterUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        if (posterUrl != null && !loadFailed) {
            AsyncImage(
                model = posterUrl,
                contentDescription = stringResource(R.string.poster_cd, title),
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PosterFallbackIcon(mediaType = mediaType)
        }
    }
}

@Composable
private fun PosterFallbackIcon(mediaType: MediaType) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (mediaType == MediaType.MOVIE) Icons.Rounded.Movie else Icons.Rounded.Tv,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
fun MediaTypeBadge(
    mediaType: MediaType,
    modifier: Modifier = Modifier
) {
    val isMovie = mediaType == MediaType.MOVIE
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = if (isMovie) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
        } else {
            Color.Black.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            width = 0.75.dp,
            color = if (isMovie) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.32f)
            }
        )
    ) {
        Text(
            text = stringResource(if (isMovie) R.string.media_movie else R.string.media_series),
            style = MaterialTheme.typography.labelSmall,
            color = if (isMovie) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun AgeCertificationBadge(
    certification: String?,
    is18Plus: Boolean,
    modifier: Modifier = Modifier
) {
    val fallbackLabel = stringResource(R.string.badge_18_plus)
    val label = TitleMaturityClassifier.formatBadgeLabel(
        certification = certification,
        is18Plus = is18Plus,
        fallback18PlusLabel = fallbackLabel
    ) ?: return
    val tier = TitleMaturityClassifier.maturityTier(
        certification = certification,
        is18Plus = is18Plus
    )
    val cd = stringResource(R.string.badge_maturity_cd, label)
    val containerColor = when (tier) {
        MaturityTier.ADULT_18_PLUS -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.90f)
        MaturityTier.TEEN_MATURE -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        MaturityTier.GENERAL -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = when (tier) {
        MaturityTier.ADULT_18_PLUS -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        MaturityTier.TEEN_MATURE -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        MaturityTier.GENERAL -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when (tier) {
        MaturityTier.ADULT_18_PLUS -> MaterialTheme.colorScheme.onErrorContainer
        MaturityTier.TEEN_MATURE -> MaterialTheme.colorScheme.secondary
        MaturityTier.GENERAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = cd
        },
        shape = RoundedCornerShape(5.dp),
        color = containerColor,
        border = BorderStroke(width = 0.7.dp, color = borderColor)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
        )
    }
}

fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 10_000 -> String.format(Locale.US, "%dK", count / 1_000)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

@Composable
fun ImdbRatingPill(
    score: Double,
    showBrandLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val formatted = String.format(Locale.US, "%.1f", score)
    val cd = stringResource(R.string.ratings_imdb_cd, formatted)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = cd
        },
        shape = RoundedCornerShape(7.dp),
        color = Color.Black.copy(alpha = 0.78f),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(11.dp)
            )
            if (showBrandLabel) {
                Text(
                    text = stringResource(R.string.ratings_imdb_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f)
                )
            }
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun RottenTomatoesIcon(
    isFresh: Boolean,
    size: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (isFresh) {
            // Plump fresh tomato silhouette with crisp green calyx
            drawCircle(
                color = TomatoFreshRed,
                radius = w * 0.40f,
                center = Offset(w * 0.50f, h * 0.58f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = w * 0.11f,
                center = Offset(w * 0.37f, h * 0.47f)
            )
            val stemPath = Path().apply {
                moveTo(w * 0.50f, h * 0.22f)
                lineTo(w * 0.33f, h * 0.12f)
                lineTo(w * 0.44f, h * 0.28f)
                lineTo(w * 0.50f, h * 0.08f)
                lineTo(w * 0.56f, h * 0.28f)
                lineTo(w * 0.67f, h * 0.12f)
                close()
            }
            drawPath(path = stemPath, color = TomatoFreshLeaf)
        } else {
            // Iconic green rotten splat
            val splatPath = Path().apply {
                moveTo(w * 0.50f, h * 0.10f)
                lineTo(w * 0.60f, h * 0.34f)
                lineTo(w * 0.88f, h * 0.24f)
                lineTo(w * 0.72f, h * 0.50f)
                lineTo(w * 0.90f, h * 0.72f)
                lineTo(w * 0.62f, h * 0.68f)
                lineTo(w * 0.52f, h * 0.92f)
                lineTo(w * 0.38f, h * 0.68f)
                lineTo(w * 0.12f, h * 0.74f)
                lineTo(w * 0.28f, h * 0.50f)
                lineTo(w * 0.14f, h * 0.26f)
                lineTo(w * 0.40f, h * 0.34f)
                close()
            }
            drawPath(path = splatPath, color = TomatoRottenGreen)
        }
    }
}

@Composable
fun RottenTomatoesPill(
    scorePercent: Int,
    isCertifiedFresh: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isFresh = scorePercent >= 60
    val accent = if (isFresh) TomatoFreshRed else TomatoRottenGreen
    val cd = stringResource(R.string.ratings_rt_cd, scorePercent)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = cd
        },
        shape = RoundedCornerShape(7.dp),
        color = Color.Black.copy(alpha = 0.78f),
        border = BorderStroke(
            width = 0.75.dp,
            color = if (isCertifiedFresh) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
            } else {
                accent.copy(alpha = 0.52f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            RottenTomatoesIcon(isFresh = isFresh, size = 11.dp)
            Text(
                text = "$scorePercent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isCertifiedFresh) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

@Composable
fun RatingsShowcaseCard(
    imdbScore: Double?,
    imdbVotes: Int?,
    tomatometerPercent: Int?,
    audiencePercent: Int?,
    isCertifiedFresh: Boolean,
    isLoadingRottenTomatoes: Boolean,
    onOpenRottenTomatoes: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ratings_showcase_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ratings_section_header).uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 1.4.sp
                )
                if (onOpenRottenTomatoes != null) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenRottenTomatoes)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("ratings_open_rt_link"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Rotten Tomatoes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Column 1: IMDb
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rating_metric_imdb"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = imdbScore?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.ratings_imdb_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = when {
                            imdbVotes != null && imdbVotes > 0 -> stringResource(
                                R.string.ratings_votes_format,
                                formatCompactCount(imdbVotes)
                            )
                            imdbScore != null -> "/ 10"
                            else -> stringResource(R.string.ratings_unavailable)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(48.dp),
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline
                )

                // Column 2: Rotten Tomatoes Critics (Tomatometer)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rating_metric_tomatometer"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoadingRottenTomatoes && tomatometerPercent == null) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(54.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (tomatometerPercent != null) {
                                RottenTomatoesIcon(
                                    isFresh = tomatometerPercent >= 60,
                                    size = 16.dp
                                )
                            }
                            Text(
                                text = tomatometerPercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.ratings_rt_critics_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            tomatometerPercent == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            tomatometerPercent >= 60 -> TomatoFreshRed
                            else -> TomatoRottenGreen
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isLoadingRottenTomatoes && tomatometerPercent == null -> "Loading…"
                            tomatometerPercent == null -> stringResource(R.string.ratings_unavailable)
                            isCertifiedFresh -> stringResource(R.string.ratings_certified_fresh)
                            tomatometerPercent >= 60 -> stringResource(R.string.ratings_fresh)
                            else -> stringResource(R.string.ratings_rotten)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCertifiedFresh) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(48.dp),
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline
                )

                // Column 3: Rotten Tomatoes Audience (Popcornmeter)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rating_metric_audience"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoadingRottenTomatoes && audiencePercent == null) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(54.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (audiencePercent != null) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalActivity,
                                    contentDescription = null,
                                    tint = if (audiencePercent >= 60) PopcornGold else TomatoRottenGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = audiencePercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.ratings_rt_audience_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (audiencePercent != null && audiencePercent >= 60) {
                            PopcornGold
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isLoadingRottenTomatoes && audiencePercent == null -> "Loading…"
                            audiencePercent != null -> stringResource(R.string.ratings_audience_verified)
                            else -> stringResource(R.string.ratings_unavailable)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun MediaFilterRow(
    selected: MediaFilter,
    onSelected: (MediaFilter) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "media_filter"
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val options = listOf(
            MediaFilter.ALL to R.string.filter_all,
            MediaFilter.MOVIES to R.string.filter_movies,
            MediaFilter.SERIES to R.string.filter_series
        )
        options.forEach { (filter, labelRes) ->
            val isSelected = filter == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelected(filter) },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .sPenHoverGlow(shape = RoundedCornerShape(14.dp))
                    .testTag("${testTagPrefix}_${filter.name.lowercase()}"),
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

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.58f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )
    Box(
        modifier = modifier.background(
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
        )
    )
}

@Composable
fun TitleListSkeleton(
    count: Int = 5,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(count) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = luxuryHairlineBorder()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(13.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(76.dp)
                            .height(114.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("error_retry_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.error_retry))
            }
        }
    }
}
