@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.music.dhvani.ui.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.music.dhvani.ui.components.ExplicitBadge
import com.music.dhvani.ui.components.TranslationLanguageDialog
import dev.chrisbanes.haze.HazeState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import com.music.dhvani.ui.components.CanvasSourceSheet
import com.music.dhvani.ui.components.AudioPipelineDialog
import com.music.dhvani.data.settings.AudioListeningMode
import com.music.dhvani.data.settings.CanvasStyle
import com.music.dhvani.data.settings.NowPlayingDefaultMode
import com.music.dhvani.data.settings.PlayerTheme
import com.music.dhvani.playback.DolbyUtils
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import kotlinx.coroutines.Job
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.music.dhvani.R
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.music.dhvani.data.canvas.CanvasArtwork
import com.music.dhvani.data.canvas.CanvasRepository
import com.music.dhvani.data.canvas.CanvasSource
import com.music.dhvani.data.model.ROW_ART_PX
import com.music.dhvani.ui.rememberIsForeground
import com.music.dhvani.ui.components.thumbnailBorder
import com.music.dhvani.ui.haptics.Haptic
import com.music.dhvani.ui.haptics.Haptics
import com.music.dhvani.ui.haptics.rememberHaptics
import com.music.dhvani.ui.icons.DhvaniIcons
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.dhvani.data.NerdStats
import com.music.dhvani.data.settings.TrackAnalysisState
import com.music.dhvani.playback.AudioOutputStatus
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Share
import android.widget.Toast
import com.music.dhvani.data.lyrics.LyricLine
import com.music.dhvani.data.lyrics.LyricWord
import com.music.dhvani.data.lyrics.withKaraokeSyllables
import com.music.dhvani.data.lyrics.LyricsSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import kotlin.math.PI
import kotlin.math.sin
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.settings.AudioQuality
import com.music.dhvani.data.settings.SliderStyle
import com.music.dhvani.data.settings.PlayerBackgroundStyle
import com.music.dhvani.data.settings.PlayerButtonsStyle
import com.music.dhvani.data.settings.LyricsPosition
import com.music.dhvani.data.settings.LyricsAnimationStyle
import com.music.dhvani.ui.components.PlayerSliderTrack
import com.music.dhvani.ui.components.WavySlider
import com.music.dhvani.ui.components.SquigglySlider
import com.music.dhvani.ui.components.NeonGlowSlider
import com.music.dhvani.ui.components.GradientFlowSlider
import com.music.dhvani.ui.components.CosmicSlider
import com.music.dhvani.ui.components.LiquidLavaSlider
import com.music.dhvani.ui.components.AudioBarsSlider
import com.music.dhvani.ui.components.RetroDotMatrixSlider
import com.music.dhvani.ui.components.VinylGrooveSlider
import com.music.dhvani.ui.components.CyberBeamSlider
import com.music.dhvani.data.model.LikeStatus
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.model.artworkAt
import com.music.dhvani.playback.BACK_RESTARTS_AFTER_MS
import com.music.dhvani.playback.autoplaySectionStart
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

val LocalSheetFraction = staticCompositionLocalOf { 1f }
val LocalPlaybackPositionMs = staticCompositionLocalOf<() -> Long> { { 0L } }

enum class NowPlayingViewMode {
    VIDEO,
    MUSIC,
}

/** Collapsed-header geometry, shared by the layout and its animation. */
/** Comfortably over the sleeve's drawn size on a phone, without wasting bytes. */
private const val ART_PX = 1200

/**
 * How long a canvas lookup waits for the track's album name before giving up
 * on it. Long enough to cover the album lookup on a normal connection, short
 * enough not to be noticed on a track that has no album to find.
 */
private const val ALBUM_SETTLE_MS = 700L

/**
 * How close the player's reported position has to get to a released scrub
 * handle before the handle stops being drawn where it was dropped. Wide enough
 * to swallow a coarse progress tick, tight enough that the handle doesn't hand
 * over while it is still visibly wrong.
 */
private const val SEEK_SETTLE_TOLERANCE_MS = 1_500L

/**
 * How long that handle is held at the drop point regardless. A backstop, not a
 * schedule: a seek normally settles in a tick or two, and this only decides how
 * long a seek that never settles can freeze the bar for. Generous enough that a
 * slow buffer still hands over smoothly rather than snapping back.
 */
private const val SEEK_SETTLE_TIMEOUT_MS = 4_000L

private val THUMB_SIZE = 62.dp
private val HEADER_HEIGHT = 68.dp
private val ART_TITLE_GAP = 20.dp
/**
 * How long the sleeve takes to travel the whole way between the full player and
 * the queue's header.
 *
 * Spent in proportion rather than in full: a drag released four fifths of the
 * way up has a fifth of the journey left and gets a fifth of the time for it.
 * Only the toggle, which travels end to end, ever spends all of it.
 */
private const val QUEUE_TRAVEL_MS = 420
/**
 * How far up the sleeve has to have been dragged for a release to carry on
 * opening the queue rather than falling back, as a share of the sleeve's travel.
 *
 * Well under half, because the gesture is only ever *started* deliberately —
 * there is nothing else an upward drag on the artwork could have meant — so the
 * doubt a halfway line exists to settle isn't there.
 */
private const val QUEUE_CARRY_FRACTION = 0.3f
/**
 * How fast a release has to be moving, in pixels a second, to decide the queue
 * on its own and overrule [QUEUE_CARRY_FRACTION].
 *
 * A flick is a whole gesture in its own right: it says "open" without ever
 * asking the finger to travel, and the distance it covered is beside the point.
 */
private const val QUEUE_FLICK_VELOCITY = 450f
/**
 * The handle strip above the artwork, which always hands drags to the sheet.
 *
 * It isn't the only place that does — the artwork and the credits under it pass
 * theirs on as well, which is what makes the whole top of the player closable
 * rather than just its topmost 44dp. See the dismiss band in `NowPlayingScreen`.
 */
private val DISMISS_STRIP_HEIGHT = 48.dp
/** The breathing room above the sleeve, needed twice: once to apply, once to measure past. */
private val ART_BOX_TOP_PAD = 14.dp
/**
 * Share of the motion-artwork banner's height given over to its dissolve.
 *
 * Generous on purpose: the banner has no card edge to stop at, so anything
 * short enough to still be reading as artwork where it ends reads as a picture
 * that was cut off rather than one that ran out.
 */
private const val HERO_FADE_FRACTION = 0.42f

/** The player's side margin. Scrollable panels reach back across it. */
private val PLAYER_GUTTER = 30.dp
/**
 * How wide the player's content is ever allowed to get. A sleeve and a volume
 * slider stretched right across a tablet aren't a bigger player, just a coarser
 * one; past this the column stops growing and centres itself instead. Phones
 * are narrower than this, so for them it does nothing.
 */
private val PLAYER_MAX_WIDTH = 560.dp
/**
 * The pane's share of a window wide enough to dock in, and the bounds it takes
 * that share within.
 *
 * A fraction alone hands a 13in screen half a metre of player. The ceiling is a
 * phone's width because that is the shape the player was drawn for and the shape
 * it looks right in — a square sleeve, one line of credits, a row of oversized
 * glyphs. Widened past that the sleeve stops being able to grow with it (it is
 * bounded by the pane's height long before that) and all the extra pane buys is
 * a scrubber and a volume slider stretched thin either side of it, which is a
 * coarser player rather than a bigger one, and a column of feed given up to pay
 * for it. The floor is there because the fraction of the narrowest window that
 * qualifies is thinner than the controls want to be.
 */
private const val DOCKED_PLAYER_FRACTION = 0.42f
private val DOCKED_PLAYER_MIN_WIDTH = 340.dp
private val DOCKED_PLAYER_MAX_WIDTH = 420.dp

/**
 * The narrowest the page is worth leaving while the player stands beside it.
 *
 * About a small phone: below this the shelves stop showing a second card, the
 * track rows lose their artist line to the ellipsis and a two-pane layout is
 * two things done badly instead of one done well.
 */
private val DOCKED_PAGE_MIN_WIDTH = 360.dp
/**
 * The room above a docked player's artwork, in place of the drag handle.
 *
 * The handle is a promise that the player can be pulled away, and a pane it is
 * pinned in cannot be — so what is left is the gap it used to sit in, minus the
 * strip the gesture needed.
 */
private val DOCKED_TOP_PAD = 12.dp
/**
 * How far a tall screen is allowed to push the transport from the blocks either
 * side of it.
 *
 * The spare height has to land somewhere, and above and below the play button is
 * where it reads as room rather than as a hole. Past this it stops reading as one
 * group of controls, so the rest goes back to the artwork block.
 */
private val CONTROL_GAP_SPREAD_MAX = 48.dp
/**
 * The spread [NowPlayingScreen] settled on the last time it was laid out.
 *
 * It follows from the window, so it is very nearly the same answer on every open
 * — and the player is torn down with its sheet, so without this the first frame
 * of each open would show the unspread gaps and then step to the real ones. Only
 * a head start: the frame after re-derives it either way. A plain var because
 * that is all it is, a cache of a measurement, not state anything observes.
 */
private var lastControlSpread: Dp = 0.dp

/**
 * Whether the player is ever narrow enough in this window to run artwork edge to
 * edge — the gate on both the motion-artwork banner and
 * [AppSettings.fullBleedArtwork]. Public so the settings sheet can leave the
 * switch out entirely where it would do nothing.
 *
 * Two ways to qualify. A window narrow enough that the player fills it is one:
 * edge to edge there means the artwork *is* the screen, which is the whole idea.
 * A window wide enough to dock the player is the other, and for the same reason
 * rather than in spite of it — the pane is a phone's width by construction (see
 * [dockedPlayerWidth]), so edge to edge inside it reads exactly as it does on a
 * phone. Only the band between the two has nothing to offer: too wide for the
 * player to fill, too narrow to stand something beside it.
 */
fun fullBleedArtworkAvailable(windowWidth: Dp): Boolean =
    playerFillsWindow(windowWidth) || dockedPlayerAvailable(windowWidth)

/**
 * Whether a player given the whole of a window this wide is still narrow enough
 * to run its artwork edge to edge.
 *
 * The player's own width is the question, always — this is just the form it takes
 * when the player *is* the window, which is the only time the window's width is
 * an answer to it. A docked pane has its own, much smaller width and does not go
 * through here.
 */
private fun playerFillsWindow(windowWidth: Dp): Boolean =
    windowWidth <= PLAYER_MAX_WIDTH + PLAYER_GUTTER * 2

/**
 * Whether [windowWidth] is enough to keep the player open beside the page rather
 * than raising it over one: the least the page can live in and the least the
 * player can live in, side by side. Stated as the sum of the two minimums rather
 * than as a number of its own, so it cannot drift out of step with either.
 *
 * [windowWidth] is the width of the *window*, and it has to be measured rather
 * than read off `Configuration.screenWidthDp` — in a freeform or desktop window
 * that can report the display instead of the window, and it lands a beat late
 * when the window is dragged. Deciding a two-pane split from a width the app
 * does not have splits it at the wrong moment and in the wrong place.
 *
 * Public because it is not only the player's business: the page it stands next
 * to loses the mini player, gets its bottom inset back, and stops being able to
 * raise the sheet at all.
 */
fun dockedPlayerAvailable(windowWidth: Dp): Boolean =
    windowWidth >= DOCKED_PAGE_MIN_WIDTH + DOCKED_PLAYER_MIN_WIDTH

/** How wide that pane is. Only meaningful where [dockedPlayerAvailable] is true. */
fun dockedPlayerWidth(windowWidth: Dp): Dp =
    (windowWidth * DOCKED_PLAYER_FRACTION)
        .coerceIn(DOCKED_PLAYER_MIN_WIDTH, DOCKED_PLAYER_MAX_WIDTH)
        // Never at the page's expense. The floor above is what the player wants;
        // this is what it may actually have, and where the two disagree the page
        // wins — [dockedPlayerAvailable] is the promise that they only disagree
        // in windows narrow enough that there is no pane at all.
        .coerceAtMost(windowWidth - DOCKED_PAGE_MIN_WIDTH)

/** Share of a lyric line's own length spent fading out, and its bounds. */
private const val LYRIC_FADE_FRACTION = 0.28f
private const val LYRIC_FADE_MIN_MS = 160f
private const val LYRIC_FADE_MAX_MS = 700f

/**
 * How far back the part of the playing line that hasn't been sung yet is held.
 *
 * The strip above the scrubber gets less of a gap than the full panel: it is
 * one line of small type with nothing around it to compare against, and taking
 * it as far down as the panel does left the words ahead of the highlight hard
 * to read at a glance.
 */
private const val UNSUNG_ALPHA = 0.45f
private const val UNSUNG_ALPHA_STRIP = 0.55f

/**
 * The bloom behind the line being sung, at its very strongest.
 *
 * Kept well under half strength: the halo is drawn from the same white as the
 * text, so at full alpha it stops reading as light and starts reading as a
 * second, badly printed copy of the words. What is actually drawn is this
 * scaled by how long the word is being held, so only a properly carried note
 * ever sees the whole of it.
 */
private const val GLOW_ALPHA = 0.62f
private val GLOW_RADIUS = 9.dp

/**
 * How far behind the sweep's leading edge the bloom reaches, at full strength.
 *
 * The glow belongs to the word being sung, not to everything sung so far —
 * lighting the whole revealed stretch made the line brighten as it went and
 * turned the last line of a verse into a slab of white. Scaled down towards
 * [GLOW_TRAIL_FLOOR] as the singing quickens; see
 * [LyricLine.glowIntensity][com.music.dhvani.data.lyrics.LyricLine.glowIntensity].
 */
private val GLOW_TRAIL = 62.dp
private const val GLOW_TRAIL_FLOOR = 0.55f

/**
 * Room reserved inside each copy of a line for the halo to spread into.
 *
 * A blur is computed on its layer's own bitmap, so a halo with nowhere to go
 * inside those bounds is a halo with a hard edge — which is what cropped the
 * bloom to the line's box. Every copy carries the same inset so they still lay
 * out identically, and the list gives the width back by taking it off its own
 * padding and row spacing.
 */
private val GLOW_ROOM = 10.dp

/**
 * How the answering vocal is drawn: smaller than the lead and a shade behind
 * it, the way Apple Music hangs a backing line under the one it answers.
 *
 * Small enough to be read as a second voice at a glance and no smaller —
 * these are the words of the song, not a caption.
 */
private val BACKING_FONT_SIZE = 19.sp
private val BACKING_LINE_HEIGHT = 24.sp
private const val BACKING_ALPHA = 0.72f

/** Stands in for an instrumental stretch on the strip. */
private const val INSTRUMENTAL_MARK = "Instrumental"

/**
 * Shown on the strip during the intro, before the first sung line — one picked
 * at random per track, so the wait for the vocals has some character to it.
 */
private val INTRO_LINES = listOf(
    "Beat's landing",
    "Song's starting",
    "Intro's cooking",
    "Warming up",
    "Here we go",
    "Setting the mood",
    "Drums are in",
    "Bass first, words later",
    "Turn it up",
    "Vibe check",
    "Wait for it",
    "Feel that build",
    "Let it ride",
    "Just the groove for now",
    "Speakers breathing",
    "Rolling in",
    "Hold tight",
    "Riff o'clock",
    "Strings first",
    "Hook's on the way",
    "Eyes closed",
    "Loading the vibe",
    "Almost words",
    "Pure heat, no words",
    "Tuning in",
    "Buckle up",
    "Let it breathe",
    "That opening though",
    "Bass is talking",
    "Lyrics loading",
    "Give it a sec",
    "Building something",
    "Cue the vocals",
    "Slow burn",
    "First notes in",
    "Nod along",
    "Groove's on deck",
    "Melody first",
    "Ease into it",
    "Big things coming",
    "Stage is set",
    "The calm before",
    "Sit with it",
    "Any second now",
    "Volume up, phone down",
    "Drums doing the talking",
    "Locked in",
    "Something's brewing",
    "Finding its feet",
    "Deep breath",
)

/**
 * Shown on the strip while a lyrics lookup is still in flight — one picked
 * at random per track, in the same spirit as [INTRO_LINES].
 */
private val LYRICS_LOADING_LINES = listOf(
    "Getting lyrics",
    "Chasing the words",
    "Digging up the lyrics",
    "Words incoming",
    "On the hunt for lyrics",
    "Fetching the verses",
    "Tracking down the words",
    "Lyrics loading",
    "Reading between the lines",
    "Scanning for lyrics",
    "Words on the way",
    "Looking this one up",
    "Checking the lyric sheet",
    "Pulling up the words",
    "Searching the songbook",
    "Lining up the lyrics",
    "One sec, finding the words",
    "Combing through for lyrics",
    "Lyrics inbound",
    "Sourcing the verses",
    "Cross-checking the words",
    "Rounding up the lyrics",
    "Text hunt in progress",
    "Syncing up the words",
    "Peeking at the lyric sheet",
    "Almost got the words",
    "Fishing for lyrics",
    "Grabbing the transcript",
    "Lyrics, one moment",
    "Tuning in the words",
    "Locating the verses",
    "Words are en route",
    "Checking the archives",
    "Piecing the lyrics together",
    "Loading up the words",
    "Lyric search underway",
    "Finding the right words",
    "Tracking the lyric sheet",
    "Verses incoming",
    "Getting the words lined up",
    "Hang tight, fetching lyrics",
    "Looking for the hook",
    "Words are loading",
    "Lyrics on their way",
    "Checking what's sung here",
    "Reading the room for lyrics",
    "Lyric lookup in progress",
    "Bringing up the words",
    "Just a sec, finding words",
    "Lyrics coming together",
)

private const val LYRICS_UNAVAILABLE_HOLD_MS = 5_000L
private const val LYRICS_UNAVAILABLE_FADE_MS = 900

/**
 * Apple Music's Now Playing, closely: artwork that shrinks when paused, a
 * hairline scrubber with elapsed / remaining either side, oversized transport
 * glyphs, a volume capsule flanked by speaker icons, and lyrics / AirPlay /
 * queue along the bottom.
 */
