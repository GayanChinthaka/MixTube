package com.pokerlanka.mixtube.ui.components.shared

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A loading placeholder that pulses between two surface tones. The pulse comes from the enclosing
 * [SkeletonSurface]'s clock and is read only while drawing, so a skeleton costs one draw pass per frame
 * and never recomposes; [delayMillis] staggers the bones of one placeholder so they ripple instead of
 * blinking together. With the user's gradient setting on, it pulses between two gradients instead,
 * whose brushes are built once per size.
 */
@Composable
fun Modifier.shimmerEffect(
    shape: Shape = MaterialTheme.shapes.small,
    durationMillis: Int = 1200,
    delayMillis: Int = 0,
): Modifier {
    val clock = currentSkeletonClock()
    if (LocalSkeletonGradientEnabled.current) {
        val gradient = LocalSkeletonGradient.current ?: themeSkeletonGradient()
        return this.clip(shape).drawWithCache {
            fun brush(
                start: Color,
                end: Color,
            ) = Brush.horizontalGradient(if (layoutDirection == LayoutDirection.Rtl) listOf(end, start) else listOf(start, end))
            val dim = brush(gradient.dimStart, gradient.dimEnd)
            val bright = brush(gradient.brightStart, gradient.brightEnd)
            onDrawBehind {
                drawRect(dim)
                drawRect(bright, alpha = clock.pulse(durationMillis, delayMillis))
            }
        }
    }
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    return this
        .clip(shape)
        .drawBehind { drawRect(lerp(base, highlight, clock.pulse(durationMillis, delayMillis))) }
}

@Composable
fun ShimmerBone(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    delayMillis: Int = 0,
) {
    Box(
        modifier =
            modifier
                .shimmerEffect(shape = shape, delayMillis = delayMillis),
    )
}

@Composable
fun ShimmerGridItem(
    modifier: Modifier = Modifier,
    thumbnailAspectRatio: Float = 1f,
) {
    SkeletonSurface {
        Column(
            modifier = modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Thumbnail
            ShimmerBone(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(thumbnailAspectRatio),
                shape = MaterialTheme.shapes.medium,
            )

            // Title
            ShimmerBone(
                modifier =
                    Modifier
                        .fillMaxWidth(0.85f)
                        .height(13.dp),
                delayMillis = 80,
            )

            // Subtitle
            ShimmerBone(
                modifier =
                    Modifier
                        .fillMaxWidth(0.55f)
                        .height(11.dp),
                shape = MaterialTheme.shapes.extraSmall,
                delayMillis = 140,
            )
        }
    }
}
