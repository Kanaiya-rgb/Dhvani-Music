package com.music.dhvani.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.dhvani.data.settings.MixBlend
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos

/**
 * Apple Music's scrubber: a hairline capsule with no thumb knob, which
 * thickens under your finger and settles back when you let go. Material's
 * Slider can't be shaped like this — it always draws a thumb and a tall
 * track — so this is drawn directly.
 */
@Composable
fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    showOverdriveNotch: Boolean = false,
    overdriveColor: Color = Color(0xFFFF5722),
    /**
     * Sends a sheen travelling along the bar for as long as it is true.
     */
    mixing: Boolean = false,
    mixPulse: MixPulse? = null,
    /**
     * Span of the track, as fractions of its duration, that the next Automix
     * transition is planned to occupy. Drawn as a brighter stretch of the
     * unplayed bar so the mix is visible before it arrives.
     */
    transitionWindow: ClosedFloatingPointRange<Float>? = null,
    idleHeight: Dp = 6.dp,
    activeHeight: Dp = 10.dp,
    activeColor: Color = Color.White.copy(alpha = 0.92f),
    inactiveColor: Color = Color.White.copy(alpha = 0.26f),
    /** Halfway between the two track colours: visible against unplayed, invisible under played. */
    markerColor: Color = Color.White.copy(alpha = 0.5f),
    /** How far the stream has buffered ahead: drawn as a translucent white bar, YouTube-style. */
    bufferedValue: Float = 0f,
    bufferedColor: Color = Color(0xFF666666),
    /** Colour-dodges the bar into what is behind it (Apple Music / BitChord cover glow effect). */
    vibrant: Boolean = false,
    /** Optional luminous gradient brush for the active fill (zero-overhead cover glow). */
    activeBrush: Brush? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    val height by animateDpAsState(
        targetValue = if (dragging) activeHeight else idleHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "sliderHeight",
    )

    val rangeSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Generous invisible touch target — the visible bar is only ~7dp.
            .height(activeHeight + 22.dp)
            .pointerInput(valueRange) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragging = true
                    val fraction = (down.position.x / size.width).coerceIn(0f, 1f)
                    val rawVal = valueRange.start + fraction * rangeSpan
                    val snappedVal = if (showOverdriveNotch && kotlin.math.abs(rawVal - 1.0f) < 0.035f) 1.0f else rawVal
                    onValueChange(snappedVal)

                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!pointer.pressed) {
                            pointer.consume()
                            break
                        }
                        if (pointer.positionChanged()) {
                            val moveFraction = (pointer.position.x / size.width).coerceIn(0f, 1f)
                            val rawMove = valueRange.start + moveFraction * rangeSpan
                            val snappedMove = if (showOverdriveNotch && kotlin.math.abs(rawMove - 1.0f) < 0.035f) 1.0f else rawMove
                            onValueChange(snappedMove)
                            pointer.consume()
                        }
                    }

                    dragging = false
                    onValueChangeFinished?.invoke()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .vibrantChrome(vibrant),
        ) {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(color = inactiveColor, cornerRadius = radius)

            // YouTube-style buffered progress: drawn above inactive track, below played progress
            if (bufferedValue > valueRange.start) {
                val bufferedFrac = ((bufferedValue - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
                val bufferedWidth = size.width * bufferedFrac
                if (bufferedWidth > 0f) {
                    drawRoundRect(
                        color = bufferedColor,
                        size = Size(bufferedWidth.coerceAtLeast(size.height), size.height),
                        cornerRadius = radius,
                    )
                }
            }

            // Automix & Crossfade upcoming transition window:
            transitionWindow?.let { window ->
                val from = size.width * ((window.start - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
                val to = size.width * ((window.endInclusive - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
                val rawSpan = to - from
                if (rawSpan > 0f) {
                    val span = rawSpan.coerceAtLeast(8.dp.toPx())
                    val markerRadius = CornerRadius(size.height / 2f, size.height / 2f)

                    // 1. Distinct illuminated transition blend zone
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.50f),
                                Color.White.copy(alpha = 0.25f),
                            ),
                            startX = from,
                            endX = from + span,
                        ),
                        topLeft = Offset(from, 0f),
                        size = Size(span, size.height),
                        cornerRadius = markerRadius,
                    )

                    // 2. Crisp start notch / cue pin at the transition boundary
                    val notchWidth = 2.5.dp.toPx()
                    val notchHeight = size.height
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.95f),
                        topLeft = Offset(from - notchWidth / 2f, 0f),
                        size = Size(notchWidth, notchHeight),
                        cornerRadius = CornerRadius(notchWidth / 2f, notchWidth / 2f),
                    )
                }
            }

            // If overdrive notch is enabled (e.g. 100% threshold on 150% volume bar)
            if (showOverdriveNotch && valueRange.endInclusive > 1.0f) {
                val normalFrac = ((1.0f - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
                val notchX = size.width * normalFrac
                drawLine(
                    color = Color.White.copy(alpha = 0.40f),
                    start = Offset(notchX, 0f),
                    end = Offset(notchX, size.height),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }

            val cover = if (dragging) 0f else mixPulse?.cover ?: if (mixing) 0.25f else 0f
            val base = ((value - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
            val fraction = base + (1f - base) * cover
            val filled = size.width * fraction

            if (filled > 0f) {
                if (showOverdriveNotch && valueRange.endInclusive > 1.0f && value > 1.0f) {
                    val normalFrac = ((1.0f - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
                    val normalWidth = size.width * normalFrac
                    // Draw standard 0-100% portion
                    drawRoundRect(
                        color = activeColor,
                        size = Size(normalWidth.coerceAtLeast(size.height), size.height),
                        cornerRadius = radius,
                    )
                    // Draw 100-150% overdrive portion in warning color
                    val overdriveWidth = (filled - normalWidth).coerceAtLeast(0f)
                    if (overdriveWidth > 0f) {
                        drawRoundRect(
                            color = overdriveColor,
                            topLeft = Offset(normalWidth, 0f),
                            size = Size(overdriveWidth, size.height),
                            cornerRadius = radius,
                        )
                    }
                } else {
                    val alpha = if (dragging) activeColor.alpha else mixPulse?.alpha(activeColor.alpha) ?: activeColor.alpha
                    if (activeBrush != null) {
                        drawRoundRect(
                            brush = activeBrush,
                            alpha = alpha,
                            size = Size(filled.coerceAtLeast(size.height), size.height),
                            cornerRadius = radius,
                        )
                    } else {
                        drawRoundRect(
                            color = activeColor.copy(alpha = alpha),
                            size = Size(filled.coerceAtLeast(size.height), size.height),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
    }
}

/**
 * MixPulse beat clock and breathing animation matching BitChord:
 * Pulses the active slider bar and the "Mixing" text label on the exact beat.
 */
class MixPulse internal constructor(private val blend: () -> MixBlend?) {
    val active: Boolean by derivedStateOf { blend() != null }
    internal val playing: Boolean by derivedStateOf { blend()?.playing == true }

    internal val coverAnim = Animatable(0f)
    internal val depthAnim = Animatable(0f)
    internal var level by mutableFloatStateOf(0f)

    internal var phase = 0.0
    internal var locked = false

    val cover: Float get() = coverAnim.value

    fun alpha(fullAlpha: Float, restShare: Float = PULSE_REST): Float {
        val rest = fullAlpha * restShare
        val pulsed = rest + (fullAlpha - rest) * level
        return fullAlpha + (pulsed - fullAlpha) * depthAnim.value
    }

    internal fun blendNow(): MixBlend? = blend()
}

@Composable
fun rememberMixPulse(mixBlend: () -> MixBlend?, enabled: Boolean = true): MixPulse {
    val current by rememberUpdatedState(mixBlend)
    val pulse = remember { MixPulse { current() } }
    val active = pulse.active
    val playing = pulse.playing
    LaunchedEffect(active, playing, enabled) {
        launch {
            pulse.coverAnim.animateTo(
                if (active) 1f else 0f,
                tween(durationMillis = COVER_MS, easing = FastOutSlowInEasing),
            )
        }
        launch {
            pulse.depthAnim.animateTo(
                if (active && playing && enabled) 1f else 0f,
                tween(durationMillis = PULSE_FADE_MS, easing = FastOutSlowInEasing),
            )
        }
        if (!enabled) return@LaunchedEffect

        var last = System.nanoTime()
        while ((active && playing) || pulse.depthAnim.value > 0f) {
            withFrameNanos {
                val now = System.nanoTime()
                val dt = (now - last).coerceIn(0L, MAX_FRAME_NANOS)
                last = now
                val blend = pulse.blendNow()
                val beatNanos = blend?.beatMs?.takeIf { it > 0f }?.let { it * 1_000_000.0 }
                var phase = pulse.phase
                if (beatNanos != null && blend != null) {
                    phase += dt / beatNanos
                    val target = Math.floorMod(now - blend.beatAnchorNanos, beatNanos.toLong()) / beatNanos
                    val error = ((target - phase) % 1.0 + 1.5) % 1.0 - 0.5
                    phase += if (pulse.locked) error * PHASE_PULL else error
                    pulse.locked = true
                } else {
                    phase += dt / BREATH_NANOS
                    if (blend != null) pulse.locked = false
                }
                phase -= kotlin.math.floor(phase)
                pulse.phase = phase
                pulse.level = beatShape(phase.toFloat())
            }
        }
        pulse.locked = false
    }
    return pulse
}

private const val COVER_MS = 700
private const val PULSE_FADE_MS = 900
private const val PULSE_REST = 0.1f
private const val PHASE_PULL = 0.06
private const val BREATH_NANOS = 1_800_000_000.0
private const val MAX_FRAME_NANOS = 100_000_000L

private fun beatShape(phase: Float): Float {
    val c = 0.5f + 0.5f * cos(2f * PI.toFloat() * phase)
    return c * c
}