@Composable
private fun CanvasNotificationPill(
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF18181E).copy(alpha = 0.94f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        shadowElevation = 8.dp,
        modifier = modifier.padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = DhvaniIcons.Video,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = message,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.15.sp,
                color = Color.White.copy(alpha = 0.95f),
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CanvasTopPillToggle(
    currentMode: NowPlayingViewMode,
    onModeSelected: (NowPlayingViewMode) -> Unit,
    hasVideo: Boolean,
    currentSource: CanvasSource? = null,
    availableSourcesCount: Int = 0,
    onOpenSourcePicker: () -> Unit = {},
    isLoading: Boolean,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val videoActive = currentMode == NowPlayingViewMode.VIDEO
    val coverActive = currentMode == NowPlayingViewMode.MUSIC

    val sourceDotColor = when (currentSource) {
        CanvasSource.SPOTIFY -> Color(0xFF1DB954)
        CanvasSource.APPLE_MUSIC -> Color(0xFFFA2D48)
        CanvasSource.TIDAL -> Color(0xFF00E5FF)
        CanvasSource.COMMUNITY -> Color(0xFFA78BFA)
        null -> null
    }

    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.38f),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.16f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(top = 6.dp, bottom = 4.dp)
            .height(36.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            // ---- Video Button ----
            val videoBgColor by animateColorAsState(
                targetValue = if (videoActive) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                label = "videoBg",
            )
            val videoContentColor by animateColorAsState(
                targetValue = if (videoActive) Color.White else Color.White.copy(alpha = 0.65f),
                label = "videoTint",
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(videoBgColor)
                    .then(
                        if (videoActive) {
                            Modifier.border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        } else Modifier
                    )
                    .combinedClickable(
                        onClick = {
                            haptics.play(Haptic.Tap)
                            if (!videoActive) {
                                if (hasVideo) {
                                    onModeSelected(NowPlayingViewMode.VIDEO)
                                } else if (isLoading) {
                                    onModeSelected(NowPlayingViewMode.VIDEO)
                                    onShowNotice("Finding motion video...")
                                } else {
                                    onOpenSourcePicker()
                                }
                            } else {
                                onOpenSourcePicker()
                            }
                        },
                        onLongClick = {
                            haptics.play(Haptic.Select)
                            onOpenSourcePicker()
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = videoContentColor,
                            strokeWidth = 1.5.dp,
                            modifier = Modifier.size(11.dp),
                        )
                    } else {
                        Icon(
                            imageVector = DhvaniIcons.Video,
                            contentDescription = "Video",
                            tint = videoContentColor,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = if (!hasVideo && !isLoading) "No Video" else "Video",
                        fontSize = 12.sp,
                        fontWeight = if (videoActive) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                        color = videoContentColor,
                    )
                    if (videoActive && hasVideo && sourceDotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(sourceDotColor)
                        )
                    }
                    if (videoActive && hasVideo) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Change Source",
                            tint = videoContentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // ---- Cover Button ----
            val coverBgColor by animateColorAsState(
                targetValue = if (coverActive) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                label = "coverBg",
            )
            val coverContentColor by animateColorAsState(
                targetValue = if (coverActive) Color.White else Color.White.copy(alpha = 0.65f),
                label = "coverTint",
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(coverBgColor)
                    .then(
                        if (coverActive) {
                            Modifier.border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        } else Modifier
                    )
                    .clickable {
                        haptics.play(Haptic.Tap)
                        onModeSelected(NowPlayingViewMode.MUSIC)
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = DhvaniIcons.Cover,
                        contentDescription = "Cover",
                        tint = coverContentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Cover",
                        fontSize = 12.sp,
                        fontWeight = if (coverActive) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                        color = coverContentColor,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    bufferedPositionMs: Long = 0L,
    durationMs: Long,
    queue: List<Song>,
    queueIndex: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    repeatMode: Int,
    shuffleEnabled: Boolean,
    autoplayEnabled: Boolean,
    signedIn: Boolean,
    likeStatus: LikeStatus? = LikeStatus.INDIFFERENT,
    onToggleLike: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    /**
     * Seek to a fraction of the track, for the scrubber.
     *
     * Separate from [onSeek] because the scrubber is the one caller that knows
     * *where along the bar* it wants to go rather than a time. Converting that
     * here would use this screen's cached duration, which lags a track change by
     * however long the session takes to report the new one — long enough to drop
     * the handle on a bar still scaled to the previous song and seek to the
     * wrong fraction of the current one. The conversion belongs wherever the
     * freshest duration is.
     */
    onSeekFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onJumpTo: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveInQueue: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    lyrics: List<LyricLine>?,
    lyricsSource: LyricsSource?,
    lyricsSongwriters: List<String> = emptyList(),
    lyricsUnavailable: Boolean,
    onReloadLyrics: (() -> Unit)? = null,
    onListenTogether: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    onDislikeAndSkip: (() -> Unit)? = null,
    onEnterAmbientCinemaMode: (() -> Unit)? = null,
    availableLyricsSources: Map<LyricsSource, Boolean> = emptyMap(),
    onSelectLyricsSource: ((LyricsSource) -> Unit)? = null,
    /** The width of the window the player is in — see [fullBleedArtworkAvailable]. */
    windowWidth: Dp,
    /**
     * Whether the player is a pane the page sits beside rather than a sheet
     * raised over it — see [dockedPlayerAvailable].
     *
     * There is no sheet under a docked player to pull away, so the handle goes
     * and with it the strip of dead space that existed to pass drags down to one.
     * The artwork is unaffected: the pane is a phone's width, so it runs the
     * cover edge to edge exactly as a phone does — see [fullBleedArtworkAvailable].
     */
    docked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val sheetFraction = LocalSheetFraction.current

    val syncedLyricsEnabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()

    // Animated motion canvas video artwork & multi-source support
    var availableCanvases by remember(song.videoId) {
        mutableStateOf(CanvasRepository.getCachedMap(song.videoId))
    }
    var canvasArtwork by remember(song.videoId) {
        mutableStateOf(CanvasRepository.getCached(song.videoId))
    }
    var canvasRendered by remember(song.videoId) { mutableStateOf(false) }
    var canvasLoading by remember(song.videoId) {
        mutableStateOf(!CanvasRepository.hasCached(song.videoId))
    }
    var showCanvasSourceSheet by remember { mutableStateOf(false) }
    var showLyricsPickerSheet by remember { mutableStateOf(false) }
    var showLangSelector by remember { mutableStateOf(false) }
    var showLyricsShareSheet by remember { mutableStateOf(false) }
    var initialLyricsShareLine by remember { mutableStateOf<LyricLine?>(null) }

    var canvasNoticeMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(canvasNoticeMessage) {
        if (canvasNoticeMessage != null) {
            delay(2500)
            canvasNoticeMessage = null
        }
    }

    LaunchedEffect(song.videoId) {
        val cached = CanvasRepository.getCached(song.videoId)
        val cachedMap = CanvasRepository.getCachedMap(song.videoId)
        availableCanvases = cachedMap
        if (cached != null) {
            canvasArtwork = cached
            canvasLoading = false
        } else {
            canvasRendered = false
            canvasArtwork = null
            canvasLoading = true
        }
        val sourcesMap = CanvasRepository.getAvailableCanvases(
            context = context,
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            album = song.albumName,
        )
        availableCanvases = sourcesMap
        if (sourcesMap.isNotEmpty()) {
            val currentSource = canvasArtwork?.source ?: CanvasRepository.getSelectedSource(song.videoId)
            val preferred = (currentSource?.let { sourcesMap[it] })
                ?: sourcesMap[CanvasSource.SPOTIFY]
                ?: sourcesMap[CanvasSource.APPLE_MUSIC]
                ?: sourcesMap[CanvasSource.TIDAL]
                ?: sourcesMap[CanvasSource.COMMUNITY]
            canvasArtwork = preferred
        }
        canvasLoading = false
    }

    LaunchedEffect(song.videoId, song.albumName) {
        if (song.albumName.isNullOrBlank() || song.videoId.isBlank()) return@LaunchedEffect
        if (availableCanvases.containsKey(CanvasSource.APPLE_MUSIC)) return@LaunchedEffect
        val extraMap = CanvasRepository.getAvailableCanvases(
            context = context,
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            album = song.albumName,
        )
        if (extraMap.isNotEmpty()) {
            availableCanvases = availableCanvases + extraMap
            if (canvasArtwork == null) {
                val currentSource = CanvasRepository.getSelectedSource(song.videoId)
                canvasArtwork = (currentSource?.let { extraMap[it] })
                    ?: extraMap[CanvasSource.SPOTIFY]
                    ?: extraMap[CanvasSource.APPLE_MUSIC]
                    ?: extraMap[CanvasSource.TIDAL]
                    ?: extraMap[CanvasSource.COMMUNITY]
            }
        }
    }

    var playerViewMode by rememberSaveable {
        // Initialise from the user preference so the player always opens to the
        // view the user last configured in Settings â†’ Appearance, rather than
        // hardcoding VIDEO every time the composable is first composed.
        val pref = AppSettings.playerDefaultViewMode.value
        mutableStateOf(
            if (pref == NowPlayingDefaultMode.MUSIC) NowPlayingViewMode.MUSIC
            else NowPlayingViewMode.VIDEO,
        )
    }
    val isVideoActive by remember(playerViewMode, canvasArtwork) {
        derivedStateOf { playerViewMode == NowPlayingViewMode.VIDEO && canvasArtwork != null }
    }

    val lyricsOffsetEvent by AppSettings.lyricsOffsetEvent.collectAsStateWithLifecycle()
    var lyricsOffsetMs by remember(song.videoId) {
        mutableLongStateOf(AppSettings.getLyricsOffset(song.videoId))
    }
    LaunchedEffect(lyricsOffsetEvent) {
        if (lyricsOffsetEvent?.first == song.videoId) {
            lyricsOffsetMs = lyricsOffsetEvent!!.second
        }
    }
    val canvasFrame: Bitmap? = null
    val meshColors = rememberArtworkColors(song.thumbnailUrl, null)
    val rawAccent = remember(meshColors) {
        meshColors.colors.maxByOrNull { color ->
            val hsl = FloatArray(3)
            androidx.core.graphics.ColorUtils.colorToHSL(color.toArgb(), hsl)
            hsl[1]
        } ?: meshColors.colors.firstOrNull() ?: Color.White
    }
    val tunedAccent = remember(rawAccent) {
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(rawAccent.toArgb(), hsl)
        hsl[1] = hsl[1].coerceAtLeast(0.55f)
        hsl[2] = hsl[2].coerceIn(0.65f, 0.90f)
        Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
    }
    val sliderActiveColor by animateColorAsState(
        targetValue = tunedAccent,
        animationSpec = tween(durationMillis = 800),
        label = "sliderColor",
    )
    val sliderInactiveColor = sliderActiveColor.copy(alpha = 0.28f)
    val songAccentColor = tunedAccent
    val meshRefreshMs: Long? = null

    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    // The queue lives inside the player, Apple-style, rather than in a sheet.
    var queueOpen by remember { mutableStateOf(false) }
    var queueFullScreen by remember { mutableStateOf(false) }
    var lyricsOpen by remember { mutableStateOf(false) }
    var lyricsFullScreen by remember { mutableStateOf(false) }
    var lastLyricsInteractionMs by remember { mutableLongStateOf(0L) }

    val onLyricsInteraction: () -> Unit = {
        lastLyricsInteractionMs = System.currentTimeMillis()
    }

    LaunchedEffect(lyricsOpen) {
        if (lyricsOpen) {
            lastLyricsInteractionMs = System.currentTimeMillis()
        }
    }

    var showAudioPipeline by remember { mutableStateOf(false) }
    var showMixViewPopup by remember { mutableStateOf(false) }
    var showMediaOutputDialog by remember { mutableStateOf(false) }
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    var hasPromptedBluetoothPermission by remember { mutableStateOf(false) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        Log.d("MediaOutput", "BLUETOOTH_CONNECT permission result: granted=$isGranted")
        if (isGranted) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                AudioOutputStatus.updateDevice(context, audioManager)
            }
        }
        showMediaOutputDialog = true
    }

    val openMediaOutput: () -> Unit = {
        Log.d("MediaOutput", "Media Output button tapped: opening MediaOutputDialog")
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            AudioOutputStatus.updateDevice(context, audioManager)
        }
        showMediaOutputDialog = true
    }
    val rawTranslationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    val targetLang = if (rawTranslationLanguage.isBlank()) {
        val appLocale = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0)
            ?: java.util.Locale.getDefault()
        appLocale.toLanguageTag()
    } else {
        rawTranslationLanguage
    }
    var showingTranslation by remember(song.videoId, targetLang) { mutableStateOf(false) }
    var translationLoading by remember(song.videoId, targetLang) { mutableStateOf(false) }
    var translationStatus by remember(song.videoId, targetLang) { mutableStateOf<String?>(null) }
    var translatedLyrics by remember(song.videoId, targetLang) { mutableStateOf<List<LyricLine>?>(null) }

    val persistentRomanization by com.music.dhvani.data.settings.AppSettings.lyricsRomanization.collectAsStateWithLifecycle()
    var showingRomanization by remember(song.videoId) { mutableStateOf(persistentRomanization) }
    var romanizationLoading by remember(song.videoId) { mutableStateOf(false) }
    var romanizationStatus by remember(song.videoId) { mutableStateOf<String?>(null) }
    var romanizedLyrics by remember(song.videoId) {
        mutableStateOf<List<LyricLine>?>(
            lyrics?.let { com.music.dhvani.data.lyrics.LyricsRomanization.getCached(song.videoId, it) }
        )
    }

    val needsRomanization = remember(lyrics) {
        if (lyrics == null) return@remember null
        val nonBlank = lyrics.filter { it.text.isNotBlank() }
        if (nonBlank.isEmpty()) false
        else {
            var nonLatinCount = 0
            var letterCount = 0
            for (line in nonBlank) {
                for (ch in line.text) {
                    if (ch.isLetter()) {
                        letterCount++
                        val script = Character.UnicodeScript.of(ch.code)
                        if (script != Character.UnicodeScript.LATIN &&
                            script != Character.UnicodeScript.COMMON &&
                            script != Character.UnicodeScript.INHERITED
                        ) {
                            nonLatinCount++
                        }
                    }
                }
            }
            letterCount > 0 && nonLatinCount >= 3
        }
    }
    LaunchedEffect(needsRomanization, persistentRomanization) {
        when (needsRomanization) {
            false -> {
                showingRomanization = false
                romanizedLyrics = null
                romanizationLoading = false
            }
            true -> {
                if (persistentRomanization) {
                    showingRomanization = true
                }
            }
            null -> {
                if (persistentRomanization) {
                    showingRomanization = true
                }
            }
        }
    }

    LaunchedEffect(song.videoId, showingRomanization, needsRomanization, lyrics) {
        if (needsRomanization == false) {
            romanizationLoading = false
            showingRomanization = false
            return@LaunchedEffect
        }
        if (showingRomanization && needsRomanization != false && !lyrics.isNullOrEmpty()) {
            val cached = com.music.dhvani.data.lyrics.LyricsRomanization.getCached(song.videoId, lyrics!!)
            if (cached != null) {
                romanizedLyrics = cached
                romanizationLoading = false
                return@LaunchedEffect
            }
            if (romanizedLyrics == null && !romanizationLoading) {
                romanizationLoading = true
                try {
                    when (val res = com.music.dhvani.data.lyrics.LyricsRomanization.romanize(
                        context = context.applicationContext,
                        trackId = song.videoId,
                        lines = lyrics!!,
                    )) {
                        is com.music.dhvani.data.lyrics.LyricsRomanization.Result.Romanized -> {
                            romanizedLyrics = res.lines
                            showingRomanization = true
                            romanizationLoading = false
                        }
                        is com.music.dhvani.data.lyrics.LyricsRomanization.Result.AlreadyLatin -> {
                            romanizationLoading = false
                            showingRomanization = false
                            romanizationStatus = "Lyrics already in Latin script"
                        }
                        com.music.dhvani.data.lyrics.LyricsRomanization.Result.Unavailable -> {
                            romanizationLoading = false
                            showingRomanization = false
                            romanizationStatus = "Pronunciation unavailable"
                        }
                    }
                } catch (e: Exception) {
                    romanizationLoading = false
                    showingRomanization = false
                    romanizationStatus = "Pronunciation unavailable"
                }
            }
        }
    }

    val baseLyrics = if (showingTranslation && translatedLyrics != null) translatedLyrics!! else lyrics.orEmpty()
    val rawDisplayed = if (showingRomanization && romanizedLyrics != null) {
        val romanMap = romanizedLyrics!!.associateBy { it.timeMs }
        baseLyrics.map { line ->
            val roman = romanMap[line.timeMs]?.romanizedText
            if (roman != null) line.copy(romanizedText = roman) else line
        }
    } else {
        baseLyrics
    }
    val displayedLyrics = remember(rawDisplayed) { rawDisplayed.withKaraokeSyllables() }
    LaunchedEffect(song.videoId, displayedLyrics, showingRomanization) {
        if (displayedLyrics.isNotEmpty()) {
            val lyricsToPush = displayedLyrics.map { line ->
                val roman = line.romanizedText
                if (showingRomanization && !roman.isNullOrBlank()) {
                    line.copy(text = roman)
                } else {
                    line
                }
            }
            com.music.dhvani.playback.DynamicIslandOverlayManager.updateActiveLyrics(song.videoId, lyricsToPush)
        }
    }
    val translationScope = rememberCoroutineScope()
    val appLoc = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0) ?: java.util.Locale.getDefault()
    val targetName = remember(targetLang, appLoc) {
        com.music.dhvani.data.lyrics.translationLanguageName(targetLang, appLoc)
    }

    val toggleTranslation: () -> Unit = {
        translationStatus = null
        if (showingTranslation) {
            showingTranslation = false
            haptics.play(Haptic.Select)
        } else if (translatedLyrics != null) {
            showingTranslation = true
            haptics.play(Haptic.Select)
        } else {
            val source = lyrics.orEmpty()
            if (source.isNotEmpty()) {
                translationLoading = true
                haptics.play(Haptic.Tap)
                translationScope.launch {
                    when (val res = com.music.dhvani.data.lyrics.LyricsTranslation.translate(
                        context = context.applicationContext,
                        trackId = song.videoId,
                        lines = source,
                        targetLanguageTag = targetLang,
                    )) {
                        is com.music.dhvani.data.lyrics.LyricsTranslation.Result.Translated -> {
                            translatedLyrics = res.lines
                            showingTranslation = true
                            translationLoading = false
                            haptics.play(Haptic.ToggleOn)
                        }
                        is com.music.dhvani.data.lyrics.LyricsTranslation.Result.SameLanguage -> {
                            translationLoading = false
                            translationStatus = "Lyrics already in $targetName"
                        }
                        com.music.dhvani.data.lyrics.LyricsTranslation.Result.Unavailable -> {
                            translationLoading = false
                            translationStatus = "Translation unavailable"
                        }
                    }
                }
            }
        }
    }
    val toggleRomanization: () -> Unit = {
        romanizationStatus = null
        if (needsRomanization == false) {
            haptics.play(Haptic.Tap)
            showingRomanization = false
            romanizationLoading = false
            romanizationStatus = "Lyrics already in English / Latin"
            android.widget.Toast.makeText(
                context,
                "Lyrics are already in English / Latin",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        } else if (showingRomanization) {
            showingRomanization = false
            romanizationLoading = false
            com.music.dhvani.data.settings.AppSettings.setLyricsRomanization(false)
            haptics.play(Haptic.Select)
        } else if (romanizedLyrics != null) {
            showingRomanization = true
            romanizationLoading = false
            com.music.dhvani.data.settings.AppSettings.setLyricsRomanization(true)
            haptics.play(Haptic.Select)
        } else {
            showingRomanization = true
            com.music.dhvani.data.settings.AppSettings.setLyricsRomanization(true)
            val cached = lyrics?.let { com.music.dhvani.data.lyrics.LyricsRomanization.getCached(song.videoId, it) }
            if (cached != null) {
                romanizedLyrics = cached
                romanizationLoading = false
                haptics.play(Haptic.ToggleOn)
            } else {
                val source = lyrics.orEmpty()
                if (source.isNotEmpty()) {
                    romanizationLoading = true
                    haptics.play(Haptic.Tap)
                    translationScope.launch {
                        try {
                            when (val res = com.music.dhvani.data.lyrics.LyricsRomanization.romanize(
                                context = context.applicationContext,
                                trackId = song.videoId,
                                lines = source,
                            )) {
                                is com.music.dhvani.data.lyrics.LyricsRomanization.Result.Romanized -> {
                                    romanizedLyrics = res.lines
                                    showingRomanization = true
                                    romanizationLoading = false
                                    haptics.play(Haptic.ToggleOn)
                                }
                                is com.music.dhvani.data.lyrics.LyricsRomanization.Result.AlreadyLatin -> {
                                    romanizationLoading = false
                                    showingRomanization = false
                                    romanizationStatus = "Lyrics already in Latin script"
                                    android.widget.Toast.makeText(
                                        context,
                                        "Lyrics are already in English / Latin",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                com.music.dhvani.data.lyrics.LyricsRomanization.Result.Unavailable -> {
                                    romanizationLoading = false
                                    showingRomanization = false
                                    romanizationStatus = "Pronunciation unavailable"
                                    android.widget.Toast.makeText(
                                        context,
                                        "Pronunciation unavailable for this song",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        } catch (e: Exception) {
                            romanizationLoading = false
                            showingRomanization = false
                            romanizationStatus = "Pronunciation unavailable"
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(song.videoId, targetLang) {
        showingTranslation = false
        translatedLyrics = null
        translationStatus = null
    }

    // Back out of the lyrics panel to the player, and only from the player
    // itself out to the mini player.
    //
    // The BackHandler can't do that on its own. The player is a
    // ModalBottomSheet, and from API 33 the sheet puts its own dismiss
    // straight onto the window's OnBackInvokedDispatcher when its layout
    // attaches — at PRIORITY_DEFAULT, which is also where the dialog
    // dispatcher that every BackHandler in here feeds ends up. Equal
    // priority, and the platform picks whichever registered last: the
    // sheet's, every time. So back put the whole player away with the panel
    // still open on top of it.
    //
    // Outranking it while the panel is open is the fix, and only while it is
    // open: shut, the sheet keeps its own back handling and with it the
    // predictive-back shrink, which is the right animation for a gesture
    // that really is dismissing the player. Below 33 there is no window
    // dispatcher to outrank and the BackHandler is already the newest
    // callback on the dialog's, so it wins there unaided.
    BackHandler(enabled = lyricsOpen || queueOpen) {
        if (lyricsOpen) {
            if (lyricsFullScreen) {
                lyricsFullScreen = false
                onLyricsInteraction()
            } else {
                lyricsOpen = false
            }
        } else if (queueOpen) {
            if (queueFullScreen) {
                queueFullScreen = false
            } else {
                queueOpen = false
            }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val view = LocalView.current
        DisposableEffect(view, lyricsOpen, lyricsFullScreen, queueOpen, queueFullScreen) {
            val callback = if (lyricsOpen || queueOpen) {
                OverlayBack.register(view) {
                    if (lyricsOpen) {
                        if (lyricsFullScreen) {
                            lyricsFullScreen = false
                            onLyricsInteraction()
                        } else {
                            lyricsOpen = false
                        }
                    } else if (queueOpen) {
                        if (queueFullScreen) {
                            queueFullScreen = false
                        } else {
                            queueOpen = false
                        }
                    }
                }
            } else {
                null
            }
            onDispose { OverlayBack.unregister(view, callback) }
        }
    }

    // 0 = full sleeve, 1 = queue. Everything that moves reads off this.
    //
    // Plain state driven by an animation rather than [animateFloatAsState],
    // because it has two drivers and only one of them is an animation: the
    // toggle at the foot of the player, which travels end to end, and a finger
    // dragging the sleeve upward, which sets it outright. An animation keyed on
    // [queueOpen] cannot be pushed around mid-flight by a drag — and a drag that
    // could only move the *target* would have nothing to show for itself until
    // it was released, then jump from wherever the animation had got to.
    val queueSlide = remember { mutableFloatStateOf(0f) }
    val queueProgress = queueSlide.floatValue
    // Whether a finger is on the sleeve right now. Parks the settle below rather
    // than leaving the two to write the same value on alternate frames.
    var queueDragging by remember { mutableStateOf(false) }
    // Bumped when a drag hands the value back, so the settle runs again even
    // though [queueOpen] may not have moved: a swipe that gave up short of
    // [QUEUE_CARRY_FRACTION] has to fall back to 0 just as surely as one that
    // carried has to finish reaching 1.
    var queueReleased by remember { mutableIntStateOf(0) }
    LaunchedEffect(queueOpen, queueDragging, queueReleased) {
        if (!queueOpen) {
            queueFullScreen = false
        }
        if (queueDragging) return@LaunchedEffect
        val target = if (queueOpen) 1f else 0f
        val from = queueSlide.floatValue
        if (from == target) return@LaunchedEffect
        animate(
            initialValue = from,
            targetValue = target,
            animationSpec = tween(
                durationMillis = (QUEUE_TRAVEL_MS * abs(target - from)).roundToInt(),
                easing = FastOutSlowInEasing,
            ),
        ) { value, _ -> queueSlide.floatValue = value }
    }

    val swipeThumbnail by AppSettings.swipeThumbnail.collectAsStateWithLifecycle()
    val swipeSensitivity by AppSettings.swipeSensitivity.collectAsStateWithLifecycle()
    val coverDoubleTapSeek by AppSettings.coverDoubleTapSeek.collectAsStateWithLifecycle()
    val swipeThreshold = with(density) { (72.dp * (1.6f - swipeSensitivity)).toPx() }
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    val swipeSettle by animateFloatAsState(
        targetValue = swipeOffset,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "swipeOffset",
    )

    // After releasing the scrubber the player needs to buffer before it
    // reports the new position. Keep showing where the user dropped it so the
    // handle doesn't snap back and then jump forward once loading finishes.
    var pendingSeek by remember { mutableStateOf<Float?>(null) }

    val positionProvider = LocalPlaybackPositionMs.current
    val effectivePositionMs = positionProvider().let { if (it > 0L) it else positionMs }
    val fraction = if (durationMs > 0) effectivePositionMs.toFloat() / durationMs else 0f
    val isTrackOffline = song.localUri != null || song.localPath != null ||
        song.videoId.startsWith("local:") || song.videoId.startsWith("file:") || song.videoId.startsWith("content:") ||
        com.music.dhvani.download.Downloads.saved.value.containsKey(song.videoId)
    val bufferedFraction = if (!isTrackOffline && durationMs > 0) {
        (bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shown = when {
        scrubbing -> scrubValue
        pendingSeek != null -> pendingSeek!!
        else -> fraction.coerceIn(0f, 1f)
    }

    // Released as soon as the player's own position agrees with where the handle
    // was dropped — and unconditionally a few seconds later whether it agrees or
    // not.
    //
    // The agreement test alone is not enough, because it is the only thing that
    // ever cleared the override: if the position never passes close to the
    // target — a clamped or rejected seek, a rendition swapped underneath, a
    // progress sample that steps straight over the window — nothing releases it
    // and the handle sits frozen at the drop point for the rest of the track.
    // Audio and lyrics follow the real position perfectly throughout, so the
    // failure looks like a stuck seek bar on a track that is playing fine.
    //
    // Tolerance is absolute rather than a share of the duration: two percent is
    // a quarter-second on a jingle and twelve seconds on a long mix, and it is
    // the wall-clock gap that decides whether the handle appears to jump.
    LaunchedEffect(positionMs, durationMs, pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        if (durationMs > 0 && abs(positionMs - (target * durationMs).toLong()) < SEEK_SETTLE_TOLERANCE_MS) {
            pendingSeek = null
        }
    }
    LaunchedEffect(pendingSeek) {
        if (pendingSeek == null) return@LaunchedEffect
        delay(SEEK_SETTLE_TIMEOUT_MS)
        pendingSeek = null
    }
    LaunchedEffect(song.videoId) { pendingSeek = null }

    // Signature Apple Music touch: the sleeve shrinks back while paused.
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "artScale",
    )

    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    val scope = rememberCoroutineScope()
    // Animatable rather than plain state: a hardware volume step is a jump of
    // 1/15th of the bar, which reads as a stutter unless it's tweened.
    val volume = remember {
        val initialStream = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / maxVolume
        Animatable(initialStream.coerceIn(0f, 1f))
    }
    var volumeDragging by remember { mutableStateOf(false) }
    var lastUserVolumeSetMs by remember { mutableStateOf(0L) }
    var systemVolume by remember { mutableFloatStateOf(volume.value) }
    var lastSetSysVolume by remember { mutableIntStateOf((volume.value * maxVolume).roundToInt()) }
    var showVolumePercent by remember { mutableStateOf(false) }
    var volumeHideJob by remember { mutableStateOf<Job?>(null) }
    var isFirstVolumeLaunch by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        com.music.dhvani.playback.eq.EqualizerManager.setLoudnessEnabled(false)
        com.music.dhvani.playback.eq.EqualizerManager.setLoudnessBoostMb(0)
    }

    // Glide to the level the system reports, but never fight the finger — a
    // drag writes the stream, which calls straight back through here.
    LaunchedEffect(systemVolume) {
        if (isFirstVolumeLaunch) {
            isFirstVolumeLaunch = false
            return@LaunchedEffect
        }
        if (!volumeDragging && android.os.SystemClock.elapsedRealtime() - lastUserVolumeSetMs > 600L) {
            showVolumePercent = true
            volumeHideJob?.cancel()
            volumeHideJob = scope.launch {
                delay(1500)
                showVolumePercent = false
            }
            volume.animateTo(systemVolume.coerceIn(0f, 1f), tween(durationMillis = 220, easing = FastOutSlowInEasing))
        }
    }

    // Hardware volume keys and the system panel change the stream behind our
    // back — watch Settings for changes so the bar tracks them live.
    DisposableEffect(audioManager) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: return
                systemVolume = (current.toFloat() / maxVolume).coerceIn(0f, 1f)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    // 0 = the ordinary square sleeve, 1 = the artwork as a full-bleed banner.
    // Both states collapse the header, but the banner only ever shows over a
    // settled player: opening the queue or the lyrics hands the sleeve back its
    // card first.
    // How collapsed the sleeve is, whichever surface asked for it.
    //
    // This used to read `if (lyricsOpen) 1f else queueProgress`, which gave the
    // queue a 420ms ease and the lyrics nothing at all: opening them snapped
    // the sleeve to a thumbnail in a single frame while [heroT] — reading off
    // this same value — went on fading the banner out over the full 420. One
    // half of the artwork jumped, the other half glided after it, and the pair
    // read as a stutter rather than as either. One animation, both surfaces.
    val p by animateFloatAsState(
        targetValue = if (lyricsOpen || queueOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "sleeveCollapse",
    )
    val fullBleedArt by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val spotifyCanvasStyle by AppSettings.spotifyCanvasStyle.collectAsStateWithLifecycle()
    val appleMusicCanvasStyle by AppSettings.appleMusicCanvasStyle.collectAsStateWithLifecycle()
    val tidalCanvasStyle by AppSettings.tidalCanvasStyle.collectAsStateWithLifecycle()
    val communityCanvasStyle by AppSettings.communityCanvasStyle.collectAsStateWithLifecycle()

    val fillsWindow = docked || playerFillsWindow(windowWidth)
    val activeCanvasStyle = when (canvasArtwork?.source) {
        CanvasSource.SPOTIFY -> spotifyCanvasStyle
        CanvasSource.APPLE_MUSIC -> appleMusicCanvasStyle
        CanvasSource.TIDAL -> tidalCanvasStyle
        CanvasSource.COMMUNITY -> communityCanvasStyle
        null -> CanvasStyle.FULL_SCREEN
    }
    val isFullScreenCanvas = fillsWindow && canvasArtwork != null && activeCanvasStyle == CanvasStyle.FULL_SCREEN
    val isBannerCanvas = fillsWindow && canvasArtwork != null && activeCanvasStyle == CanvasStyle.HALF_SCREEN
    val isCardCanvas = canvasArtwork != null && (activeCanvasStyle == CanvasStyle.SQUARE_CARD || !fillsWindow)
    val showCanvasVideo = isVideoActive && canvasArtwork != null

    // Full-bleed is a phone idiom, and a docked pane is a phone's width — so it
    // is asked of the player's own width rather than of the window's. Asking the
    // window is what left the pane with a square sleeve floating in a field of
    // backdrop: the window is wide, but the player in it never is.
    //
    // What the width has to rule out is a player running a foot wider than the
    // column of controls under it — edge to edge meaning "a picture, and
    // separately some controls" rather than "the artwork *is* the player". A pane
    // cannot do that; only the band between phone-width and dockable can, and
    // that is the band [fullBleedArtworkAvailable] excludes.
    val heroMode = fullBleedArt && fillsWindow
    // Whether there's a still image to blow out — a placeholder tile is a card
    // or it is nothing, and going full-bleed with one would just tint the top
    // third of the screen.
    //
    // Keyed on the artwork rather than on the track, because that is what it
    // actually describes and because only Coil can set it back to true. Two
    // tracks off one album share a cover, so skipping between them leaves the
    // request below byte-identical: the painter keeps the Success it already
    // had and never re-emits, so the `onState` that is the sole writer here
    // never fires again. Keyed on the track this reset to false and stayed
    // there, which pinned the sleeve fully opaque (see the alpha it feeds) on
    // top of an equally opaque banner — the same cover drawn twice, card and
    // full-bleed at once. Keyed on the cover there is nothing to reset: the
    // bitmap really is still loaded, so the state stays true and the two
    // layers go on trading places as they should.
    var artLoaded by remember(song.artworkAt(ART_PX)) { mutableStateOf(false) }
    // Sticky, unlike [artLoaded]: the banner is the shape of the player rather
    // than a property of the track in it. Waiting on each new cover would
    // collapse the banner into a card and blow it back out on every skip —
    // twice the length of the whole screen's worth of movement for a change the
    // artwork itself already announces. The frame stays; the cover arrives in
    // it, fading in as Coil fades in everywhere else.
    //
    // Latched off the clip as well as the still art, for a cover that never
    // arrives at all and leaves the banner standing on the clip alone: the clip
    // gives its frame up and takes it back every time the app leaves the screen,
    // and a banner that answered only to that would collapse behind the user's
    // back and blow itself out again in front of them on the way in.
    var heroSettled by remember { mutableStateOf(false) }
    LaunchedEffect(artLoaded, canvasRendered) {
        if (artLoaded || canvasRendered) heroSettled = true
    }
    // The clip that gets the banner, if any. Hoisted because the still frame
    // underneath keys its handover on exactly what is mounted here: both are
    // decided in the same composition pass, so opening the queue or the lyrics —
    // which takes the clip away — brings the still frame back in the very frame
    // the clip goes, instead of a frame later with the sleeve behind it still

    // is something to blow out. The collapse is deliberately *not* part of this
    // — see [heroVisible].
    val bannerTarget = when {
        heroMode -> canvasRendered || artLoaded || heroSettled
        showCanvasVideo && isBannerCanvas -> canvasRendered
        else -> false
    }
    val heroT by animateFloatAsState(
        targetValue = if (bannerTarget) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "heroCanvas",
    )

    /**
     * How much of the banner is actually on screen: its own fade, dissolved by
     * the collapse rather than after it.
     *
     * The collapse used to be a threshold on this animation's *target* — the
     * banner was told to go once [p] passed a half. That chained two 420ms
     * animations end to end when they should have been the same one: for the
     * first half of the collapse the banner sat at full size and full opacity
     * with nothing appearing to move, since the card shrinking behind it is
     * transparent while the banner is up; then the card finished collapsing and
     * a full-screen banner cross-dissolved into a finished thumbnail. Two sizes
     * of the same artwork on screen at once, which is what made every trip in
     * and out of the lyrics look wrong.
     *
     * Multiplied by the collapse instead, the banner goes as the card shrinks:
     * one movement, and the card is fading in the whole way down.
     */
    val heroVisible = heroT * (1f - p)
    // How tall that banner is, worked out down in the layout where the sleeve's
    // own geometry is known. Zero until the first measure, which is fine: there
    // is nothing to show that early either.
    var heroHeight by remember { mutableStateOf(0.dp) }
    var stillBottomDp by remember { mutableStateOf(0.dp) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // What sits between the status bar and the artwork: the drag strip in a
    // sheet, plain padding in a pane. Read in three places — the strip itself,
    // the scrim drawn over it and the banner's own height — which all have to
    // agree or the artwork and the credits under it move.
    val topStrip = if (docked) DOCKED_TOP_PAD else DISMISS_STRIP_HEIGHT

    // The band of the player a vertical drag belongs to rather than to whatever
    // is under it: from the top of the artwork to the bottom of the credits, in
    // root coordinates. Everything in between is one block — the full sleeve
    // with the title and artist beneath it — and a drag on it closes the player
    // downwards and opens the queue upwards.
    //
    // Read off the layout rather than recomputed, so it stays the block's own
    // shape whatever the screen: a height-bound sleeve on a tablet, a full-bleed
    // banner on a phone.
    //
    // Only ever the *expanded* block, though. Once a panel is up the band is not
    // this pair at all but the header, worked out from the state instead — see
    // the gesture below. The two edges do travel with the sleeve as it collapses,
    // which reads like the band could simply follow them the whole way, and that
    // is exactly what went wrong: the sleeve takes [QUEUE_TRAVEL_MS] to get
    // there, and for that whole half second the queue was already listed and
    // scrollable underneath a band still lying across it. A drag on a row came
    // out as the player closing.
    //
    // Bare numbers rather than a rect: the band runs the full width of the
    // player either way, and on a height-bound sleeve the bare backdrop down
    // each side of it should close the player too — it is part of the same
    // gesture, and a hole there would be a strip the finger mysteriously
    // slides off.
    //
    // Both start at zero, which is a band with no height and so no hole at all
    // until the first layout pass. There is nothing on screen to drag then
    // either.
    var dismissBandTop by remember { mutableFloatStateOf(0f) }
    var dismissBandBottom by remember { mutableFloatStateOf(0f) }
    // The suppressing Column's own coordinates, to put a pointer's local
    // position into the same space as the two edges above.
    var dismissBandSpace by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val f = sheetFraction
                alpha = if (docked) 1f else f.coerceIn(0f, 1f)
            }
    ) {
        val playerTheme by AppSettings.playerTheme.collectAsStateWithLifecycle()
        val artworkMesh = rememberArtworkMesh(song.artworkAt(ART_PX))
        val fullArtworkBlur = if (playerTheme == PlayerTheme.SIMPLE || (playerTheme == PlayerTheme.DEFAULT && (lyricsOpen || queueOpen))) {
            rememberFullArtworkBlurImage(song.artworkAt(ART_PX))
        } else {
            null
        }

        val fullArtworkBackdropAlpha by animateFloatAsState(
            targetValue = if ((playerTheme == PlayerTheme.DEFAULT && (lyricsOpen || queueOpen)) || playerTheme == PlayerTheme.SIMPLE) 1f else 0f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "fullArtworkBackdropAlpha",
        )

        when (playerTheme) {
            PlayerTheme.DEFAULT -> {
                ArtworkMeshBackdrop(
                    mesh = artworkMesh,
                    seam = { if (lyricsOpen || queueOpen) 0.dp else stillBottomDp },
                    modifier = Modifier.fillMaxSize(),
                    fallback = meshColors.colors.firstOrNull() ?: Color(0xFF201A18),
                )
                if (fullArtworkBackdropAlpha > 0.001f) {
                    FullArtworkBackdrop(
                        image = fullArtworkBlur,
                        fallback = meshColors.colors.firstOrNull() ?: Color(0xFF181818),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = fullArtworkBackdropAlpha },
                    )
                }
            }
            PlayerTheme.LEGACY -> {
                MeshGradientBackground(palette = meshColors, trackKey = song.videoId)
            }
            PlayerTheme.SIMPLE -> {
                FullArtworkBackdrop(
                    image = fullArtworkBlur,
                    fallback = meshColors.colors.firstOrNull() ?: Color(0xFF181818),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }


        val ambientPosterAlpha by animateFloatAsState(
            targetValue = if (showCanvasVideo && canvasRendered && isFullScreenCanvas) 0f else 0.55f,
            animationSpec = tween(durationMillis = 400),
            label = "ambientPosterAlpha",
        )
        val ambientScrimAlpha by animateFloatAsState(
            targetValue = if (showCanvasVideo && canvasRendered && isFullScreenCanvas) 0f else 0.25f,
            animationSpec = tween(durationMillis = 400),
            label = "ambientScrimAlpha",
        )

        val playerBackgroundStyle by AppSettings.playerBackgroundStyle.collectAsStateWithLifecycle()

        // Background styling according to user setting (Blur, Gradient, or Default theme wash)
        when (playerBackgroundStyle) {
            PlayerBackgroundStyle.BLUR -> {
                if (ambientPosterAlpha > 0.001f && !reduceDynamicBlur && playerTheme != PlayerTheme.SIMPLE) {
                    val styleBlur = rememberFullArtworkBlurImage(song.artworkAt(ART_PX))
                    FullArtworkBackdrop(
                        image = styleBlur,
                        fallback = Color.Transparent,
                        scrimAlpha = 0f,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = ambientPosterAlpha },
                    )
                }
            }
            PlayerBackgroundStyle.GRADIENT -> {
                if (ambientPosterAlpha > 0.001f) {
                    val gradientColors = remember(meshColors) {
                        if (meshColors.colors.isNotEmpty()) {
                            listOf(
                                meshColors.colors[0].copy(alpha = 0.85f),
                                meshColors.colors.getOrElse(1) { meshColors.colors[0] }.copy(alpha = 0.5f),
                                Color(0xFF0F1115),
                            )
                        } else {
                            listOf(
                                Color(0xFF3A1C71).copy(alpha = 0.85f),
                                Color(0xFF2B5876).copy(alpha = 0.5f),
                                Color(0xFF0F1115),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(gradientColors)),
                    )
                }
            }
            PlayerBackgroundStyle.DEFAULT -> {
                // Follows standard clean theme background
            }
        }

        // Frosted dark overlay scrim to keep all lyrics, seekers and controls crystal clear
        if (ambientScrimAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = ambientScrimAlpha)),
            )
        }

        // Full-screen edge-to-edge video artwork (Spotify, or any source configured to Full Screen)
        if (isFullScreenCanvas && p < 0.5f) {
            key(canvasArtwork?.url) {
                CanvasArtworkPlayer(
                    artwork = canvasArtwork!!,
                    isPlaying = isPlaying,
                    isActive = isVideoActive,
                    applyBottomGradientMask = false,
                    onFirstFrameRendered = { canvasRendered = true },
                    onRenderedChanged = { canvasRendered = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (isVideoActive) (1f - p) else 0f
                        },
                )
            }
        }

        // Full-bleed banner video (matches Cover mode)
        if (isBannerCanvas && heroHeight > 0.dp && (p < 0.5f || heroVisible > 0.001f)) {
            key(canvasArtwork?.url) {
                CanvasArtworkPlayer(
                    artwork = canvasArtwork!!,
                    isPlaying = isPlaying,
                    isActive = isVideoActive,
                    applyBottomGradientMask = false,
                    fadeFraction = HERO_FADE_FRACTION,
                    onFirstFrameRendered = { canvasRendered = true },
                    onRenderedChanged = { canvasRendered = it },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(heroHeight)
                        .graphicsLayer {
                            alpha = if (isVideoActive) heroVisible else 0f
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = size.height * (1f - HERO_FADE_FRACTION),
                                    endY = size.height,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
        }

        // Cinematic gradient overlays for pristine UI contrast over full-screen video
        val canvasControlsScrimAlpha by animateFloatAsState(
            targetValue = if (showCanvasVideo && canvasRendered && isFullScreenCanvas) (1f - p) else 0f,
            animationSpec = tween(durationMillis = 350),
            label = "canvasControlsScrimAlpha",
        )
        if (canvasControlsScrimAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.65f)
                    .graphicsLayer {
                        alpha = canvasControlsScrimAlpha
                    }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.90f),
                            ),
                        ),
                    ),
            )
        }

        // Top status bar scrim for clock, network icons, and top pill toggles
        val topScrimAlpha = if (showCanvasVideo && canvasRendered) 1f else heroVisible
        if (topScrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(statusBarTop + topStrip + 42.dp)
                    .graphicsLayer {
                        alpha = topScrimAlpha
                    }
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        // The still artwork banner when in Cover mode
        if (heroHeight > 0.dp && (!showCanvasVideo || !canvasRendered)) {
            if (heroMode && (p < 0.5f || heroVisible > 0.001f)) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(song.artworkAt(ART_PX))
                        .size(ART_PX)
                        .crossfade(300)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onState = { if (it is AsyncImagePainter.State.Success) artLoaded = true },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(heroHeight)
                        .graphicsLayer {
                            alpha = heroVisible
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = size.height * (1f - HERO_FADE_FRACTION),
                                    endY = size.height,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .then(
                    if (swipeThumbnail) {
                        Modifier.pointerInput(swipeThumbnail, swipeThreshold) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onDragCancel = { swipeOffset = 0f },
                                onDragEnd = {
                                    when {
                                        total <= -swipeThreshold && hasNext -> {
                                            haptics.play(Haptic.SkipNext)
                                            onNext()
                                        }
                                        total >= swipeThreshold && hasPrevious -> {
                                            haptics.play(Haptic.SkipPrevious)
                                            onPrevious()
                                        }
                                    }
                                    swipeOffset = 0f
                                },
                                onHorizontalDrag = { _, delta ->
                                    total += delta
                                    swipeOffset = total * 0.35f
                                },
                            )
                        }
                    } else Modifier
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The only strip that passes drags through to the sheet, so the
            // player closes from the handle and the space around it — not from
            // a stray downward swipe on the artwork or the controls. Docked
            // there is no sheet to pass anything to, so all that is left of it
            // is the room it kept above the artwork.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topStrip),
                contentAlignment = Alignment.Center,
            ) {
                if (p > 0.3f || lyricsOpen || queueOpen) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(24.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (lyricsFullScreen) {
                                    lyricsFullScreen = false
                                    onLyricsInteraction()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f)),
                        )
                    }
                } else {
                    CanvasTopPillToggle(
                        currentMode = playerViewMode,
                        onModeSelected = { mode ->
                            playerViewMode = mode
                        },
                        hasVideo = canvasArtwork != null,
                        currentSource = canvasArtwork?.source,
                        availableSourcesCount = availableCanvases.size,
                        onOpenSourcePicker = {
                            showCanvasSourceSheet = true
                        },
                        isLoading = canvasLoading,
                        onShowNotice = { msg ->
                            canvasNoticeMessage = msg
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = canvasNoticeMessage != null,
                enter = fadeIn(animationSpec = tween(220)) + slideInVertically(
                    animationSpec = tween(220),
                    initialOffsetY = { -it / 2 },
                ),
                exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(
                    animationSpec = tween(180),
                    targetOffsetY = { -it / 2 },
                ),
            ) {
                canvasNoticeMessage?.let { msg ->
                    CanvasNotificationPill(
                        message = msg,
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // Swallow vertical drags before the sheet can read them as
                    // "dismiss me". Children that scroll consume first, so the
                    // lists are unaffected. This sits outside the side padding
                    // on purpose: inside it, the two gutters were left as bare
                    // sheet, and a swipe that strayed into one closed the whole
                    // player instead of scrolling the lyrics or the queue.
                    //
                    // With one hole in it, and where that hole is depends on
                    // which screen of the player is up:
                    //
                    //  * The main player — the artwork-and-credits block. Down is
                    //    left unconsumed for the sheet to dismiss with, so the
                    //    player closes from the picture as well as from the
                    //    handle; up is taken here and drags the queue in.
                    //  * The queue or the lyrics — the header those panels sit
                    //    below, and nothing else. Down closes the player, up does
                    //    nothing: there is no sleeve left to pull away from.
                    //
                    // The header is worked out from the state rather than read
                    // off the sleeve, which is the whole point of doing it here:
                    // the sleeve is still on its way for [QUEUE_TRAVEL_MS] after
                    // the queue opens, and a hole that waited for it spent that
                    // half second lying across a list the finger was already
                    // scrolling.
                    .onGloballyPositioned { dismissBandSpace = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            // Unconsumed on purpose, as the blanket version was:
                            // the collapsed sleeve's own clickable — the way back
                            // out of the queue — has taken the press by the time
                            // an ancestor sees it.
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val space = dismissBandSpace
                            val y = space?.localToRoot(down.position)?.y
                                ?: down.position.y
                            // A panel is up from the moment it is asked for to
                            // the moment the sleeve has finished growing back —
                            // never mind where the sleeve is in between.
                            val panelUp = queueOpen || lyricsOpen ||
                                queueSlide.floatValue > 0.01f
                            val bandTop: Float
                            val bandBottom: Float
                            if (panelUp) {
                                bandTop = space?.positionInRoot()?.y ?: 0f
                                bandBottom = bandTop +
                                    (ART_BOX_TOP_PAD + HEADER_HEIGHT).toPx()
                            } else {
                                bandTop = dismissBandTop
                                bandBottom = dismissBandBottom
                            }
                            if (y >= bandTop && y <= bandBottom) {
                                if (!panelUp) {
                                    dragQueueIn(
                                        down = down,
                                        travel = bandBottom - bandTop -
                                            HEADER_HEIGHT.toPx(),
                                        slide = queueSlide,
                                        onHold = { queueDragging = it },
                                        onSettle = { open ->
                                            if (open != queueOpen) {
                                                haptics.play(
                                                    if (open) Haptic.Expand else Haptic.Tap,
                                                )
                                                queueOpen = open
                                                if (!open) {
                                                    queueFullScreen = false
                                                }
                                            }
                                            queueReleased++
                                        },
                                    )
                                }
                                return@awaitEachGesture
                            }
                            // What detectVerticalDragGestures does, minus the
                            // callbacks: cross the slop, then hold the gesture
                            // to the end so nothing downstream of the first
                            // event reaches the sheet either.
                            val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                            }
                            if (drag != null) verticalDrag(drag.id) { it.consume() }
                        }
                    }
                    .padding(horizontal = PLAYER_GUTTER),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            // ---- Top and centre: artwork, then the credits ----
            // Everything that changes between the artwork and the queue lives
            // in this one weighted box, so the controls below it never move.
            // Read up here rather than down by the scrubber: the stats-for-nerds
            // line now lives inside the sleeve itself, so the art Box below
            // needs these before the seek bar does.
            val showNerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
            val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
            // Hoisted alongside the other two rather than read where it is drawn:
            // the stats block is inside a condition that flips as the sleeve
            // collapses, and re-subscribing to a flow on every frame of that
            // collapse is a waste of a subscription.
            val smartFadeRaw by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
            val automixModelStatus by com.music.dhvani.playback.smart.AutomixModels.status.collectAsStateWithLifecycle()
            val smartFadeOn = smartFadeRaw && automixModelStatus is com.music.dhvani.playback.smart.AutomixModels.Status.Ready
            val smartAnalysis by AppSettings.smartAnalysis.collectAsStateWithLifecycle()
            val hidePlayerThumbnail by AppSettings.hidePlayerThumbnail.collectAsStateWithLifecycle()
            val cropAlbumArt by AppSettings.cropAlbumArt.collectAsStateWithLifecycle()
            // Height the artwork block below turns out not to need, spent by the
            // controls at the foot of the screen. Filled in from inside the box,
            // where the sleeve's real size is known; see [lastControlSpread].
            var controlSpread by remember { mutableStateOf(lastControlSpread) }
            var showQualityInfoDialog by remember { mutableStateOf(false) }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = PLAYER_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(top = ART_BOX_TOP_PAD, bottom = 18.dp),
            ) {
                // The height this box would have if the controls at the foot of
                // the screen were at their natural size. They aren't: they are
                // holding [controlSpread] of extra gap, which came out of here,
                // so adding it back cancels the only thing down there that
                // depends on what is decided up here.
                //
                // The sleeve and the slack below are both worked out from this
                // rather than from the box as it actually stands, and that is
                // what keeps the hand-off from creeping. Measured off the real
                // height, granting the gaps 20dp came back as a box 20dp
                // shorter and read as a *further* 20dp going spare — so any
                // moment the controls were briefly shorter than usual (a track
                // change, where the lyric strip drops back to its loading line,
                // or coming back from the lyrics panel, where the strip is
                // rebuilt from scratch) was pocketed for good. The gaps
                // ratcheted open a little at a time and the sleeve paid for it.
                val roomy = maxHeight + if (lyricsOpen || queueOpen) 0.dp else controlSpread
                // The sleeve is square, so it is bounded by whichever of the
                // two axes runs out first: the player's width on a phone, or —
                // on a tablet, where there is width to spare — the height left
                // over once the credits row and the gap above it have had
                // theirs. Sizing it off the width alone is what pushed the
                // credits down across the scrubber on anything but a phone.
                val wantArt = minOf(maxWidth, roomy - ART_TITLE_GAP - HEADER_HEIGHT)
                // Held to what the box has actually got, for the single frame it
                // takes the gaps below to catch up with a change in their own
                // height: a sleeve a few dp under for one frame is a better
                // failure than a credits row overhanging the lyric strip.
                val fullArt = minOf(wantArt, maxHeight - ART_TITLE_GAP - HEADER_HEIGHT)
                    .coerceAtLeast(THUMB_SIZE)
                // What's left over once the sleeve, the gap and the credits have
                // had theirs. A few dp on a phone; the better part of a
                // centimetre on anything taller, and since the group is centred,
                // half of it used to land between the credits and the lyric strip
                // as one wide hole in the middle of the controls.
                val slack = (roomy - wantArt - ART_TITLE_GAP - HEADER_HEIGHT)
                    .coerceAtLeast(0.dp)
                // Handed to the two gaps around the transport row instead, which
                // is where a tall screen should be doing its breathing.
                //
                // Assigned, not added to: [slack] is stated in terms the spread
                // cannot move, so this is the whole answer in one step, and it
                // gives the room back just as readily when the controls grow
                // into it again.
                //
                // Left alone while the lyrics panel is up: the spacers it feeds
                // aren't in the tree then, so there would be nothing to apply it.
                //
                // Granted in whole even pixels, and only when it actually moves.
                // This is a measurement feeding the layout it was measured from,
                // and [roomy] cancels that by adding the grant back — but only if
                // this pass's [maxHeight] already reflects the grant about to be
                // written, which needs the Column above to have re-measured the
                // controls at that grant already. It doesn't always have: on some
                // aspect ratios (a phone-shaped sheet as readily as a docked pane)
                // the cancellation lands a pass late, the grant overshoots, the
                // next pass corrects past it the other way, and the two chase
                // each other through the same handful of values forever instead
                // of settling — a full-amplitude standing oscillation, not the
                // single-pixel shiver this rounding alone was built to absorb.
                // See [granted] below for the fix.
                if (!lyricsOpen) {
                    val target = with(density) {
                        val half = slack
                            .coerceAtMost(CONTROL_GAP_SPREAD_MAX * 2)
                            .toPx()
                            .div(2f)
                            .roundToInt()
                        (half * 2).toDp()
                    }
                    // Stepped towards [target] rather than jumped there in one
                    // grant, so a late cancellation (see above) decays instead of
                    // standing: still one pass to settle when the cancellation
                    // does land on time, and a fast-converging approach rather
                    // than a full-amplitude swing on the passes where it doesn't.
                    val granted = with(density) {
                        val steppedPx = (controlSpread.toPx() +
                            (target.toPx() - controlSpread.toPx()) * 0.4f)
                            .roundToInt()
                        steppedPx.toDp()
                    }
                    if (granted != controlSpread) {
                        SideEffect {
                            controlSpread = granted
                            lastControlSpread = granted
                        }
                    }
                }
                // Artwork and the title row travel together as one block, so
                // the pair sits centred while the queue is closed — in whatever
                // the controls couldn't take, which on all but the tallest
                // screens is nothing.
                val groupTop = (maxHeight - fullArt - ART_TITLE_GAP - HEADER_HEIGHT)
                    .coerceAtLeast(0.dp) / 2
                val artSize = lerp(fullArt, THUMB_SIZE, p)
                val artTop = lerp(groupTop, 0.dp, p)
                // Expanded and height-bound, the sleeve is narrower than the
                // player and has to be centred in it; collapsed, it belongs
                // hard against the left edge with the credits beside it.
                val artStart = lerp((maxWidth - fullArt) / 2, 0.dp, p)
                val titleTop = lerp(groupTop + fullArt + ART_TITLE_GAP, 0.dp, p)
                val titleStart = lerp(0.dp, THUMB_SIZE + 12.dp, p)

                // How far down the *screen* the sleeve's bottom edge sits, which
                // is where the full-bleed banner has to stop for the credits
                // below it not to move when it appears. Everything between the
                // screen's top and this box's own top is fixed padding, so it
                // can simply be added back up rather than measured.
                val bannerBottom = statusBarTop + topStrip + ART_BOX_TOP_PAD +
                    groupTop + fullArt + ART_TITLE_GAP / 2
                // Guarded, like the spread above: this runs on every pass, and a
                // state write from inside a layout is a recomposition asked for
                // from inside a layout. Writing the same answer back costs a
                // comparison here and a whole frame if it is left to the snapshot
                // to notice.
                if (bannerBottom != heroHeight) {
                    SideEffect { heroHeight = bannerBottom }
                }
                val stillBottom = statusBarTop + topStrip + ART_BOX_TOP_PAD + groupTop + fullArt
                if (stillBottom != stillBottomDp) {
                    SideEffect { stillBottomDp = stillBottom }
                }

                // Empty state lives on this Box, not the AsyncImage: a
                // background *and* a painter both trying to fill the same
                // clipped shape is what read as two overlapping squares
                // whenever there was nothing to paint. One layer, one square.
                // [artLoaded] is hoisted to the screen, where the banner needs
                // it too.
                Box(
                    modifier = Modifier
                        // The lambda overload deliberately: the Dp one reads
                        // its arguments at composition, so an animated offset
                        // recomposes and re-measures this Box — cover, clip and
                        // all — once per frame. Read at placement instead, the
                        // same movement costs a placement pass.
                        .let { mod ->
                            val dock = LocalPlayerDock.current
                            DisposableEffect(dock) {
                                dock?.attached = true
                                onDispose { dock?.attached = false }
                            }
                            if (dock != null) {
                                mod.graphicsLayer {
                                    val t = dock.openFraction()
                                    val mini = dock.miniArtOnScreen()
                                    if (t < 1f && mini != null && size.width > 0f && size.height > 0f) {
                                        val targetCenterX = artStart.toPx() + size.width / 2f
                                        val targetCenterY = artTop.toPx() + size.height / 2f
                                        val miniCenterX = mini.center.x
                                        val miniCenterY = mini.center.y
                                        val sX = mini.width / size.width
                                        val sY = mini.height / size.height
                                        val s = sX + (1f - sX) * t
                                        val sYVal = sY + (1f - sY) * t
                                        scaleX = s
                                        scaleY = sYVal
                                        translationX = (miniCenterX - targetCenterX) * (1f - t)
                                        translationY = (miniCenterY - targetCenterY) * (1f - t)
                                    }
                                }
                            } else mod
                        }
                        .offset { IntOffset(artStart.roundToPx(), artTop.roundToPx()) }
                        .size(if (hidePlayerThumbnail) 0.dp else artSize)
                        // Where the dismiss band starts. Read here, above the
                        // paused shrink below, so the band covers the sleeve's
                        // slot rather than the 86% of it that is drawn while
                        // paused — the ring of backdrop the shrink opens up is
                        // still the artwork as far as a finger is concerned, and
                        // a band that breathed with the shrink would hand it
                        // back and forth on every play and pause.
                        .onGloballyPositioned { dismissBandTop = it.boundsInRoot().top }
                        .graphicsLayer {
                            // The paused shrink and the swipe nudge only make
                            // sense on the full sleeve.
                            val idle = artScale + (1f - artScale) * p
                            val f = if (docked) 1f else sheetFraction.coerceIn(0f, 1f)
                            val dockScale = androidx.compose.ui.util.lerp(0.28f, 1f, f)
                            scaleX = idle * dockScale
                            scaleY = idle * dockScale
                            translationX = swipeSettle * (1f - p) - (1f - f) * (maxWidth.toPx() * 0.32f)
                            translationY = (1f - f) * (maxHeight.toPx() * 0.42f)
                            if (hidePlayerThumbnail) alpha = 0f
                        }
                        // Collapsed, the sleeve is the way back: tapping the
                        // thumbnail puts the queue or the lyrics away again.
                        .then(
                            if (queueOpen || lyricsOpen) {
                                Modifier.clickable {
                                    queueOpen = false
                                    queueFullScreen = false
                                    lyricsOpen = false
                                    lyricsFullScreen = false
                                }
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // The sleeve proper. Separated from the box around it so
                    // the banner can dissolve the card — shadow, corners, tile
                    // and all — without taking the stats line with it.
                    //
                    // Held fully opaque until this track's own art is in,
                    // regardless of [heroT]: the banner is sticky across skips
                    // by design (see [heroSettled]), but its still image is not
                    // — a new track's cover has to come from somewhere while
                    // the banner waits on Coil, and the sleeve underneath,
                    // with its loading icon, is that somewhere. Once
                    // [artLoaded] catches up the two are showing the same
                    // bitmap, so hiding one behind the other is invisible.
                    val sleeveAlpha = when {
                        isVideoActive && isCardCanvas -> 1f
                        isVideoActive && canvasRendered && isBannerCanvas -> (1f - heroVisible).coerceIn(0f, 1f)
                        isVideoActive && canvasRendered && isFullScreenCanvas -> p.coerceIn(0f, 1f)
                        heroMode -> p.coerceIn(0f, 1f)
                        artLoaded -> (1f - heroVisible).coerceIn(0f, 1f)
                        else -> if (heroMode) 0f else 1f
                    }

                    val sleeveElevation = when {
                        sleeveAlpha <= 0.005f -> 0.dp
                        !artLoaded -> 0.dp
                        isVideoActive && !isCardCanvas -> 0.dp
                        heroMode -> lerp(14.dp, 6.dp, p) * sleeveAlpha
                        else -> lerp(14.dp, 6.dp, p) * sleeveAlpha
                    }

                    if (sleeveAlpha > 0.001f || !heroMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = sleeveAlpha
                                }
                                .then(
                                    if (sleeveElevation > 0.dp) {
                                        Modifier.shadow(
                                            elevation = sleeveElevation,
                                            shape = RoundedCornerShape(lerp(10.dp, 7.dp, p)),
                                        )
                                    } else Modifier
                                )
                                .clip(RoundedCornerShape(lerp(10.dp, 7.dp, p)))
                                .then(
                                    if (sleeveAlpha > 0.01f) {
                                        Modifier.background(Color.Black.copy(alpha = 0.18f * sleeveAlpha))
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!artLoaded) {
                                Icon(
                                    imageVector = DhvaniIcons.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.35f * sleeveAlpha),
                                    modifier = Modifier.size(lerp(40.dp, 20.dp, p)),
                                )
                            }
                            AsyncImage(
                                // Decode at the sleeve's *expanded* size, always.
                                // Coil otherwise sizes the decode to however large
                                // this is when the request goes out — and changing
                                // track from the queue does that while the sleeve is
                                // collapsed to a thumbnail, leaving a thumbnail-sized
                                // bitmap to be blown back up when the queue closes.
                                // Skipping tracks with the transport keeps it sharp
                                // only because the sleeve happens to be full size at
                                // that moment.
                                //
                                // Asked for at the source's own size rather than the
                                // sleeve's: it is the same request the full-bleed
                                // banner makes, and the banner is taller than the
                                // sleeve is wide. One ask, one decode, one bitmap for
                                // both — and nothing to upscale when the two swap.
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(song.artworkAt(ART_PX))
                                    .size(ART_PX)
                                    .crossfade(300)
                                    .build(),
                                contentDescription = null,
                                // Video thumbnails are 16:9; letterboxing them inside
                                // the square sleeve looks like a broken frame.
                                contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                                onState = { artLoaded = it is AsyncImagePainter.State.Success },
                                modifier = Modifier.fillMaxSize(),
                            )

                            // Where the clip plays when it can't have the banner:
                            // inside the same clip as the still art
                            if (isCardCanvas && canvasArtwork != null) {
                                key(canvasArtwork?.url) {
                                    CanvasArtworkPlayer(
                                        artwork = canvasArtwork!!,
                                        isPlaying = isPlaying,
                                        isActive = isVideoActive,
                                        applyBottomGradientMask = false,
                                        onFirstFrameRendered = { canvasRendered = true },
                                        onRenderedChanged = { canvasRendered = it },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    // Measured stats, pinned to the sleeve's own bottom-centre
                    // rather than squeezed under the seek bar with the
                    // "Lossless" badge — the badge is a claim, this is the
                    // evidence, and the two no longer swap for each other on a
                    // tap. Fades out with the sleeve as it collapses to a
                    // thumbnail, where there's no room to read it anyway.
                    if (showNerdStats && p < 0.5f) {
                        // A plain white line reads fine over the usual dark
                        // tile, but a light stretch of an animated cover — sky,
                        // snow, a pale sleeve — washes it out entirely. The
                        // shadow costs nothing on a dark background and is what
                        // keeps it legible on a bright one.
                        val nerdStyle = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            letterSpacing = (-0.1).sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.55f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f,
                            ),
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .graphicsLayer { alpha = 1f - p * 2f },
                        ) {
                            nerdStats?.describe()?.let { stats ->
                                Text(
                                    text = stats,
                                    style = nerdStyle,
                                    color = Color.White.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 2000,
                                        repeatDelayMillis = 1500,
                                        velocity = 28.dp,
                                    ),
                                )
                            }
                            // Only when Automix is actually switched on:
                            // otherwise this would report on analysis nothing is
                            // going to use, which is noise rather than a stat.
                            val nerdSongTransitions by AppSettings.songTransitionsEnabled.collectAsStateWithLifecycle()
                            val nerdTransitionStyle by AppSettings.transitionStyle.collectAsStateWithLifecycle()
                            if (smartFadeOn || (nerdSongTransitions && nerdTransitionStyle == AppSettings.TransitionStyle.CROSSFADE)) {
                                val automixDetail by AppSettings.automixDetail.collectAsStateWithLifecycle()
                                val nerdMixing by AppSettings.smartMixInProgress.collectAsStateWithLifecycle()
                                val planDetails = automixDetail ?: smartAnalysis.livePlanDetails
                                val nerdCrossfadeSec by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
                                val crossfadeMs = nerdCrossfadeSec * 1000L
                                val posMs = LocalPlaybackPositionMs.current()
                                val remainingMs = (durationMs - posMs).coerceAtLeast(0L)
                                val automixText = when {
                                    nerdTransitionStyle == AppSettings.TransitionStyle.CROSSFADE -> {
                                        if (nerdMixing || (durationMs > 0L && remainingMs <= crossfadeMs)) {
                                            "Crossfade • crossfading now • ${nerdCrossfadeSec}s"
                                        } else if (durationMs > 0L) {
                                            val inSec = ((remainingMs - crossfadeMs) / 1000L).coerceAtLeast(0L)
                                            "Crossfade • in ${inSec}s • ${nerdCrossfadeSec}s"
                                        } else {
                                            "Crossfade • ${nerdCrossfadeSec}s"
                                        }
                                    }
                                    !planDetails.isNullOrBlank() -> planDetails
                                    nerdMixing -> "Automix • mixing now"
                                    else ->
                                        "Automix • this song: " +
                                            smartAnalysis.current.label() +
                                            " • next: " + smartAnalysis.next.label()
                                }
                                Text(
                                    text = automixText,
                                    style = nerdStyle,
                                    // Dimmer than the measured line above it: that
                                    // one describes the audio, this one describes
                                    // the app, and the ranking should show.
                                    color = Color.White.copy(alpha = 0.5f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // Double tap cover to seek (YouTube style 10s forward / rewind)
                if (coverDoubleTapSeek && !queueOpen && !lyricsOpen && p < 0.05f) {
                    val isHeroActive = heroMode || (isBannerCanvas && canvasRendered && isVideoActive)
                    CoverDoubleTapSeekOverlay(
                        modifier = if (isHeroActive) {
                            Modifier
                                .fillMaxWidth()
                                .height(groupTop + fullArt)
                        } else {
                            Modifier
                                .let { mod ->
                            val dock = LocalPlayerDock.current
                            DisposableEffect(dock) {
                                dock?.attached = true
                                onDispose { dock?.attached = false }
                            }
                            if (dock != null) {
                                mod.graphicsLayer {
                                    val t = dock.openFraction()
                                    val mini = dock.miniArtOnScreen()
                                    if (t < 1f && mini != null && size.width > 0f && size.height > 0f) {
                                        val targetCenterX = artStart.toPx() + size.width / 2f
                                        val targetCenterY = artTop.toPx() + size.height / 2f
                                        val miniCenterX = mini.center.x
                                        val miniCenterY = mini.center.y
                                        val sX = mini.width / size.width
                                        val sY = mini.height / size.height
                                        val s = sX + (1f - sX) * t
                                        val sYVal = sY + (1f - sY) * t
                                        scaleX = s
                                        scaleY = sYVal
                                        translationX = (miniCenterX - targetCenterX) * (1f - t)
                                        translationY = (miniCenterY - targetCenterY) * (1f - t)
                                    }
                                }
                            } else mod
                        }
                        .offset { IntOffset(artStart.roundToPx(), artTop.roundToPx()) }
                                .size(artSize)
                        },
                        shape = if (isHeroActive) {
                            RoundedCornerShape(0.dp)
                        } else {
                            RoundedCornerShape(lerp(10.dp, 7.dp, p))
                        },
                        enabled = coverDoubleTapSeek && !queueOpen && !lyricsOpen && p < 0.05f,
                        positionMs = effectivePositionMs,
                        durationMs = durationMs,
                        onSeek = onSeek,
                        haptics = haptics,
                    )
                }

                // Sits in the gap under the sleeve, clear of its rounded
                // corners and shadow — no box, no clip, nothing for the art
                // itself to be cropped by. Just a glyph that fades in with
                // the drag to hint which way a release would skip.
                //
                // Shown under the banner as well as under the card, and it is
                // the only feedback the drag has there: a card can slide with
                // the finger, but a full-bleed image sliding would open a strip
                // of bare backdrop down one edge of the screen. It lands where
                // the banner has all but dissolved, so it reads against the
                // backdrop rather than against the artwork.
                val swipeHintProgress = (abs(swipeSettle) / swipeThreshold)
                    .coerceIn(0f, 1f) * (1f - p)
                if (swipeHintProgress > 0.01f) {
                    val showNext = swipeSettle < 0f
                    val enabled = if (showNext) hasNext else hasPrevious
                    Icon(
                        imageVector = if (showNext) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = Color.White.copy(
                            alpha = swipeHintProgress * if (enabled) 0.85f else 0.3f,
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = artTop + artSize + (ART_TITLE_GAP - 16.dp) / 2)
                            .size(16.dp),
                    )
                }

                // ---- Title + menu ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = titleTop)
                        .padding(start = titleStart)
                        .height(HEADER_HEIGHT)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (lyricsFullScreen) {
                                lyricsFullScreen = false
                                onLyricsInteraction()
                            }
                        }
                        // Where the dismiss band ends — see its top on the
                        // artwork above. Taken from the row rather than added up
                        // from the sleeve so the gap between the two is inside
                        // the band as well: it is a gap in one block, not a seam
                        // between two, and a finger should not be able to find it.
                        .onGloballyPositioned { dismissBandBottom = it.boundsInRoot().bottom },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        // Shrinks as the header collapses, so the queue's
                        // heading doesn't have to compete with it.
                        val titleSize = lerp(20.sp, 16.sp, p)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .opensPage(song.albumId, onOpenAlbum),
                        ) {
                            if (song.isExplicit) {
                                ExplicitBadge(
                                    size = 13.dp,
                                )
                            }
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = titleSize,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1800,
                                        repeatDelayMillis = 1200,
                                        velocity = 32.dp,
                                    ),
                            )
                        }
                        val artistText = song.artist
                        val artistMatches = remember(artistText) {
                            Regex("[^,&]+(?:\\s+(?!feat\\.?\\b|ft\\.?\\b|x\\b)[^,&]+)*", RegexOption.IGNORE_CASE)
                                .findAll(artistText)
                                .map { it.range to it.value.trim() }
                                .filter { it.second.isNotBlank() }
                                .toList()
                        }
                        val annotatedArtists = remember(artistText, artistMatches, song.artistId) {
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(artistText)
                                artistMatches.forEachIndexed { idx, (range, name) ->
                                    addLink(
                                        clickable = androidx.compose.ui.text.LinkAnnotation.Clickable(
                                            tag = "artist_$idx",
                                            linkInteractionListener = {
                                                if (idx == 0 && !song.artistId.isNullOrBlank()) {
                                                    onOpenArtist(song.artistId)
                                                } else {
                                                    onOpenArtist("name:$name")
                                                }
                                            },
                                        ),
                                        start = range.first,
                                        end = range.last + 1,
                                    )
                                }
                            }
                        }
                        Text(
                            text = annotatedArtists,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.W500,
                                fontSize = titleSize,
                            ),
                            color = Color.White.copy(alpha = 0.55f),
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1800,
                                    repeatDelayMillis = 1200,
                                    velocity = 30.dp,
                                ),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    // Beside the credits rather than down in the toggle row:
                    // liking is about *this song*, and the row below is about
                    // how the queue plays. Works for both signed-in and guest users.
                    if (!queueOpen && !lyricsOpen && song.localUri == null) {
                        val liked = likeStatus == LikeStatus.LIKE
                        CircleGlyph(
                            icon = if (liked) DhvaniIcons.HeartFilled else DhvaniIcons.Heart,
                            contentDescription = if (liked) "Remove from Liked Music" else "Like",
                            onClick = onToggleLike,
                            active = liked,
                            haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
                            containerSize = 38.dp,
                            iconSize = 22.dp,
                            hasBackground = true,
                            hasBorder = true,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (!queueOpen && !lyricsFullScreen) {
                        CircleGlyph(
                            icon = Icons.Rounded.Fullscreen,
                            contentDescription = "Cinema Mode",
                            onClick = {
                                onEnterAmbientCinemaMode?.invoke()
                            },
                            haptic = Haptic.Tap,
                            containerSize = 38.dp,
                            iconSize = 23.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    CircleGlyph(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDescription = "More",
                        onClick = onOpenMenu,
                        containerSize = 38.dp,
                        iconSize = 22.dp,
                    )
                }

                if (lyricsOpen) {
                    LyricsPanel(
                        lines = displayedLyrics,
                        lyricsUnavailable = lyricsUnavailable,
                        positionMs = effectivePositionMs,
                        lyricsOffsetMs = lyricsOffsetMs,
                        isPlaying = isPlaying,
                        onSeekToLine = {
                            onLyricsInteraction()
                            onSeek(it)
                        },
                        onLineLongClick = { line ->
                            haptics.play(Haptic.Select)
                            initialLyricsShareLine = line
                            showLyricsShareSheet = true
                        },
                        onUserInteraction = onLyricsInteraction,
                        lyricsSource = lyricsSource,
                        lyricsSongwriters = lyricsSongwriters,
                        artist = song.artist,
                        title = song.title,
                        album = song.albumName.orEmpty(),
                        onSwitchSource = {
                            showLyricsPickerSheet = true
                        },
                        onScrollDirection = { isScrollingDown ->
                            if (isScrollingDown && !lyricsFullScreen) {
                                lyricsFullScreen = true
                                onLyricsInteraction()
                            } else if (!isScrollingDown && lyricsFullScreen) {
                                lyricsFullScreen = false
                                onLyricsInteraction()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxSize()
                            .padding(top = HEADER_HEIGHT + 10.dp)
                            // Arrives once the sleeve has finished collapsing
                            // into the header, the same beat the queue below
                            // already waits for — fading lyrics in over a
                            // sleeve still mid-collapse doubled the same
                            // movement in two places on screen at once.
                            .graphicsLayer {
                                alpha = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                translationY = (1f - p) * 26.dp.toPx()
                            },
                    )
                    if (!lyricsFullScreen) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .graphicsLayer {
                                    alpha = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (!lyrics.isNullOrEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (showingRomanization) 0.32f else 0.15f))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            haptics.play(Haptic.Tap)
                                            toggleRomanization()
                                            onLyricsInteraction()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (romanizationLoading && needsRomanization != false) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_speaking),
                                            contentDescription = if (showingRomanization) "Hide pronunciation" else "Show pronunciation (Romanize)",
                                            tint = if (showingRomanization) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.95f),
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.size(42.dp))
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (showingTranslation) 0.28f else 0.14f))
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                haptics.play(Haptic.Tap)
                                                toggleTranslation()
                                                onLyricsInteraction()
                                            },
                                            onLongClick = {
                                                showLangSelector = true
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (translationLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = if (showingTranslation) "Show original lyrics" else "Translate lyrics",
                                            tint = if (showingTranslation) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.90f),
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Fullscreen lyrics action buttons
                    if (lyricsFullScreen) {
                        if (!lyrics.isNullOrEmpty()) {
                            // Top-Right: Romanization [ ðŸ—£ï¸ ] button
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = if (showingRomanization) 0.35f else 0.16f),
                                border = BorderStroke(
                                    1.2.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (showingRomanization) 0.55f else 0.35f),
                                            Color.White.copy(alpha = 0.15f),
                                        )
                                    ),
                                ),
                                shadowElevation = 16.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = titleTop + HEADER_HEIGHT + 10.dp, end = 0.dp)
                                    .size(38.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        haptics.play(Haptic.Tap)
                                        toggleRomanization()
                                        onLyricsInteraction()
                                    },
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (romanizationLoading && needsRomanization != false) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_speaking),
                                            contentDescription = if (showingRomanization) "Hide pronunciation" else "Show pronunciation (Romanize)",
                                            tint = if (showingRomanization) MaterialTheme.colorScheme.primary else Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom-Right: Floating Lyrics Source [ Layers ] button (Larger and comfortable to tap)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 20.dp, bottom = 28.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                border = BorderStroke(
                                    1.2.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.45f),
                                            Color.White.copy(alpha = 0.18f),
                                        )
                                    ),
                                ),
                                shadowElevation = 16.dp,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        haptics.play(Haptic.Tap)
                                        showLyricsPickerSheet = true
                                        onLyricsInteraction()
                                    },
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = "Lyrics Source",
                                        tint = Color.White,
                                        modifier = Modifier.size(25.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Toggles and the queue arrive after the sleeve has finished
                // travelling, and leave before it starts coming back.
                if (!lyricsOpen && queueProgress > 0.01f) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = HEADER_HEIGHT + 10.dp)
                            .graphicsLayer {
                                alpha = ((queueProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                translationY = (1f - queueProgress) * 26.dp.toPx()
                            },
                    ) {
                        InlineQueue(
                            queue = queue,
                            currentIndex = queueIndex,
                            autoplayEnabled = autoplayEnabled,
                            onJumpTo = onJumpTo,
                            onRemove = onRemoveFromQueue,
                            onMove = onMoveInQueue,
                            onClear = onClearQueue,
                            shuffleEnabled = shuffleEnabled,
                            onToggleShuffle = onToggleShuffle,
                            repeatMode = repeatMode,
                            onCycleRepeat = onCycleRepeat,
                            onToggleAutoplay = onToggleAutoplay,
                            onScrollDirection = { isScrollingDown ->
                                if (isScrollingDown && !queueFullScreen) {
                                    queueFullScreen = true
                                } else if (!isScrollingDown && queueFullScreen) {
                                    queueFullScreen = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // ---- Bottom: lyric strip, scrubber, transport, volume, toggles ----
            // One block, measured at its natural height and pinned to the foot
            // of the player. Whatever is left over above it is the artwork's,
            // which is what keeps this row of controls in the same place on
            // every screen instead of being shoved off the bottom of a tall one.
            AnimatedVisibility(
                visible = (!lyricsOpen || !lyricsFullScreen) && (!queueOpen || !queueFullScreen),
                enter = fadeIn(tween(280)),
                exit = fadeOut(tween(220)),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = PLAYER_MAX_WIDTH)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                if (lyricsOpen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        // Lyrics source attribution + "Change" link
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptics.play(Haptic.Tap)
                                    showLyricsPickerSheet = true
                                    onLyricsInteraction()
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val providerName = lyricsSource?.label ?: "Dhvani"
                            val hasNoLyrics = lyrics.isNullOrEmpty()
                            val prefixText = when {
                                showingTranslation && translatedLyrics != null -> "Lyrics translated to $targetName"
                                showingRomanization && romanizedLyrics != null -> "Pronunciation (Romanized) enabled"
                                romanizationStatus != null -> romanizationStatus!!
                                hasNoLyrics && !lyricsUnavailable -> "Lyrics are loading"
                                hasNoLyrics -> "No lyrics found"
                                else -> "Lyrics by $providerName"
                            }

                            Text(
                                text = prefixText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = Color.White.copy(alpha = 0.70f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                color = Color.White,
                            )
                        }
                    }
                } else if (queueOpen) {
                    // Sleek Apple Music / BitChord style "â™ª Lyrics >" button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                queueOpen = false
                                queueFullScreen = false
                                lyricsOpen = true
                                lyricsFullScreen = false
                                onLyricsInteraction()
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = DhvaniIcons.MusicNote,
                            contentDescription = null,
                            tint = sliderActiveColor.copy(alpha = 0.90f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Lyrics",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            ),
                            color = sliderActiveColor.copy(alpha = 0.95f),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = sliderActiveColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else if (syncedLyricsEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = (-6).dp)
                    ) {
                        if (!displayedLyrics.isNullOrEmpty()) {
                            CurrentLyricLine(
                                lines = displayedLyrics,
                                trackKey = song.videoId,
                                positionMs = effectivePositionMs,
                                lyricsOffsetMs = lyricsOffsetMs,
                                isPlaying = isPlaying,
                                durationMs = durationMs,
                                accentColor = sliderActiveColor,
                                // Still visible over the queue, so still a valid way
                                // in: opens the same full lyrics panel it always has,
                                // closing the queue behind it the same way the "Up
                                // next" glyph closes lyrics behind the queue.
                                onClick = {
                                    queueOpen = false
                                    queueFullScreen = false
                                    lyricsOpen = true
                                    lyricsFullScreen = false
                                    onLyricsInteraction()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (lyricsUnavailable) {
                            LyricsUnavailableLine(
                                trackKey = song.videoId,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LyricsLoadingLine(
                                trackKey = song.videoId,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            val mixing by AppSettings.smartMixInProgress.collectAsStateWithLifecycle()
            val smartMixBlend by AppSettings.smartMixBlend.collectAsStateWithLifecycle()
            val transitionWindow by AppSettings.smartTransitionWindow.collectAsStateWithLifecycle()
            val sliderSongTransitions by AppSettings.songTransitionsEnabled.collectAsStateWithLifecycle()
            val sliderTransitionStyle by AppSettings.transitionStyle.collectAsStateWithLifecycle()
            val sliderCrossfadeSec by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
            val isCrossfadeMode = sliderSongTransitions && sliderTransitionStyle == AppSettings.TransitionStyle.CROSSFADE
            val isAutomixMode = sliderSongTransitions && sliderTransitionStyle != AppSettings.TransitionStyle.CROSSFADE
            val isCrossfadingNow = isCrossfadeMode && durationMs > 0L && sliderCrossfadeSec > 0 && (durationMs - LocalPlaybackPositionMs.current()) <= (sliderCrossfadeSec * 1000L)
            val effectiveBlend = if (isCrossfadingNow && !scrubbing) {
                com.music.dhvani.data.settings.MixBlend(beatMs = 500f, beatAnchorNanos = 0L, playing = isPlaying)
            } else {
                smartMixBlend
            }
            val mixPulse = rememberMixPulse(mixBlend = { effectiveBlend })
            val effectiveTransitionWindow = remember(transitionWindow, isCrossfadeMode, isAutomixMode, durationMs, sliderCrossfadeSec) {
                when {
                    isAutomixMode && transitionWindow != null && transitionWindow!!.end > transitionWindow!!.start ->
                        transitionWindow!!.start..transitionWindow!!.end
                    isAutomixMode && durationMs > 0L -> {
                        val startFrac = ((durationMs - 8000L).toFloat() / durationMs).coerceIn(0f, 1f)
                        startFrac..1f
                    }
                    isCrossfadeMode && durationMs > 0L && sliderCrossfadeSec > 0 -> {
                        val crossfadeMs = sliderCrossfadeSec * 1000L
                        val startFrac = ((durationMs - crossfadeMs).toFloat() / durationMs).coerceIn(0f, 1f)
                        startFrac..1f
                    }
                    else -> null
                }
            }
            val effectiveMixing = (mixing || isCrossfadingNow) && !scrubbing
            val sliderStyle by AppSettings.sliderStyle.collectAsStateWithLifecycle()
            val squigglySlider by AppSettings.squigglySlider.collectAsStateWithLifecycle()
            val ink = sliderInk()

            val artworkSliderColors = SliderDefaults.colors(
                activeTrackColor = sliderActiveColor,
                inactiveTrackColor = sliderInactiveColor,
                thumbColor = sliderActiveColor,
            )

            when {
                sliderStyle == SliderStyle.SQUIGGLY || (sliderStyle == SliderStyle.WAVY && squigglySlider) -> {
                    SquigglySlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.WAVY -> {
                    WavySlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.SLIM -> {
                    ThinSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        mixing = effectiveMixing,
                        mixPulse = if (!scrubbing) mixPulse else null,
                        idleHeight = 2.dp,
                        activeHeight = 4.dp,
                        vibrant = ink != null,
                        activeColor = ink?.active ?: sliderActiveColor,
                        inactiveColor = ink?.inactive ?: sliderInactiveColor,
                        markerColor = ink?.marker ?: sliderActiveColor.copy(alpha = 0.70f),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.MATERIAL -> {
                    Slider(
                        value = shown,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        track = { sliderState ->
                            PlayerSliderTrack(
                                sliderState = sliderState,
                                colors = artworkSliderColors,
                                bufferedValue = bufferedFraction,
                                transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                                transitionMarkerColor = sliderActiveColor.copy(alpha = 0.70f),
                            )
                        },
                    )
                }
                sliderStyle == SliderStyle.NEON_GLOW -> {
                    NeonGlowSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.GRADIENT_FLOW -> {
                    GradientFlowSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.COSMIC -> {
                    CosmicSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.LIQUID_LAVA -> {
                    LiquidLavaSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.AUDIO_BARS -> {
                    AudioBarsSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.RETRO_LED -> {
                    RetroDotMatrixSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.VINYL_GROOVE -> {
                    VinylGrooveSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                sliderStyle == SliderStyle.CYBER_BEAM -> {
                    CyberBeamSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        isPlaying = isPlaying,
                        colors = artworkSliderColors,
                        modifier = Modifier.fillMaxWidth(),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
                else -> {
                    ThinSlider(
                        value = shown,
                        bufferedValue = bufferedFraction,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            haptics.play(Haptic.Select)
                            pendingSeek = scrubValue
                            onSeekFraction(scrubValue)
                            scrubbing = false
                        },
                        mixing = effectiveMixing,
                        mixPulse = if (!scrubbing) mixPulse else null,
                        vibrant = ink != null,
                        activeColor = ink?.active ?: sliderActiveColor,
                        inactiveColor = ink?.inactive ?: sliderInactiveColor,
                        markerColor = ink?.marker ?: sliderActiveColor.copy(alpha = 0.70f),
                        transitionWindow = if (!scrubbing) effectiveTransitionWindow else null,
                    )
                }
            }

            val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
            val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
            val isWifiConnected by AppSettings.isWifiConnected.collectAsStateWithLifecycle()
            val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
            // Whether this playback session is even asking for a lossless
            // stream — the same computation SourceResolver.requestForNow()
            // makes, mirrored here so "Loading lossless" only appears when a
            // lossless fetch is actually in flight, not on every buffering
            // YouTube track.
            val losslessRequested =
                (if (isWifiConnected == true) wifiQuality else cellularQuality) == AudioQuality.LOSSLESS
            // Whether a module is still racing YouTube for this exact track —
            // see [NerdStats.racingLossless]. YouTube can win that race and
            // already be playing while the module lookup is still running
            // detached in the background, and the badge should keep saying
            // "loading" through that stretch rather than going blank only to
            // possibly say "loading" again a moment later.
            val racingLossless by NerdStats.racingLossless.collectAsStateWithLifecycle()
            val stillRacing = song.videoId in racingLossless
            val chrome = LocalPlayerChrome.current
            val timeColor = if (chrome) brightRowInk() else chromeWhite(0.55f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // The slider's touch target extends well past the drawn
                    // bar, so pull the labels back up under it.
                    .offset(y = (-9).dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (chrome) Modifier.brightRowChrome(true) else Modifier.additiveChrome(chrome)),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime((shown * durationMs).toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = timeColor,
                    )
                    Text(
                        text = "-" + formatTime(durationMs - (shown * durationMs).toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = timeColor,
                    )
                }
                // Pinned to the box's own center rather than squeezed into the
                // gap between the two timestamps: that gap's width changes by
                // a digit's worth every time a minute rolls over, which was
                // dragging this along with it every tick. The screen's center
                // doesn't move.
                // When an Automix transition is actively mixing, pulse the Mixing text label (matching BitChord)
                // Clicking it opens the dual-waveform MixViewPopup card
                val mixingShown = mixPulse.cover > 0f || mixing || isCrossfadingNow
                if (mixingShown) {
                    val badgeTransitionStyle by AppSettings.transitionStyle.collectAsStateWithLifecycle()
                    val isCrossfadeBadge = badgeTransitionStyle == AppSettings.TransitionStyle.CROSSFADE
                    Row(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                val pulseAlpha = if (isCrossfadeBadge) 1f else (mixPulse.cover * mixPulse.alpha(1f, restShare = 0.45f)).coerceIn(0.2f, 1f)
                                alpha = pulseAlpha
                            }
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                            ) {
                                if (!isCrossfadeBadge) MixViewRequest.open = true
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isCrossfadeBadge) {
                            AnimatedCrossfadeBadgeIcon(modifier = Modifier.size(20.dp))
                        } else {
                            AnimatedAutoMixBadgeIcon(modifier = Modifier.size(19.dp))
                        }
                        ShimmerText(
                            text = if (isCrossfadeBadge) "Crossfading" else stringResource(R.string.automix_mixing),
                            level = QualityLevel.LOSSLESS,
                        )
                    }
                } else {
                    LosslessOrStats(
                        isLoading = isLoading && !isTrackOffline,
                        stillRacing = stillRacing,
                        losslessRequested = losslessRequested,
                        nerdStats = nerdStats,
                        onClick = { showAudioPipeline = true },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            if (showQualityInfoDialog) {
                val context = LocalContext.current
                val hasDolby = remember(context) { DolbyUtils.isDolbyAtmosAvailable(context) }
                val listeningMode by AppSettings.audioListeningMode.collectAsStateWithLifecycle()
                val dolbyActive = AppSettings.dolbyAtmosEnabled.collectAsStateWithLifecycle().value || nerdStats?.isDolbyAtmos == true
                val currentCeiling = if (metered == true) cellularQuality else wifiQuality
                AlertDialog(
                    onDismissRequest = { showQualityInfoDialog = false },
                    icon = {
                        Icon(
                            imageVector = when (listeningMode) {
                                AudioListeningMode.BOTH, AudioListeningMode.DOLBY_ATMOS -> Icons.Rounded.SurroundSound
                                AudioListeningMode.LOSSLESS -> Icons.Rounded.GraphicEq
                                AudioListeningMode.STANDARD -> Icons.Rounded.Headphones
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    },
                    title = {
                        Text(
                            text = "Listening Mode & Quality",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Choose Audio Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            AudioListeningMode.entries.forEach { mode ->
                                val requiresDolby = mode == AudioListeningMode.DOLBY_ATMOS || mode == AudioListeningMode.BOTH
                                val isSupported = !requiresDolby || hasDolby
                                val isSelected = mode == listeningMode && isSupported
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isSupported) 0.5f else 0.2f)
                                        )
                                        .then(
                                            if (isSupported) {
                                                Modifier.clickable {
                                                    AppSettings.applyListeningMode(mode)
                                                }
                                            } else Modifier
                                        )
                                        .alpha(if (isSupported) 1f else 0.45f)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (!isSupported) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "Not Supported",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier
                                                        .background(
                                                            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                                            RoundedCornerShape(4.dp)
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (!isSupported) "Hardware Dolby Atmos is not available on this phone" else mode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )

                            Text(
                                text = "Active Stream Stats",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            val codec = codecLabel(nerdStats?.mimeType)
                                ?: nerdStats?.claimed?.codec?.let { codecLabel(it) ?: it }
                                ?: "Not reported"
                            val sampleRate = nerdStats?.sampleRateHz?.let { "%.1f kHz".format(Locale.ROOT, it / 1000f) }
                                ?: nerdStats?.claimed?.sampleRateHz?.let { "%.1f kHz (Declared)".format(Locale.ROOT, it / 1000f) }
                                ?: "Not reported"
                            val bitDepth = nerdStats?.bitDepth?.let { "$it-bit" }
                                ?: nerdStats?.claimed?.bitDepth?.let { "$it-bit (Declared)" }
                                ?: "Not reported"
                            val bitrate = nerdStats?.effectiveBitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" }
                                ?: nerdStats?.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" }
                                ?: nerdStats?.claimed?.kbps?.takeIf { it > 0 }?.let { "$it kbps (Declared)" }
                                ?: "Not reported"

                            val qualityTier = when {
                                nerdStats?.isHiRes == true -> "Hi-Res Lossless"
                                nerdStats?.isLossless == true -> "Bit-Exact Lossless"
                                nerdStats?.isHiQuality == true -> "High Quality Lossy"
                                nerdStats?.mimeType != null -> "Compressed Audio"
                                nerdStats?.claimed?.isHiRes == true -> "Hi-Res (Unverified)"
                                nerdStats?.claimed?.isLossless == true -> "Lossless (Unverified)"
                                else -> "Not reported"
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Quality Tier", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(qualityTier, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Format / Codec", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(codec, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Sample Rate", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(sampleRate, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Bit Depth", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(bitDepth, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Bitrate", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(bitrate, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            if (nerdStats?.isSearchingBetterQuality == true) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Quality Status", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Searching for better qualityâ€¦", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            nerdStats?.qualityNotice?.let { notice ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (nerdStats?.downgraded == true) "Downgrade Notice" else "Quality Notice", style = MaterialTheme.typography.bodyMedium, color = if (nerdStats?.downgraded == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                    Text(notice, style = MaterialTheme.typography.bodyMedium, color = if (nerdStats?.downgraded == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Dolby Atmos / Spatial", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (dolbyActive) "Active (3D Stage)" else "Off", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (dolbyActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Streaming Ceiling", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${currentCeiling.label} (${if (metered == true) "Mobile" else "Wi-Fi"})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }

                            val wantsLossless = listeningMode == AudioListeningMode.LOSSLESS || listeningMode == AudioListeningMode.BOTH
                            if (wantsLossless && nerdStats?.isLossless != true) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "â„¹ï¸ YouTube Music max stream is 326 kbps Opus/AAC. To stream 1411 kbps FLAC, configure a Lossless Module in Settings > Sources or play local .flac audio.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Row {
                            TextButton(onClick = {
                                showQualityInfoDialog = false
                                showAudioPipeline = true
                            }) {
                                Text("Full Audio Pipeline")
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { showQualityInfoDialog = false }) {
                                Text("Done")
                            }
                        }
                    },
                )
            }


            // The transport rides midway between the two blocks it separates:
            // the scrubber above it, and the volume bar and toggle row below,
            // which sit close enough together to read as one. Both of its own
            // gaps take half the spread, so on a tall screen it holds the
            // centre rather than drifting up under the seek bar.
            Spacer(Modifier.height(if (lyricsOpen || queueOpen) 4.dp else 10.dp + controlSpread / 2))

            // ---- Transport ----
            val prevEnabled by remember(hasPrevious) {
                derivedStateOf { hasPrevious || positionProvider() > BACK_RESTARTS_AFTER_MS }
            }
            val previousMotion = rememberPlayerSkipMotion(active = prevEnabled)
            val nextMotion = rememberPlayerSkipMotion(active = hasNext)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val prevInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(53.dp)
                        .playerSkipPressCircle(
                            motion = previousMotion,
                            interactionSource = prevInteraction,
                            enabled = prevEnabled,
                            tint = Color.White,
                            glyphSize = 53.dp,
                            diameter = 60.dp,
                        )
                        .clickable(
                            interactionSource = prevInteraction,
                            indication = null,
                            enabled = prevEnabled,
                        ) {
                            haptics.play(Haptic.SkipPrevious)
                            previousMotion.onTap()
                            onLyricsInteraction()
                            onPrevious()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    PlayerSkipGlyph(
                        motion = previousMotion,
                        contentDescription = "Previous",
                        tint = Color.White.copy(alpha = if (prevEnabled) 1f else 0.35f),
                        modifier = Modifier
                            .size(53.dp)
                            .graphicsLayer { scaleY = 0.85f },
                        previous = true,
                    )
                }
                // While the stream URL resolves and buffers, the play glyph
                // would be a lie — show progress instead.
                if (isLoading && !isPlaying) {
                    Box(Modifier.width(92.dp).height(78.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                } else {
                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .height(78.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                            ) {
                                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                                onLyricsInteraction()
                                onPlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(74.dp),
                        )
                    }
                }
                val nextInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(53.dp)
                        .playerSkipPressCircle(
                            motion = nextMotion,
                            interactionSource = nextInteraction,
                            enabled = hasNext,
                            tint = Color.White,
                            glyphSize = 53.dp,
                            diameter = 60.dp,
                        )
                        .clickable(
                            interactionSource = nextInteraction,
                            indication = null,
                            enabled = hasNext,
                        ) {
                            haptics.play(Haptic.SkipNext)
                            nextMotion.onTap()
                            onLyricsInteraction()
                            onNext()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    PlayerSkipGlyph(
                        motion = nextMotion,
                        contentDescription = "Next",
                        tint = Color.White.copy(alpha = if (hasNext) 1f else 0.35f),
                        modifier = Modifier
                            .size(53.dp)
                            .graphicsLayer { scaleY = 0.85f },
                        previous = false,
                    )
                }
            }

            // Hidden entirely rather than just faded out — with the setting
            // on, the slider takes up no space at all, so the transport and
            // the toggle row below it close the gap instead of leaving a
            // blank strip where the volume bar used to be.
            if (hideVolumeBar) {
                Spacer(Modifier.height(if (lyricsOpen || queueOpen) 8.dp else 16.dp + controlSpread / 2))
            } else {
                Spacer(Modifier.height(if (lyricsOpen || queueOpen) 6.dp else 12.dp + controlSpread / 2))

                // ---- Volume ----
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            DhvaniIcons.VolumeLow,
                            contentDescription = null,
                            tint = if (LocalPlayerChrome.current) brightRowInk() else chromeWhite(0.5f),
                            modifier = Modifier.size(20.dp).brightRowChrome(LocalPlayerChrome.current),
                        )
                        Spacer(Modifier.width(10.dp))
                        ThinSlider(
                            value = volume.value,
                            valueRange = 0f..1f,
                            showOverdriveNotch = false,
                            onValueChange = {
                                volumeDragging = true
                                lastUserVolumeSetMs = android.os.SystemClock.elapsedRealtime()
                                showVolumePercent = true
                                volumeHideJob?.cancel()
                                val clamped = it.coerceIn(0f, 1f)
                                scope.launch { volume.snapTo(clamped) }
                                val curved = Math.pow(clamped.toDouble(), 0.65).toFloat()
                                val targetSysVol = (curved * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                if (targetSysVol != lastSetSysVolume) {
                                    lastSetSysVolume = targetSysVol
                                    audioManager?.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        targetSysVol,
                                        0,
                                    )
                                }
                            },
                            onValueChangeFinished = {
                                volumeDragging = false
                                lastUserVolumeSetMs = android.os.SystemClock.elapsedRealtime()
                                volumeHideJob?.cancel()
                                volumeHideJob = scope.launch {
                                    delay(1600)
                                    showVolumePercent = false
                                }
                            },
                            idleHeight = 6.dp,
                            activeHeight = 10.dp,
                            vibrant = ink != null,
                            activeColor = ink?.active ?: sliderActiveColor,
                            inactiveColor = ink?.inactive ?: sliderInactiveColor,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            DhvaniIcons.VolumeHigh,
                            contentDescription = null,
                            tint = if (LocalPlayerChrome.current) brightRowInk() else chromeWhite(0.5f),
                            modifier = Modifier.size(20.dp).brightRowChrome(LocalPlayerChrome.current),
                        )
                    }

                    // Floating percentage indicator shown only when volume is changing
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showVolumePercent,
                        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = tween(150)),
                        exit = fadeOut(tween(300)) + scaleOut(targetScale = 0.85f, animationSpec = tween(300)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-30).dp),
                    ) {
                        val percent = (volume.value * 100).roundToInt().coerceIn(0, 100)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E1E1E).copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            shadowElevation = 6.dp,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
            }

            // ---- Bottom Bar: Lyrics • [AirPlay / Queue Modes] • Queue ----
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val displayDevice = if (outputStatus.isBluetooth && outputStatus.deviceName.isNotBlank()) {
                    outputStatus.deviceName
                } else {
                    "This device"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Lyrics button (Apple Music Quote Bubble icon)
                    BottomGlyph(
                        icon = DhvaniIcons.LyricsQuote,
                        contentDescription = "Lyrics",
                        accentTint = if (lyricsOpen) sliderActiveColor else (if (LocalPlayerChrome.current) brightRowInk() else Color.White.copy(alpha = 0.65f)),
                        onClick = {
                            queueOpen = false
                            queueFullScreen = false
                            lyricsOpen = !lyricsOpen
                            lyricsFullScreen = false
                        },
                        highlighted = lyricsOpen,
                        haptic = if (lyricsOpen) Haptic.Tap else Haptic.Expand,
                    )

                    // Center: Audio Output icon follows the active output category.
                    BottomGlyph(
                        icon = AudioOutputStatus.iconFor(outputStatus.deviceCategory),
                        contentDescription = "Media Output: $displayDevice",
                        accentTint = if (LocalPlayerChrome.current) brightRowInk() else Color.White.copy(alpha = 0.65f),
                        onClick = openMediaOutput,
                        haptic = Haptic.Tap,
                    )

                    // Right: Queue button (Apple Music List with bullets)
                    BottomGlyph(
                        icon = DhvaniIcons.Queue,
                        contentDescription = "Up next",
                        accentTint = if (queueOpen) sliderActiveColor else (if (LocalPlayerChrome.current) brightRowInk() else Color.White.copy(alpha = 0.65f)),
                        onClick = {
                            lyricsOpen = false
                            lyricsFullScreen = false
                            if (queueOpen) {
                                queueOpen = false
                                queueFullScreen = false
                            } else {
                                queueOpen = true
                                queueFullScreen = false
                            }
                        },
                        highlighted = queueOpen,
                        haptic = if (queueOpen) Haptic.Tap else Haptic.Expand,
                    )
                }

                Spacer(Modifier.height(4.dp))

                // Under bottom bar: Sleek clean device output text (No icon, centered, matching BitChord 1:1)
                val deviceChrome = LocalPlayerChrome.current
                Text(
                    text = displayDevice,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.2.sp,
                    ),
                    color = if (outputStatus.isBluetooth) sliderActiveColor else (if (deviceChrome) brightRowInk() else Color.White.copy(alpha = 0.5f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .brightRowChrome(deviceChrome && !outputStatus.isBluetooth),
                )
            }

            Spacer(Modifier.height(6.dp))
            }
            }
            }
        }
    }

    if (showMediaOutputDialog) {
        com.music.dhvani.ui.components.MediaOutputDialog(
            onDismiss = { showMediaOutputDialog = false },
            onOpenPipeline = { showAudioPipeline = true },
            themeColors = meshColors.colors,
        )
    }

    if (showAudioPipeline) {
        com.music.dhvani.ui.components.AudioPipelineDialog(
            onDismiss = { showAudioPipeline = false },
            themeColors = meshColors.colors,
            accentColor = songAccentColor,
        )
    }

    if (showLyricsPickerSheet) {
        LyricsSourcePickerSheet(
            currentSource = lyricsSource,
            availableSources = availableLyricsSources,
            onSelectSource = { source ->
                showLyricsPickerSheet = false
                onSelectLyricsSource?.invoke(source)
            },
            onDismiss = { showLyricsPickerSheet = false },
        )
    }

    // Language selector dialog – opens on long-press of the translate button
    if (showLangSelector) {
        val langDialogHaze = remember { HazeState() }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showLangSelector = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
            ),
        ) {
            TranslationLanguageDialog(
                hazeState = langDialogHaze,
                onDismiss = { showLangSelector = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (showCanvasSourceSheet) {
        CanvasSourceSheet(
            availableSources = availableCanvases,
            currentSource = canvasArtwork?.source,
            onSelectSource = { selectedArtwork ->
                CanvasRepository.setSelectedSource(song.videoId, selectedArtwork.source)
                canvasArtwork = selectedArtwork
                canvasRendered = false
                playerViewMode = NowPlayingViewMode.VIDEO
                showCanvasSourceSheet = false
            },
            onDismiss = { showCanvasSourceSheet = false },
        )
    }

    if (showLyricsShareSheet) {
        LyricsShareCardSheet(
            song = song,
            lines = displayedLyrics,
            initialSelectedLine = initialLyricsShareLine,
            onDismiss = {
                showLyricsShareSheet = false
                initialLyricsShareLine = null
            },
        )
    }
}

/**
 * The upward half of the sleeve's vertical gesture: dragged up, the artwork
 * block pulls the queue in behind it, following the finger the whole way and
 * settling to whichever end it was nearer on release.
 *
 * Downward is deliberately not ours. The sheet the player sits in is what closes
 * when the sleeve is dragged that way, and it can only read a drag it was
 * allowed to see — so a downward crossing of the touch slop is left entirely
 * alone and this returns having consumed nothing at all.
 *
 * Which of the two it is can only be known at the crossing, which is why the
 * decision is made there rather than at the press. A pointer event reaches a
 * child before its parent, so consuming the very event that crossed the slop is
 * enough to keep the sheet out of an upward drag, and letting that one event
 * through is enough to hand it a downward one — the sheet's own slop detector
 * gives up the moment it sees a change already spoken for.
 *
 * @param travel how far the sleeve has to be dragged for the queue to arrive.
 * @param slide the 0..1 the player's whole layout reads off.
 * @param onHold true while the finger owns [slide] and false when it hands it
 *   back; the settling animation is parked in between so the two never write the
 *   same value on alternate frames.
 * @param onSettle the state the release decided on, which that animation then
 *   finishes reaching from wherever the finger left off.
 */
private suspend fun AwaitPointerEventScope.dragQueueIn(
    down: PointerInputChange,
    travel: Float,
    slide: MutableFloatState,
    onHold: (Boolean) -> Unit,
    onSettle: (Boolean) -> Unit,
) {
    // A block with nowhere to travel — a player not yet measured — would divide
    // by nothing and snap the queue open on the first pixel of movement.
    if (travel < 1f) return

    var pulled = 0f
    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
        if (overSlop < 0f) {
            pulled = -overSlop
            change.consume()
        }
    }
    if (drag == null || pulled <= 0f) return

    onHold(true)
    val velocity = VelocityTracker()
    velocity.addPointerInputChange(drag)
    slide.floatValue = (pulled / travel).coerceIn(0f, 1f)
    verticalDrag(drag.id) { change ->
        velocity.addPointerInputChange(change)
        pulled -= change.positionChange().y
        slide.floatValue = (pulled / travel).coerceIn(0f, 1f)
        change.consume()
    }

    // A flick decides on its own — it says "open" without asking the finger to
    // travel at all. Anything slower goes to whichever end it got nearer to.
    val flick = -velocity.calculateVelocity().y
    val open = when {
        flick >= QUEUE_FLICK_VELOCITY -> true
        flick <= -QUEUE_FLICK_VELOCITY -> false
        else -> slide.floatValue >= QUEUE_CARRY_FRACTION
    }
    onHold(false)
    onSettle(open)
}


/**
 * The song position, ticking every frame.
 *
 * The player reports where it is about twice a second, which is fine for a
 * scrubber and far too coarse for a highlight that has to keep up with a
 * singer. This carries that report forward on the frame clock between
 * reports, and resets to the real value whenever a fresh one lands — so it
 * never drifts, it just fills in.
 *
 * Returned as state rather than a plain value on purpose: read inside a draw
 * lambda, only the draw phase re-runs each frame. Read in composition, the
 * whole line would recompose sixty times a second.
 */
@Composable
private fun rememberLyricClock(positionMs: Long, isPlaying: Boolean, offsetMs: Long = 0L): MutableLongState {
    val clock = remember { mutableLongStateOf(positionMs + offsetMs) }
    val foreground = rememberIsForeground()

    val targetPosition = positionMs + offsetMs
    LaunchedEffect(targetPosition, isPlaying) {
        val current = clock.longValue
        val diff = kotlin.math.abs(current - targetPosition)
        if (diff > 350L || !isPlaying) {
            clock.longValue = targetPosition
        } else if (diff > 40L) {
            clock.longValue = (current * 0.65f + targetPosition * 0.35f).toLong()
        }
    }

    LaunchedEffect(isPlaying, foreground) {
        if (!isPlaying || !foreground) return@LaunchedEffect
        var previousFrame = withFrameMillis { it }
        while (true) {
            withFrameMillis { frame ->
                val delta = frame - previousFrame
                previousFrame = frame
                if (delta in 1L..100L) {
                    clock.longValue += delta
                }
            }
        }
    }
    return clock
}

/**
 * A lyric line with the sung part of it lit, the rest dimmed, and the boundary
 * travelling across the words in time with the vocal.
 *
 * Two copies of the same text stacked: a dim one and a bright one clipped to
 * whatever has been sung. Same string, same style, same constraints, so the
 * two lay out identically and the bright copy lands exactly on top of the dim
 * one. The alternative — colouring an AnnotatedString word by word — can only
 * change a whole word at a time, which turns the sweep into a flicker.
 *
 * The clip is recomputed in the draw phase, so a frame costs one clip and one
 * redraw of already-measured text.
 *
 * [glowAlpha] adds Apple's bloom: a third copy, blurred, behind the other two
 * and clipped to the same boundary. Blurring *after* the clip rather than
 * before is what makes the halo bleed a little way past the sweep's leading
 * edge, which is the part that reads as light coming off the word being sung
 * rather than a drop shadow sitting under the line.
 */
@Composable
private fun SweptLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    glowAlpha: Float = 0f,
    glowRadius: Dp = GLOW_RADIUS,
    glowRoom: Dp = 0.dp,
    lineEndMs: Long = line.endMs,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }

    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val sweep = Modifier.drawWithContent {
        val position = clock.longValue
        when {
            // Sung and done with: all of it is lit. Checked first so the lines
            // above and below the playing one — which are in this same state
            // for minutes at a time — cost a comparison per frame rather than
            // a walk of their words.
            position >= effectiveEnd && effectiveEnd > line.timeMs -> drawContent()
            // Not started: nothing lit, the dim copy is the whole of it.
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.pointerInput(line, layout) {
            detectTapGestures { tapOffset ->
                val measured = layout ?: run {
                    onSeekToPosition(line.timeMs)
                    return@detectTapGestures
                }
                val charIndex = measured.getOffsetForPosition(tapOffset)
                var currentOffset = 0
                var tappedWord: LyricWord? = null
                for (word in line.words) {
                    val start = line.text.indexOf(word.text, currentOffset).takeIf { it >= 0 } ?: currentOffset
                    val end = start + word.text.length
                    if (charIndex in start..end) {
                        tappedWord = word
                        break
                    }
                    currentOffset = end
                }
                onSeekToPosition(tappedWord?.startMs ?: line.timeMs)
            }
        }
    } else Modifier

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )
        if (glowAlpha > 0.01f) {
            Text(
                text = line.text,
                style = style,
                color = Color.White,
                maxLines = maxLines,
                overflow = overflow,
                modifier = Modifier
                    // Read in the layer block rather than in composition: the
                    // intensity changes every frame, and this way only the
                    // layer's alpha is recomputed, not the line.
                    .graphicsLayer { alpha = glowAlpha * line.glowIntensity(clock.longValue, effectiveEnd) }
                    .blur(glowRadius, BlurredEdgeTreatment.Unbounded)
                    .then(room)
                    // The band is masked with a DstIn gradient, which needs a
                    // layer of its own to erase into — against the backdrop it
                    // would take the artwork with it.
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        // Deliberately not the shared sweep: that lights
                        // everything sung so far, and this is only the front of
                        // it. No short-circuit either — the glow layer only
                        // exists for the line being sung, so it is one line's
                        // worth of arithmetic, not the whole panel's.
                        val measured = layout ?: return@drawWithContent
                        val position = clock.longValue
                        glowAt(
                            layout = measured,
                            revealedChars = line.revealedChars(position, effectiveEnd),
                            intensity = line.glowIntensity(position, effectiveEnd),
                        )
                    },
            )
        }
        Text(
            text = line.text,
            style = style,
            color = Color.White,
            maxLines = maxLines,
            overflow = overflow,
            modifier = room.then(sweep),
        )
    }
}

/**
 * Draws this text clipped to a band trailing the sweep's leading edge — the
 * word being sung, roughly, rather than the whole of what has been.
 *
 * The band widens with [intensity] as well as brightening, so a held note
 * spreads its light over the words either side of it while patter keeps its
 * halo tight to the one syllable. Alpha alone made every word glow the same
 * shape, only more or less of it.
 *
 * Only ever one band: the edge is on exactly one visual line, and a wrapped
 * line's previous row has already been left behind by the time the band would
 * have reached back into it.
 */
private fun ContentDrawScope.glowAt(
    layout: TextLayoutResult,
    revealedChars: Float,
    intensity: Float,
) {
    val length = layout.layoutInput.text.length
    if (length == 0 || revealedChars <= 0f || intensity <= 0f) return

    val edge = revealedChars.coerceIn(0f, length.toFloat())
    val visualLine = layout.getLineForOffset(edge.toInt().coerceIn(0, length - 1))
    val lineStart = layout.getLineStart(visualLine)
    val lineEnd = layout.getLineEnd(visualLine, visibleEnd = true)

    val right = horizontalAt(layout, edge.coerceIn(lineStart.toFloat(), lineEnd.toFloat()), lineStart, lineEnd)
    val trail = GLOW_TRAIL.toPx() * (GLOW_TRAIL_FLOOR + (1f - GLOW_TRAIL_FLOOR) * intensity)
    val left = (right - trail).coerceAtLeast(layout.getLineLeft(visualLine))
    if (right <= left) return

    // The band, cut out of the line. This is only the vertical and trailing
    // bounds; how it fades across is the mask below.
    clipRect(
        left = left,
        top = layout.getLineTop(visualLine),
        right = right,
        bottom = layout.getLineBottom(visualLine),
    ) {
        this@glowAt.drawContent()
    }

    // Full strength at the leading edge, ebbing away behind it. Without this
    // the band has a hard back edge, and a hard edge travelling along at a
    // constant distance behind the sweep is exactly what reads as a fixed-width
    // block of light being dragged across the words.
    //
    // Painted over the whole node rather than inside the clip on purpose:
    // DstIn keeps what the mask covers and erases the rest, and the brush
    // clamps past its ends — transparent to the left of the band, opaque to
    // the right, where the clip has already left nothing to keep.
    drawRect(
        brush = Brush.horizontalGradient(
            0f to Color.Transparent,
            0.45f to Color.White.copy(alpha = 0.22f),
            1f to Color.White,
            startX = left,
            endX = right,
        ),
        blendMode = BlendMode.DstIn,
    )
}

/** Where a fractional character index sits across a visual line, in pixels. */
private fun horizontalAt(
    layout: TextLayoutResult,
    chars: Float,
    lineStart: Int,
    lineEnd: Int,
): Float {
    val index = chars.toInt().coerceIn(lineStart, lineEnd)
    val here = layout.getHorizontalPosition(index, usePrimaryDirection = true)
    val next = layout.getHorizontalPosition(
        (index + 1).coerceAtMost(lineEnd),
        usePrimaryDirection = true,
    )
    return here + (next - here) * (chars - index)
}

/**
 * Draws this text clipped to its first [revealedChars] characters.
 *
 * Wrapped lines are handled a visual line at a time: the ones already passed
 * are drawn whole, the one holding the boundary is cut at it, and the rest are
 * left to the dim copy. Within a word the cut sits between two character
 * positions, so the edge advances smoothly rather than jumping a letter at a
 * time.
 */
private fun ContentDrawScope.sweepTo(layout: TextLayoutResult, revealedChars: Float) {
    if (revealedChars <= 0f) return
    if (revealedChars >= layout.layoutInput.text.length) {
        drawContent()
        return
    }
    for (visualLine in 0 until layout.lineCount) {
        val start = layout.getLineStart(visualLine)
        // Lines beyond the boundary have nothing lit on them, and neither has
        // anything after them.
        if (revealedChars <= start) return
        val end = layout.getLineEnd(visualLine, visibleEnd = true)
        val right = if (revealedChars >= end) {
            layout.getLineRight(visualLine)
        } else {
            horizontalAt(layout, revealedChars, start, end)
        }
        clipRect(
            left = layout.getLineLeft(visualLine),
            top = layout.getLineTop(visualLine),
            right = right,
            bottom = layout.getLineBottom(visualLine),
        ) {
            this@sweepTo.drawContent()
        }
    }
}

/**
 * Progressive mechanical typewriter animation effect.
 * Unsung characters are dimly visible, while sung characters snap into crisp focus
 * strictly on integer character boundaries with a rhythmic glowing typewriter caret.
 */
@Composable
private fun TypewriterLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = 0.dp,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "typewriterCaret")
    val caretAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caretAlpha",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val drawTypewriter = Modifier.drawWithContent {
        val position = clock.longValue
        when {
            position >= effectiveEnd && effectiveEnd > line.timeMs -> {
                drawContent()
            }
            position <= line.timeMs -> Unit
            else -> {
                val measured = layout ?: return@drawWithContent
                val revealed = line.revealedChars(position, effectiveEnd)
                val fullChars = revealed.toInt().coerceIn(0, line.text.length)
                sweepTo(measured, fullChars.toFloat())

                if (fullChars in 0..line.text.length && line.text.isNotEmpty()) {
                    val safeChar = fullChars.coerceIn(0, line.text.length - 1)
                    val visualLine = measured.getLineForOffset(safeChar)
                    val start = measured.getLineStart(visualLine)
                    val end = measured.getLineEnd(visualLine, visibleEnd = true)
                    val cursorX = horizontalAt(measured, fullChars.toFloat(), start, end)
                    val topY = measured.getLineTop(visualLine) + 4f
                    val botY = measured.getLineBottom(visualLine) - 4f

                    drawLine(
                        color = Color.White.copy(alpha = caretAlpha.coerceIn(0.25f, 1f)),
                        start = Offset(cursorX + 2f, topY),
                        end = Offset(cursorX + 2f, botY),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )
        Text(
            text = line.text,
            style = style,
            color = Color.White,
            maxLines = maxLines,
            overflow = overflow,
            modifier = room.then(drawTypewriter),
        )
    }
}

/**
 * High-voltage electric neon sign effect (fx-neon).
 * Vibrant cyan/magenta gas discharge tubes with layered ambient bloom,
 * inner core radiance, and buzzing electrical voltage drop flicker.
 */
@Composable
private fun NeonLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "neonFlicker")
    val flickerPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flickerPhase",
    )

    val isVoltageDrop = (flickerPhase.toInt() % 17 == 0 || flickerPhase.toInt() % 37 == 0)
    val flicker = if (isVoltageDrop) 0.65f else (0.92f + 0.08f * sin(flickerPhase * 12f))

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        // Cold unlit glass tube
        Text(
            text = line.text,
            style = style,
            color = Color(0xFF0369A1).copy(alpha = dimAlpha * 0.45f),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            // Layer 1: Ambient soft bloom wash
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF00E5FF).copy(alpha = 0.45f * flicker),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .blur(14.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            // Layer 2: Intense inner tube glow
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF38BDF8).copy(alpha = 0.85f * flicker),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .blur(4.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            // Layer 3: High-luminance core filament
            Text(
                text = line.text,
                style = style.copy(
                    shadow = Shadow(
                        color = Color(0xFF00F5FF).copy(alpha = flicker),
                        offset = Offset(0f, 0f),
                        blurRadius = 14f,
                    ),
                ),
                color = Color.White,
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * Split-slice digital glitch distortion effect (fx-glitch).
 * Horizontal slice tearing with cyan and magenta chromatic channel displacement,
 * micro-jitter bursts, and VHS scanline interference.
 */
@Composable
private fun GlitchLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "glitchCycle")
    val glitchTick by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 60f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glitchTick",
    )

    val isGlitching = (glitchTick.toInt() % 11 == 0 || glitchTick.toInt() % 19 == 0)
    val shiftX = if (isGlitching) (if (glitchTick.toInt() % 2 == 0) 5.dp else (-5).dp) else 0.dp

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color(0xFF64748B).copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            // Cyan channel slice (upper half displacement)
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF00FFFF).copy(alpha = if (isGlitching) 0.85f else 0.4f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(x = -shiftX - 2.dp)
                    .drawWithContent {
                        clipRect(bottom = size.height * 0.55f) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .then(sweep),
            )

            // Magenta channel slice (lower half displacement)
            Text(
                text = line.text,
                style = style,
                color = Color(0xFFFF007F).copy(alpha = if (isGlitching) 0.85f else 0.4f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(x = shiftX + 2.dp)
                    .drawWithContent {
                        clipRect(top = size.height * 0.45f) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .then(sweep),
            )

            // Core text with CRT scanline flicker
            Text(
                text = line.text,
                style = style.copy(
                    shadow = Shadow(
                        color = if (isGlitching) Color(0xFF00FFFF) else Color(0xFFFF007F).copy(alpha = 0.6f),
                        offset = Offset(if (isGlitching) 2f else 0f, 0f),
                        blurRadius = 8f,
                    ),
                ),
                color = Color.White,
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep).drawWithContent {
                    drawContent()
                    if (isGlitching) {
                        val lineY = (glitchTick * 7f) % size.height
                        drawLine(
                            color = Color.White.copy(alpha = 0.65f),
                            start = Offset(0f, lineY),
                            end = Offset(size.width, lineY),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                },
            )
        }
    }
}

/**
 * Undulating ocean liquid wave effect (fx-liquid).
 * Hollow typography containing a rising fluid wave meniscus in vibrant
 * turquoise and blue shades, continuously sloshing inside the letters.
 */
@Composable
private fun LiquidLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = 0.dp,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "liquidWave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val liquidBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF67E8F9), // Aqua Crest
                Color(0xFF06B6D4), // Cyan
                Color(0xFF0284C7), // Sky Blue
                Color(0xFF1D4ED8), // Royal Deep Blue
            ),
        )
    }

    val liquidProgress = when {
        isSung -> 0.82f
        isInProgress && line.text.isNotEmpty() -> {
            val revealed = line.revealedChars(position, effectiveEnd)
            (0.2f + 0.65f * (revealed / line.text.length.toFloat())).coerceIn(0.2f, 0.85f)
        }
        else -> 0.25f
    }

    val drawLiquid = Modifier.drawWithContent {
        val waveBaseY = size.height * (1f - liquidProgress)
        val amplitude = 5.dp.toPx()
        val wavePath = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, waveBaseY + sin(wavePhase) * amplitude)
            var x = 0f
            val step = 10f
            while (x <= size.width) {
                val y = waveBaseY + sin(x / 30f + wavePhase) * amplitude
                lineTo(x, y)
                x += step
            }
            lineTo(size.width, size.height)
            close()
        }
        clipPath(wavePath) {
            this@drawWithContent.drawContent()
        }
    }

    Box(modifier.then(tapSeek)) {
        // Translucent base
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        // Filled undulating liquid wave
        Text(
            text = line.text,
            style = style.copy(
                brush = liquidBrush,
                shadow = Shadow(
                    color = Color(0xFF06B6D4).copy(alpha = 0.8f),
                    offset = Offset(0f, 1f),
                    blurRadius = 8f,
                ),
            ),
            maxLines = maxLines,
            overflow = overflow,
            modifier = room.then(drawLiquid),
        )
    }
}

/**
 * Living celestial northern lights effect (fx-aurora).
 * Flowing iridescent holographic spectrum (mint, cyan, violet, magenta, amber)
 * constantly translating and shimmering across the letters with an ethereal aura.
 */
@Composable
private fun AuroraLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "auroraShift")
    val auroraPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "auroraPhase",
    )

    val auroraColors = remember {
        listOf(
            Color(0xFF00FFA3), // Mint
            Color(0xFF00D8F6), // Cyan
            Color(0xFF7000FF), // Violet
            Color(0xFFFF007A), // Magenta
            Color(0xFFFFBE0B), // Gold
            Color(0xFF00FFA3), // Mint loop
        )
    }

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            val auroraBrush = remember(auroraPhase) {
                Brush.linearGradient(
                    colors = auroraColors,
                    start = Offset(auroraPhase, 0f),
                    end = Offset(auroraPhase + 650f, 300f),
                    tileMode = TileMode.Repeated,
                )
            }

            // Ethereal atmospheric haze
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF7000FF).copy(alpha = 0.35f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .blur(14.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            // Celestial iridescent aurora text
            Text(
                text = line.text,
                style = style.copy(
                    brush = auroraBrush,
                    shadow = Shadow(
                        color = Color.White.copy(alpha = 0.75f),
                        offset = Offset(0f, 0f),
                        blurRadius = 8f,
                    ),
                ),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * Volcanic incandescent magma effect (fx-ember).
 * Dark volcanic rock typography with breathing molten lava heat pulses,
 * cracking gold/orange magma veins, and incandescent fiery embers.
 */
@Composable
private fun EmberLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "emberPulse")
    val heatPulse by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "heatPulse",
    )

    val emberSpectrum = remember {
        listOf(
            Color(0xFFFF1E00), // Lava Red
            Color(0xFFFF6D00), // Molten Orange
            Color(0xFFFFD600), // Incandescent Gold
            Color(0xFFFF3D00), // Flare Red
        )
    }

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        // Cooled volcanic charcoal
        Text(
            text = line.text,
            style = style,
            color = Color(0xFF78716C).copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            // Molten heat aura
            Text(
                text = line.text,
                style = style,
                color = Color(0xFFFF3D00).copy(alpha = 0.5f * heatPulse),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(y = (-2).dp)
                    .blur(12.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            // Incandescent magma text
            Text(
                text = line.text,
                style = style.copy(
                    brush = Brush.linearGradient(
                        colors = emberSpectrum,
                        start = Offset(0f, 0f),
                        end = Offset(450f * heatPulse, 200f),
                        tileMode = TileMode.Repeated,
                    ),
                    shadow = Shadow(
                        color = Color(0xFFFF9100).copy(alpha = heatPulse),
                        offset = Offset(0f, -2f),
                        blurRadius = 14f * heatPulse,
                    ),
                ),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * Specular liquid metallic chrome effect (fx-chrome).
 * Highly reflective liquid silver finish with a 45-degree sweeping lens glare
 * beam slicing across the typography.
 */
@Composable
private fun ChromeLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "chromeGlare")
    val glareOffset by infiniteTransition.animateFloat(
        initialValue = -200f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glareOffset",
    )

    val chromeBaseColors = remember {
        listOf(
            Color(0xFFCBD5E1), // Platinum
            Color(0xFFFFFFFF), // Specular White
            Color(0xFF475569), // Slate Steel
            Color(0xFFF1F5F9), // Silver
            Color(0xFF334155), // Charcoal
            Color(0xFFFFFFFF), // Highlight
        )
    }

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            val glareBrush = remember(glareOffset) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.85f),
                        Color.Transparent,
                    ),
                    start = Offset(glareOffset - 120f, 0f),
                    end = Offset(glareOffset + 120f, 150f),
                )
            }

            // Liquid mercury metallic text
            Text(
                text = line.text,
                style = style.copy(
                    brush = Brush.verticalGradient(chromeBaseColors),
                    shadow = Shadow(
                        color = Color(0xFF64748B).copy(alpha = 0.7f),
                        offset = Offset(0f, 2f),
                        blurRadius = 4f,
                    ),
                ),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )

            // Sweeping specular beam
            Text(
                text = line.text,
                style = style.copy(brush = glareBrush),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * 1980s retro cathode ray tube terminal effect (fx-crt).
 * Vintage green phosphor bloom, continuous television scanline interference,
 * and rolling CRT raster refresh beam.
 */
@Composable
private fun CrtMatrixLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "crtScan")
    val scanlinePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanlinePhase",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        // Dim retro phosphor base
        Text(
            text = line.text,
            style = style,
            color = Color(0xFF14532D).copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            // Phosphor tube glow
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF22C55E).copy(alpha = 0.45f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .blur(8.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            // Sharp CRT green phosphor with TV scanlines and roll bar
            Text(
                text = line.text,
                style = style.copy(
                    shadow = Shadow(
                        color = Color(0xFF22C55E),
                        offset = Offset(0f, 0f),
                        blurRadius = 6f,
                    ),
                ),
                color = Color(0xFF4ADE80),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep).drawWithContent {
                    drawContent()
                    val lineSpacing = 3.dp.toPx()
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.35f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                        y += lineSpacing
                    }
                    val rollY = scanlinePhase * size.height
                    drawLine(
                        color = Color(0xFF86EFAC).copy(alpha = 0.25f),
                        start = Offset(0f, rollY),
                        end = Offset(size.width, rollY),
                        strokeWidth = 3.dp.toPx(),
                    )
                },
            )
        }
    }
}

/**
 * Fluid sinusoidal bouncing wave typography (fx-wave).
 * Words physically oscillate up and down in a fluid undulating wave motion,
 * like musical notes or water ripples.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaveLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = 0.dp,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "waveCycle")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val words = remember(line.text) { line.text.split(Regex("\\s+")).filter { it.isNotEmpty() } }

    if (maxLines == 1) {
        Row(
            modifier = modifier.then(tapSeek).then(room),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            words.forEachIndexed { index, word ->
                val wordOffset = (sin(wavePhase + index * 0.7f) * 4f).dp
                Text(
                    text = if (index == words.lastIndex) word else "$word ",
                    style = style,
                    color = if (isSung || isInProgress) Color(0xFF38BDF8) else Color.White.copy(alpha = dimAlpha),
                    maxLines = 1,
                    overflow = overflow,
                    modifier = Modifier.offset(y = wordOffset),
                )
            }
        }
    } else {
        FlowRow(
            modifier = modifier.then(tapSeek).then(room),
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            words.forEachIndexed { index, word ->
                val wordOffset = (sin(wavePhase + index * 0.65f) * 7.5f).dp
                Text(
                    text = "$word ",
                    style = style.copy(
                        shadow = if (isSung || isInProgress) Shadow(
                            color = Color(0xFF38BDF8).copy(alpha = 0.75f),
                            offset = Offset(0f, 2f),
                            blurRadius = 8f,
                        ) else null,
                    ),
                    color = if (isSung || isInProgress) Color(0xFFE0F2FE) else Color.White.copy(alpha = dimAlpha),
                    modifier = Modifier.offset(y = wordOffset),
                )
            }
        }
    }
}

/**
 * Smoke-Signal lyrics effect.
 * Sung words materialize out of swirling mystical vapor clouds.
 * Rising smoke vapor layers drift upwards and dissipate as words are voiced.
 */
@Composable
private fun SmokeSignalLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "smokeDrift")
    val smokePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "smokePhase",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            val driftY1 = -(smokePhase * 12f).dp
            val driftX1 = (kotlin.math.sin(smokePhase * 6.28f) * 6f).dp
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF94A3B8).copy(alpha = (1f - smokePhase) * 0.45f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(x = driftX1, y = driftY1)
                    .blur(10.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            val driftY2 = -(((smokePhase + 0.5f) % 1f) * 16f).dp
            val driftX2 = (kotlin.math.cos(smokePhase * 6.28f) * 8f).dp
            Text(
                text = line.text,
                style = style,
                color = Color(0xFFCBD5E1).copy(alpha = (1f - ((smokePhase + 0.5f) % 1f)) * 0.35f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(x = driftX2, y = driftY2)
                    .blur(16.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            Text(
                text = line.text,
                style = style.copy(
                    shadow = Shadow(
                        color = Color(0xFFE2E8F0).copy(alpha = 0.8f),
                        offset = Offset(0f, -2f),
                        blurRadius = 12f,
                    ),
                ),
                color = Color.White,
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * Ghostwrite: Spectral phantom typography.
 * Words materialize from an otherworldly mist with breathing ectoplasm glow
 * and trailing spirit pen echoes drifting above the lyrics.
 */
@Composable
private fun GhostwriteLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "ghostBreathing")
    val ghostPulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ghostPulse",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )

        if (isInProgress || isSung) {
            Text(
                text = line.text,
                style = style,
                color = Color(0xFF5EEAD4).copy(alpha = ghostPulse * 0.22f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(y = (-6).dp)
                    .blur(10.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            Text(
                text = line.text,
                style = style,
                color = Color(0xFFA7F3D0).copy(alpha = ghostPulse * 0.35f),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room
                    .offset(y = (-3).dp)
                    .blur(5.dp, BlurredEdgeTreatment.Unbounded)
                    .then(sweep),
            )

            Text(
                text = line.text,
                style = style.copy(
                    shadow = Shadow(
                        color = Color(0xFF5EEAD4).copy(alpha = ghostPulse),
                        offset = Offset(0f, 0f),
                        blurRadius = 16f,
                    ),
                ),
                color = Color(0xFFF0FDFA),
                maxLines = maxLines,
                overflow = overflow,
                modifier = room.then(sweep),
            )
        }
    }
}

/**
 * Equalizer: Kinetic audio-reactive spectrum visualizer.
 * Dynamic multi-band frequency visualizer bars leap from the active lyric line
 * dancing in rhythm to the track's tempo and vocal amplitude.
 */
@Composable
private fun EqualizerLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineEndMs: Long = line.endMs,
    glowRoom: Dp = GLOW_ROOM,
    onSeekToPosition: ((Long) -> Unit)? = null,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier
    val effectiveEnd = if (lineEndMs > line.timeMs) lineEndMs else line.endMs

    val infiniteTransition = rememberInfiniteTransition(label = "eqBounce")
    val eqAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "eqAnim",
    )

    val tapSeek = if (onSeekToPosition != null) {
        Modifier.clickable { onSeekToPosition(line.timeMs) }
    } else Modifier

    val position = clock.longValue
    val isSung = position >= effectiveEnd && effectiveEnd > line.timeMs
    val isInProgress = position in (line.timeMs until effectiveEnd)

    val drawEq = Modifier.drawWithContent {
        drawContent()
        if (isInProgress) {
            val measured = layout ?: return@drawWithContent
            val revealed = line.revealedChars(position, effectiveEnd)
            val edge = revealed.coerceIn(0f, line.text.length.toFloat())
            if (line.text.isEmpty()) return@drawWithContent
            val visualLine = measured.getLineForOffset(edge.toInt().coerceIn(0, line.text.length - 1))
            val start = measured.getLineStart(visualLine)
            val end = measured.getLineEnd(visualLine, visibleEnd = true)
            val currentX = horizontalAt(measured, edge, start, end)
            val baselineY = measured.getLineTop(visualLine) - 2.dp.toPx()

            val barCount = 5
            val barWidth = 3.dp.toPx()
            val barGap = 2.5.dp.toPx()
            val totalW = barCount * barWidth + (barCount - 1) * barGap
            val startX = (currentX - totalW / 2).coerceAtLeast(0f)

            for (i in 0 until barCount) {
                val harmonic = sin(eqAnim * (1 + i * 0.7f) + i * 1.2f).toFloat()
                val heightFraction = (0.25f + 0.75f * ((harmonic + 1f) / 2f)).coerceIn(0.2f, 1f)
                val barH = 14.dp.toPx() * heightFraction
                val bx = startX + i * (barWidth + barGap)

                val barColor = when (i) {
                    0 -> Color(0xFF00F5D4)
                    1 -> Color(0xFF10B981)
                    2 -> Color(0xFFFBBF24)
                    3 -> Color(0xFFF97316)
                    else -> Color(0xFFF43F5E)
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(bx, baselineY - barH),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }
        }
    }

    val sweep = Modifier.drawWithContent {
        when {
            isSung || (isInProgress && !line.isWordSynced) -> drawContent()
            position <= line.timeMs -> Unit
            else -> layout?.let { sweepTo(it, line.revealedChars(position, effectiveEnd)) }
        }
    }

    Box(modifier.then(tapSeek)) {
        Text(
            text = line.text,
            style = style,
            color = Color.White.copy(alpha = dimAlpha),
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout = it },
            modifier = room,
        )
        Text(
            text = line.text,
            style = style.copy(
                shadow = Shadow(
                    color = Color(0xFF00F5D4).copy(alpha = 0.5f),
                    offset = Offset(0f, 0f),
                    blurRadius = 8f,
                ),
            ),
            color = Color.White,
            maxLines = maxLines,
            overflow = overflow,
            modifier = room.then(sweep).then(drawEq),
        )
    }
}


/**
 * Apple Music's lyrics view: big tight type, the playing line crisp and
 * everything else falling out of focus the further it is from it. Blur needs
 * API 31+, so alpha carries the same hierarchy on older devices.
 *
 * Scrolling by hand clears the blur and suspends the auto-follow, so you can
 * read ahead; a couple of seconds after you stop it snaps back to the song.
 */
@Composable
private fun LyricsPanel(
    lines: List<LyricLine>,
    positionMs: Long,
    isPlaying: Boolean,
    onSeekToLine: (Long) -> Unit,
    lyricsUnavailable: Boolean = false,
    lyricsOffsetMs: Long = 0L,
    onUserInteraction: () -> Unit = {},
    onLineLongClick: ((LyricLine) -> Unit)? = null,
    lyricsSource: LyricsSource? = null,
    lyricsSongwriters: List<String> = emptyList(),
    artist: String = "",
    title: String = "",
    album: String = "",
    onSwitchSource: (() -> Unit)? = null,
    onScrollDirection: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val displayLines = remember(lines) { lines.withKaraokeSyllables() }
    val isPlain = remember(displayLines) { displayLines.any { it.isEstimatedTiming } }
    val effectiveLines = remember(displayLines, isPlain) {
        if (!isPlain && displayLines.isNotEmpty()) {
            val first = displayLines.first()
            if (!first.isGap && first.timeMs >= 1500L) {
                listOf(LyricLine(timeMs = 0L, text = "")) + displayLines
            } else {
                displayLines
            }
        } else {
            displayLines
        }
    }
    val effectiveSongwriters = remember(lyricsSongwriters, artist) {
        if (lyricsSongwriters.isNotEmpty()) {
            lyricsSongwriters
        } else if (artist.isNotBlank() && artist != "Unknown") {
            artist.split(",", "&", "feat.", "ft.", "Feat.", "Ft.", " / ").map { it.trim() }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }
    }
    val livePositionMs = LocalPlaybackPositionMs.current().let { if (it > 0L) it else positionMs }
    val clock = rememberLyricClock(livePositionMs, isPlaying, if (isPlain) 0L else lyricsOffsetMs)

    // Which line is playing right now: the last one whose stamp has passed.
    val activeLine by remember(effectiveLines, clock, isPlain) {
        derivedStateOf {
            if (isPlain) -1 else effectiveLines.indexOfLast { it.timeMs <= clock.longValue }
        }
    }
    val alsoActive by remember(effectiveLines, activeLine, clock, isPlain) {
        derivedStateOf {
            if (isPlain || activeLine < 0) -1 else {
                val previous = activeLine - 1
                val line = effectiveLines.getOrNull(previous)
                if (line != null && line.hasKnownEnd && clock.longValue < line.endMs) previous else -1
            }
        }
    }
    val listState = rememberLazyListState()
    val keepScroll = remember(listState, onScrollDirection) {
        if (onScrollDirection != null) {
            lyricsScrollConnection(listState, onScrollDirection)
        } else {
            keepScrollInList(listState)
        }
    }
    var browsing by remember { mutableStateOf(false) }
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lyricsPosition by AppSettings.lyricsPosition.collectAsStateWithLifecycle()
    val lyricsAnimationStyle by AppSettings.lyricsAnimationStyle.collectAsStateWithLifecycle()
    val lyricsTextSize by AppSettings.lyricsTextSize.collectAsStateWithLifecycle()
    val lyricsLineSpacing by AppSettings.lyricsLineSpacing.collectAsStateWithLifecycle()
    val lyricsGlowEffect by AppSettings.lyricsGlowEffect.collectAsStateWithLifecycle()
    val lyricsAutoScroll by AppSettings.lyricsAutoScroll.collectAsStateWithLifecycle()
    val lyricsClickSeek by AppSettings.lyricsClickSeek.collectAsStateWithLifecycle()

    val isSlideStyle = lyricsAnimationStyle == LyricsAnimationStyle.SLIDE && !reduceAnimation
    val isAppleStyle = lyricsAnimationStyle == LyricsAnimationStyle.APPLE && !reduceAnimation
    val isGlowStyle = (
        lyricsAnimationStyle == LyricsAnimationStyle.NEON ||
        lyricsAnimationStyle == LyricsAnimationStyle.GLITCH ||
        lyricsAnimationStyle == LyricsAnimationStyle.LIQUID ||
        lyricsAnimationStyle == LyricsAnimationStyle.AURORA ||
        lyricsAnimationStyle == LyricsAnimationStyle.EMBER ||
        lyricsAnimationStyle == LyricsAnimationStyle.CHROME ||
        lyricsAnimationStyle == LyricsAnimationStyle.CRT ||
        lyricsAnimationStyle == LyricsAnimationStyle.WAVE ||
        lyricsAnimationStyle == LyricsAnimationStyle.SMOKE_SIGNAL ||
        lyricsAnimationStyle == LyricsAnimationStyle.EQUALIZER ||
        lyricsAnimationStyle == LyricsAnimationStyle.GHOSTWRITE ||
        lyricsGlowEffect
    ) && lyricsAnimationStyle != LyricsAnimationStyle.NONE
    val glowing = isGlowStyle && !reduceAnimation && !reduceDynamicBlur &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) browsing = true
        }
    }

    val currentLine by rememberUpdatedState(activeLine)
    val activeOnScreen by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any { it.index == currentLine }
        }
    }
    LaunchedEffect(browsing, activeOnScreen, listState.isScrollInProgress) {
        if (browsing && activeOnScreen && !listState.isScrollInProgress) {
            delay(600)
            browsing = false
        }
    }

    LaunchedEffect(browsing, listState.isScrollInProgress) {
        if (browsing && !listState.isScrollInProgress) {
            delay(5_000)
            browsing = false
        }
    }

    var placed by remember(effectiveLines) { mutableStateOf(false) }
    LaunchedEffect(activeLine, browsing, lyricsAutoScroll, isPlain) {
        if (!isPlain && lyricsAutoScroll && !browsing && !listState.isScrollInProgress &&
            activeLine >= 0 && activeLine in effectiveLines.indices
        ) {
            val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }
                .first { it > 0 }
            val itemInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == activeLine }
            val itemHeight = itemInfo?.size ?: (viewport / 8)
            val centerOffset = (viewport / 5).coerceAtLeast(0)
            if (!placed) {
                listState.scrollToItem(activeLine, -centerOffset)
                placed = true
            } else {
                listState.animateScrollToItem(activeLine, -centerOffset)
            }
        }
    }

    if (effectiveLines.isEmpty()) {
        if (!lyricsUnavailable) {
            LyricsLoadingSkeleton(modifier = modifier)
        } else {
            Box(modifier, contentAlignment = Alignment.Center) {
                Text(
                    text = "No lyrics for this track",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .bleedHorizontally(PLAYER_GUTTER)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onUserInteraction()
                }
            }
            .nestedScroll(keepScroll)
            .fadingEdges(),
        contentPadding = PaddingValues(
            vertical = 40.dp - GLOW_ROOM,
            horizontal = PLAYER_GUTTER - GLOW_ROOM,
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        itemsIndexed(effectiveLines, key = { index, line -> "$index:${line.timeMs}:${line.text.take(12)}" }) { index, line ->
            val isActive = index == activeLine || index == alsoActive
            val distance = if (activeLine >= 0) abs(index - activeLine) else 0
            val isUserScrolling = browsing || listState.isScrollInProgress
            val lineAlpha by animateFloatAsState(
                targetValue = when {
                    isPlain -> 0.85f
                    isActive -> 1f
                    isUserScrolling -> 0.45f
                    distance == 1 -> 0.45f
                    distance == 2 -> 0.35f
                    else -> 0.25f
                },
                animationSpec = tween(durationMillis = 350),
                label = "lyricAlpha",
            )
            val offset = index - (if (activeLine >= 0) activeLine else 0)

            if (line.isGap) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = (lyricsLineSpacing / 2).dp),
                    contentAlignment = when (lyricsPosition) {
                        LyricsPosition.LEFT -> Alignment.CenterStart
                        LyricsPosition.CENTER -> Alignment.Center
                        LyricsPosition.RIGHT -> Alignment.CenterEnd
                    },
                ) {
                    InstrumentalDots(
                        isActive = isActive,
                        alpha = lineAlpha,
                        onClick = {
                            onUserInteraction()
                            if (!isPlain && lyricsClickSeek) onSeekToLine(line.timeMs)
                        },
                    )
                }
            } else {
                val baseSize = lyricsTextSize.sp
                val baseLineHeight = (lyricsTextSize * 1.22f).sp
                val style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = baseSize,
                    lineHeight = baseLineHeight,
                    textAlign = when (lyricsPosition) {
                        LyricsPosition.LEFT -> TextAlign.Start
                        LyricsPosition.CENTER -> TextAlign.Center
                        LyricsPosition.RIGHT -> TextAlign.End
                    },
                )
                val targetScale = when {
                    lyricsAnimationStyle == LyricsAnimationStyle.NONE -> 1f
                    isAppleStyle -> if (isActive) 1.07f else 0.98f
                    isActive -> 1.04f
                    else -> 1f
                }
                val scale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = when {
                        isAppleStyle -> spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
                        lyricsAnimationStyle == LyricsAnimationStyle.NONE -> snap()
                        else -> tween(durationMillis = 400)
                    },
                    label = "lyricScale",
                )
                val glow by animateFloatAsState(
                    targetValue = if (isActive && glowing && !isUserScrolling) GLOW_ALPHA else 0f,
                    animationSpec = tween(durationMillis = 420),
                    label = "lyricGlow",
                )
                val slideOffsetX by animateFloatAsState(
                    targetValue = if (!isSlideStyle || isActive) 0f else {
                        when (lyricsPosition) {
                            LyricsPosition.LEFT -> 24f
                            LyricsPosition.RIGHT -> -24f
                            LyricsPosition.CENTER -> if (offset % 2 == 0) 18f else -18f
                        }
                    },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    label = "lyricSlideX",
                )
                val appleOffsetY by animateFloatAsState(
                    targetValue = if (isAppleStyle && !isActive) 3f else 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
                    label = "lyricAppleY",
                )
                val shape = Modifier
                    .fillMaxWidth()
                    .padding(vertical = (lyricsLineSpacing / 2).dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        if (isSlideStyle) {
                            translationX = slideOffsetX.dp.toPx()
                        }
                        if (isAppleStyle) {
                            translationY = appleOffsetY.dp.toPx()
                        }
                        transformOrigin = when (lyricsPosition) {
                            LyricsPosition.LEFT -> TransformOrigin(0f, 0.5f)
                            LyricsPosition.CENTER -> TransformOrigin(0.5f, 0.5f)
                            LyricsPosition.RIGHT -> TransformOrigin(1f, 0.5f)
                        }
                        alpha = lineAlpha
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (onLineLongClick != null && line.text.isNotBlank()) {
                            Modifier.pointerInput(line) {
                                detectTapGestures(
                                    onLongPress = {
                                        onUserInteraction()
                                        onLineLongClick(line)
                                    },
                                )
                            }
                        } else Modifier
                    )

                val nextLine = effectiveLines.getOrNull(index + 1)
                val lineEndMs = if (line.hasKnownEnd) {
                    line.endMs
                } else {
                    val nextStart = nextLine?.timeMs
                    if (nextStart != null && nextStart > line.timeMs) {
                        val gap = nextStart - line.timeMs
                        if (gap > 6_000L) {
                            val estDuration = (line.text.length * 160L).coerceIn(2_500L, 7_000L)
                            line.timeMs + minOf(estDuration, gap - 500L)
                        } else {
                            nextStart - 200L
                        }
                    } else {
                        line.timeMs + 4_000L
                    }
                }

                val seekCallback = if (lyricsClickSeek && !isPlain) onSeekToLine else null

                // Lead and answering vocal are one row: they are one line of
                // the song, they scale and dim together, and tapping either
                // seeks to the same place.
                Column(
                    modifier = shape,
                    horizontalAlignment = when (lyricsPosition) {
                        LyricsPosition.LEFT -> Alignment.Start
                        LyricsPosition.CENTER -> Alignment.CenterHorizontally
                        LyricsPosition.RIGHT -> Alignment.End
                    },
                ) {
                    PanelVoice(
                        line = line,
                        clock = clock,
                        style = style,
                        isActive = isActive,
                        browsing = browsing,
                        glowAlpha = glow,
                        room = GLOW_ROOM,
                        modifier = Modifier.fillMaxWidth(),
                        animationStyle = lyricsAnimationStyle,
                        lineEndMs = lineEndMs,
                        lyricsPosition = lyricsPosition,
                        onSeekToPosition = seekCallback,
                        onLineLongClick = onLineLongClick,
                    )
                    line.romanizedText?.takeIf { it.isNotBlank() }?.let { roman ->
                        Text(
                            text = roman,
                            style = style.copy(
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                                fontWeight = FontWeight.Normal,
                                fontStyle = FontStyle.Italic,
                            ),
                            color = Color.White.copy(alpha = if (isActive) 0.85f else 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = GLOW_ROOM, end = GLOW_ROOM, top = 2.dp, bottom = 4.dp),
                        )
                    }
                    line.background?.let { backing ->
                        PanelVoice(
                            line = backing.withoutBracketPunctuation(),
                            clock = clock,
                            style = style.copy(
                                fontSize = BACKING_FONT_SIZE,
                                lineHeight = BACKING_LINE_HEIGHT,
                            ),
                            isActive = isActive,
                            browsing = browsing,
                            // No bloom on the second voice. The glow marks
                            // what is being sung *at you*; putting it on both
                            // makes the row read as two equal lines, which is
                            // the thing this split exists to stop.
                            glowAlpha = 0f,
                            room = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                // No top inset: the lead's own bottom room is
                                // the gap, which leaves the two voices closer
                                // to each other than to the rows either side.
                                .padding(start = GLOW_ROOM, end = GLOW_ROOM, bottom = GLOW_ROOM)
                                .graphicsLayer { alpha = BACKING_ALPHA },
                            animationStyle = lyricsAnimationStyle,
                            lineEndMs = lineEndMs,
                            lyricsPosition = lyricsPosition,
                            onSeekToPosition = seekCallback,
                        )
                        backing.romanizedText?.takeIf { it.isNotBlank() }?.let { bgRoman ->
                            Text(
                                text = bgRoman,
                                style = style.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontStyle = FontStyle.Italic,
                                ),
                                color = Color.White.copy(alpha = if (isActive) 0.70f else 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = GLOW_ROOM, end = GLOW_ROOM, top = 1.dp, bottom = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        item(key = "lyrics_attribution_footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = GLOW_ROOM + 4.dp, end = GLOW_ROOM + 4.dp, top = 28.dp, bottom = 96.dp),
            ) {
                if (lyricsSource != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = "Source ",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                            color = Color.White.copy(alpha = 0.50f),
                        )
                        Text(
                            text = lyricsSource.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
                if (effectiveSongwriters.isNotEmpty()) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = Color.White.copy(alpha = 0.50f),
                                ),
                            ) {
                                append("Songwriters ")
                            }
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 14.5.sp,
                                    color = Color.White.copy(alpha = 0.70f),
                                ),
                            ) {
                                append(effectiveSongwriters.joinToString(", "))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 22.sp,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Elegant 3-dot pulsing wave indicator for instrumental intro and breaks.
 * Synchronized with song rhythm, scaling smoothly when active.
 */
@Composable
private fun InstrumentalDots(
    isActive: Boolean,
    alpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "instrumentalWave")

    val dotScale0 by if (isActive) {
        infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.32f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot0",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    val dotScale1 by if (isActive) {
        infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.32f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600, delayMillis = 180, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot1",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    val dotScale2 by if (isActive) {
        infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.32f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600, delayMillis = 360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot2",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val scales = listOf(dotScale0, dotScale1, dotScale2)
        scales.forEach { scale ->
            Box(
                modifier = Modifier
                    .size(8.5.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (isActive) 1f else alpha.coerceIn(0.18f, 0.45f))),
            )
        }
    }
}

/**
 * Dynamic Apple Music Sing style live syllable and word-by-word sing-along view.
 * Each word dynamically scales up with energetic bounce following vocal tempo,
 * emits a real-time luminous bloom when sung, and allows direct word-tap seeking.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveKaraokeSingVoice(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    glowAlpha: Float,
    room: Dp,
    modifier: Modifier = Modifier,
    lyricsPosition: LyricsPosition = LyricsPosition.LEFT,
    onSeekToWord: ((Long) -> Unit)? = null,
) {
    val position = clock.longValue
    val arrangement = when (lyricsPosition) {
        LyricsPosition.LEFT -> Arrangement.Start
        LyricsPosition.CENTER -> Arrangement.Center
        LyricsPosition.RIGHT -> Arrangement.End
    }

    FlowRow(
        horizontalArrangement = arrangement,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.then(if (room > 0.dp) Modifier.padding(room) else Modifier),
    ) {
        line.words.forEach { word ->
            val isWordActive = position in word.startMs..word.endMs
            val isWordSung = position > word.endMs
            val wordDuration = (word.endMs - word.startMs).coerceAtLeast(1L)
            val wordProgress = if (isWordActive) {
                ((position - word.startMs).toFloat() / wordDuration).coerceIn(0f, 1f)
            } else 0f

            // Apple Music Sing real-time vocal tempo bounce (spring/sine peak up to ~1.12x)
            val bounceScale = if (isWordActive) {
                1f + 0.12f * sin(wordProgress * PI.toFloat()).coerceAtLeast(0f)
            } else 1f

            val wordAlpha = when {
                isWordActive || isWordSung -> 1f
                else -> dimAlpha
            }

            val wordGlowIntensity = if (isWordActive && glowAlpha > 0.01f) {
                glowAlpha * (0.4f + 0.6f * sin(wordProgress * PI.toFloat()).coerceIn(0f, 1f))
            } else 0f

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.5.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .then(
                        if (onSeekToWord != null) {
                            Modifier.clickable { onSeekToWord(word.startMs) }
                        } else Modifier
                    )
                    .graphicsLayer {
                        scaleX = bounceScale
                        scaleY = bounceScale
                        alpha = wordAlpha
                    },
            ) {
                if (wordGlowIntensity > 0.01f) {
                    Text(
                        text = word.text,
                        style = style,
                        color = Color.White,
                        modifier = Modifier
                            .graphicsLayer { alpha = wordGlowIntensity }
                            .blur(GLOW_RADIUS, BlurredEdgeTreatment.Unbounded),
                    )
                }
                Text(
                    text = word.text,
                    style = style,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * One voice of a row in [LyricsPanel] - the lead, or the answering line drawn
 * under it.
 */
@Composable
private fun PanelVoice(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    isActive: Boolean,
    browsing: Boolean,
    glowAlpha: Float,
    room: Dp,
    modifier: Modifier = Modifier,
    animationStyle: LyricsAnimationStyle = LyricsAnimationStyle.FADE,
    lineEndMs: Long = line.endMs,
    lyricsPosition: LyricsPosition = LyricsPosition.LEFT,
    onSeekToPosition: ((Long) -> Unit)? = null,
    onLineLongClick: ((LyricLine) -> Unit)? = null,
) {
    val tail by animateFloatAsState(
        targetValue = if (isActive) UNSUNG_ALPHA else 1f,
        label = "lyricTail",
    )

    // When the line is actively playing and has words, render Apple Music Sing style live syllable/word bounce & glow
    val isKaraokeStyle = animationStyle == LyricsAnimationStyle.APPLE
    if (isActive && line.words.isNotEmpty() && isKaraokeStyle) {
        LiveKaraokeSingVoice(
            line = line,
            clock = clock,
            style = style,
            dimAlpha = tail,
            glowAlpha = glowAlpha,
            room = room,
            modifier = modifier,
            lyricsPosition = lyricsPosition,
            onSeekToWord = onSeekToPosition,
        )
        return
    }

    if (isActive) {
        when (animationStyle) {
            LyricsAnimationStyle.TYPEWRITER -> {
                TypewriterLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.NEON -> {
                NeonLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.GLITCH -> {
                GlitchLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.LIQUID -> {
                LiquidLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.AURORA -> {
                AuroraLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.EMBER -> {
                EmberLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.CHROME -> {
                ChromeLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.CRT -> {
                CrtMatrixLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.WAVE -> {
                WaveLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.SMOKE_SIGNAL -> {
                SmokeSignalLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.EQUALIZER -> {
                EqualizerLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            LyricsAnimationStyle.GHOSTWRITE -> {
                GhostwriteLyricLine(
                    line = line,
                    clock = clock,
                    style = style,
                    dimAlpha = tail,
                    modifier = modifier,
                    lineEndMs = lineEndMs,
                    glowRoom = room,
                    onSeekToPosition = onSeekToPosition,
                )
                return
            }
            else -> Unit
        }
    }

    val shouldSweep = when (animationStyle) {
        LyricsAnimationStyle.NONE -> false
        LyricsAnimationStyle.APPLE -> isActive
        LyricsAnimationStyle.SLIDE, LyricsAnimationStyle.FADE -> isActive && line.isWordSynced
        LyricsAnimationStyle.TYPEWRITER, LyricsAnimationStyle.NEON, LyricsAnimationStyle.GLITCH,
        LyricsAnimationStyle.LIQUID, LyricsAnimationStyle.AURORA, LyricsAnimationStyle.EMBER,
        LyricsAnimationStyle.CHROME, LyricsAnimationStyle.CRT, LyricsAnimationStyle.WAVE,
        LyricsAnimationStyle.SMOKE_SIGNAL, LyricsAnimationStyle.EQUALIZER,
        LyricsAnimationStyle.GHOSTWRITE -> false
    }

    if (shouldSweep) {
        SweptLyricLine(
            line = line,
            clock = clock,
            style = style,
            dimAlpha = tail,
            modifier = modifier,
            glowAlpha = glowAlpha,
            glowRoom = room,
            lineEndMs = lineEndMs,
            onSeekToPosition = onSeekToPosition,
        )
    } else {
        val tapModifier = if (onSeekToPosition != null || onLineLongClick != null) {
            Modifier.pointerInput(line) {
                detectTapGestures(
                    onTap = { onSeekToPosition?.invoke(line.timeMs) },
                    onLongPress = { onLineLongClick?.invoke(line) },
                )
            }
        } else Modifier

        if (glowAlpha > 0.01f && isActive) {
            Box(modifier.then(tapModifier)) {
                Text(
                    text = line.text,
                    style = style,
                    color = Color.White,
                    modifier = Modifier
                        .graphicsLayer { alpha = glowAlpha * 0.75f }
                        .blur(GLOW_RADIUS, BlurredEdgeTreatment.Unbounded)
                        .then(if (room > 0.dp) Modifier.padding(room) else Modifier),
                )
                Text(
                    text = line.text,
                    style = style,
                    color = Color.White,
                    modifier = modifier.padding(room),
                )
            }
        } else {
            Text(
                text = line.text,
                style = style,
                color = Color.White,
                modifier = modifier.padding(room).then(tapModifier),
            )
        }
    }
}

/**
 * The answering vocal without the parentheses every text-only source wraps it
 * in — see [withBackgroundVocals]. Apple Music draws its own equivalent line
 * bare, and the brackets were only ever there to mark the split before there
 * was a row of its own to draw it on.
 *
 * The LRC writer still gets the line with its brackets: that punctuation is
 * what the provider published, so a downloaded file keeps it. This is a
 * display-only trim, done here rather than in the data layer, and applied to
 * the words too, not just [LyricLine.text] — [SweptLyricLine] measures the
 * words against the text it draws, and a sweep reading "(echoed" against a
 * line reading "echoed" would search for a substring that is no longer there.
 */
private fun LyricLine.withoutBracketPunctuation(): LyricLine = copy(
    text = text.stripParens(),
    words = words.mapNotNull { word ->
        word.text.stripParens().takeIf { it.isNotEmpty() }?.let { word.copy(text = it) }
    },
)

private fun String.stripParens(): String = replace("(", "").replace(")", "").trim()


/**
 * The single lyric line above the scrubber.
 *
 * A line dims away just before its time is up and the next one arrives at full
 * strength — no fade in, so the change reads as a cut rather than a dissolve.
 * The fade is a fraction of the line's own length, so rapid-fire lines snap and
 * long held ones ebb out.
 *
 * Position is interpolated between the player's twice-a-second reports,
 * otherwise the fade would step. The alpha is applied in a graphicsLayer so
 * only the draw phase runs each frame; the text itself recomposes just once
 * per line.
 */
@Composable
private fun CurrentLyricLine(
    lines: List<LyricLine>,
    trackKey: Any,
    positionMs: Long,
    isPlaying: Boolean,
    durationMs: Long,
    lyricsOffsetMs: Long = 0L,
    onClick: () -> Unit,
    accentColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val displayLines = remember(lines) { lines.withKaraokeSyllables() }
    val isPlain = remember(displayLines) { displayLines.any { it.isEstimatedTiming } }
    if (isPlain) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
        ) {
            Icon(
                imageVector = DhvaniIcons.MusicNote,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Plain Lyrics • Tap to view",
                style = MaterialTheme.typography.titleMedium,
                color = accentColor.copy(alpha = 0.95f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val lyricsAnimationStyle by AppSettings.lyricsAnimationStyle.collectAsStateWithLifecycle()
    val livePositionMs = LocalPlaybackPositionMs.current().let { if (it > 0L) it else positionMs }
    val clock = rememberLyricClock(livePositionMs, isPlaying, lyricsOffsetMs)

    val index by remember(displayLines, clock) {
        derivedStateOf { displayLines.indexOfLast { it.timeMs <= clock.longValue } }
    }
    val current = displayLines.getOrNull(index)
    // Before the first line, and through instrumental breaks, show the note.
    val instrumental = current == null || current.isGap
    // Everything ahead of the first sung line is the intro — LRC files open on a
    // bare [00:00.00] gap, so that stretch is gap lines rather than nothing.
    val firstSung = remember(displayLines) { displayLines.indexOfFirst { !it.isGap } }
    val intro = instrumental && firstSung >= 0 && index < firstSung
    // The intro gets one of the slang lines; mid-song breaks stay plain.
    val introLine = remember(trackKey) { INTRO_LINES.random() }
    // The strip is one line and switches the moment the next one is due, so
    // the answering vocal — where there is one — has nowhere to go: showing
    // it would mean either cutting it short when the next line arrives or
    // holding the strip back and leaving a gap before the next line's own
    // words appear. [LyricsPanel] has the room to draw it properly; here it
    // is simply left off, same as before this line had a bracket in it.
    val text = when {
        intro -> introLine
        instrumental -> INSTRUMENTAL_MARK
        else -> current.text
    }

    val nextLine = displayLines.getOrNull(index + 1)
    val endMs = if (current?.hasKnownEnd == true) current.endMs else nextLine?.timeMs ?: (current?.timeMs?.plus(4_000L) ?: 0L)
    val shouldSweepCurrent = !instrumental && current != null && lyricsAnimationStyle != LyricsAnimationStyle.NONE

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .graphicsLayer {
                if (instrumental) {
                    // Nothing is being sung; hold it steady rather than fading.
                    alpha = 0.5f
                    return@graphicsLayer
                }
                val start = displayLines.getOrNull(index)?.timeMs ?: 0L
                val end = endMs.coerceAtLeast(start + 1_000L)
                val fade = ((end - start) * LYRIC_FADE_FRACTION)
                    .coerceIn(LYRIC_FADE_MIN_MS, LYRIC_FADE_MAX_MS)
                val remaining = (end - clock.longValue).toFloat()
                alpha = (if (shouldSweepCurrent) 1f else 0.78f) * (remaining / fade).coerceIn(0f, 1f)
            },
    ) {
        if (instrumental) {
            Icon(
                imageVector = DhvaniIcons.MusicNote,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }

        val lyric = current
        val romanText = lyric?.romanizedText?.takeIf { it.isNotBlank() }
        val stripStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)

        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.Center,
        ) {
            if (shouldSweepCurrent && lyric != null) {
                when (lyricsAnimationStyle) {
                    LyricsAnimationStyle.TYPEWRITER -> {
                        TypewriterLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                        )
                    }
                    LyricsAnimationStyle.NEON -> {
                        NeonLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.GLITCH -> {
                        GlitchLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.LIQUID -> {
                        LiquidLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.AURORA -> {
                        AuroraLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.EMBER -> {
                        EmberLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.CHROME -> {
                        ChromeLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.CRT -> {
                        CrtMatrixLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.WAVE -> {
                        WaveLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.SMOKE_SIGNAL -> {
                        SmokeSignalLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.EQUALIZER -> {
                        EqualizerLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    LyricsAnimationStyle.GHOSTWRITE -> {
                        GhostwriteLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowRoom = 0.dp,
                        )
                    }
                    else -> {
                        SweptLyricLine(
                            line = lyric,
                            clock = clock,
                            style = stripStyle,
                            dimAlpha = UNSUNG_ALPHA_STRIP,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                            lineEndMs = endMs,
                            glowAlpha = if (lyricsAnimationStyle == LyricsAnimationStyle.APPLE) 0.85f else 0f,
                        )
                    }
                }
            } else {
                Text(
                    text = text,
                    style = stripStyle,
                    color = accentColor.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier,
                )
            }

            if (romanText != null) {
                Text(
                    text = romanText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                    ),
                    color = accentColor.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        // Disclosure hint: this strip opens the full lyrics screen.
        Icon(
            imageVector = DhvaniIcons.ChevronRight,
            contentDescription = null,
            tint = accentColor.copy(alpha = 0.65f),
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * Stands in for [CurrentLyricLine] once a lookup has come back empty — shown
 * for a few seconds so it registers, then left to fade rather than snapping
 * out or lingering for the rest of the track.
 */
@Composable
private fun LyricsUnavailableLine(trackKey: Any, modifier: Modifier = Modifier) {
    var visible by remember(trackKey) { mutableStateOf(true) }
    LaunchedEffect(trackKey) {
        delay(LYRICS_UNAVAILABLE_HOLD_MS)
        visible = false
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 0.55f else 0f,
        animationSpec = tween(durationMillis = LYRICS_UNAVAILABLE_FADE_MS),
        label = "lyricsUnavailableAlpha",
    )
    Text(
        text = "Lyrics not available",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(vertical = 4.dp)
            .graphicsLayer { this.alpha = alpha },
    )
}

@Composable
private fun LyricsLoadingSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "lyricsSkeletonShimmer")
    val shimmerProgress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lyricsSkeletonProgress",
    )
    val baseColor = Color.White.copy(alpha = 0.12f)
    val highlightColor = Color.White.copy(alpha = 0.28f)
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shimmerProgress * 800f - 300f, 0f),
        end = Offset(shimmerProgress * 800f + 300f, 120f),
    )
    val groups = remember {
        listOf(
            listOf(0.88f, 0.52f),
            listOf(0.82f, 0.90f, 0.40f),
            listOf(0.65f),
            listOf(0.86f, 0.68f),
            listOf(0.80f, 0.87f, 0.36f),
            listOf(0.74f, 0.58f),
            listOf(0.85f, 0.48f),
        )
    }
    Column(
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black,
                        0.90f to Color.Black,
                        1.0f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        groups.forEach { widths ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                widths.forEach { fraction ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(shimmerBrush),
                    )
                }
            }
        }
    }
}

/** Stands in for [CurrentLyricLine] while a lookup is still in flight. */
@Composable
private fun LyricsLoadingLine(trackKey: Any, modifier: Modifier = Modifier) {
    val text = remember(trackKey) { LYRICS_LOADING_LINES.random() }
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White.copy(alpha = 0.55f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(vertical = 4.dp),
    )
}

/**
 * Translucent circular button used for the track menu and the like control.
 *
 * [active] brightens the disc rather than only the glyph: this sits on album
 * artwork of any colour, and a white icon on a white-ish sleeve has no tint
 * change left to make. The filled heart carries the state as a shape too —
 * see [DhvaniIcons.HeartFilled].
 */
@Composable
private fun CircleGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    haptic: Haptic = Haptic.Tap,
    containerSize: Dp = 38.dp,
    iconSize: Dp = 22.dp,
    hasBackground: Boolean = true,
    hasBorder: Boolean = true,
) {
    val haptics = rememberHaptics()
    val discAlpha by animateFloatAsState(
        targetValue = if (active) 0.36f else 0.18f,
        label = "glyphDisc",
    )
    Box(
        modifier = Modifier
            .size(containerSize)
            .clip(CircleShape)
            .then(
                if (hasBackground) Modifier.background(Color.White.copy(alpha = discAlpha))
                else Modifier
            )
            .then(
                if (hasBorder) Modifier.border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Conveyor Skip Transport Glyph with BitChord 1:1 Apple-grade morphing motion and press halo.
 */
@Composable
private fun SkipTransportGlyph(
    motion: PlayerSkipMotion,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp = 53.dp,
    touchSize: androidx.compose.ui.unit.Dp = 53.dp,
    heightScale: Float = 0.85f,
    onClick: () -> Unit,
    enabled: Boolean = true,
    previous: Boolean = false,
    haptic: Haptic = if (previous) Haptic.SkipPrevious else Haptic.SkipNext,
) {
    val haptics = rememberHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val playerButtonsStyle by AppSettings.playerButtonsStyle.collectAsStateWithLifecycle()
    val baseColor = when (playerButtonsStyle) {
        PlayerButtonsStyle.PRIMARY -> MaterialTheme.colorScheme.primary
        PlayerButtonsStyle.TERTIARY -> MaterialTheme.colorScheme.tertiary
        PlayerButtonsStyle.DEFAULT -> Color.White
    }
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.3f,
        label = "skipAlpha",
    )
    Box(
        modifier = Modifier
            .size(touchSize)
            .playerSkipPressCircle(
                motion = motion,
                interactionSource = interactionSource,
                enabled = enabled,
                tint = baseColor.copy(alpha = alpha),
                glyphSize = size,
                diameter = 76.dp,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
            ) {
                haptics.play(haptic)
                motion.onTap()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        PlayerSkipGlyph(
            motion = motion,
            contentDescription = contentDescription,
            tint = baseColor.copy(alpha = alpha),
            modifier = Modifier
                .size(size)
                .then(if (heightScale != 1f) Modifier.graphicsLayer { scaleY = heightScale } else Modifier),
            previous = previous,
        )
    }
}

/**
 * Transport / bottom glyphs. The circular clip belongs on the touch target,
 * never on the [Icon] — clipping the icon itself shaves the corners off wide
 * glyphs like fast-forward and the queue list.
 */
@Composable
private fun TransportGlyph(
    icon: ImageVector,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Haptic = Haptic.Tap,
) {
    val haptics = rememberHaptics()
    val playerButtonsStyle by AppSettings.playerButtonsStyle.collectAsStateWithLifecycle()
    val baseColor = when (playerButtonsStyle) {
        PlayerButtonsStyle.PRIMARY -> MaterialTheme.colorScheme.primary
        PlayerButtonsStyle.TERTIARY -> MaterialTheme.colorScheme.tertiary
        PlayerButtonsStyle.DEFAULT -> Color.White
    }
    // Faded rather than hidden: the row keeps its shape at the ends of a queue.
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.3f,
        label = "transportAlpha",
    )
    Box(
        modifier = Modifier
            .size(size + 12.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
            ) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = baseColor.copy(alpha = alpha),
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun BottomGlyph(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    haptic: Haptic = Haptic.Tap,
    label: String? = null,
    accentTint: Color = Color.White,
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(haptic)
                onClick()
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (highlighted) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accentTint.copy(alpha = 0.35f), shape = CircleShape),
            )
        }
        val chrome = LocalPlayerChrome.current
        val tint = if (highlighted) Color.White else if (chrome) brightRowInk() else accentTint.copy(alpha = 0.85f)
        val iconChrome = Modifier.brightRowChrome(chrome && !highlighted)
        val iconSize = when (icon) {
            DhvaniIcons.AirPlay -> 22.dp
            DhvaniIcons.LyricsQuote -> 24.dp
            DhvaniIcons.Queue -> 24.dp
            else -> 26.dp
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize).then(iconChrome),
            )
        } else if (label != null) {
            Text(
                text = label,
                color = tint,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = iconChrome,
            )
        }
    }
}

@Composable
private fun PillSegment(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    label: String? = null,
    haptic: Haptic = Haptic.Tap,
    width: Dp = 64.dp,
) {
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(
                if (highlighted) Color.White.copy(alpha = 0.16f) else Color.Transparent,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        val tint = Color.White.copy(alpha = if (highlighted) 1f else 0.70f)
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        } else if (label != null) {
            Text(
                text = label,
                color = tint,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PillDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(Color.White.copy(alpha = 0.20f)),
    )
}

/**
 * Swallows whatever scroll the queue list itself didn't use. The player is a
 * ModalBottomSheet, and the sheet's own nested-scroll handler reads that
 * leftover as "drag me down" — so scrolling the queue would slide the player
 * away. Consuming it here keeps the gesture inside the list.
 *
 * A downward *fling* has to be caught in the pre-phase, before the sheet sees
 * it, but only at the top of the list — otherwise the queue could never fling.
 */
private fun keepScrollInList(listState: LazyListState) = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = available

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (available.y > 0f && !listState.canScrollBackward) available else Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}


/**
 * Handles smooth scroll-driven collapsing/expanding between half-screen and full-screen lyrics.
 * When user drags finger up (scrolling down to read lyrics ahead), the player controls smoothly slide down.
 * When user drags finger down (scrolling up towards top), the player controls smoothly slide back up into view.
 */
private fun lyricsScrollConnection(
    listState: LazyListState,
    onScrollDirection: (Boolean) -> Unit,
) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            val delta = available.y
            if (delta < -16f) {
                // Dragged up -> scrolled down into lyrics -> expand to full screen
                onScrollDirection(true)
            } else if (delta > 16f) {
                // Dragged down -> scrolled up towards top -> restore half lyrics
                onScrollDirection(false)
            }
        }
        return Offset.Zero
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = available

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (available.y > 0f && !listState.canScrollBackward) available else Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/**
 * Handles smooth scroll-driven collapsing/expanding between half-screen and full-screen queue.
 * When user drags finger up (scrolling down to browse songs ahead), the player controls smoothly slide down out of view,
 * giving full vertical screen real estate to the queue.
 * When user drags finger down (scrolling up towards top), the player controls smoothly slide back up into view.
 */
private fun queueScrollConnection(
    listState: LazyListState,
    onScrollDirection: (Boolean) -> Unit,
    isDragging: () -> Boolean,
) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && !isDragging()) {
            val delta = available.y
            if (delta < -16f) {
                // Dragged up -> scrolled down into queue -> full screen queue
                onScrollDirection(true)
            } else if (delta > 16f) {
                // Dragged down -> scrolled up towards top -> restore controls
                onScrollDirection(false)
            }
        }
        return Offset.Zero
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = available

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (available.y > 0f && !listState.canScrollBackward) available else Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/** A credit that links somewhere, when [browseId] is known. */
private fun Modifier.opensPage(browseId: String?, onOpen: (String) -> Unit): Modifier =
    if (browseId == null) {
        this
    } else {
        clip(RoundedCornerShape(6.dp)).clickable { onOpen(browseId) }
    }

/**
 * Measure a child wider than its slot by [gutter] on each side and place it back
 * over that margin, still reporting the original width to the parent.
 *
 * The lists are the only things in the player you can scroll, and the side
 * padding left a strip of bare sheet down each edge. A finger that drifted into
 * one scrolled nothing and closed the player instead. Matching content padding
 * puts every row back exactly where it was drawn, so this is invisible.
 */
private fun Modifier.bleedHorizontally(gutter: Dp): Modifier = layout { measurable, constraints ->
    val extra = gutter.roundToPx() * 2
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(
            minWidth = constraints.minWidth + extra,
            maxWidth = constraints.maxWidth + extra,
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    val width = (placeable.width - extra).coerceAtLeast(0)
    layout(width, placeable.height) {
        placeable.place(-(placeable.width - width) / 2, 0)
    }
}

/** Softens the list where it meets the header and the scrubber. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = 28.dp.toPx()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startY = 0f,
                endY = fade,
            ),
            blendMode = BlendMode.DstIn,
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startY = size.height - fade,
                endY = size.height,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** Apple Music-style pill toggle for Queue modes (Shuffle, Repeat, AutoMix). */
@Composable
private fun QueueModePill(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    highlighted: Boolean,
    haptic: Haptic,
    label: String? = null,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val bgColor = if (highlighted) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f)
    val contentColor = Color.White
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(haptic)
                onClick()
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            val isCustomSvg = icon == DhvaniIcons.AutoMix || icon == DhvaniIcons.Crossfade
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isCustomSvg) Color.Unspecified else contentColor,
                modifier = Modifier.size(if (isCustomSvg) 36.dp else iconSize),
            )
        } else if (label != null) {
            Text(
                text = label,
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The live queue, in the player itself. */
@Composable
private fun InlineQueue(
    queue: List<Song>,
    currentIndex: Int,
    autoplayEnabled: Boolean,
    onJumpTo: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onClear: () -> Unit,
    shuffleEnabled: Boolean,
    onToggleShuffle: () -> Unit,
    repeatMode: Int,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onScrollDirection: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    // Where AutoPlay's tracks start. The queue is kept with them last, so this
    // is one boundary rather than a category to test row by row.
    val autoplayStart = remember(queue, currentIndex) {
        autoplaySectionStart(queue.map { it.fromAutoplay }, currentIndex)
    }

    // Each section reorders on its own — a drag never crosses the line
    // between what was queued by hand and what AutoPlay picked, same as
    // [addToQueue] and [playNext] already respect it.
    //
    // Both draw straight from the live [queue], never from a snapshot taken
    // when the drag began: the boundary between the sections moves on its own
    // as tracks play, so a frozen copy of either one goes stale the moment it
    // does — AutoPlay's section would keep listing tracks that have long
    // since played, and the row indices behind `onJumpTo`/`onRemove` would
    // start pointing at the wrong songs. Each swap is sent to the player as
    // it happens instead, and the rows animate into place off the live order.
    val manualRows = queue.subList(0, autoplayStart)
    val autoplayRows = queue.subList(autoplayStart, queue.size)
    // A song can be queued twice, so videoId alone isn't always a unique key
    // — LazyColumn throws on a repeat. Suffixing by how many times that id
    // has already been seen keeps every key unique while staying stable
    // across a reorder, which plain videoId+index (the previous key) wasn't:
    // that changed on every swap and silently broke animateItem's ability to
    // tell "this row moved" from "this row was replaced".
    val manualKeys = remember(manualRows) { manualRows.stableQueueKeys() }
    val autoplayKeys = remember(autoplayRows) { autoplayRows.stableQueueKeys("autoplay/") }

    // The heading is a row of the same LazyColumn, so it shifts every
    // AutoPlay index below it along by one — hence the offset back to queue
    // indices, which is what [onMove] and the rest of the callbacks take.
    val headingShown = autoplayEnabled || autoplayStart < queue.size
    val headingCount = if (headingShown) 1 else 0
    // Nothing moves at or above the track playing right now: what's already
    // been played is history, and the current row is the boundary the sections
    // are drawn from. Only what's still to come is the user's to reorder.
    // AutoPlay's section needs no such limit — [autoplaySectionStart] always
    // puts it after the current track.
    val firstMovable = (currentIndex + 1).coerceIn(0, autoplayStart)
    val manualDrag = rememberQueueDragState(
        listState = listState,
        lazyRange = firstMovable until autoplayStart,
        lazyOffset = 0,
        onMove = onMove,
    )
    val autoplayDrag = rememberQueueDragState(
        listState = listState,
        lazyRange = (autoplayStart + headingCount) until (autoplayStart + headingCount + autoplayRows.size),
        lazyOffset = headingCount,
        onMove = onMove,
    )

    val keepScroll = remember(listState, onScrollDirection) {
        if (onScrollDirection != null) {
            queueScrollConnection(
                listState = listState,
                onScrollDirection = onScrollDirection,
                isDragging = { manualDrag.draggedKey != null || autoplayDrag.draggedKey != null },
            )
        } else {
            keepScrollInList(listState)
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            onScrollDirection?.invoke(false)
        }
    }

    // Open on what's playing, not at the top of a long queue. The heading sits
    // between the two sections, so it counts as a row once it's above this one.
    //
    // Never mid-drag, though. A track ending while a row is held would jump the
    // list out from under the finger, and the jump takes the list's scroll off
    // the edge auto-scroll below — which would leave the rest of that drag
    // unable to scroll at all. Reordering is also the one time the user is
    // certainly looking somewhere other than at the current track.
    LaunchedEffect(currentIndex) {
        val holding = manualDrag.draggedKey != null || autoplayDrag.draggedKey != null
        if (!holding && currentIndex in queue.indices) {
            listState.scrollToItem(currentIndex + if (currentIndex >= autoplayStart) 1 else 0)
        }
    }

    Column(modifier.fillMaxWidth()) {
        val songTransitionsEnabled by AppSettings.songTransitionsEnabled.collectAsStateWithLifecycle()
        val transitionStyle by AppSettings.transitionStyle.collectAsStateWithLifecycle()
        val crossfadeSeconds by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()

        val transitionIcon = when {
            !songTransitionsEnabled -> DhvaniIcons.AutoMix
            transitionStyle == AppSettings.TransitionStyle.AUTOMIX -> DhvaniIcons.AutoMix
            else -> DhvaniIcons.Crossfade
        }
        val transitionDesc = when {
            !songTransitionsEnabled -> "Song transitions off"
            transitionStyle == AppSettings.TransitionStyle.AUTOMIX -> "AutoMix on"
            else -> "Crossfade on (${crossfadeSeconds}s)"
        }

        // Apple Music 4-button mode row: [ Shuffle ]  [ Repeat ]  [ AutoPlay (Infinity) ]  [ Song Transitions: AutoMix / Crossfade / Off ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QueueModePill(
                icon = DhvaniIcons.Shuffle,
                contentDescription = if (shuffleEnabled) "Shuffle on" else "Shuffle off",
                onClick = onToggleShuffle,
                highlighted = shuffleEnabled,
                haptic = if (shuffleEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                iconSize = 20.dp,
                modifier = Modifier.weight(1f),
            )
            QueueModePill(
                icon = if (repeatMode == Player.REPEAT_MODE_ONE) DhvaniIcons.RepeatOne else DhvaniIcons.Repeat,
                contentDescription = when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Repeat one"
                    Player.REPEAT_MODE_ALL -> "Repeat all"
                    else -> "Repeat off"
                },
                onClick = onCycleRepeat,
                highlighted = repeatMode != Player.REPEAT_MODE_OFF,
                haptic = when (repeatMode) {
                    Player.REPEAT_MODE_OFF -> Haptic.ToggleOn
                    Player.REPEAT_MODE_ONE -> Haptic.ToggleOff
                    else -> Haptic.Select
                },
                iconSize = 20.dp,
                modifier = Modifier.weight(1f),
            )
            QueueModePill(
                icon = DhvaniIcons.Infinity,
                contentDescription = if (autoplayEnabled) "Autoplay on" else "Autoplay off",
                onClick = onToggleAutoplay,
                highlighted = autoplayEnabled,
                haptic = if (autoplayEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                iconSize = 20.dp,
                modifier = Modifier.weight(1f),
            )
            QueueModePill(
                icon = transitionIcon,
                contentDescription = transitionDesc,
                onClick = { AppSettings.cycleTransitionMode() },
                highlighted = songTransitionsEnabled,
                haptic = if (songTransitionsEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                iconSize = 20.dp,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Queue",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                ),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Clear",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                ),
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        val currentSong = queue.getOrNull(currentIndex)
        val contextTitle = currentSong?.albumName?.takeIf { it.isNotBlank() }
            ?: currentSong?.artist?.takeIf { it.isNotBlank() }
            ?: "Music"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Next from: $contextTitle",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                ),
                color = Color.White.copy(alpha = 0.70f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Add to playlist",
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .bleedHorizontally(PLAYER_GUTTER)
                // Without this the sheet treats the list's leftover scroll as a
                // drag on itself and slides the whole player away.
                .nestedScroll(keepScroll)
                .fadingEdges(),
            contentPadding = PaddingValues(
                start = PLAYER_GUTTER,
                end = PLAYER_GUTTER,
                bottom = 28.dp,
            ),
        ) {
            // What was asked for: the album, playlist or station the queue was
            // started from, plus anything queued by hand since.
            itemsIndexed(
                items = manualRows,
                key = { index, _ -> manualKeys[index] },
            ) { index, song ->
                val key = manualKeys[index]
                val dragging = manualDrag.draggedKey == key
                InlineQueueRow(
                    song = song,
                    isCurrent = index == currentIndex,
                    onClick = { onJumpTo(index) },
                    onRemove = { onRemove(index) },
                    // Only what's still queued ahead. The playing track and
                    // everything already played sit above the line a drag
                    // can't cross.
                    draggable = index >= firstMovable,
                    dragging = dragging,
                    onDragStart = { manualDrag.onDragStart(key) },
                    onDrag = manualDrag::onDrag,
                    onDragEnd = manualDrag::onDragEnd,
                    modifier = Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) manualDrag.renderOffset else 0f }
                        // The dragged row follows the finger, so it is the one
                        // row that must not also be animating to a slot. Its
                        // neighbours skip the animation too, for as long as
                        // *anything* in the section is being dragged — see the
                        // note on [manualDrag] below for why.
                        .then(if (manualDrag.draggedKey != null) Modifier else Modifier.animateItem()),
                )
            }
            // Heading first, then what AutoPlay has lined up under it. With
            // nothing lined up yet it closes the queue as a promise instead.
            if (autoplayEnabled || autoplayStart < queue.size) {
                item(key = "autoplay-heading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            DhvaniIcons.Infinity,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "AutoPlay",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = if (autoplayStart < queue.size) {
                                    "Similar music, picked to follow on"
                                } else {
                                    "Similar music will keep playing"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        }
                    }
                }
            }
            itemsIndexed(
                items = autoplayRows,
                key = { index, _ -> autoplayKeys[index] },
            ) { index, song ->
                val at = autoplayStart + index
                val key = autoplayKeys[index]
                val dragging = autoplayDrag.draggedKey == key
                InlineQueueRow(
                    song = song,
                    isCurrent = at == currentIndex,
                    onClick = { onJumpTo(at) },
                    onRemove = { onRemove(at) },
                    draggable = true,
                    dragging = dragging,
                    onDragStart = { autoplayDrag.onDragStart(key) },
                    onDrag = autoplayDrag::onDrag,
                    onDragEnd = autoplayDrag::onDragEnd,
                    modifier = Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) autoplayDrag.renderOffset else 0f }
                        .then(if (autoplayDrag.draggedKey != null) Modifier else Modifier.animateItem()),
                )
            }
        }
    }
}

/**
 * A key per row, stable across a reorder and unique even when the same song
 * appears twice — the Nth time a given videoId is seen gets suffixed with
 * that count, so two copies of one song each keep their own identity instead
 * of colliding on the same LazyColumn key.
 */
private fun List<Song>.stableQueueKeys(prefix: String = ""): List<String> {
    val seen = HashMap<String, Int>()
    return map { song ->
        val n = seen.getOrDefault(song.videoId, 0)
        seen[song.videoId] = n + 1
        if (n == 0) "$prefix${song.videoId}" else "$prefix${song.videoId}#$n"
    }
}

/**
 * How far in from either end of the queue a held row starts scrolling the list,
 * and how fast it scrolls once it is all the way at the edge.
 *
 * The zone is a shade deeper than the 28.dp the list fades out over, so the
 * list is already moving by the time the row begins to disappear into the fade
 * rather than only once it has. The speed at the edge is about six rows a
 * second: quick enough to cross a long queue without waiting on it, slow
 * enough to still read the titles going past and stop on the right one.
 */
private val QUEUE_EDGE_SCROLL_ZONE = 40.dp
private val QUEUE_EDGE_SCROLL_SPEED = 340.dp

/**
 * The pace, in pixels a second, to scroll a list at while a row occupying
 * [top] to [bottom] is held in a viewport spanning [viewportStart] to
 * [viewportEnd] — negative towards the start of the list, positive towards its
 * end, and zero while the row is clear of both edges.
 *
 * Ramped by how far into the [zone] the row has reached, so how fast the queue
 * goes by stays the user's to choose — but from a fifth of [speed] rather than
 * from nothing, since a row just inside the zone should visibly move the list
 * instead of creeping a pixel a second until it is pushed further. A viewport
 * too short to hold the row clear of both edges at once scrolls neither way,
 * rather than picking one arbitrarily and running away with it.
 */
internal fun edgeScrollSpeed(
    top: Float,
    bottom: Float,
    viewportStart: Int,
    viewportEnd: Int,
    zone: Float,
    speed: Float,
): Float {
    if (zone <= 0f) return 0f
    val intoStart = (viewportStart + zone) - top
    val intoEnd = bottom - (viewportEnd - zone)
    val reach = when {
        intoStart > 0f && intoEnd <= 0f -> -intoStart
        intoEnd > 0f && intoStart <= 0f -> intoEnd
        else -> return 0f
    }
    val ramp = speed * (0.2f + 0.8f * (abs(reach) / zone).coerceAtMost(1f))
    return if (reach < 0f) -ramp else ramp
}

/**
 * Drag-to-reorder for one contiguous section of [InlineQueue]'s LazyColumn —
 * the user's own queue and AutoPlay's each get their own instance, since a
 * drag never crosses the boundary between them.
 *
 * Each swap goes to the player the moment the dragged row crosses a
 * neighbour, so the live queue is always what's on screen and the rows the
 * drag displaces animate to their new slots off it. The dragged row is
 * tracked by its LazyColumn key rather than by index, because the index under
 * it changes with every swap.
 *
 * [lazyRange] is the section's span of LazyColumn indices, and [lazyOffset]
 * the distance from those to queue indices — the AutoPlay heading is a row
 * of the list too, so below it the two no longer line up.
 */
@Composable
private fun rememberQueueDragState(
    listState: LazyListState,
    lazyRange: IntRange,
    lazyOffset: Int,
    onMove: (Int, Int) -> Unit,
): QueueDragState {
    val state = remember(listState) { QueueDragState(listState) }
    state.lazyRange = lazyRange
    state.lazyOffset = lazyOffset
    state.onMove = onMove
    with(LocalDensity.current) {
        state.edgeZone = QUEUE_EDGE_SCROLL_ZONE.toPx()
        state.edgeSpeed = QUEUE_EDGE_SCROLL_SPEED.toPx()
    }

    // Held near either end of the list, the row scrolls it. A track can be
    // moved across a queue many screens long without letting go, where before
    // the only way down was to drop the row at the edge, scroll by hand and
    // pick it up again, once per screenful.
    //
    // What the scroll moves is the list, not the finger, and
    // [QueueDragState.onScrolled] says exactly that: the held position stays
    // where it is and the new layout is read back against it. The row sits
    // still on screen while the rows above or below slide past it, and swaps
    // through them on the same terms it would if the finger had covered the
    // distance itself.
    val direction = state.autoScrollDir
    LaunchedEffect(state, direction) {
        if (direction == 0) return@LaunchedEffect
        listState.scroll {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                // A frame the system dropped, paid back in full, lands as a
                // lurch — so it isn't.
                val seconds = ((now - previous) / 1_000_000_000f).coerceAtMost(1f / 30f)
                previous = now
                val scrolled = scrollBy(state.autoScrollSpeed * seconds)
                // Nowhere left to scroll, or the row has left the edge and the
                // speed has gone to nothing. Let the list's scroll go rather
                // than spin on it holding the lock: the row can still be
                // dragged the rest of the way by hand, and coming back to an
                // edge starts this over.
                if (scrolled == 0f) break
                state.onScrolled()
            }
        }
    }
    return state
}

/**
 * Where a held row is being held, what it may do from there, and the moves it
 * has sent to the player on the way.
 *
 * The whole thing turns on one number: [heldCenter], where the row's centre is
 * being held, in the LazyColumn's own viewport pixels. The finger moves it and
 * nothing else does — not a scroll, not a swap, not a relayout. Everything
 * drawn or decided is then read back off the live layout against it: the row
 * is drawn at whatever its slot currently is plus the distance to
 * [heldCenter], and it trades places with whichever neighbour's slot
 * [heldCenter] has reached into.
 *
 * Tracking where the row is rather than how far it has come is what lets the
 * drag survive the list moving underneath it. The offset this replaces was
 * kept by hand — corrected on every scrolled pixel and again on every swap —
 * and held together only for as long as it was told about every last thing
 * that moved the list. It wasn't: LazyColumn re-anchors its own scroll
 * position when the row it measures from is reordered elsewhere (see
 * [swapTarget]), and one such jump left the offset a full row wrong, the row
 * drawn a row off the finger and its slot pushed clean out of the viewport.
 * Read fresh off the layout there is nothing left to be wrong — wherever the
 * list has ended up, the row is still under the finger.
 */
private class QueueDragState(private val listState: LazyListState) {
    var lazyRange: IntRange = IntRange.EMPTY
    var lazyOffset: Int = 0
    var onMove: (Int, Int) -> Unit = { _, _ -> }

    /** [QUEUE_EDGE_SCROLL_ZONE] and [QUEUE_EDGE_SCROLL_SPEED], in pixels. */
    var edgeZone: Float = 0f
    var edgeSpeed: Float = 0f

    /** LazyColumn key of the row being dragged; null at rest. */
    var draggedKey by mutableStateOf<Any?>(null)
        private set

    /**
     * How far from its own slot to draw the held row, in pixels.
     *
     * Not simply the distance to [heldCenter]: a queue longer than the screen
     * has nowhere to show a row above its first slot or below its last, so a
     * finger held past either end was drawing the row off the list into
     * nothing. Kept inside the viewport it sits at whichever edge it reached
     * and stays visible there while the auto-scroll carries the list under it.
     */
    var renderOffset by mutableFloatStateOf(0f)
        private set

    /**
     * Which way the list is scrolling itself under the held row: -1 towards the
     * start of the queue, 1 towards its end, 0 not at all. State, because this
     * is what starts and stops the loop that does the scrolling.
     */
    var autoScrollDir by mutableIntStateOf(0)
        private set

    /**
     * How fast it is doing so, signed, in pixels a second — and deliberately
     * *not* state. It changes with every pixel of drag travel, and only the
     * loop reads it, once a frame; as state it would recompose the whole queue
     * on every touch event to tell the composition something it has no use for.
     */
    var autoScrollSpeed: Float = 0f
        private set

    /**
     * Where the finger is holding the row's centre, in viewport pixels. NaN
     * until the first drag event, which takes it from the row's own slot — a
     * drag begins with the row exactly where it already was.
     */
    private var heldCenter: Float = Float.NaN

    /** Where the last swap put the row, until the list is laid out with it. */
    private var awaiting: Int? = null

    fun onDragStart(key: Any) {
        draggedKey = key
        heldCenter = Float.NaN
        renderOffset = 0f
        awaiting = null
        setAutoScroll(0f)
    }

    /** The finger moved [deltaY] pixels and the list stayed put. */
    fun onDrag(deltaY: Float) = settle(deltaY)

    /** The list moved under the finger and the finger stayed put. */
    fun onScrolled() = settle(0f)

    fun onDragEnd() {
        draggedKey = null
        heldCenter = Float.NaN
        renderOffset = 0f
        awaiting = null
        setAutoScroll(0f)
    }

    /**
     * Takes the drag in [deltaY] pixels further, then reads the list back to
     * see where that leaves the row: where to draw it, whether it has reached
     * an edge, and whether it has reached a neighbour worth trading with.
     */
    private fun settle(deltaY: Float) {
        val key = draggedKey ?: return
        val items = listState.layoutInfo.visibleItemsInfo
        // The row's own slot is off screen. There is nothing to measure an
        // edge or a swap against and nothing to draw against either, so the
        // way back is to stand still and let the swap already sent land and
        // bring the slot into view. If the row has been disposed outright
        // rather than merely scrolled past, it ends the drag itself on the
        // way out — see the disposal guard in [InlineQueueRow].
        val dragged = items.find { it.key == key } ?: run {
            setAutoScroll(0f)
            return
        }
        val half = dragged.size / 2f
        if (heldCenter.isNaN()) heldCenter = dragged.offset + half
        heldCenter += deltaY
        holdToSection(items, dragged)

        val top = heldCenter - half
        // Aimed before the guard below, not after: a swap in flight is a frame
        // or two of the list not having caught up yet, and the scroll should
        // carry on evenly through those rather than stutter once per row.
        aimAutoScroll(top, dragged)
        renderOffset = insideViewport(top, dragged.size) - dragged.offset

        // A swap already sent but not yet laid out: deciding the next one off
        // a position the list has moved on from would send a second move for
        // a swap that has already happened, and the two would fight.
        awaiting?.let {
            if (dragged.index != it) return
            awaiting = null
        }
        val target = swapTarget(items, dragged) ?: return
        onMove(dragged.index - lazyOffset, target.index - lazyOffset)
        awaiting = target.index
    }

    /**
     * The neighbour [heldCenter] has reached far enough into to trade places
     * with, or null while there is none to trade with yet.
     */
    private fun swapTarget(
        items: List<LazyListItemInfo>,
        dragged: LazyListItemInfo,
    ): LazyListItemInfo? {
        // Only rows of this section are fair targets — the heading and the
        // other section's rows share the LazyColumn but not this range.
        val target = items
            .filter { it.index in lazyRange && it.index != dragged.index }
            .minByOrNull { abs((it.offset + it.size / 2f) - heldCenter) }
            ?: return null
        // Held short of halfway the rows would swap back and forth over a
        // single pixel of travel; a full half-height of overlap is what makes
        // one swap per row crossed.
        if (abs(heldCenter - (target.offset + target.size / 2f)) > target.size / 2f) return null
        // Never with the row the list is keeping its own place by, while there
        // is still list above it to scroll.
        //
        // LazyColumn remembers where it is scrolled to as the *key* of its
        // first visible row plus an offset into it. Reorder that particular
        // row and it follows the key to wherever the row went, which slides
        // the entire list along by a row — and the held row, which has just
        // moved into the slot that row left, goes off the top of the viewport
        // with it. LazyColumn then disposes it, and disposal cancels the drag
        // gesture outright: neither onDragEnd nor onDragCancel runs, so the
        // row was left highlighted and offset with nothing dragging it,
        // stranded a row above where it was picked up. Dragging *down* never
        // met this, because the row traded with is the one below and the list
        // anchors on the one at the top; dragging up, the row traded with is
        // precisely the one the edge scroll is drawing in at the top, which is
        // why one direction worked and the other did not.
        //
        // Declining to swap this frame is the whole fix. The scroll that
        // brought the row here carries on, the next row up becomes the one the
        // list is anchored by, and the trade goes through a few frames later —
        // by which time it moves nothing the list is holding on to. With no
        // list left above to scroll there is no jump to decline in the first
        // place, so a row can still be dropped into the first slot of its
        // section.
        if (target.index == listState.firstVisibleItemIndex && listState.canScrollBackward) {
            return null
        }
        return target
    }

    /**
     * Points the auto-scroll at whichever edge the row now spanning [top] has
     * reached, if either — but only while there is both a row that way for it
     * to swap with and list left to scroll. Held past the last row of its own
     * section it would otherwise keep the list moving with no move left to
     * make, carrying the row's slot away under a finger that has nothing left
     * to answer with.
     */
    private fun aimAutoScroll(top: Float, dragged: LazyListItemInfo) {
        val info = listState.layoutInfo
        val speed = edgeScrollSpeed(
            top = top,
            bottom = top + dragged.size,
            viewportStart = info.viewportStartOffset,
            viewportEnd = info.viewportEndOffset,
            zone = edgeZone,
            speed = edgeSpeed,
        )
        val blocked = when {
            speed < 0f -> dragged.index <= lazyRange.first || !listState.canScrollBackward
            speed > 0f -> dragged.index >= lazyRange.last || !listState.canScrollForward
            else -> true
        }
        setAutoScroll(if (blocked) 0f else speed)
    }

    /**
     * Holds the drag inside the section it started in.
     *
     * A row can only be dropped between the first and last slots of its own
     * section — the playing track and the history above it are not the user's
     * to reorder, and neither is the far side of the AutoPlay heading. The
     * swap loop already respects that, by having no target to offer past
     * either end; what it does not do is stop [heldCenter] running on past the
     * boundary, and a finger a screen beyond it then has that whole distance
     * to travel back before the row answers again. Held at the boundary it
     * stops there under the finger, which is what "this is as far as it goes"
     * ought to look like.
     *
     * Only the ends actually on screen bound anything. A section that runs off
     * the viewport has more of itself that way for the auto-scroll to bring
     * in, and holding to whichever of its rows happens to be measured would
     * stop the drag at the edge of the screen instead of at the edge of the
     * section.
     */
    private fun holdToSection(items: List<LazyListItemInfo>, dragged: LazyListItemInfo) {
        val half = dragged.size / 2f
        items.firstOrNull { it.index == lazyRange.first }?.let {
            heldCenter = heldCenter.coerceAtLeast(it.offset + half)
        }
        items.firstOrNull { it.index == lazyRange.last }?.let {
            heldCenter = heldCenter.coerceAtMost(it.offset + it.size - half)
        }
    }

    /** [top], kept where a row of [size] can still be seen — see [renderOffset]. */
    private fun insideViewport(top: Float, size: Int): Float {
        val info = listState.layoutInfo
        val minTop = info.viewportStartOffset.toFloat()
        val maxTop = (info.viewportEndOffset - size).toFloat().coerceAtLeast(minTop)
        return top.coerceIn(minTop, maxTop)
    }

    private fun setAutoScroll(speed: Float) {
        autoScrollSpeed = speed
        val direction = when {
            speed > 0f -> 1
            speed < 0f -> -1
            else -> 0
        }
        if (autoScrollDir != direction) autoScrollDir = direction
    }
}

@Composable
private fun InlineQueueRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    draggable: Boolean = false,
    dragging: Boolean = false,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
) {
    // LazyColumn disposes a row the instant its slot leaves the viewport, and
    // that takes the drag gesture below down with it: the coroutine running
    // [detectDragGestures] is cancelled where it stands, so neither onDragEnd
    // nor onDragCancel is ever reached and the drag is left held by nothing —
    // the row comes back into view highlighted and offset from its slot, and
    // stays that way until the queue is closed. The swap guard in
    // [QueueDragState.swapTarget] is what stops the slot being thrown out of
    // the viewport in the first place; this is here because "the gesture ended
    // and nothing was told" should not be a state the queue can be left in at
    // all, whatever put it there.
    val heldOnDispose by rememberUpdatedState(dragging)
    val endDrag by rememberUpdatedState(onDragEnd)
    DisposableEffect(Unit) {
        onDispose { if (heldOnDispose) endDrag() }
    }
    val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (!isCurrent && (value == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd ||
                    value == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart)
            ) {
                onRemove()
                true
            } else {
                false
            }
        },
    )
    androidx.compose.material3.SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = !isCurrent,
        enableDismissFromEndToStart = !isCurrent,
        backgroundContent = {
            if (dismissState.dismissDirection != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFE53935).copy(alpha = 0.85f))
                        .padding(horizontal = 16.dp),
                    contentAlignment = if (dismissState.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    },
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove from queue",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (dragging) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (draggable) {
                Icon(
                    Icons.Rounded.DragHandle,
                    contentDescription = "Drag to reorder",
                    tint = Color.White.copy(alpha = 0.40f),
                    modifier = Modifier
                        .size(22.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { onDragStart() },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onDrag(dragAmount.y)
                                },
                            )
                        },
                )
                Spacer(Modifier.width(10.dp))
            }
            AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .thumbnailBorder(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (song.isExplicit) {
                    ExplicitBadge()
                }
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp,
                    ),
                    color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = "Now playing",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        if (!isCurrent) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove from queue",
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d:%02d".format(Locale.ROOT, minutes, seconds)
}

/**
 * The gap between the two timestamps under the seek bar: just the "Lossless"
 * badge when one applies, and nothing otherwise. The measured stats line
 * that used to fall back to lives inside the sleeve now (see the bottom-centre
 * overlay on the artwork Box above), so there is no tap here to swap it in —
 * the badge is a claim, the sleeve is where the evidence is.
 */
private enum class QualityLevel {
    STANDARD,
    HIGH_QUALITY,
    LOSSLESS,
    HI_RES_LOSSLESS,
}

@Composable
private fun LosslessOrStats(
    isLoading: Boolean,
    stillRacing: Boolean,
    losslessRequested: Boolean,
    nerdStats: NerdStats.Snapshot?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    when {
        (stillRacing && nerdStats?.isLossless != true) ||
            (isLoading && losslessRequested && nerdStats == null) -> QualityIndicator(
            text = if (nerdStats?.isHiQuality == true) {
                "Hi-Quality, Upgrading Quality"
            } else {
                "Upgrading Quality"
            },
            level = if (nerdStats?.isHiQuality == true) QualityLevel.HIGH_QUALITY else QualityLevel.STANDARD,
            animated = false,
            modifier = modifier,
            onClick = onClick,
        )
        nerdStats?.isDolbyAtmos == true && nerdStats.isLossless -> QualityIndicator(
            text = "Dolby Atmos • Lossless",
            level = if (nerdStats.isHiRes) QualityLevel.HI_RES_LOSSLESS else QualityLevel.LOSSLESS,
            animated = true,
            modifier = modifier,
            onClick = onClick,
        )
        nerdStats?.isDolbyAtmos == true -> QualityIndicator(
            text = "Dolby Atmos",
            level = QualityLevel.HIGH_QUALITY,
            animated = true,
            modifier = modifier,
            onClick = onClick,
        )
        nerdStats?.isLossless == true -> QualityIndicator(
            text = if (nerdStats.isHiRes) "Hi-Res Lossless" else "Lossless",
            level = if (nerdStats.isHiRes) QualityLevel.HI_RES_LOSSLESS else QualityLevel.LOSSLESS,
            animated = true,
            modifier = modifier,
            onClick = onClick,
        )
        nerdStats?.isHiQuality == true -> QualityIndicator(
            text = "High quality",
            level = QualityLevel.HIGH_QUALITY,
            animated = false,
            modifier = modifier,
            onClick = onClick,
        )
        else -> QualityIndicator(
            text = "Standard",
            level = QualityLevel.STANDARD,
            animated = false,
            modifier = modifier,
            onClick = onClick,
        )
    }
}

/**
 * Animated Apple Lossless 3-ribbon wave icon with sweeping gradient and subtle ripple.
 */
@Composable
private fun AnimatedLosslessWaveIcon(
    isHiRes: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "lossless_wave_anim")
    val sweepProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )
    val rippleProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ripple",
    )

    val ribbonPath = remember {
        PathParser().parsePathString(
            "M 17.1 42 C 22.1 10.5, 39.2 10.5, 44.8 39.2 C 49.5 64.5, 60.2 65.5, 65.1 38 L 66.9 38 C 61.8 70.5, 44.8 70.5, 39.2 40.8 C 34.5 15.5, 23.8 14.5, 18.9 42 Z"
        ).toNodes().toPath()
    }

    val goldBase = Color(0xFF9E6E1A)
    val goldMid = Color(0xFFF59E0B)
    val goldPeak = Color(0xFFFFFBEB)

    val silverBase = Color(0xFF5A5E66)
    val silverMid = Color(0xFFD1D5DB)
    val silverPeak = Color(0xFFFFFFFF)

    val base = if (isHiRes) goldBase else silverBase
    val mid = if (isHiRes) goldMid else silverMid
    val peak = if (isHiRes) goldPeak else silverPeak

    Canvas(
        modifier = modifier.aspectRatio(68f / 60f),
    ) {
        val s = minOf(size.width / 68f, size.height / 60f)
        scale(s, pivot = Offset.Zero) {
            translate(left = -17f, top = -10.5f) {
                val delays = if (isHiRes) floatArrayOf(0f, 0.105f, 0.21f) else floatArrayOf(0f, 0.13f, 0.26f)
                val rippleDelays = floatArrayOf(0f, 0.16f, 0.32f)

                val ribbonLocalLeft = 17.1f
                val ribbonLocalWidth = 49.8f

                for (i in 0..2) {
                    val dx = i * 9f
                    val delaySweep = delays[i]
                    val sp = ((sweepProgress - delaySweep) % 1f + 1f) % 1f
                    val sweepCenter = ribbonLocalLeft - ribbonLocalWidth * 0.25f + sp * (ribbonLocalWidth * 1.5f)
                    val halfBand = ribbonLocalWidth * 0.40f

                    val brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.00f to base,
                            0.25f to mid,
                            0.50f to peak,
                            0.75f to mid,
                            1.00f to base,
                        ),
                        start = Offset(sweepCenter - halfBand, 0f),
                        end = Offset(sweepCenter + halfBand, 0f),
                    )

                    val delayRipple = rippleDelays[i]
                    val rp = ((rippleProgress - delayRipple) % 1f + 1f) % 1f
                    val dy = -1.2f * kotlin.math.sin(rp * Math.PI.toFloat())
                    val sy = 1f + 0.03f * kotlin.math.sin(rp * Math.PI.toFloat())

                    translate(left = dx, top = dy) {
                        scale(scaleX = 1f, scaleY = sy, pivot = Offset(ribbonLocalLeft + ribbonLocalWidth / 2f, 40.5f)) {
                            drawPath(ribbonPath, brush = brush)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean, compact inline audio quality indicator displayed directly on the screen.
 * Shows quality level icon and label with pure inline presentation (no pill box, no border).
 * For Hi-Res Lossless, renders a radiant gold/amber effect with subtle warm ambient glow.
 */
@Composable
private fun QualityIndicator(
    text: String,
    level: QualityLevel,
    animated: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val tierColor = when (level) {
        QualityLevel.HI_RES_LOSSLESS -> Color(0xFFFBBF24) // Gold for Hi-Res
        QualityLevel.LOSSLESS -> Color.White.copy(alpha = 0.90f) // Clean White for Lossless
        QualityLevel.HIGH_QUALITY -> Color(0xFFE2E8F0)     // Crisp White for High Quality
        QualityLevel.STANDARD -> Color.White.copy(alpha = 0.70f) // Subdued Silver for Standard
    }

    val icon: ImageVector = when (level) {
        QualityLevel.HI_RES_LOSSLESS -> DhvaniIcons.QualityHiRes
        QualityLevel.LOSSLESS -> DhvaniIcons.QualityLossless
        QualityLevel.HIGH_QUALITY -> if (text.contains("Dolby", ignoreCase = true)) {
            Icons.Rounded.SurroundSound
        } else {
            DhvaniIcons.QualityHigh
        }
        QualityLevel.STANDARD -> DhvaniIcons.QualityStandard
    }

    val isAppleLossless = level == QualityLevel.LOSSLESS || level == QualityLevel.HI_RES_LOSSLESS

    // Pure inline presentation directly on the screen without pill background, border, or outline
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "$text audio stream quality"
            }
            .clip(RoundedCornerShape(6.dp))
            .clickable(
                enabled = onClick != null,
                onClick = { onClick?.invoke() },
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = if (isAppleLossless) Modifier.size(width = 12.dp, height = 10.5.dp) else Modifier.size(10.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isAppleLossless) {
                AnimatedLosslessWaveIcon(
                    isHiRes = level == QualityLevel.HI_RES_LOSSLESS,
                    modifier = Modifier.size(width = 12.dp, height = 10.5.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tierColor,
                    modifier = Modifier.size(10.5.dp),
                )
            }
        }
        Spacer(Modifier.width(3.dp))
        if (animated) {
            ShimmerText(
                text = text,
                level = level,
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f,
                    ),
                ),
                color = tierColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Legacy alias redirecting to [QualityIndicator] for backward compatibility. */
@Composable
private fun LosslessLabel(
    text: String,
    animated: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val level = when {
        text.contains("Hi-Res", ignoreCase = true) -> QualityLevel.HI_RES_LOSSLESS
        text.contains("Lossless", ignoreCase = true) -> QualityLevel.LOSSLESS
        text.contains("High quality", ignoreCase = true) || text.contains("Hi-Quality", ignoreCase = true) || text.contains("Dolby", ignoreCase = true) -> QualityLevel.HIGH_QUALITY
        else -> QualityLevel.STANDARD
    }
    QualityIndicator(
        text = text,
        level = level,
        animated = animated,
        modifier = modifier,
        onClick = onClick,
    )
}

/**
 * Sweeping highlight across quality label with support for radiant gold effect on Hi-Res Lossless
 * and crisp silvery white sweep on Lossless.
 */
@Composable
private fun ShimmerText(
    text: String,
    level: QualityLevel = QualityLevel.LOSSLESS,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val transition = rememberInfiniteTransition(label = "lossless-shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lossless-shimmer-progress",
    )

    val brush = if (widthPx <= 0) {
        val staticColor = when (level) {
            QualityLevel.HI_RES_LOSSLESS -> Color(0xFFFBBF24)
            QualityLevel.LOSSLESS -> Color.White.copy(alpha = 0.90f)
            QualityLevel.HIGH_QUALITY -> Color(0xFFE2E8F0)
            QualityLevel.STANDARD -> Color.White.copy(alpha = 0.75f)
        }
        Brush.linearGradient(listOf(staticColor, staticColor))
    } else {
        val band = widthPx * 0.45f
        val center = -band + progress * (widthPx + 2 * band)
        when (level) {
            QualityLevel.HI_RES_LOSSLESS -> {
                val goldBase = Color(0xFFD97706).copy(alpha = 0.65f)
                val goldPeak = Color(0xFFFBBF24)
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to goldBase,
                        0.5f to goldPeak,
                        1f to goldBase,
                    ),
                    start = Offset(center - band, 0f),
                    end = Offset(center + band, 0f),
                )
            }
            QualityLevel.LOSSLESS -> {
                // Clear, visible shimmer movement with crisp muted base and pure sharp white peak (no blurry glow)
                val baseColor = Color.White.copy(alpha = 0.50f)
                val peakColor = Color.White.copy(alpha = 0.96f)
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to baseColor,
                        0.5f to peakColor,
                        1f to baseColor,
                    ),
                    start = Offset(center - band, 0f),
                    end = Offset(center + band, 0f),
                )
            }
            else -> {
                val baseColor = Color.White.copy(alpha = 0.55f)
                val peakColor = Color.White.copy(alpha = 0.95f)
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to baseColor,
                        0.5f to peakColor,
                        1f to baseColor,
                    ),
                    start = Offset(center - band, 0f),
                    end = Offset(center + band, 0f),
                )
            }
        }
    }

    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            brush = brush,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            letterSpacing = 0.2.sp,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.onSizeChanged { widthPx = it.width },
    )
}

