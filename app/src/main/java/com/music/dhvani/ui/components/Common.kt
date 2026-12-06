package com.music.dhvani.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.model.detectSongLanguage
import com.music.dhvani.download.Downloads
import com.music.dhvani.ui.haptics.Haptic
import com.music.dhvani.ui.haptics.rememberHaptics
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.dhvani.R
import com.music.dhvani.data.model.ROW_ART_PX
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.model.artworkAt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border

fun Modifier.thumbnailBorder(shape: Shape): Modifier =
    this.border(
        width = 1.dp,
        color = Color.White.copy(alpha = 0.12f),
        shape = shape,
    )

@Composable
fun LanguageBadgePill(
    language: String,
    modifier: Modifier = Modifier,
) {
    val (bgColor, textColor, borderColor) = when (language.lowercase(Locale.ROOT)) {
        "hindi" -> Triple(Color(0xFFFF9800).copy(alpha = 0.18f), Color(0xFFFFB74D), Color(0xFFFF9800).copy(alpha = 0.45f))
        "telugu" -> Triple(Color(0xFF10B981).copy(alpha = 0.18f), Color(0xFF34D399), Color(0xFF10B981).copy(alpha = 0.45f))
        "tamil" -> Triple(Color(0xFF3B82F6).copy(alpha = 0.18f), Color(0xFF60A5FA), Color(0xFF3B82F6).copy(alpha = 0.45f))
        "kannada" -> Triple(Color(0xFF8B5CF6).copy(alpha = 0.18f), Color(0xFFA78BFA), Color(0xFF8B5CF6).copy(alpha = 0.45f))
        "malayalam" -> Triple(Color(0xFF06B6D4).copy(alpha = 0.18f), Color(0xFF22D3EE), Color(0xFF06B6D4).copy(alpha = 0.45f))
        "punjabi" -> Triple(Color(0xFFEC4899).copy(alpha = 0.18f), Color(0xFFF472B6), Color(0xFFEC4899).copy(alpha = 0.45f))
        "bhojpuri" -> Triple(Color(0xFFEAB308).copy(alpha = 0.18f), Color(0xFFFACC15), Color(0xFFEAB308).copy(alpha = 0.45f))
        "bengali" -> Triple(Color(0xFF14B8A6).copy(alpha = 0.18f), Color(0xFF2DD4BF), Color(0xFF14B8A6).copy(alpha = 0.45f))
        "gujarati" -> Triple(Color(0xFFF97316).copy(alpha = 0.18f), Color(0xFFFB923C), Color(0xFFF97316).copy(alpha = 0.45f))
        "marathi" -> Triple(Color(0xFFEF4444).copy(alpha = 0.18f), Color(0xFFF87171), Color(0xFFEF4444).copy(alpha = 0.45f))
        "odia" -> Triple(Color(0xFF0284C7).copy(alpha = 0.18f), Color(0xFF38BDF8), Color(0xFF0284C7).copy(alpha = 0.45f))
        "japanese", "korean" -> Triple(Color(0xFFA855F7).copy(alpha = 0.18f), Color(0xFFC084FC), Color(0xFFA855F7).copy(alpha = 0.45f))
        else -> Triple(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(
                0.6.dp,
                borderColor,
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = language.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * Official explicit content advisory badge ([E]) for mature tracks with
 * sweeping metallic gradient and subtle breathing animation.
 */
@Composable
fun ExplicitBadge(
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
    animated: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "explicit_anim")
    val sweepProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "explicit_sweep",
    )
    val breatheProgress by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "explicit_breathe",
    )

    val letterEPath = remember {
        PathParser().parsePathString(
            "M 24 20.5 H 40 A 2 2 0 0 1 42 22.5 V 23.5 A 2 2 0 0 1 40 25.5 H 28.5 V 29.5 H 38 A 2 2 0 0 1 40 31.5 V 32.5 A 2 2 0 0 1 38 34.5 H 28.5 V 38.5 H 40 A 2 2 0 0 1 42 40.5 V 41.5 A 2 2 0 0 1 40 43.5 H 24 A 2.5 2.5 0 0 1 21.5 41 V 23 A 2.5 2.5 0 0 1 24 20.5 Z"
        ).toNodes().toPath()
    }

    val badgeColors = listOf(
        Color(0xFF3A3A3C),
        Color(0xFF68686C),
        Color(0xFF9E9EA4),
        Color(0xFF68686C),
        Color(0xFF3A3A3C),
    )
    val letterColors = listOf(
        Color(0xFFD2D2D7),
        Color(0xFFF2F2F7),
        Color(0xFFFFFFFF),
        Color(0xFFF2F2F7),
        Color(0xFFD2D2D7),
    )

    val scaleModifier = if (animated) Modifier.graphicsLayer {
        scaleX = breatheProgress
        scaleY = breatheProgress
    } else Modifier

    Canvas(
        modifier = modifier
            .size(size)
            .then(scaleModifier),
    ) {
        val s = this.size.width / 64f
        scale(s, pivot = Offset.Zero) {
            val bgSweepX = -64f + sweepProgress * 128f
            val bgBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to badgeColors[0],
                    0.32f to badgeColors[1],
                    0.50f to badgeColors[2],
                    0.68f to badgeColors[3],
                    1.00f to badgeColors[4],
                ),
                start = Offset(bgSweepX, 0f),
                end = Offset(bgSweepX + 64f, 0f),
            )

            drawRoundRect(
                brush = bgBrush,
                topLeft = Offset(10f, 10f),
                size = Size(44f, 44f),
                cornerRadius = CornerRadius(9f, 9f),
            )

            val letterDelay = 0.105f // 0.4s / 3.8s
            val letterSp = (sweepProgress - letterDelay).let { if (it < 0f) it + 1f else it }
            val letterSweepX = -64f + letterSp * 128f
            val letterBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to letterColors[0],
                    0.35f to letterColors[1],
                    0.50f to letterColors[2],
                    0.65f to letterColors[3],
                    1.00f to letterColors[4],
                ),
                start = Offset(letterSweepX, 0f),
                end = Offset(letterSweepX + 64f, 0f),
            )

            drawPath(letterEPath, brush = letterBrush)
        }
    }
}

