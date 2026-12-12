package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.data.model.AppDisplayPreferences

/**
 * Global Liquid Glass intensity (0.0f = pure matte OLED, 1.0f = rich refractive Liquid Glass).
 * Provided at the root shell from UserPreferences so every surface responds live with zero idle
 * animation overhead on LTPO 120Hz AMOLED displays.
 */
val LocalLiquidGlassIntensity = compositionLocalOf {
    AppDisplayPreferences.DEFAULT_LIQUID_GLASS_INTENSITY
}

/**
 * Returns an OLED-safe translucent container tint that transitions smoothly from pure matte
 * obsidian (intensity = 0f) to luminous dark crystal glass (intensity = 1f).
 */
@Composable
fun liquidGlassContainerColor(
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    intensityOverride: Float? = null,
    elevated: Boolean = false
): Color {
    val intensity = (intensityOverride ?: LocalLiquidGlassIntensity.current).coerceIn(0f, 1f)
    if (intensity <= 0.01f) return baseColor
    val surfaceLift = if (elevated) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val glassTint = lerp(
        surfaceLift,
        MaterialTheme.colorScheme.secondary,
        if (elevated) 0.06f else 0.03f
    )
    val blended = lerp(baseColor, glassTint, intensity * 0.62f)
    val targetAlpha = if (elevated) {
        1f - (intensity * 0.22f)
    } else {
        1f - (intensity * 0.16f)
    }
    return blended.copy(alpha = targetAlpha.coerceIn(0.68f, 1f))
}

/**
 * Applies a battery-friendly, hardware-cached Liquid Glass specular sheen & refractive top
 * meniscus highlight directly in the draw pass (zero extra offscreen RenderNode allocations
 * and zero infinite animations so LTPO panels stay at 1Hz when idle).
 */
fun Modifier.liquidGlassOverlay(
    shape: Shape,
    highlighted: Boolean = false,
    intensityOverride: Float? = null
): Modifier = composed {
    val intensity = (intensityOverride ?: LocalLiquidGlassIntensity.current).coerceIn(0f, 1f)
    if (intensity <= 0.01f) return@composed this

    val goldAccent = MaterialTheme.colorScheme.secondary
    val rubyAccent = MaterialTheme.colorScheme.primary

    this
        .clip(shape)
        .drawWithCache {
            val w = size.width
            val h = size.height

            val specularAccent = lerp(Color.White, goldAccent, 0.25f)
            val diagonalSheen = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (if (highlighted) 0.18f else 0.12f) * intensity),
                    0.26f to specularAccent.copy(alpha = (if (highlighted) 0.07f else 0.045f) * intensity),
                    0.58f to Color.Transparent,
                    1.0f to goldAccent.copy(alpha = (if (highlighted) 0.13f else 0.06f) * intensity)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )

            val topMeniscus = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (if (highlighted) 0.26f else 0.17f) * intensity),
                    0.18f to Color.White.copy(alpha = (if (highlighted) 0.05f else 0.025f) * intensity),
                    0.45f to Color.Transparent
                ),
                startY = 0f,
                endY = (h * 0.45f).coerceAtLeast(18f)
            )

            val causticGlow = if (highlighted) {
                Brush.radialGradient(
                    colors = listOf(
                        rubyAccent.copy(alpha = 0.11f * intensity),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.88f, h * 0.12f),
                    radius = (maxOf(w, h) * 0.65f).coerceAtLeast(1f)
                )
            } else {
                null
            }

            onDrawWithContent {
                drawRect(brush = diagonalSheen)
                drawRect(brush = topMeniscus)
                if (causticGlow != null) {
                    drawRect(brush = causticGlow)
                }
                drawContent()
            }
        }
}

/**
 * S Pen Air View & desktop pointer hover feedback tailored for 120Hz LTPO AMOLED displays
 * (Samsung Galaxy S26 Ultra & OnePlus 12). Avoids allocating extra GPU render layers while idle
 * so LTPO displays drop cleanly to 1Hz and touch scrolling stays locked at 120fps.
 */
fun Modifier.sPenHoverGlow(
    shape: Shape,
    accentColor: Color? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = if (isHovered) 1.016f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "spen_hover_scale"
    )
    val glowColor = accentColor ?: MaterialTheme.colorScheme.secondary

    this
        .hoverable(interactionSource = interactionSource)
        .then(
            if (scale != 1f) {
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            } else {
                Modifier
            }
        )
        .then(
            if (isHovered) {
                val hoverBrush = remember(glowColor) {
                    Brush.linearGradient(
                        listOf(
                            glowColor.copy(alpha = 0.72f),
                            glowColor.copy(alpha = 0.22f)
                        )
                    )
                }
                Modifier.border(
                    width = 1.dp,
                    brush = hoverBrush,
                    shape = shape
                )
            } else {
                Modifier
            }
        )
}

/**
 * Prismatic Fresnel border that gracefully adapts from a crisp obsidian hairline (intensity = 0f)
 * to a crystalline Liquid Glass specular rim (intensity up to 1f).
 */
@Composable
fun luxuryHairlineBorder(
    highlighted: Boolean = false,
    intensityOverride: Float? = null
): BorderStroke {
    val secondary = MaterialTheme.colorScheme.secondary
    val primary = MaterialTheme.colorScheme.primary
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val intensity = (intensityOverride ?: LocalLiquidGlassIntensity.current).coerceIn(0f, 1f)

    return remember(highlighted, secondary, primary, outlineVariant, intensity) {
        val brush = if (intensity <= 0.01f) {
            if (highlighted) {
                Brush.verticalGradient(
                    listOf(
                        secondary.copy(alpha = 0.45f),
                        primary.copy(alpha = 0.28f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        secondary.copy(alpha = 0.14f),
                        outlineVariant.copy(alpha = 0.75f)
                    )
                )
            }
        } else {
            val topCrystal = Color.White.copy(
                alpha = (if (highlighted) 0.16f + 0.34f * intensity else 0.08f + 0.24f * intensity)
            )
            val midRim = if (highlighted) {
                secondary.copy(alpha = 0.24f + 0.26f * intensity)
            } else {
                lerp(Color.White, secondary, 0.25f).copy(alpha = 0.06f + 0.12f * intensity)
            }
            val bottomRim = if (highlighted) {
                primary.copy(alpha = 0.22f + 0.18f * intensity)
            } else {
                outlineVariant.copy(alpha = 0.55f + 0.2f * intensity)
            }
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to topCrystal,
                    0.48f to midRim,
                    1.0f to bottomRim
                )
            )
        }
        val strokeWidth = if (intensity > 0.01f) (0.85f + 0.35f * intensity).dp else 0.85.dp
        BorderStroke(width = strokeWidth, brush = brush)
    }
}
