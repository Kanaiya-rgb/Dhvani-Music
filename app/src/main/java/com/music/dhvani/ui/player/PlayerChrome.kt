package com.music.dhvani.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.drawLayer

/**
 * Whether the player's glyphs, slider, and secondary text are blended into the backdrop
 * rather than laid over it.
 */
val LocalPlayerChrome = compositionLocalOf { false }

/**
 * Whether the boosted chrome (the bars, timestamps, and bottom row) is dodged
 * a touch less over the mesh backdrop.
 */
val LocalChromeSoftened = compositionLocalOf { false }

internal const val CHROME_FULL_ALPHA = 0.73f
private const val CHROME_ALPHA_DROP = 0.15f

@Composable
@ReadOnlyComposable
fun chromeWhite(alpha: Float): Color =
    Color.White.copy(alpha = if (LocalPlayerChrome.current) alpha - CHROME_ALPHA_DROP else alpha)

val VibrantChromeInk = Color(0xFF999999).copy(alpha = 1f - CHROME_ALPHA_DROP)
private const val VIBRANT_CHROME_FLOOR = 0.12f

private val SliderChromeInk = Color(0xFFB0B0B0)
private val SoftenedSliderInk = Color(0xFFA8A8A8)
private const val SLIDER_TRACK_ALPHA = 0.6f
private const val SLIDERS_DODGED = true

private val BrightChromeInk = Color(0xFFB8B8B8)
private val SoftenedChromeInk = Color(0xFFA2A2A2)
private const val BOTTOM_ROW_BRIGHT = true

@Composable
@ReadOnlyComposable
fun brightRowInk(): Color = when {
    !BOTTOM_ROW_BRIGHT -> VibrantChromeInk
    LocalChromeSoftened.current -> SoftenedChromeInk
    else -> BrightChromeInk
}

@Composable
@ReadOnlyComposable
fun sliderChromeInk(): Color =
    if (LocalChromeSoftened.current) SoftenedSliderInk else SliderChromeInk

data class SliderInk(val active: Color, val inactive: Color, val marker: Color)

@Composable
fun sliderInk(): SliderInk? =
    if (LocalPlayerChrome.current && SLIDERS_DODGED) {
        SliderInk(
            active = sliderChromeInk(),
            inactive = sliderChromeInk().copy(alpha = SLIDER_TRACK_ALPHA),
            marker = sliderChromeInk().copy(alpha = 0.75f),
        )
    } else {
        null
    }

fun Modifier.additiveChrome(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithCache {
            val layer = obtainGraphicsLayer().apply { blendMode = BlendMode.Plus }
            onDrawWithContent {
                layer.record { this@onDrawWithContent.drawContent() }
                drawLayer(layer)
            }
        }
    }

fun Modifier.vibrantChrome(enabled: Boolean): Modifier =
    if (!enabled || !BlendMode.ColorDodge.isSupported()) {
        additiveChrome(enabled)
    } else {
        drawWithCache {
            val floor = obtainGraphicsLayer().apply {
                blendMode = BlendMode.Plus
                alpha = VIBRANT_CHROME_FLOOR
            }
            val dodge = obtainGraphicsLayer().apply { blendMode = BlendMode.ColorDodge }
            onDrawWithContent {
                floor.record { this@onDrawWithContent.drawContent() }
                dodge.record { this@onDrawWithContent.drawContent() }
                drawLayer(floor)
                drawLayer(dodge)
            }
        }
    }

fun Modifier.brightRowChrome(chrome: Boolean): Modifier = vibrantChrome(chrome)
