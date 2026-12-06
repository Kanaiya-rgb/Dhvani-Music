package com.music.dhvani.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.dhvani.ui.haptics.Haptic
import com.music.dhvani.ui.haptics.rememberHaptics
import kotlinx.coroutines.launch

private fun lerpColor(c1: Color, c2: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = c1.red + (c2.red - c1.red) * f,
        green = c1.green + (c2.green - c1.green) * f,
        blue = c1.blue + (c2.blue - c1.blue) * f,
        alpha = c1.alpha + (c2.alpha - c1.alpha) * f,
    )
}

/**
 * Animated Crossfade badge icon displayed before the Crossfading text under the player slider.
 */
@Composable
fun AnimatedCrossfadeBadgeIcon(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "crossfade_badge_anim")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "progress",
    )

    val cubic = remember { CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f) }

    val backColor = when {
        progress < 0.15f -> Color(0xFF9D9DA0)
        progress < 0.50f -> lerpColor(Color(0xFF9D9DA0), Color.White, cubic.transform((progress - 0.15f) / 0.35f))
        progress < 0.85f -> lerpColor(Color.White, Color(0xFF9D9DA0), cubic.transform((progress - 0.50f) / 0.35f))
        else -> Color(0xFF9D9DA0)
    }

    val frontColor = when {
        progress < 0.15f -> Color.White
        progress < 0.50f -> lerpColor(Color.White, Color(0xFF9D9DA0), cubic.transform((progress - 0.15f) / 0.35f))
        progress < 0.85f -> lerpColor(Color(0xFF9D9DA0), Color.White, cubic.transform((progress - 0.50f) / 0.35f))
        else -> Color.White
    }

    val dashOffset = when {
        progress < 0.15f -> 0f
        progress < 0.50f -> -42f * cubic.transform((progress - 0.15f) / 0.35f)
        progress < 0.85f -> 42f * (1f - cubic.transform((progress - 0.50f) / 0.35f))
        else -> 0f
    }

    val backPath = remember {
        Path().apply {
            moveTo(16f, 23f)
            cubicTo(32f, 23f, 32f, 41f, 48f, 41f)
        }
    }
    val frontPath = remember {
        Path().apply {
            moveTo(16f, 41f)
            cubicTo(32f, 41f, 32f, 23f, 48f, 23f)
        }
    }

    Canvas(
        modifier = modifier.aspectRatio(1f),
    ) {
        val s = size.width / 64f
        scale(s, pivot = Offset.Zero) {
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(42f, 42f), dashOffset)
            drawPath(
                path = backPath,
                color = backColor,
                style = Stroke(
                    width = 4.5f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = dashEffect,
                ),
            )
            drawPath(
                path = frontPath,
                color = frontColor,
                style = Stroke(
                    width = 4.5f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = dashEffect,
                ),
            )
        }
    }
}

/**
 * Animated AutoMix badge icon displayed before the mixing text under the player slider.
 * Left ring and right white circle slide back and forth in an infinite loop matching user SVG.
 */
@Composable
fun AnimatedAutoMixBadgeIcon(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "automix_badge_anim")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "progress",
    )

    // Keyframes from SVG:
    // 0..15% -> 0
    // 15%..50% -> ease to 14px (cubic-bezier(0.45, 0.05, 0.55, 0.95))
    // 50%..85% -> ease back to 0px
    // 85%..100% -> 0
    val cubic = remember { CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f) }
    val factor = when {
        progress < 0.15f -> 0f
        progress < 0.50f -> cubic.transform((progress - 0.15f) / 0.35f)
        progress < 0.85f -> cubic.transform(1f - (progress - 0.50f) / 0.35f)
        else -> 0f
    }
    val leftSlide = 14f * factor
    val rightSlide = -14f * factor

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val s = size.width / 64f
        scale(s, pivot = Offset.Zero) {
            // Right circle (white with transparent center hole):
            val rcx = 39f + rightSlide
            val rcy = 32f
            drawCircle(
                color = Color.White,
                radius = 11.5f,
                center = Offset(rcx, rcy),
            )
            drawCircle(
                color = Color.Transparent,
                radius = 3.5f,
                center = Offset(rcx, rcy),
                blendMode = BlendMode.Clear,
            )

            // Left circle (outline ring):
            val lcx = 25f + leftSlide
            val lcy = 32f
            drawCircle(
                color = Color(0xFFB8B8BB),
                radius = 11.5f,
                center = Offset(lcx, lcy),
                style = Stroke(width = 5.5f),
            )
        }
    }
}