/**
 * Compact audio quality badge pill (Hi-Res, Lossless, FLAC) displayed beside song titles.
 * Displayed only when the track's confirmed source metadata verifies the format.
 */
@Composable
fun AudioQualityBadgePill(
    quality: String,
    modifier: Modifier = Modifier,
) {
    val (bgColor, textColor, borderColor) = when (quality.uppercase(Locale.ROOT)) {
        "HI-RES" -> Triple(
            Color(0xFFFBBF24).copy(alpha = 0.16f),
            Color(0xFFFBBF24),
            Color(0xFFFBBF24).copy(alpha = 0.45f),
        )
        "LOSSLESS" -> Triple(
            Color(0xFF2DD4BF).copy(alpha = 0.16f),
            Color(0xFF2DD4BF),
            Color(0xFF2DD4BF).copy(alpha = 0.45f),
        )
        "FLAC" -> Triple(
            Color(0xFF38BDF8).copy(alpha = 0.16f),
            Color(0xFF38BDF8),
            Color(0xFF38BDF8).copy(alpha = 0.45f),
        )
        else -> Triple(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(
                0.6.dp,
                borderColor,
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 4.5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = quality,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * Returns a confirmed quality badge label ("Hi-Res", "Lossless", "FLAC") only when
 * the track's exact audio-source metadata confirms it. Returns null if unknown.
 */
fun getAudioQualityBadge(song: Song): String? {
    val sq = song.sourceQuality?.uppercase(Locale.ROOT)
    return when {
        sq != null && (sq.contains("HI-RES") || sq.contains("HI_RES") || sq.contains("HIRES") || sq.contains("24-BIT")) -> "Hi-Res"
        sq != null && sq.contains("FLAC") -> "FLAC"
        sq != null && (sq.contains("LOSSLESS") || sq.contains("ALAC") || sq.contains("WAV")) -> "Lossless"
        song.localPath?.endsWith(".flac", ignoreCase = true) == true || song.localUri?.endsWith(".flac", ignoreCase = true) == true -> "FLAC"
        song.localPath?.endsWith(".wav", ignoreCase = true) == true || song.localUri?.endsWith(".wav", ignoreCase = true) == true -> "Lossless"
        song.localPath?.endsWith(".alac", ignoreCase = true) == true || song.localUri?.endsWith(".alac", ignoreCase = true) == true -> "Lossless"
        else -> null
    }
}

/**
 * The left and right inset every page's content sits at.
 *
 * It is the same inset the mini player and the tab bar float at, so the edge of
 * a track row, a card or a heading lines up with the edge of the bars stacked
 * below them rather than stepping in from them. One constant, shared by the
 * bars and the pages, is what keeps that true.
 */
val PAGE_GUTTER = 10.dp

/** Where a divider under a track row starts: clear of the 52dp of artwork. */
val ROW_DIVIDER_INSET = PAGE_GUTTER + 68.dp

/**
 * How wide the floating bars at the foot of the page — the tab bar and the mini
 * player above it — are ever allowed to get.
 *
 * Both are fixed rows of controls with a fixed amount to say, not content that
 * benefits from room, and a phone is the width they were spaced for. Run right
 * across a tablet the four tabs end up a hand apart with their labels marooned
 * in the middle of nothing, and the mini player puts its artwork and its buttons
 * at opposite ends of the screen with a lake of frosted glass between. Past this
 * they stop growing and centre themselves over the page instead.
 *
 * Set clear of the widest phone (448dp less the two [PAGE_GUTTER]s is 428dp), so
 * on a phone it does nothing and the bars still line up with the page's content.
 */
val FLOATING_BAR_MAX_WIDTH = 440.dp

/**
 * Width of a card in the compact carousels — home shelves, library shelves and
 * the artist page's releases alike.
 *
 * Sized so a phone-width row shows two cards whole with the edge of a third
 * showing: enough to say the row scrolls without a card being half a card.
 */
val SHELF_CARD_WIDTH = 150.dp

/** Share of the row a lead-shelf card takes, so the next one peeks in past it. */
private const val HERO_CARD_FRACTION = 0.70f

/**
 * How wide a lead-shelf card is ever allowed to get.
 *
 * The fraction alone is a phone measurement wearing a percent sign: 70% of a
 * tablet is a card the better part of a foot across, and a hero card is a
 * caption over some artwork rather than a canvas — blown up that far it stops
 * being the top of a feed and becomes a poster with a shelf hiding under it.
 *
 * Set just clear of what the widest phone asks for (0.70 of 448dp is 314dp), so
 * every phone keeps the width the fraction gives it and only a screen wider than
 * any phone is held back to it.
 */
private val HERO_CARD_MAX_WIDTH = 320.dp

/** A lead-shelf card's proportions: a touch taller than it is wide. */
const val HERO_CARD_RATIO = 0.92f

/**
 * How wide a lead-shelf card should be in a row [available] wide — the shared
 * answer for the real shelf and for the skeleton that stands in for it, which
 * have to agree to the pixel or the feed jumps when the data lands.
 *
 * Given the row's own width rather than the window's, so it is still right in
 * the narrower column a tablet leaves once the player has taken its pane.
 * Height follows from [HERO_CARD_RATIO], so the card keeps its shape at any
 * width.
 */
fun heroCardWidth(available: Dp): Dp = minOf(available * HERO_CARD_FRACTION, HERO_CARD_MAX_WIDTH)

/** How many cards sit across a library grid row, and how wide each lands. */
data class LibraryGridSpec(val columns: Int, val cardWidth: Dp)

/** The narrowest a library grid card is let get before another column gives way. */
private val LIBRARY_GRID_MIN_CARD_WIDTH = 150.dp

/** Gap between cards in a library grid, in both directions. */
val LIBRARY_GRID_SPACING = 12.dp

private const val LIBRARY_GRID_MIN_COLUMNS = 2

/** Library shelves never grow past this many across, however wide the screen. */
private const val LIBRARY_GRID_MAX_COLUMNS = 5

/**
 * How a Library shelf's full "Show all" page lays out as a grid, in
 * [available] dp of row — see `LibraryGridPage`.
 *
 * Columns follow from [LIBRARY_GRID_MIN_CARD_WIDTH] — as many as fit — rather
 * than from a fixed count, so a phone settles on 3 or 4 and a tablet fills out
 * to the 5-column ceiling. Every width here is already in dp, which is what
 * makes this "based on device width and dpi" rather than a raw pixel count: a
 * dp reads the same physical size on a 420ppi phone as on a 160ppi tablet, so
 * the column count tracks how much room there actually is rather than how
 * many pixels the panel happens to report.
 *
 * The shelf's own preview row on the Library page itself is unrelated — it
 * keeps the fixed [SHELF_CARD_WIDTH] every other shelf uses and a flat
 * five-card cap rather than a width-derived one, so a card is the same size
 * whether the row it's in scrolls or not. See `LibraryGridShelf`.
 */
fun libraryGrid(available: Dp): LibraryGridSpec {
    val raw = ((available + LIBRARY_GRID_SPACING) / (LIBRARY_GRID_MIN_CARD_WIDTH + LIBRARY_GRID_SPACING))
        .toInt()
    val columns = raw.coerceIn(LIBRARY_GRID_MIN_COLUMNS, LIBRARY_GRID_MAX_COLUMNS)
    val cardWidth = (available - LIBRARY_GRID_SPACING * (columns - 1)) / columns
    return LibraryGridSpec(columns, cardWidth)
}

/**
 * One track row, used by search, library and detail pages.
 *
 * Swiping it either way queues the track or plays it next, per
 * [AppSettings.swipeToPlayNext] — the row springs back rather than
 * dismissing, since nothing is being removed. Long-press opens the actions
 * menu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    onSwipeToQueue: (() -> Unit)? = null,
    /**
     * What the row paints over the swipe reveal as it slides back.
     *
     * It has to be the colour of the page the row is *on*, not the theme's
     * background — an album page tinted from its sleeve would otherwise drag a
     * black band across itself on every swipe.
     */
    rowBackground: Color = MaterialTheme.colorScheme.background,
    /**
     * Drawn in place of the artwork, for lists where every row would otherwise
     * repeat the same cover — an album's own track listing.
     */
    trackNumber: Int? = null,
    /**
     * The artist line, and the track number when there is one.
     *
     * A page tinted from its artwork wants this brighter than the flat feeds
     * do: the usual dim grey is pitched against black, and against a mid-toned
     * wash it stops being legible as a second line and starts disappearing.
     */
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /**
     * What the badge on an already-downloaded row is tinted, or null to leave
     * those rows unmarked.
     *
     * Null is for the Downloads page itself, where every row qualifies and the
     * badge would say nothing. The colour is a parameter for the same reason
     * [subtitleColor] is: a page tinted from its artwork draws its accent from
     * the sleeve, and the theme's primary against that wash is exactly the
     * kind of thing that reads as pasted on.
     */
    downloadedTint: Color? = MaterialTheme.colorScheme.primary,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val swipeStateHolder = remember { mutableStateOf<SwipeToDismissBoxState?>(null) }
    var boxWidth by remember { mutableFloatStateOf(0f) }

    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled && onSwipeToQueue != null) {
                val offset = try { swipeStateHolder.value?.requireOffset() ?: 0f } catch (e: Exception) { 0f }
                // Only queue if the physical drag reached half the box width, ignoring short accidental flings.
                if (abs(offset) >= boxWidth * 0.45f) {
                    haptics.play(Haptic.Select)
                    onSwipeToQueue()
                }
            }
            false // never actually dismiss; snap back
        },
        positionalThreshold = { distance -> distance * 0.5f },
    )
    swipeStateHolder.value = swipeState

    if (onSwipeToQueue == null) {
        SongRowContent(song, onClick, onLongPress, modifier, trackNumber, subtitleColor, downloadedTint, trailingContent)
        return
    }

    // The row reveals "Queue" from the first pixel of the drag, but it only
    // *commits* past 45% of the width — so without this the label is a promise
    // the finger can't check. One light tick at the crossing is the whole point:
    // let go now and it queues.
    LaunchedEffect(swipeState, boxWidth) {
        if (boxWidth <= 0f) return@LaunchedEffect
        val armAt = boxWidth * 0.45f
        var armed = false
        snapshotFlow { try { swipeState.requireOffset() } catch (e: Exception) { 0f } }
            .collect { offset ->
                val travelled = abs(offset)
                when {
                    !armed && travelled >= armAt -> {
                        armed = true
                        haptics.play(Haptic.Tick)
                    }
                    // Silent, and with hysteresis: dragging back under the line
                    // re-arms, but so does the spring-back after a successful
                    // queue, and that must not buzz the same gesture twice.
                    armed && travelled < armAt * 0.8f -> armed = false
                }
            }
    }

    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier.onSizeChanged { boxWidth = it.width.toFloat() },
        backgroundContent = { QueueSwipeBackground(swipeState) },
    ) {
        SongRowContent(
            song = song,
            onClick = onClick,
            onLongPress = onLongPress,
            modifier = Modifier.background(rowBackground),
            trackNumber = trackNumber,
            subtitleColor = subtitleColor,
            downloadedTint = downloadedTint,
            trailingContent = trailingContent,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSwipeBackground(swipeState: SwipeToDismissBoxState) {
    val playNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val offset = try { swipeState.requireOffset() } catch (e: Exception) { 0f }
                if (offset > 0f) {
                    clipRect(left = 0f, top = 0f, right = offset, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                } else if (offset < 0f) {
                    clipRect(left = size.width + offset, top = 0f, right = size.width, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            .padding(horizontal = PAGE_GUTTER + 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        QueueSwipeLabel(playNext)
        QueueSwipeLabel(playNext)
    }
}

@Composable
private fun QueueSwipeLabel(playNext: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (playNext) Icons.Rounded.PlaylistPlay else Icons.Rounded.PlaylistAdd,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(if (playNext) R.string.play_next else R.string.queue),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRowContent(
    song: Song,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trackNumber: Int? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    downloadedTint: Color? = MaterialTheme.colorScheme.primary,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            // Dhvani Stitch spec: 64dp track row height (52dp artwork + 6dp top/bottom padding each)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (trackNumber != null) {
            // Same 52dp the artwork would take, so a numbered list and an
            // illustrated one share a left edge and a divider inset.
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "$trackNumber",
                    style = MaterialTheme.typography.bodyLarge,
                    color = subtitleColor,
                )
            }
        } else {
            AsyncImage(
                model = song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .thumbnailBorder(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val detectedLang = remember(song.title, song.artist, song.albumName) {
                detectSongLanguage(song.title, song.artist, song.albumName)
            }
            val qualityBadge = remember(song.sourceQuality, song.localPath, song.localUri) {
                getAudioQualityBadge(song)
            }
            val isExplicit = remember(song.isExplicit, song.title, song.artist, song.albumName) {
                com.music.dhvani.data.ExplicitDetector.isExplicit(song.isExplicit, song.title, song.artist, song.albumName)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isExplicit) {
                    ExplicitBadge()
                }
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (qualityBadge != null) {
                    AudioQualityBadgePill(quality = qualityBadge)
                }
                if (detectedLang != null) {
                    LanguageBadgePill(detectedLang)
                }
            }
            Spacer(Modifier.height(2.dp))
            val subtitleText = remember(song.artist, song.albumName) {
                val album = song.albumName?.trim()
                if (!album.isNullOrBlank() && !album.equals(song.title.trim(), ignoreCase = true)) {
                    "${song.artist} • $album"
                } else {
                    song.artist
                }
            }
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song.videoId, downloadedTint)
        }
        song.durationText?.let {
            Spacer(Modifier.width(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = subtitleColor,
            )
        }
        // Same sheet the long-press opens, for anyone who doesn't think to hold.
        if (trailingContent != null) {
            trailingContent()
        } else if (onLongPress != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onLongPress),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.more),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * The mark on a row whose track is already on disk.
 *
 * Sized under the row's "more" glyph on purpose: this is a statement about the
 * track, not something to press, and a status mark that matches an affordance
 * in weight invites a tap that does nothing.
 *
 * Reads [Downloads.saved] rather than touching the filesystem — a list cannot
 * afford a file check per row, and the map is kept honest by the disk check
 * every real read of a download goes through. The cost of that trade is a row
 * that can claim a file a file manager has since deleted, until something asks
 * for it and the record is pruned.
 */
@Composable
fun DownloadedBadge(videoId: String, tint: Color, modifier: Modifier = Modifier) {
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    if (videoId !in saved) return
    Spacer(Modifier.width(8.dp))
    Icon(
        Icons.Rounded.DownloadDone,
        contentDescription = "Downloaded",
        tint = tint,
        modifier = modifier.size(16.dp),
    )
}

/**
 * Pull-to-refresh for the tab feeds, with the usual circular puck suppressed.
 *
 * The feeds sit under a frosted bar that already occupies the top 96dp, so a
 * puck dropping into that space would be blurred out by the glass it lands
 * behind. The drag feedback is the loader line along the bottom edge of the
 * bar instead — which is why [state] is hoisted: the bar lives beside this
 * content, not inside it, and has to follow the same drag.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    state: PullToRefreshState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {
            val pullFraction = state.distanceFraction.coerceIn(0f, 1f)
            val showIndicator = refreshing || pullFraction > 0.15f
            if (showIndicator) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeight() + (8.dp * (if (refreshing) 1f else pullFraction)))
                        .graphicsLayer {
                            val s = if (refreshing) 1f else pullFraction.coerceIn(0.4f, 1f)
                            scaleX = s
                            scaleY = s
                            alpha = if (refreshing) 1f else (pullFraction * 1.5f).coerceIn(0f, 1f)
                        },
                ) {
                    M3ContainedLoadingIndicator(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        indicatorColor = MaterialTheme.colorScheme.primary,
                        containerSize = 40.dp,
                        indicatorSize = 28.dp,
                    )
                }
            }
        },
    ) {
        content()
    }
}

/** Slim dismissible-looking prompt shown atop Home while signed out. */
@Composable
fun SignInBanner(onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onSignIn)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.sign_in_youtube_music),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.personalized_recommendations),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Button(onClick = onSignIn) { Text(stringResource(R.string.sign_in)) }
    }
}

@Composable
fun MessageState(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER + 12.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
