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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * S Pen Air View & desktop pointer hover feedback tailored for the 120Hz Dynamic AMOLED display
 * on Samsung Galaxy S26 Ultra. Smoothly scales the card and illuminates a champagne hairline border.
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
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (isHovered) {
                Modifier.border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            glowColor.copy(alpha = 0.72f),
                            glowColor.copy(alpha = 0.22f)
                        )
                    ),
                    shape = shape
                )
            } else {
                Modifier
            }
        )
}

@Composable
fun luxuryHairlineBorder(
    highlighted: Boolean = false
): BorderStroke {
    val highlightBrush = if (highlighted) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            )
        )
    }
    return BorderStroke(width = 0.85.dp, brush = highlightBrush)
}