/**
 * Previous and Next buttons with exact 3D glide conveyor animation from user SVGs:
 * On tap: Front arrow glides to back (0.88 scale, 0.55 opacity, shifts 15px)
 *         Back arrow glides to front (1.06 scale, shifts -15px)
 * Duration: 450ms with cubic-bezier(0.22, 1, 0.36, 1).
 */
@Composable
fun SmoothSkipButton(
    isNext: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 54.dp,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // 0f = idle, 1f = animated
    val animProgress = remember { Animatable(0f) }
    val glowAnim = remember { Animatable(0f) }

    // Front arrow (left arrowhead in 48x48 viewport, pointing left)
    val frontPath = remember {
        PathParser().parsePathString(
            "M9.6 25.45C8.4 24.75 8.4 23.25 9.6 22.55L21.4 15.65C22.65 14.92 24.2 15.82 24.2 17.27V30.73C24.2 32.18 22.65 33.08 21.4 32.35L9.6 25.45Z"
        ).toNodes().toPath()
    }
    // Back arrow (right arrowhead in 48x48 viewport, pointing left)
    val backPath = remember {
        PathParser().parsePathString(
            "M24.6 25.45C23.4 24.75 23.4 23.25 24.6 22.55L36.4 15.65C37.65 14.92 39.2 15.82 39.2 17.27V30.73C39.2 32.18 37.65 33.08 36.4 32.35L24.6 25.45Z"
        ).toNodes().toPath()
    }

    val ease = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val radius = this.size.minDimension * 0.72f
                val haloFill = tint.copy(alpha = 0.16f)
                val haloBrush = Brush.radialGradient(
                    0f to haloFill,
                    0.88f to haloFill,
                    1f to Color.Transparent,
                    center = Offset(this.size.width / 2f, this.size.height / 2f),
                    radius = radius,
                )
                onDrawBehind {
                    val gAlpha = glowAnim.value
                    if (gAlpha > 0f) {
                        drawCircle(haloBrush, radius = radius, alpha = gAlpha)
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
            ) {
                haptics.play(if (isNext) Haptic.SkipNext else Haptic.SkipPrevious)
                onClick()
                scope.launch {
                    glowAnim.snapTo(1f)
                    glowAnim.animateTo(0f, tween(300))
                }
                scope.launch {
                    animProgress.snapTo(0f)
                    animProgress.animateTo(1f, tween(durationMillis = 450, easing = ease))
                    animProgress.snapTo(0f)
                }
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.88f)) {
            val p = animProgress.value
            val alphaMod = if (enabled) 1f else 0.35f

            // Keyframes for Front Arrow (glideToBack):
            // 0% -> tx=0, s=1, a=1
            // 45% -> tx=7.5, s=0.88, a=0.55
            // 100% -> tx=15, s=1, a=1
            val (frontTx, frontS, frontA) = if (p <= 0f) {
                Triple(0f, 1f, 1f)
            } else if (p <= 0.45f) {
                val f = p / 0.45f
                Triple(7.5f * f, 1f - 0.12f * f, 1f - 0.45f * f)
            } else {
                val f = (p - 0.45f) / 0.55f
                Triple(7.5f + 7.5f * f, 0.88f + 0.12f * f, 0.55f + 0.45f * f)
            }

            // Keyframes for Back Arrow (glideToFront):
            // 0% -> tx=0, s=1
            // 45% -> tx=-7.5, s=1.06
            // 100% -> tx=-15, s=1
            val (backTx, backS) = if (p <= 0f) {
                Pair(0f, 1f)
            } else if (p <= 0.45f) {
                val f = p / 0.45f
                Pair(-7.5f * f, 1f + 0.06f * f)
            } else {
                val f = (p - 0.45f) / 0.55f
                Pair(-7.5f - 7.5f * f, 1.06f - 0.06f * f)
            }

            val scaleFactor = this.size.width / 48f
            scale(
                scaleX = if (isNext) -scaleFactor else scaleFactor,
                scaleY = scaleFactor,
                pivot = Offset(this.size.width / 2f, this.size.height / 2f),
            ) {
                // If isNext is true, flipping scaleX mirrors coordinates across center (24, 24).
                // Arrows now point RIGHT, and glide directions mirror naturally!

                // Draw Back arrow gliding to front (drawn first so it passes in front):
                translate(left = backTx, top = 0f) {
                    scale(scale = backS, pivot = Offset(31.5f, 24f)) {
                        drawPath(backPath, color = tint.copy(alpha = alphaMod))
                    }
                }

                // Draw Front arrow gliding to back:
                translate(left = frontTx, top = 0f) {
                    scale(scale = frontS, pivot = Offset(16.5f, 24f)) {
                        drawPath(frontPath, color = tint.copy(alpha = frontA * alphaMod))
                    }
                }
            }
        }
    }
}