/**
 * "FLAC • 24-bit • 96.0 kHz • Stereo" — whichever of those the player has
 * actually reported. A figure it hasn't is dropped rather than filled in, so a
 * short line means little was known, never that something was invented.
 *
 * Bitrate is omitted once the stream is known to be lossless: the number is
 * real but says nothing useful about the quality, and reading "1411 kbps" next
 * to "FLAC" invites the comparison with a lossy figure that the two do not
 * support.
 *
 * A stream that arrived worse than its source promised gets that stated
 * outright rather than left to be spotted — see [NerdStats.Snapshot.downgraded].
 */
private fun NerdStats.Snapshot.describe(): String? {
    val parts = buildList {
        codecLabel(mimeType)?.let(::add)
        if (isLossless) {
            bitDepth?.let { add("$it-bit") }
        }
        sampleRateHz?.let { add("%.1f kHz".format(Locale.ROOT, it / 1000f)) }
        effectiveBitrateKbps?.let { add("$it kbps") }
        channels?.let {
            add(
                when (it) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    else -> "$it ch"
                },
            )
        }
        qualityNotice?.let(::add)
    }
    return parts.joinToString(" • ").takeIf { it.isNotEmpty() }
}

/** The codec under its usual name rather than its MIME type. */
private fun codecLabel(mimeType: String?): String? = when {
    mimeType == null -> null
    mimeType.endsWith("opus") -> "Opus"
    mimeType.endsWith("mp4a-latm") -> "AAC"
    mimeType.endsWith("vorbis") -> "Vorbis"
    mimeType.endsWith("mpeg") -> "MP3"
    mimeType.endsWith("flac") -> "FLAC"
    mimeType.endsWith("alac") -> "ALAC"
    else -> mimeType.substringAfter('/').uppercase(Locale.ROOT)
}

/** Wording for the stats line; see [TrackAnalysisState]. */
private fun TrackAnalysisState.label(): String = when (this) {
    TrackAnalysisState.ANALYSED -> "analysed"
    TrackAnalysisState.REFINING -> "analysed, refiningâ€¦"
    TrackAnalysisState.ANALYSING -> "analysingâ€¦"
    TrackAnalysisState.WAITING -> "waiting"
    TrackAnalysisState.FAILED -> "failed"
}
/**
 * Detects double-tap and rapid multi-tap gestures on either side of the cover to trigger
 * seek actions. Captures the exact tap offset coordinates for water ripple shockwave animation.
 * If a user drags vertically (e.g. to dismiss player) or horizontally (e.g. to swipe tracks),
 * the tap gesture is cleanly aborted without consuming events.
 */
private suspend fun PointerInputScope.detectYouTubeDoubleTap(
    onSeekTap: (isForward: Boolean, tapOffset: Offset) -> Unit,
) {
    var lastTapTime = 0L
    var lastTapSide: Boolean? = null
    var tapCount = 0

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downTime = SystemClock.uptimeMillis()
        val width = size.width
        val isForward = down.position.x >= width / 2f

        var upOrCancel: PointerInputChange? = null
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                upOrCancel = change
                break
            }
            val distance = (change.position - down.position).getDistance()
            if (distance > viewConfiguration.touchSlop) {
                upOrCancel = null
                break
            }
        }

        if (upOrCancel != null) {
            val upTime = SystemClock.uptimeMillis()
            val tapDuration = upTime - downTime
            if (tapDuration < 400L) {
                val timeSinceLastTap = upTime - lastTapTime
                if (lastTapSide == isForward && timeSinceLastTap < 650L) {
                    tapCount++
                    upOrCancel.consume()
                    onSeekTap(isForward, upOrCancel.position)
                    lastTapTime = upTime
                } else {
                    tapCount = 1
                    lastTapSide = isForward
                    lastTapTime = upTime
                }
            } else {
                tapCount = 0
                lastTapSide = null
            }
        } else {
            tapCount = 0
            lastTapSide = null
        }
    }
}

/**
 * Modern double-tap seek overlay over the album cover:
 * - Expanding water shockwave concentric rings radiating from the exact finger tap position.
 * - Sleek glassmorphic frosted pill badge (+10s / -10s) with spring bounce & punch animation on consecutive taps.
 */
@Composable
private fun CoverDoubleTapSeekOverlay(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    haptics: Haptics,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(0.dp),
) {
    if (!enabled) return

    val positionProvider = LocalPlaybackPositionMs.current
    val currentPositionMs by rememberUpdatedState(positionProvider().let { if (it > 0L) it else positionMs })
    val currentDurationMs by rememberUpdatedState(durationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)

    val coroutineScope = rememberCoroutineScope()
    var isSeeking by remember { mutableStateOf(false) }
    var seekingForward by remember { mutableStateOf(true) }
    var accumulatedSeconds by remember { mutableIntStateOf(0) }
    var tapSequenceJob by remember { mutableStateOf<Job?>(null) }
    var virtualPositionMs by remember { mutableLongStateOf(0L) }

    // Tap location ripple animation
    var tapOffset by remember { mutableStateOf(Offset.Zero) }
    var rippleKey by remember { mutableIntStateOf(0) }
    val rippleProgress = remember { Animatable(0f) }

    // Glass pill badge animation
    val badgeScale = remember { Animatable(0.7f) }
    val badgeAlpha = remember { Animatable(0f) }

    LaunchedEffect(rippleKey) {
        if (rippleKey > 0) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .pointerInput(enabled) {
                detectYouTubeDoubleTap { isForward, offset ->
                    haptics.play(Haptic.Tap)

                    tapOffset = offset
                    rippleKey++

                    if (!isSeeking || seekingForward != isForward) {
                        isSeeking = true
                        seekingForward = isForward
                        accumulatedSeconds = 10
                        virtualPositionMs = currentPositionMs
                    } else {
                        accumulatedSeconds += 10
                    }

                    // Animate badge entrance and punchy bounce on each tap
                    coroutineScope.launch {
                        badgeAlpha.animateTo(1f, tween(100))
                    }
                    coroutineScope.launch {
                        badgeScale.snapTo(1.22f)
                        badgeScale.animateTo(
                            targetValue = 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessLow,
                            ),
                        )
                    }

                    val seekDelta = 10_000L
                    val maxDuration = if (currentDurationMs > 0L) currentDurationMs else Long.MAX_VALUE
                    virtualPositionMs = if (isForward) {
                        (virtualPositionMs + seekDelta).coerceAtMost(maxDuration)
                    } else {
                        (virtualPositionMs - seekDelta).coerceAtLeast(0L)
                    }
                    currentOnSeek(virtualPositionMs)

                    tapSequenceJob?.cancel()
                    tapSequenceJob = coroutineScope.launch {
                        delay(750)
                        launch { badgeAlpha.animateTo(0f, tween(180)) }
                        launch { badgeScale.animateTo(0.75f, tween(180)) }
                        delay(200)
                        isSeeking = false
                        accumulatedSeconds = 0
                    }
                }
            },
    ) {
        // Layer 1: Tap location shockwave ripples radiating from touch point
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val p = rippleProgress.value
            if (p > 0f && p < 1f) {
                val maxRadius = 155.dp.toPx()
                val radius = p * maxRadius
                val alpha = (1f - p) * 0.42f

                // Glowing radial backdrop
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = alpha * 0.50f),
                            Color.White.copy(alpha = alpha * 0.16f),
                            Color.Transparent,
                        ),
                        center = tapOffset,
                        radius = radius.coerceAtLeast(1f),
                    ),
                    center = tapOffset,
                    radius = radius,
                )

                // Primary luminous shockwave ring
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.90f),
                    center = tapOffset,
                    radius = radius,
                    style = Stroke(width = (2.4f * (1f - p * 0.5f)).dp.toPx()),
                )

                // Secondary echoing inner ring
                if (p > 0.12f) {
                    val innerRadius = ((p - 0.12f) / 0.88f) * maxRadius * 0.65f
                    val innerAlpha = (1f - p) * 0.28f
                    drawCircle(
                        color = Color.White.copy(alpha = innerAlpha),
                        center = tapOffset,
                        radius = innerRadius,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
            }
        }

        // Layer 2: Pure Floating White Indicator (No background box)
        if (isSeeking || badgeAlpha.value > 0.01f) {
            val badgeAlignment = if (seekingForward) Alignment.CenterEnd else Alignment.CenterStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                contentAlignment = badgeAlignment,
            ) {
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = badgeScale.value
                            scaleY = badgeScale.value
                            alpha = badgeAlpha.value
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!seekingForward) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = if (seekingForward) "+${accumulatedSeconds}s" else "-${accumulatedSeconds}s",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 2f),
                                blurRadius = 12f,
                            ),
                        ),
                    )
                    if (seekingForward) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A back callback that outranks whatever else the window has registered —
 * here, the sheet the player is drawn in. See the call site in
 * [NowPlayingScreen] for why it takes that.
 *
 * Everything that names an `android.window` type lives in this object so those
 * classes, which don't exist below API 33, are only ever *loaded* on a device
 * that has them: the callback comes back as [Any] rather than as the platform
 * interface for the same reason. Gating the calls on [Build.VERSION.SDK_INT]
 * is very likely enough by itself; this way it can't come down to how eagerly
 * a particular runtime resolves a reference it is never going to use.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object OverlayBack {
    /** The registered callback, to hand back to [unregister]; null if it couldn't be. */
    fun register(view: View, onBack: () -> Unit): Any? {
        val dispatcher = view.findOnBackInvokedDispatcher() ?: return null
        val callback = OnBackInvokedCallback { onBack() }
        dispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_OVERLAY,
            callback,
        )
        return callback
    }

    fun unregister(view: View, callback: Any?) {
        if (callback !is OnBackInvokedCallback) return
        view.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback)
    }
}
