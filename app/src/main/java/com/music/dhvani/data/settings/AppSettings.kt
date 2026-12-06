package com.music.dhvani.data.settings

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Environment
import com.music.dhvani.BuildConfig
import com.music.dhvani.auth.AuthStore
import com.music.dhvani.data.lyrics.LyricsSource
import com.music.dhvani.data.model.Song
import com.music.dhvani.playback.DolbyUtils
import com.music.dhvani.playback.EqLayout
import com.music.dhvani.playback.EqualizerPreset
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

enum class EqualizerMode {
    /** The tone pad: tilt, contour, and how wide each is. */
    DYNAMIC,

    /** Seven sliders and a preset list. */
    MANUAL,
}

/**
 * Stream bitrate ceiling. HIGH means "whatever the best available format is".
 *
 * [hourly] is what the ceiling costs in data over an hour of listening, which
 * is the only part of this a user actually cares about on a metered plan.
 */
enum class AudioQuality(
    val maxKbps: Int,
    val label: String,
    val detail: String,
    val hourly: String,
) {
    LOW(128, "Low", "Standard · ~64–128 kbps · data saver", "29 MB/hr"),
    MEDIUM(128, "Medium", "~128 kbps · balanced", "58 MB/hr"),
    HIGH(320, "High", "High · up to 320 kbps", "77 MB/hr"),
    LOSSLESS(Int.MAX_VALUE, "Lossless", "Hi-Res / FLAC · bit-exact if available", "~350 MB/hr"),
}

enum class OutputPcmMode(val label: String) {
    PCM_16("16-bit PCM"),
    FLOAT_32("32-bit float"),
}

/**
 * Automix background analysis performance mode: balances CPU threads, battery consumption,
 * and analysis speed.
 */
enum class AutomixPerformanceMode(
    val threads: Int,
    val title: String,
    val subtitle: String,
) {
    EFFICIENT(
        threads = 1,
        title = "Efficient",
        subtitle = "1 thread · lowest heat and battery use · analysis may take longer",
    ),
    BALANCED(
        threads = 2,
        title = "Balanced",
        subtitle = "2 threads · recommended balance of speed, heat and battery",
    ),
    PERFORMANCE(
        threads = 4,
        title = "Performance",
        subtitle = "4 threads · fastest analysis · higher heat and battery use",
    );

    companion object {
        fun fromName(name: String?): AutomixPerformanceMode {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
        }
    }
}

/**
 * Listening mode preferences allowing users to quickly switch their acoustic experience:
 * - [DOLBY_ATMOS]: 3D surround soundstage and spatial acoustic processing
 * - [LOSSLESS]: Pure bit-exact master fidelity without spatial DSP
 * - [BOTH]: Studio lossless streaming paired with 3D spatial surround stage
 * - [STANDARD]: Original balanced stereo mix
 */
enum class AudioListeningMode(
    val label: String,
    val subtitle: String,
) {
    DOLBY_ATMOS("Dolby Atmos", "3D spatial soundstage & virtualized surround"),
    LOSSLESS("Lossless Audio", "Pure bit-exact studio master (FLAC / ALAC)"),
    BOTH("Dolby Atmos + Lossless", "Lossless audio with 3D spatial soundstage"),
    STANDARD("Standard Stereo", "Original unenhanced stereo mix"),
    ;

    companion object {
        fun fromMode(dolbyAtmos: Boolean, losslessCeiling: Boolean): AudioListeningMode = when {
            dolbyAtmos && losslessCeiling -> BOTH
            dolbyAtmos -> DOLBY_ATMOS
            losslessCeiling -> LOSSLESS
            else -> STANDARD
        }
    }
}

/**
 * Display style presentation for motion canvas video artwork.
 */
enum class CanvasStyle(val label: String, val description: String) {
    HALF_SCREEN("Full-Bleed Banner", "Top banner with smooth bottom fade into background (like cover)"),
    SQUARE_CARD("1:1 Square Card", "Centered album sleeve card with rounded corners"),
    FULL_SCREEN("Full Screen", "Edge-to-edge cinematic video loop behind player"),
}

/**
 * Which view the now-playing screen opens to when the user returns
 * after minimising the player.
 */
enum class NowPlayingDefaultMode(val label: String) {
    /** Always open on the canvas / motion-video tab (if available). */
    VIDEO("Video"),
    /** Always open on the album-cover / static-art tab. */
    MUSIC("Cover"),
}


/**
 * What to keep when a track is saved to the device.
 *
 * Deliberately not [AudioQuality]. That enum budgets a *stream*, and is priced
 * per hour because the same bytes are spent again on every replay. A download is
 * the opposite trade — paid for once, kept, played from disk forever after — so
 * the figure that decides it is what one track costs, and the rung worth
 * defaulting to is the top one rather than the cheap one.
 *
 * The rungs themselves differ too. On the YouTube path a download is
 * AAC-in-MP4 or nothing (see
 * [StreamResolver.resolveForDownload][com.music.dhvani.data.innertube.StreamResolver.resolveForDownload]),
 * so there is no Opus here to describe the way [AudioQuality.HIGH] does. And
 * [LOSSLESS] has no streaming counterpart at all: it is the only rung that lets
 * a configured source's bit-exact file end up as a file on disk.
 */

enum class DownloadQuality(
    /** Ceiling for the AAC ladder. [Int.MAX_VALUE] means "whichever rung is best". */
    val maxKbps: Int,
    val label: String,
    val detail: String,
    /** Roughly what one four-minute track costs at this rung, sans unit context. */
    val perTrack: String,
    /** Whether a source's bit-exact file is worth keeping, or a transcode will do. */
    val keepsLossless: Boolean,
) {
    STANDARD(128, "Standard", "~128 kbps AAC · fits more on the device", "~4 MB", false),
    HIGH(Int.MAX_VALUE, "High", "Best AAC on offer, usually ~256 kbps", "~8 MB", false),
    LOSSLESS(
        Int.MAX_VALUE,
        "Lossless",
        "Bit-exact if a source has it, best AAC if not",
        "~35 MB",
        true,
    ),
}

/**
 * Network options for downloading songs.
 */
enum class DownloadNetwork {
    /** Download songs over any network (Mobile Data & Wi-Fi) - Default */
    BOTH,

    /** Only download songs when connected to unmetered Wi-Fi */
    WIFI_ONLY,

    /** Only download songs over mobile cellular data */
    CELLULAR_ONLY;

    companion object {
        fun fromString(name: String?): DownloadNetwork = when (name?.uppercase()) {
            "WIFI_ONLY" -> WIFI_ONLY
            "CELLULAR_ONLY" -> CELLULAR_ONLY
            else -> BOTH
        }
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

enum class SliderStyle(val label: String) {
    DEFAULT("Default"),
    CAPSULE("Capsule"),
    MATERIAL("Material"),
    WAVY("Wavy"),
    SQUIGGLY("Squiggly"),
    SLIM("Slim"),
    NEON_GLOW("Neon Glow"),
    GRADIENT_FLOW("Gradient Flow"),
    COSMIC("Cosmic Stars"),
    LIQUID_LAVA("Liquid Lava"),
    AUDIO_BARS("Audio Visualizer"),
    RETRO_LED("Retro Dot Matrix"),
    VINYL_GROOVE("Vinyl Groove"),
    CYBER_BEAM("Cyber Beam"),
}

enum class PlayerTheme(val label: String) {
    DEFAULT("Default"),
    LEGACY("Legacy"),
    SIMPLE("Simple");

    val description: String
        get() = when (this) {
            DEFAULT -> "The cover's own colours carry on below it"
            LEGACY -> "Brings back the drifting colour blobs behind the player from v1.5"
            SIMPLE -> "A soft blur of the cover behind the whole player"
        }
}

enum class PlayerBackgroundStyle(val label: String) {
    DEFAULT("Follow Theme"),
    GRADIENT("Gradient"),
    BLUR("Blur"),
}

enum class MiniPlayerBackgroundStyle(val label: String) {
    DEFAULT("Follow Theme"),
    TRANSPARENT("Transparent"),
    BLUR("Blur"),
    GRADIENT("Gradient"),
    PURE_BLACK("Pure Black"),
}

enum class PlayerButtonsStyle(val label: String) {
    DEFAULT("Default"),
    PRIMARY("Primary Color"),
    TERTIARY("Tertiary Color"),
}

enum class LyricsPosition(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class LyricsAnimationStyle(val label: String) {
    NONE("None"),
    FADE("Classic Fade"),
    SLIDE("Kinetic Slide"),
    APPLE("Apple Music Bounce"),
    TYPEWRITER("Typewriter"),
    NEON("Neon Pulse"),
    GLITCH("Glitch Slice"),
    LIQUID("Liquid Fill"),
    AURORA("Aurora Stream"),
    EMBER("Ember Lava"),
    CHROME("Chrome Shimmer"),
    CRT("CRT Matrix"),
    WAVE("Kinetic Wave"),
    SMOKE_SIGNAL("Smoke-Signal"),
    EQUALIZER("Equalizer"),
    GHOSTWRITE("Ghostwrite"),
    ;

    companion object {
        fun fromString(value: String?): LyricsAnimationStyle = when (value?.uppercase()?.replace("-", "_")) {
            "NONE" -> NONE
            "FADE" -> FADE
            "SLIDE" -> SLIDE
            "APPLE", "KARAOKE" -> APPLE
            "TYPEWRITER" -> TYPEWRITER
            "NEON", "GLOW" -> NEON
            "GLITCH", "CYBER_GLITCH" -> GLITCH
            "LIQUID" -> LIQUID
            "AURORA", "CHROMIA", "HOLO_AURORA" -> AURORA
            "EMBER" -> EMBER
            "CHROME" -> CHROME
            "CRT" -> CRT
            "WAVE" -> WAVE
            "SMOKE_SIGNAL", "SMOKESIGNAL" -> SMOKE_SIGNAL
            "EQUALIZER" -> EQUALIZER
            "GHOSTWRITE" -> GHOSTWRITE
            "REVEAL" -> CHROME
            "STEP_FADE" -> FADE
            else -> FADE
        }
    }
}

enum class AudioPreset(val displayName: String) {
    NORMAL("Normal"),
    SLOWED_REVERB("Slowed + Reverb 🌙"),
    RAINY_LOFI("Rainy Lo-Fi 🌧️"),
    NIGHTCORE("Nightcore ⚡"),
    CUSTOM("Custom 🎧")
}

enum class LockscreenStyle(val label: String) {
    CARD("Floating Art Card"),
    FLUID_BLUR("Fluid Ambient Blur"),
    CINEMATIC("Cinematic Full Bleed"),
}

enum class UiDesignStyle(
    val id: String,
    val displayName: String,
    val tagLine: String,
    val description: String,
) {
    DEFAULT("default", "Dhvani Classic", "Midnight Raag", "Obsidian depth with warm saffron & peacock emerald accents"),
    SKEUOMORPHISM("skeuomorphism", "Skeuomorphism", "Tactile & Realistic", "Rich physical bevels, tactile surfaces, chrome/leather trims & depth"),
    NEUMORPHISM("neumorphism", "Neumorphism", "Soft Extrusion", "Dual soft light highlights and drop shadows on smooth matte surfaces"),
    GLASSMORPHISM("glassmorphism", "Glassmorphism", "Frosted Glass Blur", "Translucent frosted glass blur, specular white border sheens & transparency"),
    CLAYMORPHISM("claymorphism", "Claymorphism", "Bubbly 3D Clay", "Inflated soft rounded 3D clay pill cards, pastel inner glow and playful depth"),
    MINIMALISM("minimalism", "Minimalism", "Pure & Clean", "Razor-thin borders, monochrome contrast, flat geometric surfaces & zero noise"),
    LIQUID_GLASS("liquid_glass", "Liquid Glass UI", "Fluid Chromatic Sheen", "Flowing luminous watery refractions, glossy highlights & iridescent borders"),
    BENTO_GRID("bento_grid", "Bento Grid", "Modular Compartments", "Structured compartmentalized bento cards, micro-borders & modern hierarchy"),
    SPATIAL_UI("spatial_ui", "Spatial UI", "VisionOS Spatial Glass", "Futuristic floating spatial glass planes, elevated depth layers & neon halos");

    companion object {
        fun fromId(id: String?): UiDesignStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
    }
}


enum class DensityScale(val value: Float, val label: String) {
    NATIVE(1.0f, "Native (100%)"),
    SLIGHTLY_COMPACT(0.85f, "Slightly Compact (85%)"),
    COMPACT(0.75f, "Compact (75%)"),
    VERY_COMPACT(0.65f, "Very Compact (65%)"),
    ULTRA_COMPACT(0.55f, "Ultra Compact (55%)"),
    ;

    companion object {
        fun fromValue(value: Float): DensityScale = entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: NATIVE
    }
}

enum class GridItemSize(val label: String) {
    SMALL("Small"),
    BIG("Big"),
}

enum class AppFontStyle(val id: String, val label: String, val subtitle: String = "") {
    CUSTOM("custom", "Custom Font", "Personal font from URL or file"),
    SF_PRO("sf_pro", "Apple SF Pro", "Official Apple Music typography · iOS San Francisco"),
    CASUAL("casual", "Casual", "Friendly rounded playful typography"),
    CONDENSED("condensed", "Condensed", "Modern compact & sleek typography"),
    CURSIVE("cursive", "Cursive", "Artistic handwritten script typography"),
    INTER("inter", "Inter", "Ultra-crisp UI specialist"),
    LATO("lato", "Lato", "Warm classical harmony"),
    MONOSPACE("monospace", "Monospace", "Clean fixed-width typography"),
    MONTSERRAT("montserrat", "Montserrat", "Urban geometric & bold"),
    NUNITO("nunito", "Nunito", "Soft & rounded cozy aesthetic"),
    OPEN_SANS("open_sans", "Open Sans", "Friendly & readable humanist"),
    OSWALD("oswald", "Oswald", "Condensed gothic headlines"),
    OUTFIT("outfit", "Outfit", "Sleek luxury modern aesthetic"),
    PLAYFAIR("playfair", "Playfair Display", "Classical royal serif elegance"),
    JAKARTA("jakarta", "Plus Jakarta Sans", "Modern geometric grotesque · Dhvani classic"),
    POPPINS("poppins", "Poppins", "Modern geometric curves · India's favorite"),
    RALEWAY("raleway", "Raleway", "Elegant artistic display"),
    SERIF("serif", "Serif", "Classic serif typography"),
    SYSTEM("system", "System Default", "Standard Android system typography"),
    TELMA("telma", "Telma", "Chic modern display typography"),
    ;

    companion object {
        fun fromId(id: String?): AppFontStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SF_PRO
    }
}

/**
 * App settings, backed by SharedPreferences and exposed as flows.
 *
 * PlaybackService runs in the same process as the UI, so it observes these
 * same flows and applies changes to the live ExoPlayer instance immediately —
 * no restart, no rebinding.
 */
object AppSettings {

    private var appContext: Context? = null
    private lateinit var prefs: SharedPreferences

    /** Only for the Discord token — everything else on here is plain prefs. */
    private lateinit var authStore: AuthStore

    /**
     * Quality ceilings, one per kind of connection — the point of the split is
     * that Wi-Fi can stay on Lossless while mobile data can be capped. Both default
     * to Lossless as requested by the user.
     */
    val audioQualityWifi = MutableStateFlow(AudioQuality.HIGH)
    val audioQualityCellular = MutableStateFlow(AudioQuality.HIGH)

    val equalizerEnabled = MutableStateFlow(false)
    val equalizerMode = MutableStateFlow(EqualizerMode.DYNAMIC)
    val equalizerToneX = MutableStateFlow(0)
    val equalizerToneY = MutableStateFlow(0)
    val equalizerFocused = MutableStateFlow(false)
    val equalizerBalance = MutableStateFlow(0f)
    val equalizerBands = MutableStateFlow(EqualizerPreset.FLAT.bands)
    val equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)

    /**
     * What a saved file should be, answered on its own terms.
     *
     * Kept apart from the two ceilings above on purpose. Those are about what
     * this minute's connection costs, and a download outlives the minute it was
     * started in — capping a permanent file at whichever network happened to be
     * in hand bakes a temporary decision into a lasting artefact, and the
     * reverse (a High ceiling on Wi-Fi implying 35MB FLACs of everything) is
     * just as wrong in the other direction.
     *
     * Data spend on a download is [wifiOnlyDownloads]' problem, not this
     * setting's, which is what lets this one be purely about the file.
     *
     * Defaults to [DownloadQuality.LOSSLESS] because that is what the download
     * path already did on an uncapped connection, and [migrateDownloadQuality]
     * keeps it that way for the people it didn't.
     */
    val downloadQuality = MutableStateFlow(DownloadQuality.LOSSLESS)

    /**
     * Refuse to start a download while the connection charges for data.
     *
     * Metered rather than literally-Wi-Fi, the same test [effectiveAudioQuality]
     * makes, because the thing worth protecting is the bill and not the radio: a
     * tethered hotspot is Wi-Fi that costs money, and an unmetered home
     * connection is worth using whether or not it arrives over Wi-Fi.
     *
     * On by default, and that is a deliberate change of behaviour for anyone
     * updating. [downloadQuality] defaulting to Lossless means a tap that used
     * to spend four megabytes of mobile data can now spend thirty-five, and of
     * the two ways to get that wrong — silently overspending a data plan, or
     * refusing with a sentence naming the switch that would allow it — only the
     * second is recoverable by the person it happens to.
     */
    /**
     * Which network types downloads are permitted on.
     * Defaults to [DownloadNetwork.BOTH] so mobile data is enabled out of the box.
     */
    val downloadNetwork = MutableStateFlow(DownloadNetwork.BOTH)

    /**
     * Backward-compatible indicator for Wi-Fi only download restriction.
     * True only when [downloadNetwork] is [DownloadNetwork.WIFI_ONLY].
     */
    val wifiOnlyDownloads = MutableStateFlow(false)

    /** Whether to prompt the user to choose quality and network on every song download. */
    val alwaysAskDownloadOptions = MutableStateFlow(false)

    /** Automatically download played/streamed tracks for offline listening. */
    val autoDownloadOnPlay = MutableStateFlow(false)

    /** Automatically download tracks when marked as favorite/liked. */
    val autoDownloadLiked = MutableStateFlow(false)

    /** Whether user has been prompted about the Auto-Download feature notice. */
    val hasPromptedAutoDownloadNotice = MutableStateFlow(false)
    private const val KEY_HAS_PROMPTED_AUTO_DOWNLOAD_NOTICE = "has_prompted_auto_download_notice_v232"

    /** Whether user has been prompted about the AutoMix AI feature announcement. */
    val hasPromptedAutomixNotice = MutableStateFlow(false)
    private const val KEY_HAS_PROMPTED_AUTOMIX_NOTICE = "has_prompted_automix_notice_v303"

    /** Whether the active network charges for data. `null` while offline. */
    val meteredConnection = MutableStateFlow<Boolean?>(null)
    val isWifiConnected = MutableStateFlow<Boolean?>(null)
    val isCellularConnected = MutableStateFlow<Boolean?>(null)

    // `losslessAudio` used to live here, behind a "Prefer lossless" switch on
    // the Sources screen. It is gone: sources are asked for their best and each
    // degrades on its own terms, so the switch's only real effect was to ask a
    // module for a worse file than it was holding. See
    // [SourceResolver.requestForNow][com.music.dhvani.data.sources.SourceResolver.requestForNow],
    // which now reads [effectiveAudioQuality] and nothing else.

    enum class TransitionStyle {
        AUTOMIX,
        CROSSFADE;
    }

    val songTransitionsEnabled = MutableStateFlow(true)
    val transitionStyle = MutableStateFlow(TransitionStyle.AUTOMIX)
    val savedCrossfadeSeconds = MutableStateFlow(4)

    val crossfadeSeconds = MutableStateFlow(4)
    val gaplessPlayback = MutableStateFlow(true)
    val preferredPlaybackSource = MutableStateFlow("JIOSAAVN")

    /**
     * Lets Automix's analyzer decide the transition's timing and length
     * from each track's tempo, energy and structure, replacing the fixed
     * [crossfadeSeconds] window rather than needing it set to anything first
     * — [crossfadeSeconds] only matters here as a fallback while a pair is
     * still being analysed. Off by default: analysis costs a background
     * decode per track.
     *
     * See [com.music.dhvani.playback.smart.TransitionPlanner].
     */
    val smartFadeEnabled = MutableStateFlow(false)
    val automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)
    val automixCrossfadeArtwork = MutableStateFlow(true)
    val skipSilence = MutableStateFlow(false)
    val outputPcmMode = MutableStateFlow(OutputPcmMode.PCM_16)
    val preferUsbDac = MutableStateFlow(false)
    val loudnessNormalization = MutableStateFlow(false)
    val disableNormalizationOnSpeaker = MutableStateFlow(true)
    val deviceCategoryOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    private const val KEY_DEVICE_CATEGORY_OVERRIDES = "device_category_overrides"

    /**
     * Widens stereo output via [com.music.dhvani.playback.SpatialAudioProcessor],
     * a stereo widening + cross-feed effect running inside ExoPlayer's own
     * pipeline. Not true object-based spatial audio — YouTube only ever hands
     * us a stereo stream, so there's no Atmos-style source to render.
     */
    val spatialAudio = MutableStateFlow(false)

    /**
     * Whether Dolby Atmos / 3D spatial surround sound is toggled on.
     */
    val dolbyAtmosEnabled = MutableStateFlow(false)

    /**
     * Unified listening mode choice (Dolby Atmos, Lossless, Both, Standard).
     */
    val audioListeningMode = MutableStateFlow(AudioListeningMode.STANDARD)
    val playbackSpeed = MutableStateFlow(1.0f)
    val playbackPitch = MutableStateFlow(1.0f)
    val audioPreset = MutableStateFlow(AudioPreset.NORMAL)
    val reverbDepth = MutableStateFlow(0.0f)
    val lofiWarmth = MutableStateFlow(0.0f)
    val themeMode = MutableStateFlow(ThemeMode.DARK)

    /** Keep playing similar music once the queue runs out. */
    val autoplay = MutableStateFlow(true)

    /** Put the playing track's codec, bitrate and sample rate on the player. */
    val showNerdStats = MutableStateFlow(false)

    /** Freezes the main player's mesh gradient instead of letting it drift/crossfade. */
    val reduceAnimation = MutableStateFlow(false)

    // ── Appearance & Theming (Meld features) ───────────────────────────
    val dynamicTheme = MutableStateFlow(true)
    val accentColor = MutableStateFlow<Int?>(null)
    val uiDesignStyle = MutableStateFlow(UiDesignStyle.DEFAULT)
    val fontStyle = MutableStateFlow(AppFontStyle.SF_PRO)
    val boldText = MutableStateFlow(false)
    val customFontPath = MutableStateFlow("")
    val customFontName = MutableStateFlow("Custom Font")
    val customFontUrl = MutableStateFlow("")
    val enableHighRefreshRate = MutableStateFlow(true)
    val densityScale = MutableStateFlow(1.0f)
    val sliderStyle = MutableStateFlow(SliderStyle.DEFAULT)
    val squigglySlider = MutableStateFlow(false)
    val playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)
    val playerBackgroundStyle = MutableStateFlow(PlayerBackgroundStyle.DEFAULT)
    val miniPlayerBackgroundStyle = MutableStateFlow(MiniPlayerBackgroundStyle.DEFAULT)
    val playerButtonsStyle = MutableStateFlow(PlayerButtonsStyle.DEFAULT)
    val hidePlayerThumbnail = MutableStateFlow(false)
    val cropAlbumArt = MutableStateFlow(false)
    val dynamicLockscreenArt = MutableStateFlow(false)
    val lockscreenStyle = MutableStateFlow(LockscreenStyle.CARD)
    val customRestoreWallpaperUri = MutableStateFlow<String?>(null)
    val lockscreenPlayerEnabled = MutableStateFlow(true)
    val hideStatusBarOnFullscreen = MutableStateFlow(false)
    val swipeThumbnail = MutableStateFlow(true)
    val swipeSensitivity = MutableStateFlow(0.73f)
    val coverDoubleTapSeek = MutableStateFlow(true)
    val lyricsPosition = MutableStateFlow(LyricsPosition.LEFT)
    val lyricsAnimationStyle = MutableStateFlow(LyricsAnimationStyle.FADE)
    val lyricsGlowEffect = MutableStateFlow(false)
    val lyricsTextSize = MutableStateFlow(24f)
    val lyricsLineSpacing = MutableStateFlow(1.2f)
    val lyricsClickSeek = MutableStateFlow(true)
    val lyricsAutoScroll = MutableStateFlow(true)
    val lyricsRomanization = MutableStateFlow(false)
    val respectAgentPositioning = MutableStateFlow(true)
    val defaultOpenTab = MutableStateFlow(0)
    val gridItemSize = MutableStateFlow(GridItemSize.SMALL)
    val slimNavBar = MutableStateFlow(false)
    val systemDynamicIslandEnabled = MutableStateFlow(false)
    val translationLanguage = MutableStateFlow("")
    val lyricsTranslationLanguage = translationLanguage
    val showRecognizeButton = MutableStateFlow(true)
    val showPlayRandomButton = MutableStateFlow(true)
    val showLikedPlaylist = MutableStateFlow(true)
    val showDownloadedPlaylist = MutableStateFlow(true)
    val showTopPlaylist = MutableStateFlow(true)
    val showCachedPlaylist = MutableStateFlow(true)
    val showUploadedPlaylist = MutableStateFlow(true)

    /** Motion artwork canvas video player settings */
    val animatedCanvas = MutableStateFlow(true)
    val canvasOverCellular = MutableStateFlow(true)

    /**
     * When true the canvas video pauses whenever the audio is paused.
     * When false (default) the canvas keeps looping regardless of playback state.
     */
    val canvasPauseWithAudio = MutableStateFlow(false)

    /**
     * Controls which view the player opens in after the user minimises and
     * reopens it. VIDEO = always jump to the canvas/video tab; MUSIC = stay on
     * the album-cover tab. Stored as the enum name string.
     */
    val playerDefaultViewMode = MutableStateFlow(NowPlayingDefaultMode.VIDEO)

    /** Stop playback when the app is swiped away from the recent apps screen. */
    val stopOnTaskRemoved = MutableStateFlow(false)

    /** Hides the volume slider on the main player, leaving the rest of the layout to reflow. */
    val hideVolumeBar = MutableStateFlow(false)

    /** Swiping a song row plays it next instead of adding it to the end of the queue. */
    val swipeToPlayNext = MutableStateFlow(false)

    /** Automatically resume playback when Bluetooth headphones or devices connect. */
    val resumeOnBluetooth = MutableStateFlow(false)

    /** Continue playing on phone speaker when Bluetooth disconnects instead of pausing. */
    val continueOnBluetoothDisconnect = MutableStateFlow(false)

    /** Once a song has been suggested or played this session, AutoPlay won't offer it again. */
    val dontRepeatSuggestions = MutableStateFlow(false)

    /**
     * Replaces video items on the fly with their official audio counterparts.
     *
     * Off by default in early versions, now on: the catalogue contains many
     * videos that have a cleaner, louder studio master behind them, and playing
     * the video is usually the worse experience. Carried through to
     * [YtMusicRepository.resolveAudio][com.music.dhvani.data.YtMusicRepository.resolveAudio],
     * which checks this before ever running the swap.
     */
    val convertVideoToAudio = MutableStateFlow(true)
    /** Open full player screen immediately when tapping a song in list/search. When false, starts playback and shows Mini Player. */
    val openPlayerOnSongSelect = MutableStateFlow(false)
    /** Drops haze blur (status bar, mini player, bottom fade, lyrics focus) for a solid-fill look. */
    val reduceDynamicBlur = MutableStateFlow(false)
    /** Frosted glass blur behind the top app bar / header. Decoupled from bottom Liquid Glass. */
    val frostedHeaderBlur = MutableStateFlow(false)

    /** Real backdrop-sampled glass (blur, lens refraction) on the floating nav bar, Android 12+ only. */
    val liquidGlass = MutableStateFlow(true)
    val liquidGlassVibrancy = MutableStateFlow(1.0f)
    val liquidGlassBlurRadius = MutableStateFlow(0.0f) // 0dp for crystal clear liquid glass (not frosted blur)
    val liquidGlassMenuResolution = MutableStateFlow("HIGH") // Native 1:1 razor-sharp resolution
    val liquidGlassRefractionHeight = MutableStateFlow(0.85f)
    val liquidGlassRefractionAmount = MutableStateFlow(0.75f)
    val liquidGlassChromaticAberration = MutableStateFlow(true)
    val liquidGlassDepthEffect = MutableStateFlow(true)

    /** Performance Mode for budget / low-end devices: drops blur, freezes mesh gradient, reduces heavy animations */
    val performanceMode = MutableStateFlow(false)



    /**
     * Blows the player's cover art out to a full-bleed banner running off the
     * top of the screen, rather than sitting it in a square card.
     *
     * The treatment motion artwork has always had, applied to still sleeves too.
     * Off restores the card: the sleeve keeps its corners, its shadow and its
     * shrink-while-paused, and only a clip goes full-bleed. Phones only either
     * way — see the hero notes in
     * [NowPlayingScreen][com.music.dhvani.ui.player.NowPlayingScreen].
     */
    val fullBleedArtwork = MutableStateFlow(true)
    val spotifyCanvasStyle = MutableStateFlow(CanvasStyle.FULL_SCREEN)
    val appleMusicCanvasStyle = MutableStateFlow(CanvasStyle.HALF_SCREEN)
    val tidalCanvasStyle = MutableStateFlow(CanvasStyle.HALF_SCREEN)
    val communityCanvasStyle = MutableStateFlow(CanvasStyle.HALF_SCREEN)

    /** Whether to show the Dhvani app icon in the top status bar during playback. */
    val showStatusBarIcon = MutableStateFlow(false)

    /** Whether to display handwritten artist signatures on artist profile pages. */
    val artistSignaturesEnabled = MutableStateFlow(true)

    /** Optional custom Signature API URL endpoint (e.g. self-hosted or community endpoint). */
    val customSignatureApiUrl = MutableStateFlow("")

    /**
     * Time-synced lyrics on the player, lit up as they are sung.
     *
     * On by default — it is most of the point of the player screen — but it
     * reaches third-party lyric databases for every track played, so it stays
     * a switch, and [lyricsSources] narrows which of them get asked.
     */
    val syncedLyrics = MutableStateFlow(true)

    /** The databases [syncedLyrics] may ask. Empty is the same as off. */
    val lyricsSources = MutableStateFlow(LyricsSource.entries.toSet())

    /**
     * The order [lyricsSources] are asked in — see [LyricsRepository][com.music.dhvani.data.lyrics.LyricsRepository]:
     * every enabled source is asked at once, but a higher-priority one still
     * pending is never preempted by a lower one that happened to answer first.
     * Reordered from Settings, so this is a full permutation of
     * [LyricsSource.entries] rather than a subset — enabling and ordering are
     * independent choices.
     */
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.entries)

    /**
     * Off, the highest-priority source to answer at all is taken as the
     * lyrics, word-synced or not. On, a merely line-synced answer is held as
     * a fallback while the rest of [lyricsSourceOrder] is still checked for a
     * word-synced one — worth the extra network calls to some, not to others,
     * which is why it defaults off rather than being how [LyricsRepository]
     * always behaved.
     */
    val prioritizeSyllableSync = MutableStateFlow(false)

    /** Disk budget for cached audio. [AudioCache][com.music.dhvani.playback.AudioCache] evicts past it. */
    val audioCacheLimitBytes = MutableStateFlow(DEFAULT_CACHE_LIMIT_BYTES)

    // ── Replay ──────────────────────────────────────────────────────────────

    /**
     * Whether Replay may work out a genre chart.
     *
     * Its own switch because it is the one part of Replay that isn't purely
     * local: everything else on that page is counted on this device and never
     * leaves it, while a genre has to be looked up by artist name — see
     * [ArtistFacts][com.music.dhvani.data.stats.ArtistFacts]. On by default,
     * since it sends a name and nothing else and the answer is what makes a
     * quarter of the page exist; off, the genre chart simply isn't drawn.
     */
    val replayGenres = MutableStateFlow(true)

    // ── Library ─────────────────────────────────────────────────────────────

    /**
     * Browse ids of the playlists pinned to the top of the Library tab, in the
     * order they were pinned.
     *
     * A [List] rather than a [Set]: pin order is part of what a pin means here —
     * the whole point is a small, hand-picked front row, and a set would leave
     * that order to hash iteration. Capped at [MAX_PINNED_PLAYLISTS] by
     * [togglePinnedPlaylist], the only way this is ever written.
     */
    val pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())

    /** How many playlists [pinnedPlaylists] can hold at once. */
    const val MAX_PINNED_PLAYLISTS = 5

    data class CustomLocalPlaylist(
        val id: String,
        val title: String,
        val songs: List<Song>,
        val source: String = "YOUTUBE",
        val author: String? = null,
        val authorAvatarUrl: String? = null,
        val sourceId: String? = null,
        val lastSyncedAt: Long = 0L,
        val coverUrl: String? = null,
        val isAlbum: Boolean = false,
    ) {
        val displayTitle: String
            get() = if (title.contains(" • ")) title.split(" • ", limit = 2)[1].trim() else title

        val effectiveAuthor: String?
            get() = author?.takeIf { it.isNotBlank() } ?: if (title.contains(" • ")) title.split(" • ", limit = 2)[0].trim() else null
    }

    val localCustomPlaylists = MutableStateFlow<List<CustomLocalPlaylist>>(emptyList())
    private const val KEY_LOCAL_CUSTOM_PLAYLISTS = "local_custom_playlists_json"

    // ── Telemetry & User Profile ─────────────────────────────────────────
    val userName = MutableStateFlow("")
    val hasPromptedUserName = MutableStateFlow(false)
    val userAvatarType = MutableStateFlow("PRESET") // "PRESET", "CUSTOM"
    val userPresetAvatarId = MutableStateFlow(1001) // 1001 (Bram) from Nuvio catalog
    val userCustomAvatarPath = MutableStateFlow("")
    val userCity = MutableStateFlow("")
    val userState = MutableStateFlow("")
    private const val KEY_USER_NAME = "telemetry_user_name"
    private const val KEY_HAS_PROMPTED_USER_NAME = "telemetry_has_prompted_user_name"
    private const val KEY_USER_AVATAR_TYPE = "user_avatar_type"
    private const val KEY_USER_PRESET_AVATAR_ID = "user_preset_avatar_id"
    private const val KEY_USER_CUSTOM_AVATAR_PATH = "user_custom_avatar_path"
    private const val KEY_USER_CITY = "telemetry_user_city"
    private const val KEY_USER_STATE = "telemetry_user_state"

    fun setUserLocation(city: String, state: String = "") {
        userCity.value = city.trim()
        userState.value = state.trim()
        prefs.edit()
            .putString(KEY_USER_CITY, userCity.value)
            .putString(KEY_USER_STATE, userState.value)
            .apply()
        com.music.dhvani.data.telemetry.TelemetryManager.registerDeviceHeartbeat()
    }

    // ── Scrobbling ──────────────────────────────────────────────────────

    /** One release gate shared by the settings UI and the playback service. */
    val scrobblingAvailable = true

    val lastfmEnabled = MutableStateFlow(false)
    val lastfmUsername = MutableStateFlow("")
    val lastfmSessionKey = MutableStateFlow("")
    val lastfmApiKey = MutableStateFlow("")
    val lastfmSecret = MutableStateFlow("")
    val lastfmEndpoint = MutableStateFlow("")
    val lastfmScrobbleEnabled = MutableStateFlow(false)
    val lastfmNowPlaying = MutableStateFlow(false)
    val scrobbleMinDuration = MutableStateFlow(30)
    val scrobbleDelayPercent = MutableStateFlow(0.5f)
    val scrobbleDelaySeconds = MutableStateFlow(180)
    val listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzToken = MutableStateFlow("")
    val spotifySpdcToken = MutableStateFlow(BuildConfig.DEFAULT_SPOTIFY_SPDC_TOKEN)
    val isCustomSpotifyToken = MutableStateFlow(false)
    val spotifyRemoteTokenUrl = MutableStateFlow("")
    val remoteSpotifyToken = MutableStateFlow("")
    val sourcesRemoteUrl = MutableStateFlow("")
    val appleMusicUserToken = MutableStateFlow(DEFAULT_APPLE_MUSIC_USER_TOKEN)
    val appleMusicDevToken = MutableStateFlow(DEFAULT_APPLE_MUSIC_DEV_TOKEN)

    // ── Discord Rich Presence ───────────────────────────────────────────

    /**
     * The connected Discord account's token, mirrored out of [AuthStore] so
     * [PlaybackService][com.music.dhvani.playback.PlaybackService] can pick
     * up a login without polling for one. Empty means not connected.
     *
     * Only the mirror is here — the persisted copy is encrypted, because unlike
     * a scrobbler key this one is the account itself.
     */
    val discordToken = MutableStateFlow("")

    /**
     * Who the token belongs to, cached at login. Kept so the settings screen
     * can show the account without a round trip every time it opens, and can
     * still show it offline.
     */
    val discordUsername = MutableStateFlow("")
    val discordName = MutableStateFlow("")
    val discordAvatar = MutableStateFlow("")

    val discordRpcEnabled = MutableStateFlow(true)

    /** Put the track title on the bold profile line, in place of the artist. */
    val discordUseDetails = MutableStateFlow(false)

    /** Reveals the presence-shape controls: status, activity type/name, buttons. */
    val discordAdvancedMode = MutableStateFlow(false)

    val discordStatus = MutableStateFlow("online")
    val discordActivityType = MutableStateFlow("listening")

    /** Overrides the "Listening to ___" line; empty means the app's own name. */
    val discordActivityName = MutableStateFlow("")

    val discordButton1Text = MutableStateFlow("")
    val discordButton1Visible = MutableStateFlow(true)
    val discordButton2Text = MutableStateFlow("")
    val discordButton2Visible = MutableStateFlow(true)

    // ── Listen Together ─────────────────────────────────────────────────
    val listenTogetherUsername = MutableStateFlow("Listener")
    val listenTogetherServerUrl = MutableStateFlow("wss://metroserverx.meowery.eu/ws")
    val listenTogetherAutoApproval = MutableStateFlow(false)
    val listenTogetherAutoApproveSuggestions = MutableStateFlow(false)
    val listenTogetherSyncVolume = MutableStateFlow(false)
    val listenTogetherSessionToken = MutableStateFlow("")
    val listenTogetherRoomCode = MutableStateFlow("")
    val listenTogetherUserId = MutableStateFlow("")
    val listenTogetherIsHost = MutableStateFlow(false)
    val listenTogetherSessionTimestamp = MutableStateFlow(0L)

    /** The notice about what connecting an account actually does has been read. */
    val discordInfoDismissed = MutableStateFlow(false)

    /** Published by PlaybackService so the UI can open the system equalizer. */
    val audioSessionId = MutableStateFlow(0)

    /**
     * True only while a Automix transition that is actually *mixing* is
     * audible — one that beat-matched, cued the incoming track into its
     * arrangement, or rode a filter.
     *
     * Deliberately not "a crossfade is running". The fallback case, where
     * neither track was analysed in time and the incoming one starts from 0:00
     * under a plain equal-power fade, is exactly what this must stay dark for:
     * the whole point is that seeing it means the analysis landed and did
     * something a plain crossfade could not.
     */
    val smartMixInProgress = MutableStateFlow(false)

    /**
     * Automix's detailed line for stats for nerds: each song's analysis while
     * it waits, then the planned mix. Published by the crossfade controller;
     * null while Automix is off.
     */
    val automixDetail = MutableStateFlow<String?>(null)

    /** The Automix blend in flight — its progress and the beat it runs on. */
    val smartMixBlend = MutableStateFlow<MixBlend?>(null)

    /** The Automix blend in flight laid out for the mix popup, or null between blends. */
    val smartMixView = MutableStateFlow<MixTransitionView?>(null)

    /** How far through [smartMixView]'s blend playback is, 0..1. Read it in draw. */
    val smartMixProgress = MutableStateFlow(0f)

    /** The next Automix transition laid out for the mix popup. */
    val smartMixPreview = MutableStateFlow<MixTransitionView?>(null)

    /** The mix popup is up. Written by the player; tells the crossfade controller someone is looking. */
    val mixViewOpen = MutableStateFlow(false)

    fun setMixViewOpen(open: Boolean) {
        mixViewOpen.value = open
    }

    /**
     * How much of the *upcoming* transition has been analysed, for stats for
     * nerds. Published by the crossfade controller, which is the only thing
     * that knows which two tracks the next transition is between.
     */
    val smartAnalysis = MutableStateFlow(SmartAnalysis())

    /**
     * Where on the *playing* track the next transition is planned to happen, as
     * fractions of its duration, or null when there is nothing worth drawing.
     *
     * Only published once both tracks are measured. Before that the planner is
     * still working from a fallback window that moves as evidence arrives, and
     * a marker that slides around the bar would be worse than no marker.
     */
    val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)

    /** Whether the current audio output device supports Dolby / Spatial / Wired / Bluetooth Hi-Res. */
    val isOutputHiResCapable = MutableStateFlow(true)

    /** When true, Lossless automatically steps down to High on non-Dolby/non-Hi-Res outputs. */
    val autoLosslessByOutput = MutableStateFlow(true)

    fun setAutoLosslessByOutput(enabled: Boolean) {
        autoLosslessByOutput.value = enabled
        prefs?.edit()?.putBoolean("auto_lossless_by_output", enabled)?.apply()
    }

    /** The ceiling that applies to a stream started right now. */
    val effectiveAudioQuality: AudioQuality
        get() {
            val raw = when {
                isWifiConnected.value == true -> audioQualityWifi.value
                isCellularConnected.value == true -> audioQualityCellular.value
                meteredConnection.value == false -> audioQualityWifi.value
                else -> audioQualityCellular.value
            }
            return if (raw == AudioQuality.LOSSLESS && autoLosslessByOutput.value && !isOutputHiResCapable.value) {
                AudioQuality.HIGH
            } else {
                raw
            }
        }

    /**
     * Whether a download may start on the connection in hand.
     *
     * A null [meteredConnection] means there is no active network, and that is
     * deliberately allowed through: a download with nothing to download over
     * fails on the network and says so, which is true, where refusing it here
     * would blame a Wi-Fi setting for an outage.
     */
    val downloadsAllowedNow: Boolean
        get() = when {
            wifiOnlyDownloads.value || downloadNetwork.value == DownloadNetwork.WIFI_ONLY ->
                meteredConnection.value != true
            downloadNetwork.value == DownloadNetwork.CELLULAR_ONLY ->
                meteredConnection.value != false
            else -> true
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("flux_settings", Context.MODE_PRIVATE)
        authStore = AuthStore(context)
        readAll()
        watchConnection(context)
    }

    /**
     * Re-reads every setting off disk.
     *
     * The one caller is an import ([Backup][com.music.dhvani.data.stats.Backup]),
     * which writes the whole preference file underneath these flows. Nothing
     * else in the app changes a preference without going through the setter
     * beside it, so nothing else has a reason to ask.
     *
     * Deliberately not re-registering the network callback: that watches the
     * device, not the preferences, and a second one would have both firing.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        readAll()
    }

    /**
     * Resets all app preferences back to factory defaults.
     * Preserves user account data (username, avatar, local playlists, scrobbler logins)
     * by default so user is not logged out or data wiped.
     */
    fun resetAllSettings(preserveUserIdentity: Boolean = true) {
        if (!this::prefs.isInitialized) return
        val editor = prefs.edit()

        // Temporarily stash user identity and local data if requested
        val savedUserName = if (preserveUserIdentity) prefs.getString(KEY_USER_NAME, null) else null
        val savedHasPromptedUserName = if (preserveUserIdentity) prefs.getBoolean(KEY_HAS_PROMPTED_USER_NAME, false) else false
        val savedUserAvatarType = if (preserveUserIdentity) prefs.getString(KEY_USER_AVATAR_TYPE, null) else null
        val savedUserPresetAvatarId = if (preserveUserIdentity) prefs.getInt(KEY_USER_PRESET_AVATAR_ID, 1001) else 1001
        val savedUserCustomAvatarPath = if (preserveUserIdentity) prefs.getString(KEY_USER_CUSTOM_AVATAR_PATH, null) else null
        val savedUserCity = if (preserveUserIdentity) prefs.getString(KEY_USER_CITY, null) else null
        val savedUserState = if (preserveUserIdentity) prefs.getString(KEY_USER_STATE, null) else null
        val savedLocalCustomPlaylists = if (preserveUserIdentity) prefs.getString(KEY_LOCAL_CUSTOM_PLAYLISTS, null) else null
        val savedPinnedPlaylists = if (preserveUserIdentity) prefs.getString(KEY_PINNED_PLAYLISTS, null) else null

        val savedLastfmEnabled = if (preserveUserIdentity) prefs.getBoolean(KEY_LASTFM_ENABLED, false) else false
        val savedLastfmUsername = if (preserveUserIdentity) prefs.getString(KEY_LASTFM_USERNAME, null) else null
        val savedLastfmSessionKey = if (preserveUserIdentity) prefs.getString(KEY_LASTFM_SESSION_KEY, null) else null
        val savedLastfmApiKey = if (preserveUserIdentity) prefs.getString(KEY_LASTFM_API_KEY, null) else null
        val savedLastfmSecret = if (preserveUserIdentity) prefs.getString(KEY_LASTFM_SECRET, null) else null

        val savedListenBrainzEnabled = if (preserveUserIdentity) prefs.getBoolean(KEY_LISTENBRAINZ_ENABLED, false) else false
        val savedListenBrainzToken = if (preserveUserIdentity) prefs.getString(KEY_LISTENBRAINZ_TOKEN, null) else null

        val savedDiscordUsername = if (preserveUserIdentity) prefs.getString(KEY_DISCORD_USERNAME, null) else null
        val savedDiscordName = if (preserveUserIdentity) prefs.getString(KEY_DISCORD_NAME, null) else null
        val savedDiscordAvatar = if (preserveUserIdentity) prefs.getString(KEY_DISCORD_AVATAR, null) else null

        // Preserve device-local records (e.g. downloaded tracks/collections)
        val deviceLocalCopies = prefs.all.filterKeys { it in DEVICE_LOCAL }

        // Clear all stored preferences
        editor.clear()

        // Restore device-local and user identity if preserved
        deviceLocalCopies.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                else -> Unit
            }
        }

        if (preserveUserIdentity) {
            savedUserName?.let { editor.putString(KEY_USER_NAME, it) }
            if (savedHasPromptedUserName) editor.putBoolean(KEY_HAS_PROMPTED_USER_NAME, true)
            savedUserAvatarType?.let { editor.putString(KEY_USER_AVATAR_TYPE, it) }
            editor.putInt(KEY_USER_PRESET_AVATAR_ID, savedUserPresetAvatarId)
            savedUserCustomAvatarPath?.let { editor.putString(KEY_USER_CUSTOM_AVATAR_PATH, it) }
            savedUserCity?.let { editor.putString(KEY_USER_CITY, it) }
            savedUserState?.let { editor.putString(KEY_USER_STATE, it) }
            savedLocalCustomPlaylists?.let { editor.putString(KEY_LOCAL_CUSTOM_PLAYLISTS, it) }
            savedPinnedPlaylists?.let { editor.putString(KEY_PINNED_PLAYLISTS, it) }

            if (savedLastfmEnabled) editor.putBoolean(KEY_LASTFM_ENABLED, true)
            savedLastfmUsername?.let { editor.putString(KEY_LASTFM_USERNAME, it) }
            savedLastfmSessionKey?.let { editor.putString(KEY_LASTFM_SESSION_KEY, it) }
            savedLastfmApiKey?.let { editor.putString(KEY_LASTFM_API_KEY, it) }
            savedLastfmSecret?.let { editor.putString(KEY_LASTFM_SECRET, it) }

            if (savedListenBrainzEnabled) editor.putBoolean(KEY_LISTENBRAINZ_ENABLED, true)
            savedListenBrainzToken?.let { editor.putString(KEY_LISTENBRAINZ_TOKEN, it) }

            savedDiscordUsername?.let { editor.putString(KEY_DISCORD_USERNAME, it) }
            savedDiscordName?.let { editor.putString(KEY_DISCORD_NAME, it) }
            savedDiscordAvatar?.let { editor.putString(KEY_DISCORD_AVATAR, it) }
        }

        editor.apply()
        readAll()
    }

    @Volatile
    private var cachedIsLowEnd: Boolean? = null

    /**
     * Determines whether the current device is resource-constrained / budget hardware
     * that should prioritize battery, thermals, and smooth 60 FPS over heavy GPU shaders.
     *
     * Classifies as low-end / budget:
     * - Android OS marked low-RAM device (Android Go / isLowRamDevice)
     * - Total RAM <= 2.5 GB (e.g. Android Go / 1GB / 2GB legacy devices)
     * - CPU cores <= 6
     * - Device currently in low-memory state
     */
    fun isLowEndDevice(): Boolean {
        cachedIsLowEnd?.let { return it }
        val context = appContext ?: return false
        val result = runCatching {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = activityManager?.isLowRamDevice == true
            val memInfo = ActivityManager.MemoryInfo().also { activityManager?.getMemoryInfo(it) }
            val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            val cores = Runtime.getRuntime().availableProcessors()
            val isLowMem = memInfo.lowMemory
            isLowRam || totalRamGb <= 2.5 || cores <= 4 || isLowMem
        }.getOrDefault(false)
        cachedIsLowEnd = result
        return result
    }

    private fun readAll() {
        migrateSingleQuality()
        audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        autoLosslessByOutput.value = prefs.getBoolean("auto_lossless_by_output", true)
        migrateDownloadQuality()
        downloadQuality.value = readDownloadQuality()
        val savedNetwork = prefs.getString(KEY_DOWNLOAD_NETWORK, null)
        val networkMode = if (savedNetwork != null) {
            DownloadNetwork.fromString(savedNetwork)
        } else if (prefs.contains(KEY_WIFI_ONLY_DOWNLOADS)) {
            if (prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)) DownloadNetwork.WIFI_ONLY else DownloadNetwork.BOTH
        } else {
            DownloadNetwork.BOTH
        }
        downloadNetwork.value = networkMode
        wifiOnlyDownloads.value = (networkMode == DownloadNetwork.WIFI_ONLY)
        alwaysAskDownloadOptions.value = prefs.getBoolean(KEY_ALWAYS_ASK_DOWNLOAD_OPTIONS, false)
        autoDownloadOnPlay.value = prefs.getBoolean(KEY_AUTO_DOWNLOAD_ON_PLAY, false)
        autoDownloadLiked.value = prefs.getBoolean(KEY_AUTO_DOWNLOAD_LIKED, false)
        hasPromptedAutoDownloadNotice.value = prefs.getBoolean(KEY_HAS_PROMPTED_AUTO_DOWNLOAD_NOTICE, false)
        hasPromptedAutomixNotice.value = prefs.getBoolean(KEY_HAS_PROMPTED_AUTOMIX_NOTICE, false)
        songTransitionsEnabled.value = prefs.getBoolean(KEY_SONG_TRANSITIONS_ENABLED, true)
        transitionStyle.value = TransitionStyle.entries.firstOrNull {
            it.name == prefs.getString(KEY_TRANSITION_STYLE, TransitionStyle.AUTOMIX.name)
        } ?: TransitionStyle.AUTOMIX
        savedCrossfadeSeconds.value = prefs.getInt(KEY_SAVED_CROSSFADE_SECONDS, 4).coerceIn(1, 12)
        crossfadeSeconds.value = prefs.getInt(KEY_CROSSFADE, 4)
        smartFadeEnabled.value = prefs.getBoolean(KEY_SMART_FADE, false)
        syncTransitionState()
        automixCrossfadeArtwork.value = prefs.getBoolean(KEY_AUTOMIX_CROSSFADE_ARTWORK, true)
        automixPerformanceMode.value = AutomixPerformanceMode.fromName(
            prefs.getString(KEY_AUTOMIX_PERFORMANCE, AutomixPerformanceMode.BALANCED.name)
        )
        appContext?.let { com.music.dhvani.playback.smart.AutomixModels.init(it) }
        skipSilence.value = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        outputPcmMode.value = runCatching {
            OutputPcmMode.valueOf(
                prefs.getString(KEY_OUTPUT_PCM_MODE, OutputPcmMode.PCM_16.name)
                    ?: OutputPcmMode.PCM_16.name,
            )
        }.getOrDefault(OutputPcmMode.PCM_16)
        preferUsbDac.value = prefs.getBoolean(KEY_PREFER_USB_DAC, false)
        loudnessNormalization.value = prefs.getBoolean(KEY_LOUDNESS_NORMALIZATION, false)
        disableNormalizationOnSpeaker.value = prefs.getBoolean(KEY_DISABLE_NORMALIZATION_ON_SPEAKER, true)
        val savedOverrides = prefs.getString(KEY_DEVICE_CATEGORY_OVERRIDES, null)
        if (!savedOverrides.isNullOrBlank()) {
            try {
                deviceCategoryOverrides.value = savedOverrides.split(";").mapNotNull {
                    val parts = it.split("=")
                    if (parts.size == 2) parts[0] to parts[1] else null
                }.toMap()
            } catch (_: Exception) {}
        }

        equalizerEnabled.value = prefs.getBoolean(KEY_EQ_ENABLED, false)
        equalizerMode.value = runCatching {
            EqualizerMode.valueOf(prefs.getString(KEY_EQ_MODE, null) ?: EqualizerMode.DYNAMIC.name)
        }.getOrDefault(EqualizerMode.DYNAMIC)
        equalizerToneX.value = prefs.getInt(KEY_EQ_TONE_X, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerToneY.value = prefs.getInt(KEY_EQ_TONE_Y, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerFocused.value = prefs.getBoolean(KEY_EQ_FOCUSED, false)
        equalizerBalance.value = prefs.getFloat(KEY_EQ_BALANCE, 0f).coerceIn(-1f, 1f)
        equalizerBands.value = readEqualizerBands()
        equalizerPreset.value = EqualizerPreset.matching(equalizerBands.value)
        gaplessPlayback.value = prefs.getBoolean(KEY_GAPLESS_PLAYBACK, true)
        spatialAudio.value = prefs.getBoolean(KEY_SPATIAL_AUDIO, false)
        val hasHardwareDolby = appContext?.let { DolbyUtils.isDolbyAtmosAvailable(it) } ?: false
        val rawDolby = if (hasHardwareDolby) prefs.getBoolean(KEY_DOLBY_ATMOS_ENABLED, false) else false
        dolbyAtmosEnabled.value = rawDolby
        if (!hasHardwareDolby && prefs.getBoolean(KEY_DOLBY_ATMOS_ENABLED, false)) {
            prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, false).apply()
        }
        val storedListeningMode = prefs.getString(KEY_AUDIO_LISTENING_MODE, null)
        val initialMode = if (storedListeningMode != null) {
            runCatching { AudioListeningMode.valueOf(storedListeningMode) }.getOrDefault(
                AudioListeningMode.fromMode(rawDolby, audioQualityWifi.value == AudioQuality.LOSSLESS)
            )
        } else {
            AudioListeningMode.fromMode(rawDolby, audioQualityWifi.value == AudioQuality.LOSSLESS)
        }
        audioListeningMode.value = if (!hasHardwareDolby && (initialMode == AudioListeningMode.DOLBY_ATMOS || initialMode == AudioListeningMode.BOTH)) {
            if (initialMode == AudioListeningMode.BOTH || audioQualityWifi.value == AudioQuality.LOSSLESS) AudioListeningMode.LOSSLESS else AudioListeningMode.STANDARD
        } else {
            initialMode
        }
        if (audioListeningMode.value != initialMode) {
            prefs.edit().putString(KEY_AUDIO_LISTENING_MODE, audioListeningMode.value.name).apply()
        }
        playbackSpeed.value = prefs.getFloat(KEY_SPEED, 1.0f)
        playbackPitch.value = prefs.getFloat(KEY_PITCH, 1.0f)
        reverbDepth.value = prefs.getFloat(KEY_REVERB_DEPTH, 0.0f)
        lofiWarmth.value = prefs.getFloat(KEY_LOFI_WARMTH, 0.0f)
        audioPreset.value = runCatching {
            AudioPreset.valueOf(prefs.getString(KEY_AUDIO_PRESET, null) ?: "NORMAL")
        }.getOrDefault(AudioPreset.NORMAL)
        themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "DARK")
        }.getOrDefault(ThemeMode.DARK)
        autoplay.value = prefs.getBoolean(KEY_AUTOPLAY, true)
        val defaultPreferred = "monochrome"
        val savedPreferred = prefs.getString(KEY_PREFERRED_PLAYBACK_SOURCE, defaultPreferred) ?: defaultPreferred
        preferredPlaybackSource.value = savedPreferred
        showNerdStats.value = prefs.getBoolean(KEY_NERD_STATS, false)

        val isLowEnd = isLowEndDevice()
        val isPerfMode = prefs.getBoolean(KEY_PERFORMANCE_MODE, false)
        performanceMode.value = isPerfMode
        reduceAnimation.value = prefs.getBoolean(KEY_REDUCE_ANIMATION, false)
        stopOnTaskRemoved.value = prefs.getBoolean(KEY_STOP_ON_TASK_REMOVED, false)
        hideVolumeBar.value = prefs.getBoolean(KEY_HIDE_VOLUME_BAR, false)
        swipeToPlayNext.value = prefs.getBoolean(KEY_SWIPE_TO_PLAY_NEXT, false)
        resumeOnBluetooth.value = prefs.getBoolean(KEY_RESUME_ON_BLUETOOTH, false)
        continueOnBluetoothDisconnect.value = prefs.getBoolean(KEY_CONTINUE_ON_BT_DISCONNECT, false)
        dontRepeatSuggestions.value = prefs.getBoolean(KEY_DONT_REPEAT_SUGGESTIONS, false)
        convertVideoToAudio.value = prefs.getBoolean(KEY_CONVERT_VIDEO_TO_AUDIO, true)
        openPlayerOnSongSelect.value = prefs.getBoolean(KEY_OPEN_PLAYER_ON_SONG_SELECT, false)
        reduceDynamicBlur.value = prefs.getBoolean(KEY_REDUCE_BLUR, false)
        frostedHeaderBlur.value = prefs.getBoolean(KEY_FROSTED_HEADER_BLUR, false)
        val isLiquidGlass = prefs.getBoolean(KEY_LIQUID_GLASS, true)
        liquidGlass.value = isLiquidGlass

        // If Liquid Glass is active (default), ensure performance mode and blur reduction
        // are off unless explicitly enabled by user
        if (isLiquidGlass && !prefs.contains(KEY_PERFORMANCE_MODE)) {
            performanceMode.value = false
            reduceAnimation.value = false
            reduceDynamicBlur.value = false
        }
        liquidGlassVibrancy.value = prefs.getFloat(KEY_LIQUID_GLASS_VIBRANCY, 1.0f)
        val savedBlur = prefs.getFloat(KEY_LIQUID_GLASS_BLUR_RADIUS, 0.0f)
        liquidGlassBlurRadius.value = if (savedBlur == 8.0f) 0.0f else savedBlur
        liquidGlassMenuResolution.value = prefs.getString(KEY_LIQUID_GLASS_MENU_RESOLUTION, "HIGH") ?: "HIGH"
        liquidGlassRefractionHeight.value = prefs.getFloat(KEY_LIQUID_GLASS_REFRACTION_HEIGHT, 0.85f)
        liquidGlassRefractionAmount.value = prefs.getFloat(KEY_LIQUID_GLASS_REFRACTION_AMOUNT, 0.75f)
        liquidGlassChromaticAberration.value = prefs.getBoolean(KEY_LIQUID_GLASS_CHROMATIC_ABERRATION, true)
        liquidGlassDepthEffect.value = prefs.getBoolean(KEY_LIQUID_GLASS_DEPTH_EFFECT, true)
        dynamicTheme.value = prefs.getBoolean(KEY_DYNAMIC_THEME, true)
        accentColor.value = if (prefs.contains(KEY_ACCENT_COLOR)) {
            val c = prefs.getInt(KEY_ACCENT_COLOR, 0)
            if (c != 0) c else null
        } else null
        uiDesignStyle.value = UiDesignStyle.DEFAULT
        fontStyle.value = runCatching {
            AppFontStyle.fromId(prefs.getString(KEY_FONT_STYLE, AppFontStyle.SF_PRO.id))
        }.getOrDefault(AppFontStyle.SF_PRO)
        boldText.value = prefs.getBoolean(KEY_BOLD_TEXT, false)
        customFontPath.value = prefs.getString(KEY_CUSTOM_FONT_PATH, "") ?: ""
        customFontName.value = prefs.getString(KEY_CUSTOM_FONT_NAME, "Custom Font") ?: "Custom Font"
        customFontUrl.value = prefs.getString(KEY_CUSTOM_FONT_URL, "") ?: ""
        enableHighRefreshRate.value = prefs.getBoolean(KEY_ENABLE_HIGH_REFRESH_RATE, !isLowEnd)
        densityScale.value = prefs.getFloat(KEY_DENSITY_SCALE, 1.0f)
        sliderStyle.value = runCatching {
            SliderStyle.valueOf(prefs.getString(KEY_SLIDER_STYLE, null) ?: "DEFAULT")
        }.getOrDefault(SliderStyle.DEFAULT)
        squigglySlider.value = prefs.getBoolean(KEY_SQUIGGLY_SLIDER, false)
        playerTheme.value = runCatching {
            PlayerTheme.valueOf(prefs.getString(KEY_PLAYER_THEME, null) ?: "DEFAULT")
        }.getOrDefault(PlayerTheme.DEFAULT)
        playerBackgroundStyle.value = runCatching {
            PlayerBackgroundStyle.valueOf(prefs.getString(KEY_PLAYER_BACKGROUND_STYLE, null) ?: "DEFAULT")
        }.getOrDefault(PlayerBackgroundStyle.DEFAULT)
        miniPlayerBackgroundStyle.value = runCatching {
            MiniPlayerBackgroundStyle.valueOf(prefs.getString(KEY_MINI_PLAYER_BACKGROUND_STYLE, null) ?: "DEFAULT")
        }.getOrDefault(MiniPlayerBackgroundStyle.DEFAULT)
        playerButtonsStyle.value = runCatching {
            PlayerButtonsStyle.valueOf(prefs.getString(KEY_PLAYER_BUTTONS_STYLE, null) ?: "DEFAULT")
        }.getOrDefault(PlayerButtonsStyle.DEFAULT)
        hidePlayerThumbnail.value = prefs.getBoolean(KEY_HIDE_PLAYER_THUMBNAIL, false)
        cropAlbumArt.value = prefs.getBoolean(KEY_CROP_ALBUM_ART, false)
        dynamicLockscreenArt.value = prefs.getBoolean(KEY_DYNAMIC_LOCKSCREEN_ART, false)
        lockscreenStyle.value = runCatching {
            LockscreenStyle.valueOf(prefs.getString(KEY_LOCKSCREEN_STYLE, null) ?: "CARD")
        }.getOrDefault(LockscreenStyle.CARD)
        customRestoreWallpaperUri.value = prefs.getString(KEY_CUSTOM_RESTORE_WALLPAPER_URI, null)
        lockscreenPlayerEnabled.value = prefs.getBoolean(KEY_LOCKSCREEN_PLAYER_ENABLED, true)
        hideStatusBarOnFullscreen.value = prefs.getBoolean(KEY_HIDE_STATUS_BAR_ON_FULLSCREEN, false)
        swipeThumbnail.value = prefs.getBoolean(KEY_SWIPE_THUMBNAIL, true)
        swipeSensitivity.value = prefs.getFloat(KEY_SWIPE_SENSITIVITY, 0.73f)
        coverDoubleTapSeek.value = prefs.getBoolean(KEY_COVER_DOUBLE_TAP_SEEK, true)
        lyricsPosition.value = runCatching {
            LyricsPosition.valueOf(prefs.getString(KEY_LYRICS_POSITION, null) ?: "LEFT")
        }.getOrDefault(LyricsPosition.LEFT)
        lyricsAnimationStyle.value = LyricsAnimationStyle.fromString(prefs.getString(KEY_LYRICS_ANIMATION_STYLE, null))
        lyricsGlowEffect.value = prefs.getBoolean(KEY_LYRICS_GLOW_EFFECT, false)
        lyricsTextSize.value = prefs.getFloat(KEY_LYRICS_TEXT_SIZE, 24f)
        lyricsLineSpacing.value = prefs.getFloat(KEY_LYRICS_LINE_SPACING, 1.2f)
        lyricsClickSeek.value = prefs.getBoolean(KEY_LYRICS_CLICK_SEEK, true)
        lyricsAutoScroll.value = prefs.getBoolean(KEY_LYRICS_AUTO_SCROLL, true)
        lyricsRomanization.value = prefs.getBoolean(KEY_LYRICS_ROMANIZATION, false)
        respectAgentPositioning.value = prefs.getBoolean(KEY_RESPECT_AGENT_POSITIONING, true)
        defaultOpenTab.value = prefs.getInt(KEY_DEFAULT_OPEN_TAB, 0)
        gridItemSize.value = runCatching {
            GridItemSize.valueOf(prefs.getString(KEY_GRID_ITEM_SIZE, null) ?: "SMALL")
        }.getOrDefault(GridItemSize.SMALL)
        slimNavBar.value = prefs.getBoolean(KEY_SLIM_NAV_BAR, false)
        systemDynamicIslandEnabled.value = prefs.getBoolean(KEY_SYSTEM_DYNAMIC_ISLAND_ENABLED, false)
        showRecognizeButton.value = prefs.getBoolean(KEY_SHOW_RECOGNIZE_BUTTON, true)
        showPlayRandomButton.value = prefs.getBoolean(KEY_SHOW_PLAY_RANDOM_BUTTON, true)
        showLikedPlaylist.value = prefs.getBoolean(KEY_SHOW_LIKED_PLAYLIST, true)
        showDownloadedPlaylist.value = prefs.getBoolean(KEY_SHOW_DOWNLOADED_PLAYLIST, true)
        showTopPlaylist.value = prefs.getBoolean(KEY_SHOW_TOP_PLAYLIST, true)
        showCachedPlaylist.value = prefs.getBoolean(KEY_SHOW_CACHED_PLAYLIST, true)
        animatedCanvas.value = prefs.getBoolean(KEY_ANIMATED_CANVAS, true)
        canvasOverCellular.value = prefs.getBoolean(KEY_CANVAS_OVER_CELLULAR, true)
        canvasPauseWithAudio.value = prefs.getBoolean(KEY_CANVAS_PAUSE_WITH_AUDIO, false)
        playerDefaultViewMode.value = prefs.getString(KEY_PLAYER_DEFAULT_VIEW_MODE, null)?.let {
            runCatching { NowPlayingDefaultMode.valueOf(it) }.getOrNull()
        } ?: NowPlayingDefaultMode.VIDEO
        fullBleedArtwork.value = prefs.getBoolean(KEY_FULL_BLEED_ARTWORK, true)
        spotifyCanvasStyle.value = prefs.getString(KEY_SPOTIFY_CANVAS_STYLE, null)?.let {
            runCatching { CanvasStyle.valueOf(it) }.getOrNull()
        } ?: CanvasStyle.FULL_SCREEN
        appleMusicCanvasStyle.value = prefs.getString(KEY_APPLE_MUSIC_CANVAS_STYLE, null)?.let {
            runCatching { CanvasStyle.valueOf(it) }.getOrNull()
        } ?: CanvasStyle.HALF_SCREEN
        tidalCanvasStyle.value = prefs.getString(KEY_TIDAL_CANVAS_STYLE, null)?.let {
            runCatching { CanvasStyle.valueOf(it) }.getOrNull()
        } ?: CanvasStyle.HALF_SCREEN
        communityCanvasStyle.value = prefs.getString(KEY_COMMUNITY_CANVAS_STYLE, null)?.let {
            runCatching { CanvasStyle.valueOf(it) }.getOrNull()
        } ?: CanvasStyle.HALF_SCREEN
        showStatusBarIcon.value = prefs.getBoolean(KEY_SHOW_STATUS_BAR_ICON, false)
        artistSignaturesEnabled.value = prefs.getBoolean(KEY_ARTIST_SIGNATURES_ENABLED, true)
        customSignatureApiUrl.value = prefs.getString(KEY_CUSTOM_SIGNATURE_API_URL, "").orEmpty()
        syncedLyrics.value = prefs.getBoolean(KEY_SYNCED_LYRICS, true)
        lyricsSources.value = readLyricsSources()
        lyricsSourceOrder.value = readLyricsSourceOrder()
        prioritizeSyllableSync.value = prefs.getBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, false)
        translationLanguage.value = prefs.getString(KEY_TRANSLATION_LANGUAGE, "").orEmpty()
        audioCacheLimitBytes.value = prefs.getLong(KEY_CACHE_LIMIT, DEFAULT_CACHE_LIMIT_BYTES)
            .coerceIn(DEFAULT_CACHE_LIMIT_BYTES, MAX_CACHE_LIMIT_BYTES)
        lastfmEnabled.value = prefs.getBoolean(KEY_LASTFM_ENABLED, false)
        lastfmUsername.value = prefs.getString(KEY_LASTFM_USERNAME, "").orEmpty()
        lastfmSessionKey.value = prefs.getString(KEY_LASTFM_SESSION_KEY, "").orEmpty()
        lastfmApiKey.value = prefs.getString(KEY_LASTFM_API_KEY, "").orEmpty().ifBlank { BuildConfig.LASTFM_API_KEY }
        lastfmSecret.value = prefs.getString(KEY_LASTFM_SECRET, "").orEmpty().ifBlank { BuildConfig.LASTFM_SECRET }
        lastfmEndpoint.value = prefs.getString(KEY_LASTFM_ENDPOINT, "").orEmpty()
        lastfmScrobbleEnabled.value = prefs.getBoolean(KEY_LASTFM_SCROBBLE_ENABLED, false)
        lastfmNowPlaying.value = prefs.getBoolean(KEY_LASTFM_NOW_PLAYING, false) && lastfmScrobbleEnabled.value
        scrobbleMinDuration.value = prefs.getInt(KEY_SCROBBLE_MIN_DURATION, 30)
        scrobbleDelayPercent.value = prefs.getFloat(KEY_SCROBBLE_DELAY_PERCENT, 0.5f)
        scrobbleDelaySeconds.value = prefs.getInt(KEY_SCROBBLE_DELAY_SECONDS, 180)
        listenBrainzEnabled.value = prefs.getBoolean(KEY_LISTENBRAINZ_ENABLED, false)
        listenBrainzToken.value = prefs.getString(KEY_LISTENBRAINZ_TOKEN, "").orEmpty()
        val savedSpotifyToken = prefs.getString(KEY_SPOTIFY_SPDC_TOKEN, null)
        isCustomSpotifyToken.value = !savedSpotifyToken.isNullOrBlank()
        spotifySpdcToken.value = if (!savedSpotifyToken.isNullOrBlank()) savedSpotifyToken else DEFAULT_SPOTIFY_SPDC_TOKEN
        spotifyRemoteTokenUrl.value = prefs.getString(KEY_SPOTIFY_REMOTE_TOKEN_URL, "").orEmpty()
        sourcesRemoteUrl.value = prefs.getString(KEY_SOURCES_REMOTE_URL, "").orEmpty()
        remoteSpotifyToken.value = prefs.getString(KEY_REMOTE_SPOTIFY_TOKEN, "").orEmpty()
        appleMusicUserToken.value = prefs.getString(KEY_APPLE_MUSIC_USER_TOKEN, DEFAULT_APPLE_MUSIC_USER_TOKEN).orEmpty()
        appleMusicDevToken.value = prefs.getString(KEY_APPLE_MUSIC_DEV_TOKEN, DEFAULT_APPLE_MUSIC_DEV_TOKEN).orEmpty()
        replayGenres.value = prefs.getBoolean(KEY_REPLAY_GENRES, true)
        pinnedPlaylists.value = readPinnedPlaylists()
        kotlin.concurrent.thread(name = "discord-token-loader") {
            discordToken.value = authStore.discordToken.orEmpty()
        }
        discordUsername.value = prefs.getString(KEY_DISCORD_USERNAME, "").orEmpty()
        discordName.value = prefs.getString(KEY_DISCORD_NAME, "").orEmpty()
        discordAvatar.value = prefs.getString(KEY_DISCORD_AVATAR, "").orEmpty()
        discordRpcEnabled.value = prefs.getBoolean(KEY_DISCORD_RPC_ENABLED, true)
        discordUseDetails.value = prefs.getBoolean(KEY_DISCORD_USE_DETAILS, false)
        discordAdvancedMode.value = prefs.getBoolean(KEY_DISCORD_ADVANCED_MODE, false)
        discordStatus.value = prefs.getString(KEY_DISCORD_STATUS, "online").orEmpty()
        discordActivityType.value = prefs.getString(KEY_DISCORD_ACTIVITY_TYPE, "listening").orEmpty()
        discordActivityName.value = prefs.getString(KEY_DISCORD_ACTIVITY_NAME, "").orEmpty()
        discordButton1Text.value = prefs.getString(KEY_DISCORD_BUTTON_1_TEXT, "").orEmpty()
        discordButton1Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, true)
        discordButton2Text.value = prefs.getString(KEY_DISCORD_BUTTON_2_TEXT, "").orEmpty()
        discordButton2Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, true)
        discordInfoDismissed.value = prefs.getBoolean(KEY_DISCORD_INFO_DISMISSED, false)
        val savedUName = prefs.getString(KEY_USER_NAME, "") ?: ""
        userName.value = savedUName
        hasPromptedUserName.value = prefs.getBoolean(KEY_HAS_PROMPTED_USER_NAME, false)
        val savedLtUser = prefs.getString(KEY_LISTEN_TOGETHER_USERNAME, null)
        listenTogetherUsername.value = when {
            !savedLtUser.isNullOrBlank() && savedLtUser != "Listener" -> savedLtUser
            savedUName.isNotBlank() -> savedUName
            !savedLtUser.isNullOrBlank() -> savedLtUser
            else -> "Listener"
        }
        listenTogetherServerUrl.value = prefs.getString(KEY_LISTEN_TOGETHER_SERVER_URL, null) ?: "wss://metroserverx.meowery.eu/ws"
        listenTogetherAutoApproval.value = prefs.getBoolean(KEY_LISTEN_TOGETHER_AUTO_APPROVAL, false)
        listenTogetherAutoApproveSuggestions.value = prefs.getBoolean(KEY_LISTEN_TOGETHER_AUTO_APPROVE_SUGGESTIONS, false)
        listenTogetherSyncVolume.value = prefs.getBoolean(KEY_LISTEN_TOGETHER_SYNC_VOLUME, false)
        listenTogetherSessionToken.value = prefs.getString(KEY_LISTEN_TOGETHER_SESSION_TOKEN, null) ?: ""
        listenTogetherRoomCode.value = prefs.getString(KEY_LISTEN_TOGETHER_ROOM_CODE, null) ?: ""
        listenTogetherUserId.value = prefs.getString(KEY_LISTEN_TOGETHER_USER_ID, null) ?: ""
        listenTogetherIsHost.value = prefs.getBoolean(KEY_LISTEN_TOGETHER_IS_HOST, false)
        listenTogetherSessionTimestamp.value = prefs.getLong(KEY_LISTEN_TOGETHER_SESSION_TIMESTAMP, 0L)
        userAvatarType.value = prefs.getString(KEY_USER_AVATAR_TYPE, "PRESET") ?: "PRESET"
        val rawPresetId = prefs.getInt(KEY_USER_PRESET_AVATAR_ID, 1001)
        userPresetAvatarId.value = com.music.dhvani.ui.components.getPresetAvatar(rawPresetId).id
        userCustomAvatarPath.value = prefs.getString(KEY_USER_CUSTOM_AVATAR_PATH, "") ?: ""
        userCity.value = prefs.getString(KEY_USER_CITY, "") ?: ""
        userState.value = prefs.getString(KEY_USER_STATE, "") ?: ""
        localCustomPlaylists.value = readLocalCustomPlaylists()
        restoreUserDataIfNeeded()
    }

    /**
     * True the first time this is called after [currentVersionCode] rises above
     * whatever was last recorded — i.e. once per update, on the first launch
     * after it installs. A fresh install has nothing to compare against, so
     * the very first call seeds the stored value from [currentVersionCode]
     * rather than reporting an update.
     *
     * Dhvani ships sideloaded (see [com.music.dhvani.data.AppUpdateChecker]),
     * so installing a new APK over the old one is the only "update" there is —
     * app data, this pref included, survives it exactly like a Play Store
     * update. Call once per process start, before anything reads a cache that
     * an update should invalidate.
     */
    fun consumeVersionUpdate(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        if (last != currentVersionCode) {
            prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
        }
        return currentVersionCode > last
    }

    /**
     * A ceiling saved when there was only one applies to both connections.
     * Someone who picked Low to protect a data plan would not thank us for
     * quietly putting Wi-Fi *and* mobile back on High.
     */
    private fun migrateSingleQuality() {
        val legacy = prefs.getString(KEY_QUALITY_LEGACY, null) ?: return
        prefs.edit()
            .putString(KEY_QUALITY_WIFI, legacy)
            .putString(KEY_QUALITY_CELLULAR, legacy)
            .remove(KEY_QUALITY_LEGACY)
            .apply()
    }

    private fun readQuality(key: String): AudioQuality {
        val stored = prefs.getString(key, null) ?: return AudioQuality.HIGH
        return runCatching { AudioQuality.valueOf(stored) }.getOrDefault(AudioQuality.HIGH)
    }

    /**
     * Write down what the download path was already doing, before it starts
     * being asked instead.
     *
     * Download quality used to be derived rather than chosen: a lossless copy
     * was kept when `SourceResolver.requestForNow()` said Lossless, which meant
     * a download quietly turned on the lossless preference and off again with
     * it. Someone who switched that off on the Sources screen was getting AAC
     * downloads on purpose, and defaulting them to Lossless now would answer a
     * question they had already answered — with thirty-five megabytes a track.
     *
     * The ceilings are deliberately *not* consulted. They were only in that
     * derivation because there was nowhere else to say "not on mobile data",
     * and [wifiOnlyDownloads] is now where that is said.
     */
    private fun migrateDownloadQuality() {
        if (prefs.contains(KEY_QUALITY_DOWNLOAD)) return
        // Was derived from the old `losslessAudio` switch, which defaulted to
        // on; LOSSLESS is what that produced for all but the few installs that
        // had turned it off, and is the default a fresh install gets anyway.
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, DownloadQuality.LOSSLESS.name).apply()
    }

    private fun readDownloadQuality(): DownloadQuality {
        val stored = prefs.getString(KEY_QUALITY_DOWNLOAD, null) ?: return DownloadQuality.LOSSLESS
        return runCatching { DownloadQuality.valueOf(stored) }.getOrDefault(DownloadQuality.LOSSLESS)
    }

    /**
     * Track the active network so [effectiveAudioQuality] can answer without
     * touching ConnectivityManager. Stream resolution happens off the main
     * thread mid-playback; a callback keeps that lookup off the hot path and
     * lets the settings page show which ceiling is currently in force.
     */
    private fun watchConnection(context: Context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val refresh: () -> Unit = {
            runCatching {
                val activeNetwork = manager.activeNetwork
                if (activeNetwork == null) {
                    isWifiConnected.value = null
                    isCellularConnected.value = null
                    meteredConnection.value = null
                } else {
                    val caps = manager.getNetworkCapabilities(activeNetwork)
                    val wifi = caps?.let {
                        it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    } ?: false
                    val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ?: false

                    isWifiConnected.value = wifi
                    isCellularConnected.value = if (!wifi) cellular else false
                    meteredConnection.value = manager.isActiveNetworkMetered
                }
            }
        }
        refresh()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) { refresh() }
                    override fun onLost(network: Network) { refresh() }
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) { refresh() }
                },
            )
        }
    }

    fun setAutoplay(value: Boolean) {
        autoplay.value = value
        prefs.edit().putBoolean(KEY_AUTOPLAY, value).apply()
    }

    fun setAudioQualityWifi(value: AudioQuality) {
        audioQualityWifi.value = value
        prefs.edit().putString(KEY_QUALITY_WIFI, value.name).apply()
        syncListeningMode()
    }

    fun setAudioQualityCellular(value: AudioQuality) {
        audioQualityCellular.value = value
        prefs.edit().putString(KEY_QUALITY_CELLULAR, value.name).apply()
        syncListeningMode()
    }

    fun setPreferredPlaybackSource(value: String) {
        preferredPlaybackSource.value = value
        prefs.edit().putString(KEY_PREFERRED_PLAYBACK_SOURCE, value).apply()
    }

    fun setDownloadQuality(value: DownloadQuality) {
        downloadQuality.value = value
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, value.name).apply()
    }

    fun setDownloadNetwork(value: DownloadNetwork) {
        downloadNetwork.value = value
        wifiOnlyDownloads.value = (value == DownloadNetwork.WIFI_ONLY)
        prefs.edit()
            .putString(KEY_DOWNLOAD_NETWORK, value.name)
            .putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value == DownloadNetwork.WIFI_ONLY)
            .apply()
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        setDownloadNetwork(if (value) DownloadNetwork.WIFI_ONLY else DownloadNetwork.BOTH)
    }

    fun setAlwaysAskDownloadOptions(value: Boolean) {
        alwaysAskDownloadOptions.value = value
        prefs.edit().putBoolean(KEY_ALWAYS_ASK_DOWNLOAD_OPTIONS, value).apply()
    }

    fun setAutoDownloadOnPlay(value: Boolean) {
        autoDownloadOnPlay.value = value
        prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD_ON_PLAY, value).apply()
    }

    fun setAutoDownloadLiked(value: Boolean) {
        autoDownloadLiked.value = value
        prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD_LIKED, value).apply()
    }

    fun setPromptedAutoDownloadNotice(value: Boolean) {
        hasPromptedAutoDownloadNotice.value = value
        prefs.edit().putBoolean(KEY_HAS_PROMPTED_AUTO_DOWNLOAD_NOTICE, value).apply()
    }

    fun setPromptedAutomixNotice(value: Boolean) {
        hasPromptedAutomixNotice.value = value
        prefs.edit().putBoolean(KEY_HAS_PROMPTED_AUTOMIX_NOTICE, value).apply()
    }

    fun disableAllAutoDownloads() {
        autoDownloadLiked.value = false
        autoDownloadOnPlay.value = false
        hasPromptedAutoDownloadNotice.value = true
        prefs.edit()
            .putBoolean(KEY_AUTO_DOWNLOAD_LIKED, false)
            .putBoolean(KEY_AUTO_DOWNLOAD_ON_PLAY, false)
            .putBoolean(KEY_HAS_PROMPTED_AUTO_DOWNLOAD_NOTICE, true)
            .apply()
    }

    fun setSongTransitionsEnabled(enabled: Boolean) {
        songTransitionsEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SONG_TRANSITIONS_ENABLED, enabled).apply()
        syncTransitionState()
    }

    fun setTransitionStyle(style: TransitionStyle) {
        transitionStyle.value = style
        prefs.edit().putString(KEY_TRANSITION_STYLE, style.name).apply()
        syncTransitionState()
    }

    fun setCrossfadeSeconds(value: Int) {
        val sec = value.coerceIn(1, 12)
        savedCrossfadeSeconds.value = sec
        prefs.edit().putInt(KEY_SAVED_CROSSFADE_SECONDS, sec).apply()
        if (songTransitionsEnabled.value && transitionStyle.value == TransitionStyle.CROSSFADE) {
            crossfadeSeconds.value = sec
            prefs.edit().putInt(KEY_CROSSFADE, sec).apply()
        }
    }

    fun cycleTransitionMode() {
        if (!songTransitionsEnabled.value) {
            setSongTransitionsEnabled(true)
            setTransitionStyle(TransitionStyle.AUTOMIX)
        } else if (transitionStyle.value == TransitionStyle.AUTOMIX) {
            setTransitionStyle(TransitionStyle.CROSSFADE)
        } else {
            setSongTransitionsEnabled(false)
        }
    }

    private fun syncTransitionState() {
        if (!songTransitionsEnabled.value) {
            smartFadeEnabled.value = false
            crossfadeSeconds.value = 0
        } else {
            when (transitionStyle.value) {
                TransitionStyle.AUTOMIX -> {
                    smartFadeEnabled.value = true
                    crossfadeSeconds.value = savedCrossfadeSeconds.value.coerceAtLeast(1)
                }
                TransitionStyle.CROSSFADE -> {
                    smartFadeEnabled.value = false
                    crossfadeSeconds.value = savedCrossfadeSeconds.value.coerceAtLeast(1)
                }
            }
        }
        prefs.edit()
            .putBoolean(KEY_SMART_FADE, smartFadeEnabled.value)
            .putInt(KEY_CROSSFADE, crossfadeSeconds.value)
            .apply()
    }

    fun setGaplessPlayback(value: Boolean) {
        gaplessPlayback.value = value
        prefs.edit().putBoolean(KEY_GAPLESS_PLAYBACK, value).apply()
        if (value && !skipSilence.value) {
            setSkipSilence(true)
        }
    }

    fun setSmartFadeEnabled(value: Boolean) {
        if (value) {
            setSongTransitionsEnabled(true)
            setTransitionStyle(TransitionStyle.AUTOMIX)
        } else {
            setSongTransitionsEnabled(false)
        }
    }

    fun setAutomixPerformanceMode(value: AutomixPerformanceMode) {
        automixPerformanceMode.value = value
        prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE, value.name).apply()
    }

    fun setAutomixCrossfadeArtwork(value: Boolean) {
        automixCrossfadeArtwork.value = value
        prefs.edit().putBoolean(KEY_AUTOMIX_CROSSFADE_ARTWORK, value).apply()
    }

    fun setSkipSilence(value: Boolean) {
        skipSilence.value = value
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()
    }

    fun setOutputPcmMode(value: OutputPcmMode) {
        outputPcmMode.value = value
        prefs.edit().putString(KEY_OUTPUT_PCM_MODE, value.name).apply()
    }

    fun setPreferUsbDac(value: Boolean) {
        preferUsbDac.value = value
        prefs.edit().putBoolean(KEY_PREFER_USB_DAC, value).apply()
    }

    fun setLoudnessNormalization(value: Boolean) {
        loudnessNormalization.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_NORMALIZATION, value).apply()
    }

    fun setDisableNormalizationOnSpeaker(value: Boolean) {
        disableNormalizationOnSpeaker.value = value
        prefs.edit().putBoolean(KEY_DISABLE_NORMALIZATION_ON_SPEAKER, value).apply()
    }

    fun setDeviceCategoryOverride(deviceName: String, category: String) {
        val key = deviceName.trim().lowercase()
        val updated = deviceCategoryOverrides.value.toMutableMap()
        updated[key] = category
        deviceCategoryOverrides.value = updated
        val serialized = updated.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString(KEY_DEVICE_CATEGORY_OVERRIDES, serialized).apply()
    }

    fun getDeviceCategoryOverride(deviceName: String): String? {
        val key = deviceName.trim().lowercase()
        return deviceCategoryOverrides.value[key]
    }

    fun setEqualizerEnabled(value: Boolean) {
        equalizerEnabled.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()
    }

    fun setEqualizerMode(value: EqualizerMode) {
        equalizerMode.value = value
        if (this::prefs.isInitialized) prefs.edit().putString(KEY_EQ_MODE, value.name).apply()
    }

    fun setEqualizerTone(x: Int, y: Int) {
        val steps = EqLayout.TONE_STEPS
        val clampedX = x.coerceIn(-steps, steps)
        val clampedY = y.coerceIn(-steps, steps)
        equalizerToneX.value = clampedX
        equalizerToneY.value = clampedY
        if (this::prefs.isInitialized) {
            prefs.edit().putInt(KEY_EQ_TONE_X, clampedX).putInt(KEY_EQ_TONE_Y, clampedY).apply()
        }
    }

    fun setEqualizerFocused(value: Boolean) {
        equalizerFocused.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_EQ_FOCUSED, value).apply()
    }

    fun setEqualizerBalance(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        equalizerBalance.value = clamped
        if (this::prefs.isInitialized) prefs.edit().putFloat(KEY_EQ_BALANCE, clamped).apply()
    }

    fun setEqualizerBands(values: List<Float>) {
        val clamped = List(EqLayout.MANUAL_COUNT) {
            values.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
        equalizerBands.value = clamped
        equalizerPreset.value = EqualizerPreset.matching(clamped)
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_EQ_BANDS, clamped.joinToString(",")).apply()
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setEqualizerBands(preset.bands)
    }

    private fun readEqualizerBands(): List<Float> {
        if (!this::prefs.isInitialized) return EqualizerPreset.FLAT.bands
        val stored = prefs.getString(KEY_EQ_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            .orEmpty()
        return List(EqLayout.MANUAL_COUNT) { index ->
            stored.getOrElse(index) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
    }

    fun setSpatialAudio(value: Boolean) {
        spatialAudio.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()
    }

    fun hasHardwareDolby(): Boolean = appContext?.let { DolbyUtils.isDolbyAtmosAvailable(it) } ?: false

    fun setDolbyAtmosEnabled(value: Boolean) {
        val hasHardware = hasHardwareDolby()
        val safeValue = value && hasHardware
        dolbyAtmosEnabled.value = safeValue
        prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, safeValue).apply()
        if (safeValue) {
            setSpatialAudio(true)
        }
        syncListeningMode()
    }

    fun applyListeningMode(mode: AudioListeningMode) {
        val hasHardware = hasHardwareDolby()
        val safeMode = if (!hasHardware && (mode == AudioListeningMode.DOLBY_ATMOS || mode == AudioListeningMode.BOTH)) {
            if (mode == AudioListeningMode.BOTH || audioQualityWifi.value == AudioQuality.LOSSLESS) AudioListeningMode.LOSSLESS else AudioListeningMode.STANDARD
        } else {
            mode
        }
        audioListeningMode.value = safeMode
        prefs.edit().putString(KEY_AUDIO_LISTENING_MODE, safeMode.name).apply()
        when (safeMode) {
            AudioListeningMode.DOLBY_ATMOS -> {
                dolbyAtmosEnabled.value = hasHardware
                prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, hasHardware).apply()
                setSpatialAudio(true)
            }
            AudioListeningMode.LOSSLESS -> {
                dolbyAtmosEnabled.value = false
                prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, false).apply()
                setSpatialAudio(false)
                setAudioQualityWifi(AudioQuality.LOSSLESS)
                setAudioQualityCellular(AudioQuality.LOSSLESS)
            }
            AudioListeningMode.BOTH -> {
                dolbyAtmosEnabled.value = hasHardware
                prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, hasHardware).apply()
                setSpatialAudio(true)
                setAudioQualityWifi(AudioQuality.LOSSLESS)
                setAudioQualityCellular(AudioQuality.LOSSLESS)
            }
            AudioListeningMode.STANDARD -> {
                dolbyAtmosEnabled.value = false
                prefs.edit().putBoolean(KEY_DOLBY_ATMOS_ENABLED, false).apply()
                setSpatialAudio(false)
            }
        }
    }

    private fun syncListeningMode() {
        val hasHardware = hasHardwareDolby()
        val dolby = hasHardware && dolbyAtmosEnabled.value
        val lossless = audioQualityWifi.value == AudioQuality.LOSSLESS || audioQualityCellular.value == AudioQuality.LOSSLESS
        val mode = AudioListeningMode.fromMode(dolby, lossless)
        audioListeningMode.value = mode
        prefs.edit().putString(KEY_AUDIO_LISTENING_MODE, mode.name).apply()
    }

    fun setPlaybackSpeed(value: Float) {
        playbackSpeed.value = value
        prefs.edit().putFloat(KEY_SPEED, value).apply()
    }

    fun setPlaybackPitch(value: Float) {
        playbackPitch.value = value
        prefs.edit().putFloat(KEY_PITCH, value).apply()
    }

    fun setReverbDepth(value: Float) {
        val clamped = value.coerceIn(0.0f, 1.0f)
        reverbDepth.value = clamped
        prefs.edit().putFloat(KEY_REVERB_DEPTH, clamped).apply()
    }

    fun setLofiWarmth(value: Float) {
        val clamped = value.coerceIn(0.0f, 0.90f)
        lofiWarmth.value = clamped
        prefs.edit().putFloat(KEY_LOFI_WARMTH, clamped).apply()
    }

    fun setAudioPreset(preset: AudioPreset) {
        audioPreset.value = preset
        prefs.edit().putString(KEY_AUDIO_PRESET, preset.name).apply()
        when (preset) {
            AudioPreset.NORMAL -> {
                setPlaybackSpeed(1.0f)
                setPlaybackPitch(1.0f)
                setReverbDepth(0.0f)
                setLofiWarmth(0.0f)
            }
            AudioPreset.SLOWED_REVERB -> {
                setPlaybackSpeed(0.85f)
                setPlaybackPitch(0.85f)
                setReverbDepth(0.40f)
                setLofiWarmth(0.0f)
            }
            AudioPreset.RAINY_LOFI -> {
                setPlaybackSpeed(0.80f)
                setPlaybackPitch(0.80f)
                setReverbDepth(0.55f)
                setLofiWarmth(0.60f)
            }
            AudioPreset.NIGHTCORE -> {
                setPlaybackSpeed(1.25f)
                setPlaybackPitch(1.25f)
                setReverbDepth(0.0f)
                setLofiWarmth(0.0f)
            }
            AudioPreset.CUSTOM -> {
                // Keep currently configured custom speed/pitch/reverb/warmth
            }
        }
    }

    fun setShowNerdStats(value: Boolean) {
        showNerdStats.value = value
        prefs.edit().putBoolean(KEY_NERD_STATS, value).apply()
    }

    fun setThemeMode(value: ThemeMode) {
        themeMode.value = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun setAccentColor(value: Int?) {
        accentColor.value = value
        if (value == null) {
            prefs.edit().remove(KEY_ACCENT_COLOR).apply()
        } else {
            prefs.edit().putInt(KEY_ACCENT_COLOR, value).apply()
        }
        backupUserData()
    }

    fun setPerformanceMode(value: Boolean) {
        performanceMode.value = value
        prefs.edit().putBoolean(KEY_PERFORMANCE_MODE, value).apply()
        if (value) {
            setReduceDynamicBlur(true)
            setReduceAnimation(true)
            setLyricsGlowEffect(false)
        } else {
            setReduceDynamicBlur(false)
            setReduceAnimation(false)
        }
    }

    fun setReduceAnimation(value: Boolean) {
        reduceAnimation.value = value
        prefs.edit().putBoolean(KEY_REDUCE_ANIMATION, value).apply()
        if (!value && performanceMode.value) {
            performanceMode.value = false
            prefs.edit().putBoolean(KEY_PERFORMANCE_MODE, false).apply()
        }
    }

    fun setStopOnTaskRemoved(value: Boolean) {
        stopOnTaskRemoved.value = value
        prefs.edit().putBoolean(KEY_STOP_ON_TASK_REMOVED, value).apply()
    }

    fun setHideVolumeBar(value: Boolean) {
        hideVolumeBar.value = value
        prefs.edit().putBoolean(KEY_HIDE_VOLUME_BAR, value).apply()
    }

    fun setSwipeToPlayNext(value: Boolean) {
        swipeToPlayNext.value = value
        prefs.edit().putBoolean(KEY_SWIPE_TO_PLAY_NEXT, value).apply()
    }

    fun setResumeOnBluetooth(value: Boolean) {
        resumeOnBluetooth.value = value
        prefs.edit().putBoolean(KEY_RESUME_ON_BLUETOOTH, value).apply()
    }

    fun setContinueOnBluetoothDisconnect(value: Boolean) {
        continueOnBluetoothDisconnect.value = value
        prefs.edit().putBoolean(KEY_CONTINUE_ON_BT_DISCONNECT, value).apply()
    }

    fun setDontRepeatSuggestions(value: Boolean) {
        dontRepeatSuggestions.value = value
        prefs.edit().putBoolean(KEY_DONT_REPEAT_SUGGESTIONS, value).apply()
    }

    fun setConvertVideoToAudio(value: Boolean) {
        convertVideoToAudio.value = value
        prefs.edit().putBoolean(KEY_CONVERT_VIDEO_TO_AUDIO, value).apply()
    }
    fun setOpenPlayerOnSongSelect(value: Boolean) {
        openPlayerOnSongSelect.value = value
        prefs.edit().putBoolean(KEY_OPEN_PLAYER_ON_SONG_SELECT, value).apply()
    }
    fun setReduceDynamicBlur(value: Boolean) {
        reduceDynamicBlur.value = value
        prefs.edit().putBoolean(KEY_REDUCE_BLUR, value).apply()
        if (!value && performanceMode.value) {
            performanceMode.value = false
            prefs.edit().putBoolean(KEY_PERFORMANCE_MODE, false).apply()
        }
    }

    fun setFrostedHeaderBlur(value: Boolean) {
        frostedHeaderBlur.value = value
        prefs.edit().putBoolean(KEY_FROSTED_HEADER_BLUR, value).apply()
    }

    fun setLiquidGlass(value: Boolean) {
        liquidGlass.value = value
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, value).apply()
        if (value) {
            if (performanceMode.value) setPerformanceMode(false)
            if (reduceDynamicBlur.value) setReduceDynamicBlur(false)
            if (reduceAnimation.value) setReduceAnimation(false)
        }
    }

    fun setLiquidGlassVibrancy(value: Float) {
        liquidGlassVibrancy.value = value
        prefs.edit().putFloat(KEY_LIQUID_GLASS_VIBRANCY, value).apply()
    }

    fun setLiquidGlassBlurRadius(value: Float) {
        liquidGlassBlurRadius.value = value
        prefs.edit().putFloat(KEY_LIQUID_GLASS_BLUR_RADIUS, value).apply()
    }

    fun setLiquidGlassMenuResolution(value: String) {
        liquidGlassMenuResolution.value = value
        prefs.edit().putString(KEY_LIQUID_GLASS_MENU_RESOLUTION, value).apply()
    }

    fun setLiquidGlassRefractionHeight(value: Float) {
        liquidGlassRefractionHeight.value = value
        prefs.edit().putFloat(KEY_LIQUID_GLASS_REFRACTION_HEIGHT, value).apply()
    }

    fun setLiquidGlassRefractionAmount(value: Float) {
        liquidGlassRefractionAmount.value = value
        prefs.edit().putFloat(KEY_LIQUID_GLASS_REFRACTION_AMOUNT, value).apply()
    }

    fun setLiquidGlassChromaticAberration(value: Boolean) {
        liquidGlassChromaticAberration.value = value
        prefs.edit().putBoolean(KEY_LIQUID_GLASS_CHROMATIC_ABERRATION, value).apply()
    }

    fun setLiquidGlassDepthEffect(value: Boolean) {
        liquidGlassDepthEffect.value = value
        prefs.edit().putBoolean(KEY_LIQUID_GLASS_DEPTH_EFFECT, value).apply()
    }

    fun setDynamicTheme(value: Boolean) {
        dynamicTheme.value = value
        prefs.edit().putBoolean(KEY_DYNAMIC_THEME, value).apply()
    }

    fun setUiDesignStyle(value: UiDesignStyle) {
        uiDesignStyle.value = value
        prefs.edit().putString(KEY_UI_DESIGN_STYLE, value.id).apply()
    }

    fun setFontStyle(value: AppFontStyle) {
        fontStyle.value = value
        prefs.edit().putString(KEY_FONT_STYLE, value.id).apply()
    }

    fun setBoldText(value: Boolean) {
        boldText.value = value
        prefs.edit().putBoolean(KEY_BOLD_TEXT, value).apply()
    }

    fun setCustomFont(path: String, name: String, url: String) {
        customFontPath.value = path
        customFontName.value = name
        customFontUrl.value = url
        prefs.edit()
            .putString(KEY_CUSTOM_FONT_PATH, path)
            .putString(KEY_CUSTOM_FONT_NAME, name)
            .putString(KEY_CUSTOM_FONT_URL, url)
            .apply()
    }

    fun clearCustomFont() {
        customFontPath.value = ""
        customFontName.value = "Custom Font"
        customFontUrl.value = ""
        prefs.edit()
            .remove(KEY_CUSTOM_FONT_PATH)
            .remove(KEY_CUSTOM_FONT_NAME)
            .remove(KEY_CUSTOM_FONT_URL)
            .apply()
    }

    fun setEnableHighRefreshRate(value: Boolean) {
        enableHighRefreshRate.value = value
        prefs.edit().putBoolean(KEY_ENABLE_HIGH_REFRESH_RATE, value).apply()
    }

    fun setDensityScale(value: Float) {
        densityScale.value = value
        prefs.edit().putFloat(KEY_DENSITY_SCALE, value).apply()
    }

    fun setSliderStyle(value: SliderStyle) {
        sliderStyle.value = value
        prefs.edit().putString(KEY_SLIDER_STYLE, value.name).apply()
    }

    fun setSquigglySlider(value: Boolean) {
        squigglySlider.value = value
        prefs.edit().putBoolean(KEY_SQUIGGLY_SLIDER, value).apply()
    }

    fun setPlayerTheme(value: PlayerTheme) {
        playerTheme.value = value
        prefs.edit().putString(KEY_PLAYER_THEME, value.name).apply()
    }

    fun setPlayerBackgroundStyle(value: PlayerBackgroundStyle) {
        playerBackgroundStyle.value = value
        prefs.edit().putString(KEY_PLAYER_BACKGROUND_STYLE, value.name).apply()
    }

    fun setMiniPlayerBackgroundStyle(value: MiniPlayerBackgroundStyle) {
        miniPlayerBackgroundStyle.value = value
        prefs.edit().putString(KEY_MINI_PLAYER_BACKGROUND_STYLE, value.name).apply()
    }

    fun setPlayerButtonsStyle(value: PlayerButtonsStyle) {
        playerButtonsStyle.value = value
        prefs.edit().putString(KEY_PLAYER_BUTTONS_STYLE, value.name).apply()
    }

    fun setHidePlayerThumbnail(value: Boolean) {
        hidePlayerThumbnail.value = value
        prefs.edit().putBoolean(KEY_HIDE_PLAYER_THUMBNAIL, value).apply()
    }

    fun setCropAlbumArt(value: Boolean) {
        cropAlbumArt.value = value
        prefs.edit().putBoolean(KEY_CROP_ALBUM_ART, value).apply()
    }

    fun setDynamicLockscreenArt(value: Boolean) {
        dynamicLockscreenArt.value = value
        prefs.edit().putBoolean(KEY_DYNAMIC_LOCKSCREEN_ART, value).apply()
    }

    fun setLockscreenPlayerEnabled(value: Boolean) {
        lockscreenPlayerEnabled.value = value
        prefs.edit().putBoolean(KEY_LOCKSCREEN_PLAYER_ENABLED, value).apply()
    }

    fun setLockscreenStyle(value: LockscreenStyle) {
        lockscreenStyle.value = value
        prefs.edit().putString(KEY_LOCKSCREEN_STYLE, value.name).apply()
    }

    fun setCustomRestoreWallpaperUri(value: String?) {
        customRestoreWallpaperUri.value = value
        if (value == null) {
            prefs.edit().remove(KEY_CUSTOM_RESTORE_WALLPAPER_URI).apply()
        } else {
            prefs.edit().putString(KEY_CUSTOM_RESTORE_WALLPAPER_URI, value).apply()
        }
    }

    fun setHideStatusBarOnFullscreen(value: Boolean) {
        hideStatusBarOnFullscreen.value = value
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR_ON_FULLSCREEN, value).apply()
    }

    fun setSystemDynamicIslandEnabled(value: Boolean) {
        systemDynamicIslandEnabled.value = value
        prefs.edit().putBoolean(KEY_SYSTEM_DYNAMIC_ISLAND_ENABLED, value).apply()
    }

    fun setAnimatedCanvas(value: Boolean) {
        animatedCanvas.value = value
        prefs.edit().putBoolean(KEY_ANIMATED_CANVAS, value).apply()
    }

    fun setCanvasOverCellular(value: Boolean) {
        canvasOverCellular.value = value
        prefs.edit().putBoolean(KEY_CANVAS_OVER_CELLULAR, value).apply()
    }

    fun setCanvasPauseWithAudio(value: Boolean) {
        canvasPauseWithAudio.value = value
        prefs.edit().putBoolean(KEY_CANVAS_PAUSE_WITH_AUDIO, value).apply()
    }

    fun setPlayerDefaultViewMode(mode: NowPlayingDefaultMode) {
        playerDefaultViewMode.value = mode
        prefs.edit().putString(KEY_PLAYER_DEFAULT_VIEW_MODE, mode.name).apply()
    }

    private const val KEY_FLOATING_ISLAND_PROMPTED_VERSION = "floating_island_prompted_version"

    fun shouldPromptFloatingIslandPermission(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_FLOATING_ISLAND_PROMPTED_VERSION, -1)
        return last < currentVersionCode
    }

    fun markFloatingIslandPrompted(currentVersionCode: Int) {
        prefs.edit().putInt(KEY_FLOATING_ISLAND_PROMPTED_VERSION, currentVersionCode).apply()
    }

    fun setSwipeThumbnail(value: Boolean) {
        swipeThumbnail.value = value
        prefs.edit().putBoolean(KEY_SWIPE_THUMBNAIL, value).apply()
    }

    fun setSwipeSensitivity(value: Float) {
        swipeSensitivity.value = value
        prefs.edit().putFloat(KEY_SWIPE_SENSITIVITY, value).apply()
    }

    fun setCoverDoubleTapSeek(value: Boolean) {
        coverDoubleTapSeek.value = value
        prefs.edit().putBoolean(KEY_COVER_DOUBLE_TAP_SEEK, value).apply()
    }

    fun setLyricsPosition(value: LyricsPosition) {
        lyricsPosition.value = value
        prefs.edit().putString(KEY_LYRICS_POSITION, value.name).apply()
    }

    fun setLyricsAnimationStyle(value: LyricsAnimationStyle) {
        lyricsAnimationStyle.value = value
        prefs.edit().putString(KEY_LYRICS_ANIMATION_STYLE, value.name).apply()
    }

    fun setLyricsGlowEffect(value: Boolean) {
        lyricsGlowEffect.value = value
        prefs.edit().putBoolean(KEY_LYRICS_GLOW_EFFECT, value).apply()
    }

    fun setLyricsTextSize(value: Float) {
        lyricsTextSize.value = value
        prefs.edit().putFloat(KEY_LYRICS_TEXT_SIZE, value).apply()
    }

    fun setLyricsLineSpacing(value: Float) {
        lyricsLineSpacing.value = value
        prefs.edit().putFloat(KEY_LYRICS_LINE_SPACING, value).apply()
    }

    fun setLyricsClickSeek(value: Boolean) {
        lyricsClickSeek.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CLICK_SEEK, value).apply()
    }

    fun getLyricsOffset(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return prefs.getLong("lyrics_offset_$videoId", 0L)
    }

    val lyricsOffsetEvent = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Long>?>(null)

    fun setLyricsOffset(videoId: String, offsetMs: Long) {
        if (videoId.isBlank()) return
        if (offsetMs == 0L) {
            prefs.edit().remove("lyrics_offset_$videoId").apply()
        } else {
            prefs.edit().putLong("lyrics_offset_$videoId", offsetMs).apply()
        }
        lyricsOffsetEvent.value = videoId to offsetMs
    }

    private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
    private const val KEY_PAXSENIX_API_KEY = "paxsenix_api_key"
    private const val KEY_MUSIXMATCH_USER_TOKEN = "musixmatch_user_token"

    fun setTranslationLanguage(value: String) {
        translationLanguage.value = value
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, value).apply()
    }

    fun setLyricsTranslationLanguage(lang: String) = setTranslationLanguage(lang)

    fun deduplicatePlaylists(list: List<CustomLocalPlaylist>): List<CustomLocalPlaylist> {
        fun isValidProfileAvatar(url: String?, songs: List<Song>): Boolean {
            if (url.isNullOrBlank()) return false
            if (url.contains("mosaic.scdn.co") || url.startsWith("spotify:mosaic")) return false
            return !songs.any { it.thumbnailUrl?.equals(url, ignoreCase = true) == true }
        }

        val result = mutableListOf<CustomLocalPlaylist>()
        val seenKeys = mutableMapOf<String, Int>()

        for (rawPl in list) {
            val author = rawPl.effectiveAuthor
            val isRevibe = author?.equals("Revibe", ignoreCase = true) == true
            val cleanedAvatar = when {
                isValidProfileAvatar(rawPl.authorAvatarUrl, rawPl.songs) -> rawPl.authorAvatarUrl
                isRevibe -> "https://i.scdn.co/image/ab6775700000ee85eccb3d2f203ca94bf0e1afd0"
                else -> null
            }
            val pl = rawPl.copy(authorAvatarUrl = cleanedAvatar)

            val key = when {
                !pl.sourceId.isNullOrBlank() -> "src:${pl.sourceId.lowercase()}"
                pl.effectiveAuthor != null -> "author:${pl.effectiveAuthor!!.lowercase()}:${pl.displayTitle.lowercase()}"
                else -> "title:${pl.displayTitle.lowercase()}"
            }

            val existingIndex = seenKeys[key]
            if (existingIndex != null) {
                val existing = result[existingIndex]
                val mergedSongs = (existing.songs + pl.songs).distinctBy { s ->
                    if (s.videoId.isNotBlank()) s.videoId else "${s.title.lowercase()}:${s.artist.lowercase()}"
                }
                val bestAuthor = existing.author ?: pl.author
                val bestAvatar = when {
                    isValidProfileAvatar(existing.authorAvatarUrl, existing.songs) -> existing.authorAvatarUrl
                    isValidProfileAvatar(pl.authorAvatarUrl, pl.songs) -> pl.authorAvatarUrl
                    isRevibe -> "https://i.scdn.co/image/ab6775700000ee85eccb3d2f203ca94bf0e1afd0"
                    else -> null
                }
                val bestSourceId = existing.sourceId ?: pl.sourceId
                val bestTitle = if (existing.title.contains(" • ")) existing.title else pl.title
                val bestCoverUrl = existing.coverUrl ?: pl.coverUrl
                val isAlbum = existing.isAlbum || pl.isAlbum
                result[existingIndex] = existing.copy(
                    title = bestTitle,
                    songs = if (pl.songs.size > existing.songs.size) pl.songs else mergedSongs,
                    author = bestAuthor,
                    authorAvatarUrl = bestAvatar,
                    sourceId = bestSourceId,
                    lastSyncedAt = maxOf(existing.lastSyncedAt, pl.lastSyncedAt),
                    coverUrl = bestCoverUrl,
                    isAlbum = isAlbum,
                )
            } else {
                seenKeys[key] = result.size
                result.add(pl)
            }
        }
        return result
    }

    fun updateAuthorAvatar(author: String, avatarUrl: String) {
        if (author.isBlank() || avatarUrl.isBlank()) return
        val current = readLocalCustomPlaylists().toMutableList()
        var changed = false
        for (i in current.indices) {
            val pl = current[i]
            if (pl.effectiveAuthor?.equals(author, ignoreCase = true) == true) {
                if (pl.authorAvatarUrl != avatarUrl) {
                    current[i] = pl.copy(authorAvatarUrl = avatarUrl)
                    changed = true
                }
            }
        }
        if (changed) {
            val deduplicated = deduplicatePlaylists(current)
            localCustomPlaylists.value = deduplicated
            persistLocalCustomPlaylists(deduplicated)
        }
    }

    fun findDuplicatePlaylist(
        title: String,
        author: String? = null,
        sourceId: String? = null,
    ): CustomLocalPlaylist? {
        val targetDisplay = if (title.contains(" • ")) title.split(" • ", limit = 2)[1].trim() else title
        val targetAuthor = author?.takeIf { it.isNotBlank() } ?: if (title.contains(" • ")) title.split(" • ", limit = 2)[0].trim() else null

        return localCustomPlaylists.value.firstOrNull { pl ->
            if (!sourceId.isNullOrBlank() && !pl.sourceId.isNullOrBlank()) {
                pl.sourceId.equals(sourceId, ignoreCase = true)
            } else if (targetAuthor != null && pl.effectiveAuthor != null) {
                pl.effectiveAuthor.equals(targetAuthor, ignoreCase = true) &&
                    pl.displayTitle.equals(targetDisplay, ignoreCase = true)
            } else {
                pl.displayTitle.equals(targetDisplay, ignoreCase = true) ||
                    pl.title.equals(title, ignoreCase = true)
            }
        }
    }

    fun saveLocalPlaylist(
        title: String,
        songs: List<Song>,
        source: String = "YOUTUBE",
        author: String? = null,
        authorAvatarUrl: String? = null,
        sourceId: String? = null,
        coverUrl: String? = null,
        isAlbum: Boolean = false,
        replaceExisting: Boolean = true,
    ): String {
        val targetDisplay = if (title.contains(" • ")) title.split(" • ", limit = 2)[1].trim() else title
        val targetAuthor = author?.takeIf { it.isNotBlank() } ?: if (title.contains(" • ")) title.split(" • ", limit = 2)[0].trim() else null

        val list = localCustomPlaylists.value.toMutableList()
        val existingIndex = list.indexOfFirst { pl ->
            if (!sourceId.isNullOrBlank() && !pl.sourceId.isNullOrBlank()) {
                pl.sourceId.equals(sourceId, ignoreCase = true)
            } else if (targetAuthor != null && pl.effectiveAuthor != null) {
                pl.effectiveAuthor.equals(targetAuthor, ignoreCase = true) &&
                    pl.displayTitle.equals(targetDisplay, ignoreCase = true)
            } else {
                pl.title.equals(title, ignoreCase = true) || pl.displayTitle.equals(targetDisplay, ignoreCase = true)
            }
        }

        val id: String
        if (existingIndex >= 0 && replaceExisting) {
            val existing = list[existingIndex]
            id = existing.id
            val mergedSongs = (existing.songs + songs).distinctBy { s ->
                if (s.videoId.isNotBlank()) s.videoId else "${s.title.lowercase()}:${s.artist.lowercase()}"
            }
            val updated = existing.copy(
                title = title,
                songs = if (songs.size >= existing.songs.size) songs else mergedSongs,
                source = source,
                author = author ?: existing.author,
                authorAvatarUrl = authorAvatarUrl ?: existing.authorAvatarUrl,
                sourceId = sourceId ?: existing.sourceId,
                lastSyncedAt = System.currentTimeMillis(),
                coverUrl = coverUrl ?: existing.coverUrl,
                isAlbum = isAlbum || existing.isAlbum,
            )
            list[existingIndex] = updated
        } else {
            id = "local_pl_" + System.currentTimeMillis()
            val finalTitle = if (existingIndex >= 0 && !replaceExisting) "$title (Copy)" else title
            val playlist = CustomLocalPlaylist(
                id = id,
                title = finalTitle,
                songs = songs,
                source = source,
                author = author,
                authorAvatarUrl = authorAvatarUrl,
                sourceId = sourceId,
                lastSyncedAt = System.currentTimeMillis(),
                coverUrl = coverUrl,
                isAlbum = isAlbum,
            )
            list.add(0, playlist)
        }

        val deduplicated = deduplicatePlaylists(list)
        localCustomPlaylists.value = deduplicated
        persistLocalCustomPlaylists(deduplicated)
        return id
    }

    fun renameLocalPlaylist(id: String, newTitle: String) {
        val trimmed = newTitle.trim().ifBlank { return }
        val list = localCustomPlaylists.value.map { pl ->
            if (pl.id == id) {
                val author = pl.effectiveAuthor
                val finalTitle = if (author != null && !trimmed.contains(" • ")) {
                    "$author • $trimmed"
                } else {
                    trimmed
                }
                pl.copy(title = finalTitle)
            } else {
                pl
            }
        }
        localCustomPlaylists.value = list
        persistLocalCustomPlaylists(list)
    }

    fun deleteLocalPlaylistsByAuthor(author: String) {
        val list = localCustomPlaylists.value.filterNot { pl ->
            pl.effectiveAuthor?.equals(author, ignoreCase = true) == true
        }
        localCustomPlaylists.value = list
        persistLocalCustomPlaylists(list)
    }

    fun deleteLocalPlaylist(id: String) {
        val list = localCustomPlaylists.value.filterNot { it.id == id }
        localCustomPlaylists.value = list
        persistLocalCustomPlaylists(list)
    }

    fun addSongToLocalPlaylist(playlistIdOrTitle: String, song: Song) {
        val list = localCustomPlaylists.value.toMutableList()
        val index = list.indexOfFirst { it.id == playlistIdOrTitle || it.title.equals(playlistIdOrTitle, ignoreCase = true) }
        if (index >= 0) {
            val pl = list[index]
            val alreadyIn = pl.songs.any { (it.videoId.isNotBlank() && it.videoId == song.videoId) || (it.title == song.title && it.artist == song.artist) }
            if (!alreadyIn) {
                list[index] = pl.copy(
                    songs = pl.songs + song,
                    lastSyncedAt = System.currentTimeMillis(),
                    coverUrl = pl.coverUrl ?: song.thumbnailUrl,
                )
                localCustomPlaylists.value = list
                persistLocalCustomPlaylists(list)
            }
        }
    }

    fun getLocalPlaylist(id: String): CustomLocalPlaylist? {
        return localCustomPlaylists.value.firstOrNull { it.id == id }
    }

    fun setUserName(name: String) {
        val trimmed = name.trim()
        userName.value = trimmed
        hasPromptedUserName.value = true
        prefs.edit()
            .putString(KEY_USER_NAME, trimmed)
            .putBoolean(KEY_HAS_PROMPTED_USER_NAME, true)
            .apply()
        setListenTogetherUsername(trimmed, syncProfile = false)
        runCatching {
            com.music.dhvani.data.telemetry.TelemetryManager.updateUserName(trimmed)
        }
        backupUserData()
    }

    fun setUserAvatarPreset(presetId: Int) {
        userAvatarType.value = "PRESET"
        userPresetAvatarId.value = presetId
        prefs.edit()
            .putString(KEY_USER_AVATAR_TYPE, "PRESET")
            .putInt(KEY_USER_PRESET_AVATAR_ID, presetId)
            .apply()
        backupUserData()
    }

    fun setUserCustomAvatar(filePath: String) {
        userAvatarType.value = "CUSTOM"
        userCustomAvatarPath.value = filePath
        prefs.edit()
            .putString(KEY_USER_AVATAR_TYPE, "CUSTOM")
            .putString(KEY_USER_CUSTOM_AVATAR_PATH, filePath)
            .apply()
        backupUserData()
    }

    fun clearUserAvatar() {
        userAvatarType.value = "PRESET"
        userCustomAvatarPath.value = ""
        userPresetAvatarId.value = 1001
        prefs.edit()
            .putString(KEY_USER_AVATAR_TYPE, "PRESET")
            .putInt(KEY_USER_PRESET_AVATAR_ID, 1001)
            .putString(KEY_USER_CUSTOM_AVATAR_PATH, "")
            .apply()
        backupUserData()
    }

    private fun parseCustomPlaylistsJson(raw: String): List<CustomLocalPlaylist> {
        return runCatching {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val array = json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonArray ?: return emptyList()
            array.mapNotNull { item ->
                val obj = item as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val id = (obj["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                val title = (obj["title"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                val songArray = obj["songs"] as? kotlinx.serialization.json.JsonArray ?: return@mapNotNull null
                val songs = songArray.mapNotNull { s ->
                    val sObj = s as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val videoId = (sObj["videoId"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                    val sTitle = (sObj["title"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    val artist = (sObj["artist"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                    val thumb = (sObj["thumbnailUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val dur = (sObj["durationText"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val artistId = (sObj["artistId"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val albumId = (sObj["albumId"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val albumName = (sObj["albumName"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    Song(
                        videoId = videoId,
                        title = sTitle,
                        artist = artist,
                        thumbnailUrl = thumb,
                        durationText = dur,
                        artistId = artistId,
                        albumId = albumId,
                        albumName = albumName,
                    )
                }
                val source = (obj["source"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "YOUTUBE"
                val author = (obj["author"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val authorAvatarUrl = (obj["authorAvatarUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val sourceId = (obj["sourceId"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val lastSyncedAt = (obj["lastSyncedAt"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L
                val coverUrl = (obj["coverUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val isAlbum = (obj["isAlbum"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
                CustomLocalPlaylist(
                    id = id,
                    title = title,
                    songs = songs,
                    source = source,
                    author = author,
                    authorAvatarUrl = authorAvatarUrl,
                    sourceId = sourceId,
                    lastSyncedAt = lastSyncedAt,
                    coverUrl = coverUrl,
                    isAlbum = isAlbum,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun readLocalCustomPlaylists(): List<CustomLocalPlaylist> {
        val raw = prefs.getString(KEY_LOCAL_CUSTOM_PLAYLISTS, null)
        if (!raw.isNullOrBlank()) {
            val parsed = parseCustomPlaylistsJson(raw)
            if (parsed.isNotEmpty()) {
                val deduplicated = deduplicatePlaylists(parsed)
                if (deduplicated.size != parsed.size) {
                    persistLocalCustomPlaylists(deduplicated)
                }
                return deduplicated
            }
        }
        return emptyList()
    }

    private fun persistLocalCustomPlaylists(list: List<CustomLocalPlaylist>) {
        val json = kotlinx.serialization.json.buildJsonArray {
            list.forEach { pl ->
                add(
                    kotlinx.serialization.json.buildJsonObject {
                        put("id", kotlinx.serialization.json.JsonPrimitive(pl.id))
                        put("title", kotlinx.serialization.json.JsonPrimitive(pl.title))
                        put("source", kotlinx.serialization.json.JsonPrimitive(pl.source))
                        pl.author?.let { put("author", kotlinx.serialization.json.JsonPrimitive(it)) }
                        pl.authorAvatarUrl?.let { put("authorAvatarUrl", kotlinx.serialization.json.JsonPrimitive(it)) }
                        pl.sourceId?.let { put("sourceId", kotlinx.serialization.json.JsonPrimitive(it)) }
                        pl.coverUrl?.let { put("coverUrl", kotlinx.serialization.json.JsonPrimitive(it)) }
                        if (pl.isAlbum) put("isAlbum", kotlinx.serialization.json.JsonPrimitive(true))
                        if (pl.lastSyncedAt > 0L) put("lastSyncedAt", kotlinx.serialization.json.JsonPrimitive(pl.lastSyncedAt))
                        put(
                            "songs",
                            kotlinx.serialization.json.buildJsonArray {
                                pl.songs.forEach { s ->
                                    add(
                                        kotlinx.serialization.json.buildJsonObject {
                                            put("videoId", kotlinx.serialization.json.JsonPrimitive(s.videoId))
                                            put("title", kotlinx.serialization.json.JsonPrimitive(s.title))
                                            put("artist", kotlinx.serialization.json.JsonPrimitive(s.artist))
                                            s.thumbnailUrl?.let { put("thumbnailUrl", kotlinx.serialization.json.JsonPrimitive(it)) }
                                            s.durationText?.let { put("durationText", kotlinx.serialization.json.JsonPrimitive(it)) }
                                            s.artistId?.let { put("artistId", kotlinx.serialization.json.JsonPrimitive(it)) }
                                            s.albumId?.let { put("albumId", kotlinx.serialization.json.JsonPrimitive(it)) }
                                            s.albumName?.let { put("albumName", kotlinx.serialization.json.JsonPrimitive(it)) }
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }.toString()
        prefs.edit().putString(KEY_LOCAL_CUSTOM_PLAYLISTS, json).apply()
        backupUserData(json)
    }

    /**
     * Permanent user data backup to prevent data loss even if the user clears app cache or storage.
     * Backs up to both app internal filesDir and the public Music/DhvaniMusic directory.
     */
    fun backupUserData(playlistsJson: String? = null) {
        runCatching {
            val jsonToSave = playlistsJson ?: prefs.getString(KEY_LOCAL_CUSTOM_PLAYLISTS, "[]") ?: "[]"
            val uName = userName.value
            val avType = userAvatarType.value
            val pId = userPresetAvatarId.value
            val cPath = userCustomAvatarPath.value
            val backupContent = kotlinx.serialization.json.buildJsonObject {
                put("userName", kotlinx.serialization.json.JsonPrimitive(uName))
                put("userAvatarType", kotlinx.serialization.json.JsonPrimitive(avType))
                put("userPresetAvatarId", kotlinx.serialization.json.JsonPrimitive(pId))
                put("userCustomAvatarPath", kotlinx.serialization.json.JsonPrimitive(cPath))
                put("playlistsRaw", kotlinx.serialization.json.JsonPrimitive(jsonToSave))
                put("timestamp", kotlinx.serialization.json.JsonPrimitive(System.currentTimeMillis()))
            }.toString()

            // 1. App internal filesDir (survives Android Settings -> Clear Cache)
            appContext?.let { ctx ->
                File(ctx.filesDir, "dhvani_backup.json").writeText(backupContent, Charsets.UTF_8)
            }

            // 2. Public Music/DhvaniMusic directory (survives Clear Storage / Data & App Reinstalls)
            val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val dhvaniDir = File(musicDir, "DhvaniMusic").apply { mkdirs() }
            File(dhvaniDir, "dhvani_backup.json").writeText(backupContent, Charsets.UTF_8)
        }
    }

    /**
     * Automatically restores playlists & user info if cleared by cache or app reset.
     */
    fun restoreUserDataIfNeeded() {
        runCatching {
            val hasPrefsPlaylists = !prefs.getString(KEY_LOCAL_CUSTOM_PLAYLISTS, null).isNullOrBlank()
            val hasPrefsName = !prefs.getString(KEY_USER_NAME, null).isNullOrBlank()
            if (hasPrefsPlaylists && hasPrefsName && localCustomPlaylists.value.isNotEmpty()) return

            var backupContent: String? = null
            // Try internal storage first
            appContext?.let { ctx ->
                val internal = File(ctx.filesDir, "dhvani_backup.json")
                if (internal.exists() && internal.length() > 0) {
                    backupContent = internal.readText(Charsets.UTF_8)
                }
            }
            // Fallback to public Music/DhvaniMusic directory
            if (backupContent.isNullOrBlank()) {
                val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val external = File(musicDir, "DhvaniMusic/dhvani_backup.json")
                if (external.exists() && external.length() > 0) {
                    backupContent = external.readText(Charsets.UTF_8)
                }
            }

            if (!backupContent.isNullOrBlank()) {
                val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                val root = json.parseToJsonElement(backupContent) as? kotlinx.serialization.json.JsonObject ?: return
                val uName = (root["userName"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val plRaw = (root["playlistsRaw"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val bAvType = (root["userAvatarType"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val bPId = (root["userPresetAvatarId"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 1001
                val bCPath = (root["userCustomAvatarPath"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()

                val editor = prefs.edit()
                if (userName.value.isBlank() && uName.isNotBlank()) {
                    userName.value = uName
                    hasPromptedUserName.value = true
                    editor.putString(KEY_USER_NAME, uName)
                    editor.putBoolean(KEY_HAS_PROMPTED_USER_NAME, true)
                }
                if (bAvType.isNotBlank()) {
                    userAvatarType.value = bAvType
                    editor.putString(KEY_USER_AVATAR_TYPE, bAvType)
                }
                userPresetAvatarId.value = bPId
                editor.putInt(KEY_USER_PRESET_AVATAR_ID, bPId)
                if (bCPath.isNotBlank()) {
                    userCustomAvatarPath.value = bCPath
                    editor.putString(KEY_USER_CUSTOM_AVATAR_PATH, bCPath)
                }
                if (localCustomPlaylists.value.isEmpty() && plRaw.isNotBlank() && plRaw != "[]") {
                    editor.putString(KEY_LOCAL_CUSTOM_PLAYLISTS, plRaw)
                    localCustomPlaylists.value = parseCustomPlaylistsJson(plRaw)
                }
                editor.apply()
            }
        }
    }

    fun setLyricsAutoScroll(value: Boolean) {
        lyricsAutoScroll.value = value
        prefs.edit().putBoolean(KEY_LYRICS_AUTO_SCROLL, value).apply()
    }

    fun setLyricsRomanization(value: Boolean) {
        lyricsRomanization.value = value
        prefs.edit().putBoolean(KEY_LYRICS_ROMANIZATION, value).apply()
    }

    fun setRespectAgentPositioning(value: Boolean) {
        respectAgentPositioning.value = value
        prefs.edit().putBoolean(KEY_RESPECT_AGENT_POSITIONING, value).apply()
    }

    fun setDefaultOpenTab(value: Int) {
        defaultOpenTab.value = value
        prefs.edit().putInt(KEY_DEFAULT_OPEN_TAB, value).apply()
    }

    fun setGridItemSize(value: GridItemSize) {
        gridItemSize.value = value
        prefs.edit().putString(KEY_GRID_ITEM_SIZE, value.name).apply()
    }

    fun setSlimNavBar(value: Boolean) {
        slimNavBar.value = value
        prefs.edit().putBoolean(KEY_SLIM_NAV_BAR, value).apply()
    }

    fun setShowRecognizeButton(value: Boolean) {
        showRecognizeButton.value = value
        prefs.edit().putBoolean(KEY_SHOW_RECOGNIZE_BUTTON, value).apply()
    }

    fun setShowPlayRandomButton(value: Boolean) {
        showPlayRandomButton.value = value
        prefs.edit().putBoolean(KEY_SHOW_PLAY_RANDOM_BUTTON, value).apply()
    }

    fun setShowLikedPlaylist(value: Boolean) {
        showLikedPlaylist.value = value
        prefs.edit().putBoolean(KEY_SHOW_LIKED_PLAYLIST, value).apply()
    }

    fun setShowDownloadedPlaylist(value: Boolean) {
        showDownloadedPlaylist.value = value
        prefs.edit().putBoolean(KEY_SHOW_DOWNLOADED_PLAYLIST, value).apply()
    }

    fun setShowTopPlaylist(value: Boolean) {
        showTopPlaylist.value = value
        prefs.edit().putBoolean(KEY_SHOW_TOP_PLAYLIST, value).apply()
    }

    fun setShowCachedPlaylist(value: Boolean) {
        showCachedPlaylist.value = value
        prefs.edit().putBoolean(KEY_SHOW_CACHED_PLAYLIST, value).apply()
    }

    fun setShowUploadedPlaylist(value: Boolean) {
        showUploadedPlaylist.value = value
        prefs.edit().putBoolean(KEY_SHOW_UPLOADED_PLAYLIST, value).apply()
    }

    fun setSyncedLyrics(value: Boolean) {
        syncedLyrics.value = value
        prefs.edit().putBoolean(KEY_SYNCED_LYRICS, value).apply()
    }

    fun setLyricsSources(value: Set<LyricsSource>) {
        lyricsSources.value = value
        prefs.edit().putString(KEY_LYRICS_SOURCES, value.joinToString(",") { it.name }).apply()
    }

    /**
     * Stored as a joined list of names rather than a string set: a name that
     * no longer exists — a source dropped in a later build — has to fall out
     * quietly, and the default when nothing has been saved is "all of them",
     * which a missing key and an empty set would otherwise be unable to tell
     * apart.
     */
    private fun readLyricsSources(): Set<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCES, null)
            ?: return LyricsSource.entries.toSet()
        val saved = stored.split(",")
            .mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
            .toSet()
        val unconfigured = LyricsSource.entries.filter { it !in saved && !stored.contains(it.name) }
        return if (saved.isEmpty()) LyricsSource.entries.toSet() else (saved + unconfigured)
    }

    fun setLyricsSourceOrder(value: List<LyricsSource>) {
        lyricsSourceOrder.value = value
        prefs.edit().putString(KEY_LYRICS_SOURCE_ORDER, value.joinToString(",") { it.name }).apply()
    }

    /**
     * A named source dropped from the stored order — an upgrade reordered
     * since it was saved — falls out on read; one added since is appended, in
     * [LyricsSource]'s own declared order, so a fresh install and an upgraded
     * one agree on where a new source lands until the user says otherwise.
     */
    private fun readLyricsSourceOrder(): List<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCE_ORDER, null)
            ?: return LyricsSource.entries
        val saved = stored.split(",")
            .mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
        return saved + LyricsSource.entries.filter { it !in saved }
    }

    fun setPrioritizeSyllableSync(value: Boolean) {
        prioritizeSyllableSync.value = value
        prefs.edit().putBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, value).apply()
    }

    /**
     * Puts the source list, its order and [prioritizeSyllableSync] back the
     * way a fresh install finds them. [syncedLyrics] itself is left alone —
     * this is "start over on *which* lyrics", not "turn lyrics off".
     */
    fun resetLyricsSourceSettings() {
        setLyricsSources(LyricsSource.entries.toSet())
        setLyricsSourceOrder(LyricsSource.entries)
        setPrioritizeSyllableSync(false)
    }



    fun setFullBleedArtwork(value: Boolean) {
        fullBleedArtwork.value = value
        prefs.edit().putBoolean(KEY_FULL_BLEED_ARTWORK, value).apply()
    }

    fun setSpotifyCanvasStyle(style: CanvasStyle) {
        spotifyCanvasStyle.value = style
        prefs.edit().putString(KEY_SPOTIFY_CANVAS_STYLE, style.name).apply()
    }

    fun setAppleMusicCanvasStyle(style: CanvasStyle) {
        appleMusicCanvasStyle.value = style
        prefs.edit().putString(KEY_APPLE_MUSIC_CANVAS_STYLE, style.name).apply()
    }

    fun setTidalCanvasStyle(style: CanvasStyle) {
        tidalCanvasStyle.value = style
        prefs.edit().putString(KEY_TIDAL_CANVAS_STYLE, style.name).apply()
    }

    fun setCommunityCanvasStyle(style: CanvasStyle) {
        communityCanvasStyle.value = style
        prefs.edit().putString(KEY_COMMUNITY_CANVAS_STYLE, style.name).apply()
    }

    fun setShowStatusBarIcon(value: Boolean) {
        showStatusBarIcon.value = value
        prefs.edit().putBoolean(KEY_SHOW_STATUS_BAR_ICON, value).apply()
    }

    fun setArtistSignaturesEnabled(value: Boolean) {
        artistSignaturesEnabled.value = value
        prefs.edit().putBoolean(KEY_ARTIST_SIGNATURES_ENABLED, value).apply()
    }

    fun setCustomSignatureApiUrl(value: String) {
        val trimmed = value.trim()
        customSignatureApiUrl.value = trimmed
        prefs.edit().putString(KEY_CUSTOM_SIGNATURE_API_URL, trimmed).apply()
    }

    /** Clamped to [DEFAULT_CACHE_LIMIT_BYTES]..[MAX_CACHE_LIMIT_BYTES] — the floor is the default, not zero. */
    fun setAudioCacheLimitBytes(value: Long) {
        val clamped = value.coerceIn(DEFAULT_CACHE_LIMIT_BYTES, MAX_CACHE_LIMIT_BYTES)
        audioCacheLimitBytes.value = clamped
        prefs.edit().putLong(KEY_CACHE_LIMIT, clamped).apply()
    }

    fun setLastfmEnabled(value: Boolean) {
        lastfmEnabled.value = value
        prefs.edit().putBoolean(KEY_LASTFM_ENABLED, value).apply()
    }

    fun setLastfmUsername(value: String) {
        lastfmUsername.value = value
        prefs.edit().putString(KEY_LASTFM_USERNAME, value).apply()
    }

    fun setLastfmSessionKey(value: String) {
        lastfmSessionKey.value = value
        prefs.edit().putString(KEY_LASTFM_SESSION_KEY, value).apply()
    }

    fun setLastfmApiKey(value: String) {
        lastfmApiKey.value = value
        prefs.edit().putString(KEY_LASTFM_API_KEY, value).apply()
    }

    fun setLastfmSecret(value: String) {
        lastfmSecret.value = value
        prefs.edit().putString(KEY_LASTFM_SECRET, value).apply()
    }

    fun setLastfmEndpoint(value: String) {
        lastfmEndpoint.value = value
        prefs.edit().putString(KEY_LASTFM_ENDPOINT, value).apply()
    }

    fun setSpotifySpdcToken(value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            resetSpotifySpdcToken()
        } else {
            spotifySpdcToken.value = trimmed
            isCustomSpotifyToken.value = true
            prefs.edit().putString(KEY_SPOTIFY_SPDC_TOKEN, trimmed).apply()
        }
    }

    fun resetSpotifySpdcToken() {
        spotifySpdcToken.value = DEFAULT_SPOTIFY_SPDC_TOKEN
        isCustomSpotifyToken.value = false
        prefs.edit().remove(KEY_SPOTIFY_SPDC_TOKEN).apply()
    }

    fun setSpotifyRemoteTokenUrl(value: String) {
        val trimmed = value.trim()
        spotifyRemoteTokenUrl.value = trimmed
        prefs.edit().putString(KEY_SPOTIFY_REMOTE_TOKEN_URL, trimmed).apply()
    }

    fun setSourcesRemoteUrl(value: String) {
        val trimmed = value.trim()
        sourcesRemoteUrl.value = trimmed
        prefs.edit().putString(KEY_SOURCES_REMOTE_URL, trimmed).apply()
    }

    fun setRemoteSpotifyToken(value: String) {
        val trimmed = value.trim()
        remoteSpotifyToken.value = trimmed
        prefs.edit().putString(KEY_REMOTE_SPOTIFY_TOKEN, trimmed).apply()
    }

    fun setAppleMusicUserToken(value: String) {
        appleMusicUserToken.value = value
        prefs.edit().putString(KEY_APPLE_MUSIC_USER_TOKEN, value).apply()
    }

    fun setAppleMusicDevToken(value: String) {
        appleMusicDevToken.value = value
        prefs.edit().putString(KEY_APPLE_MUSIC_DEV_TOKEN, value).apply()
    }

    fun setLastfmScrobbleEnabled(value: Boolean) {
        lastfmScrobbleEnabled.value = value
        if (!value) lastfmNowPlaying.value = false
        prefs.edit()
            .putBoolean(KEY_LASTFM_SCROBBLE_ENABLED, value)
            .putBoolean(KEY_LASTFM_NOW_PLAYING, if (value) lastfmNowPlaying.value else false)
            .apply()
    }

    fun setLastfmNowPlaying(value: Boolean) {
        if (!lastfmScrobbleEnabled.value && value) return
        lastfmNowPlaying.value = value
        prefs.edit().putBoolean(KEY_LASTFM_NOW_PLAYING, value).apply()
    }

    fun setScrobbleMinDuration(value: Int) {
        scrobbleMinDuration.value = value
        prefs.edit().putInt(KEY_SCROBBLE_MIN_DURATION, value).apply()
    }

    fun setScrobbleDelayPercent(value: Float) {
        scrobbleDelayPercent.value = value
        prefs.edit().putFloat(KEY_SCROBBLE_DELAY_PERCENT, value).apply()
    }

    fun setScrobbleDelaySeconds(value: Int) {
        scrobbleDelaySeconds.value = value
        prefs.edit().putInt(KEY_SCROBBLE_DELAY_SECONDS, value).apply()
    }

    fun setListenBrainzEnabled(value: Boolean) {
        listenBrainzEnabled.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_ENABLED, value).apply()
    }

    fun setListenBrainzToken(value: String) {
        listenBrainzToken.value = value
        prefs.edit().putString(KEY_LISTENBRAINZ_TOKEN, value).apply()
    }

    /** Writes through to the encrypted store; pass "" to disconnect. */
    fun setDiscordToken(value: String) {
        discordToken.value = value
        authStore.discordToken = value.ifEmpty { null }
    }

    fun setDiscordAccount(username: String, name: String, avatar: String?) {
        discordUsername.value = username
        discordName.value = name
        discordAvatar.value = avatar.orEmpty()
        prefs.edit()
            .putString(KEY_DISCORD_USERNAME, username)
            .putString(KEY_DISCORD_NAME, name)
            .putString(KEY_DISCORD_AVATAR, avatar.orEmpty())
            .apply()
    }

    fun setDiscordRpcEnabled(value: Boolean) {
        discordRpcEnabled.value = value
        prefs.edit().putBoolean(KEY_DISCORD_RPC_ENABLED, value).apply()
    }

    fun setDiscordUseDetails(value: Boolean) {
        discordUseDetails.value = value
        prefs.edit().putBoolean(KEY_DISCORD_USE_DETAILS, value).apply()
    }

    fun setDiscordAdvancedMode(value: Boolean) {
        discordAdvancedMode.value = value
        prefs.edit().putBoolean(KEY_DISCORD_ADVANCED_MODE, value).apply()
    }

    fun setDiscordStatus(value: String) {
        discordStatus.value = value
        prefs.edit().putString(KEY_DISCORD_STATUS, value).apply()
    }

    fun setDiscordActivityType(value: String) {
        discordActivityType.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_TYPE, value).apply()
    }

    fun setDiscordActivityName(value: String) {
        discordActivityName.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_NAME, value).apply()
    }

    fun setDiscordButton1Text(value: String) {
        discordButton1Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_1_TEXT, value).apply()
    }

    fun setDiscordButton1Visible(value: Boolean) {
        discordButton1Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, value).apply()
    }

    fun setDiscordButton2Text(value: String) {
        discordButton2Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_2_TEXT, value).apply()
    }

    fun setDiscordButton2Visible(value: Boolean) {
        discordButton2Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, value).apply()
    }

    fun setDiscordInfoDismissed(value: Boolean) {
        discordInfoDismissed.value = value
        prefs.edit().putBoolean(KEY_DISCORD_INFO_DISMISSED, value).apply()
    }

    fun setReplayGenres(value: Boolean) {
        replayGenres.value = value
        prefs.edit().putBoolean(KEY_REPLAY_GENRES, value).apply()
    }

    /**
     * Pins or unpins [browseId], returning whether it is pinned afterwards.
     *
     * Pinning past [MAX_PINNED_PLAYLISTS] is refused rather than evicting the
     * oldest pin: a silent swap would mean a playlist someone pinned on purpose
     * disappears from the row without them ever having touched it, the moment
     * they pin a sixth. Unpinning always succeeds.
     */
    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
        return browseId in updated
    }

    private fun readPinnedPlaylists(): List<String> {
        val stored = prefs.getString(KEY_PINNED_PLAYLISTS, null) ?: return emptyList()
        return stored.split(",").filter { it.isNotBlank() }
    }

    /** Forgets the account: token and cached profile. */
    fun clearDiscordAccount() {
        setDiscordToken("")
        setDiscordAccount("", "", null)
    }

    // ── Backup ──────────────────────────────────────────────────────────────

    /**
     * Every stored preference, for an export.
     *
     * Read off the preference file wholesale rather than assembled from the
     * flows above, so a setting added in a later build is in the backup the day
     * it is added instead of the day somebody remembers to list it here. What is
     * *left out* is therefore the part worth stating explicitly, and it is
     * [SECRETS]: an export is a file the user is about to put in Drive or a
     * chat, and a scrobbler session key or an API secret in it is a credential
     * that has left the device in plain text. Signing back in after a restore is
     * a minute; a leaked session key is not recoverable at all.
     *
     * The Discord token is not here for the same reason and one more: it never
     * reaches this file. It lives in the encrypted store — see [AuthStore] — and
     * so does the YouTube cookie, which means neither can be exported by
     * accident.
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return prefs.all.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
    }

    fun setListenTogetherUsername(value: String, syncProfile: Boolean = false) {
        listenTogetherUsername.value = value
        prefs.edit().putString(KEY_LISTEN_TOGETHER_USERNAME, value).apply()
        if (syncProfile) {
            val trimmed = value.trim()
            if (trimmed.isNotBlank() && trimmed != userName.value) {
                setUserName(trimmed)
            }
        }
    }

    fun setListenTogetherServerUrl(value: String) {
        listenTogetherServerUrl.value = value
        prefs.edit().putString(KEY_LISTEN_TOGETHER_SERVER_URL, value).apply()
    }

    fun setListenTogetherAutoApproval(value: Boolean) {
        listenTogetherAutoApproval.value = value
        prefs.edit().putBoolean(KEY_LISTEN_TOGETHER_AUTO_APPROVAL, value).apply()
    }

    fun setListenTogetherAutoApproveSuggestions(value: Boolean) {
        listenTogetherAutoApproveSuggestions.value = value
        prefs.edit().putBoolean(KEY_LISTEN_TOGETHER_AUTO_APPROVE_SUGGESTIONS, value).apply()
    }

    fun setListenTogetherSyncVolume(value: Boolean) {
        listenTogetherSyncVolume.value = value
        prefs.edit().putBoolean(KEY_LISTEN_TOGETHER_SYNC_VOLUME, value).apply()
    }

    fun setListenTogetherSession(token: String, roomCode: String, userId: String, isHost: Boolean, timestamp: Long) {
        listenTogetherSessionToken.value = token
        listenTogetherRoomCode.value = roomCode
        listenTogetherUserId.value = userId
        listenTogetherIsHost.value = isHost
        listenTogetherSessionTimestamp.value = timestamp
        prefs.edit()
            .putString(KEY_LISTEN_TOGETHER_SESSION_TOKEN, token)
            .putString(KEY_LISTEN_TOGETHER_ROOM_CODE, roomCode)
            .putString(KEY_LISTEN_TOGETHER_USER_ID, userId)
            .putBoolean(KEY_LISTEN_TOGETHER_IS_HOST, isHost)
            .putLong(KEY_LISTEN_TOGETHER_SESSION_TIMESTAMP, timestamp)
            .apply()
    }

    fun clearListenTogetherSession() {
        setListenTogetherSession("", "", "", false, 0L)
    }

    /**
     * Replaces the preference file with [values] and re-reads it.
     *
     * A replace, not a merge: a partial restore leaves a device holding half of
     * one configuration and half of another, which is the one outcome nobody
     * asked for. Keys in [SECRETS] survive untouched — they were never in the
     * file being restored from, and clearing them would sign the user out of
     * services the backup has nothing to say about.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        val kept = prefs.all.filterKeys { it in SECRETS || it in DEVICE_LOCAL }
        prefs.edit().apply {
            clear()
            val incoming = values.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
            (kept + incoming).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> Unit
                }
            }
        }.apply()
        reload()
    }

    /**
     * Preferences an export must not carry — credentials, not configuration.
     * See [exportPrefs].
     */
    private val SECRETS = setOf(
        KEY_LASTFM_SESSION_KEY,
        KEY_LASTFM_API_KEY,
        KEY_LASTFM_SECRET,
        KEY_LISTENBRAINZ_TOKEN,
    )

    /**
     * Preferences that describe *this device* rather than this configuration,
     * and so are neither exported nor overwritten by an import.
     *
     * [Downloads][com.music.dhvani.download.Downloads] keeps its record of
     * what is saved in this same preference file, and that record is a list of
     * files on this phone's storage. Carrying it into a backup would restore a
     * folder full of tracks that are not here; clearing it on import would leave
     * the files on disk with nothing pointing at them, which is worse — the
     * Downloads page would read as empty while the space stayed used.
     */
    private val DEVICE_LOCAL = setOf(
        "downloaded_tracks",
        "downloaded_tracks_metadata",
        "downloaded_collections",
        KEY_CUSTOM_RESTORE_WALLPAPER_URI,
        KEY_LAST_VERSION_CODE,
    )

    const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024 * 1024
    const val MAX_CACHE_LIMIT_BYTES = 10L * 1024 * 1024 * 1024

    private const val KEY_QUALITY_LEGACY = "audio_quality"
    private const val KEY_QUALITY_WIFI = "audio_quality_wifi"
    private const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
    private const val KEY_QUALITY_DOWNLOAD = "audio_quality_download"
    private const val KEY_DOWNLOAD_NETWORK = "download_network"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_ALWAYS_ASK_DOWNLOAD_OPTIONS = "always_ask_download_options"
    private const val KEY_LOSSLESS = "lossless_audio"
    private const val KEY_SONG_TRANSITIONS_ENABLED = "song_transitions_enabled"
    private const val KEY_TRANSITION_STYLE = "transition_style"
    private const val KEY_SAVED_CROSSFADE_SECONDS = "saved_crossfade_seconds"
    private const val KEY_CROSSFADE = "crossfade_seconds"
    private const val KEY_SMART_FADE = "smart_fade_enabled"
    private const val KEY_AUTOMIX_PERFORMANCE = "automix_performance_mode"
    private const val KEY_AUTOMIX_CROSSFADE_ARTWORK = "automix_crossfade_artwork"
    private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_OUTPUT_PCM_MODE = "output_pcm_mode"
    private const val KEY_PREFER_USB_DAC = "prefer_usb_dac"
    private const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
    private const val KEY_DISABLE_NORMALIZATION_ON_SPEAKER = "disable_normalization_on_speaker"
    private const val KEY_EQ_ENABLED = "equalizer_enabled"
    private const val KEY_EQ_MODE = "equalizer_mode"
    private const val KEY_EQ_TONE_X = "equalizer_tone_x"
    private const val KEY_EQ_TONE_Y = "equalizer_tone_y"
    private const val KEY_EQ_FOCUSED = "equalizer_focused"
    private const val KEY_EQ_BALANCE = "equalizer_balance"
    private const val KEY_EQ_BANDS = "equalizer_bands"
    private const val KEY_SPATIAL_AUDIO = "spatial_audio"
    private const val KEY_DOLBY_ATMOS_ENABLED = "dolby_atmos_enabled"
    private const val KEY_PREFERRED_PLAYBACK_SOURCE = "preferred_playback_source"
    private const val KEY_AUDIO_LISTENING_MODE = "audio_listening_mode"
    private const val KEY_SPEED = "playback_speed"
    private const val KEY_PITCH = "playback_pitch"
    private const val KEY_AUDIO_PRESET = "audio_preset"
    private const val KEY_REVERB_DEPTH = "reverb_depth"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_UI_DESIGN_STYLE = "ui_design_style"
    private const val KEY_FONT_STYLE = "app_font_style"
    private const val KEY_BOLD_TEXT = "bold_text"
    private const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
    private const val KEY_CUSTOM_FONT_NAME = "custom_font_name"
    private const val KEY_CUSTOM_FONT_URL = "custom_font_url"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_NERD_STATS = "show_nerd_stats"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
    private const val KEY_PERFORMANCE_MODE = "performance_mode"
    private const val KEY_REDUCE_ANIMATION = "reduce_animation"
    private const val KEY_STOP_ON_TASK_REMOVED = "stop_on_task_removed"
    private const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    private const val KEY_SWIPE_TO_PLAY_NEXT = "swipe_to_play_next"
    private const val KEY_RESUME_ON_BLUETOOTH = "resume_on_bluetooth"
    private const val KEY_CONTINUE_ON_BT_DISCONNECT = "continue_on_bt_disconnect"
    private const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"
    private const val KEY_CONVERT_VIDEO_TO_AUDIO = "convert_video_to_audio"
    private const val KEY_OPEN_PLAYER_ON_SONG_SELECT = "open_player_on_song_select"
    private const val KEY_REDUCE_BLUR = "reduce_dynamic_blur"
    private const val KEY_FROSTED_HEADER_BLUR = "frosted_header_blur"
    private const val KEY_LIQUID_GLASS = "liquid_glass"
    private const val KEY_LIQUID_GLASS_VIBRANCY = "liquid_glass_vibrancy"
    private const val KEY_LIQUID_GLASS_BLUR_RADIUS = "liquid_glass_blur_radius"
    private const val KEY_LIQUID_GLASS_MENU_RESOLUTION = "liquid_glass_menu_resolution"
    private const val KEY_LIQUID_GLASS_REFRACTION_HEIGHT = "liquid_glass_refraction_height"
    private const val KEY_LIQUID_GLASS_REFRACTION_AMOUNT = "liquid_glass_refraction_amount"
    private const val KEY_LIQUID_GLASS_CHROMATIC_ABERRATION = "liquid_glass_chromatic_aberration"
    private const val KEY_LIQUID_GLASS_DEPTH_EFFECT = "liquid_glass_depth_effect"
    private const val KEY_DEFAULT_TO_SONG_ON_CELLULAR = "default_to_song_on_cellular"
    private const val KEY_VIDEO_BACKDROP_QUALITY = "video_backdrop_quality"
    private const val KEY_VIDEO_BACKDROP_LOOP_MODE = "video_backdrop_loop_mode"
    private const val KEY_DEFAULT_PLAYER_MODE = "default_player_mode"
    private const val KEY_FULL_BLEED_ARTWORK = "full_bleed_artwork"
    private const val KEY_SPOTIFY_CANVAS_STYLE = "spotify_canvas_style"
    private const val KEY_APPLE_MUSIC_CANVAS_STYLE = "apple_music_canvas_style"
    private const val KEY_TIDAL_CANVAS_STYLE = "tidal_canvas_style"
    private const val KEY_COMMUNITY_CANVAS_STYLE = "community_canvas_style"
    private const val KEY_SHOW_STATUS_BAR_ICON = "show_status_bar_icon"
    private const val KEY_SYNCED_LYRICS = "synced_lyrics"
    private const val KEY_LYRICS_SOURCES = "lyrics_sources"
    private const val KEY_LYRICS_SOURCE_ORDER = "lyrics_source_order"
    private const val KEY_PRIORITIZE_SYLLABLE_SYNC = "prioritize_syllable_sync"
    private const val KEY_REPLAY_GENRES = "replay_genres"
    private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"

    private const val KEY_DYNAMIC_THEME = "dynamic_theme"
    private const val KEY_ACCENT_COLOR = "custom_accent_color"
    private const val KEY_ENABLE_HIGH_REFRESH_RATE = "enable_high_refresh_rate"
    private const val KEY_DENSITY_SCALE = "density_scale_factor"
    private const val KEY_SLIDER_STYLE = "slider_style"
    private const val KEY_SQUIGGLY_SLIDER = "squiggly_slider"
    private const val KEY_PLAYER_THEME = "player_theme"
    private const val KEY_PLAYER_BACKGROUND_STYLE = "player_background_style"
    private const val KEY_MINI_PLAYER_BACKGROUND_STYLE = "mini_player_background_style"
    private const val KEY_PLAYER_BUTTONS_STYLE = "player_buttons_style"
    private const val KEY_HIDE_PLAYER_THUMBNAIL = "hide_player_thumbnail"
    private const val KEY_CROP_ALBUM_ART = "crop_album_art"
    private const val KEY_DYNAMIC_LOCKSCREEN_ART = "dynamic_lockscreen_art"
    private const val KEY_LOCKSCREEN_STYLE = "lockscreen_style"
    private const val KEY_CUSTOM_RESTORE_WALLPAPER_URI = "custom_restore_wallpaper_uri"
    private const val KEY_LOCKSCREEN_PLAYER_ENABLED = "lockscreen_player_enabled"
    private const val KEY_HIDE_STATUS_BAR_ON_FULLSCREEN = "hide_status_bar_on_fullscreen"
    private const val KEY_SWIPE_THUMBNAIL = "swipe_thumbnail"
    private const val KEY_SWIPE_SENSITIVITY = "swipe_sensitivity"
    private const val KEY_COVER_DOUBLE_TAP_SEEK = "cover_double_tap_seek"
    private const val KEY_LYRICS_POSITION = "lyrics_position"
    private const val KEY_LYRICS_ANIMATION_STYLE = "lyrics_animation_style"
    private const val KEY_LYRICS_GLOW_EFFECT = "lyrics_glow_effect"
    private const val KEY_LYRICS_TEXT_SIZE = "lyrics_text_size"
    private const val KEY_LYRICS_LINE_SPACING = "lyrics_line_spacing"
    private const val KEY_LYRICS_CLICK_SEEK = "lyrics_click_seek"
    private const val KEY_LYRICS_AUTO_SCROLL = "lyrics_auto_scroll"
    private const val KEY_LYRICS_ROMANIZATION = "lyrics_romanization"
    private const val KEY_RESPECT_AGENT_POSITIONING = "respect_agent_positioning"
    private const val KEY_DEFAULT_OPEN_TAB = "default_open_tab"
    private const val KEY_GRID_ITEM_SIZE = "grid_item_size"
    private const val KEY_SLIM_NAV_BAR = "slim_nav_bar"
    private const val KEY_LOFI_WARMTH = "lofi_warmth"
    private const val KEY_SHOW_RECOGNIZE_BUTTON = "show_recognize_button"
    private const val KEY_SHOW_PLAY_RANDOM_BUTTON = "show_play_random_button"
    private const val KEY_SHOW_LIKED_PLAYLIST = "show_liked_playlist"
    private const val KEY_SHOW_DOWNLOADED_PLAYLIST = "show_downloaded_playlist"
    private const val KEY_SHOW_TOP_PLAYLIST = "show_top_playlist"
    private const val KEY_SHOW_CACHED_PLAYLIST = "show_cached_playlist"
    private const val KEY_SHOW_UPLOADED_PLAYLIST = "show_uploaded_playlist"

    private const val KEY_LASTFM_ENABLED = "lastfm_enabled"
    private const val KEY_LASTFM_USERNAME = "lastfm_username"
    private const val KEY_LASTFM_SESSION_KEY = "lastfm_session_key"
    private const val KEY_LASTFM_API_KEY = "lastfm_api_key"
    private const val KEY_LASTFM_SECRET = "lastfm_secret"
    private const val KEY_LASTFM_ENDPOINT = "lastfm_endpoint"
    private const val KEY_LASTFM_SCROBBLE_ENABLED = "lastfm_scrobble_enabled"
    private const val KEY_LASTFM_NOW_PLAYING = "lastfm_now_playing"
    private const val KEY_SCROBBLE_MIN_DURATION = "scrobble_min_duration"
    private const val KEY_SCROBBLE_DELAY_PERCENT = "scrobble_delay_percent"
    private const val KEY_SCROBBLE_DELAY_SECONDS = "scrobble_delay_seconds"
    private const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
    private const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
    val DEFAULT_SPOTIFY_SPDC_TOKEN: String = BuildConfig.DEFAULT_SPOTIFY_SPDC_TOKEN
    private const val KEY_SPOTIFY_SPDC_TOKEN = "spotify_spdc_token"
    const val DEFAULT_SPOTIFY_REMOTE_TOKEN_URL = "https://gist.githubusercontent.com/Kanaiya-rgb/d92b26ecfcee065ecbf75283cedc7272/raw/spotify_spdc.txt"
    private const val KEY_SPOTIFY_REMOTE_TOKEN_URL = "spotify_remote_token_url"
    private const val KEY_REMOTE_SPOTIFY_TOKEN = "remote_spotify_token"
    const val DEFAULT_SOURCES_REMOTE_URL = "https://gist.githubusercontent.com/Kanaiya-rgb/d92b26ecfcee065ecbf75283cedc7272/raw/sources.json"
    const val FALLBACK_SOURCES_REMOTE_URL = "https://gist.githubusercontent.com/Kanaiya-rgb/d92b26ecfcee065ecbf75283cedc7272/raw/sources.json"
    private const val KEY_SOURCES_REMOTE_URL = "sources_remote_url"
    const val DEFAULT_APPLE_MUSIC_USER_TOKEN = "0.AtD3rSsiNHsC6xGrKVuH9D8Q3wLfagnppQVNecUb8c4urIsjzfQjX6NRY4hl04yQ/KfFYuTiiX09EGrnFGsjaK1EUQNWEU6l5smve9Md4kVQ9oz5VUN4uVPHYzwAcbEs6hp17uRNAG1TzE2tSeEKm/P/4BqhRNHsH3nxFdPYyN8n2pjGUx6xMwGOku3qNcMVWxIf4Hw3glOhfWAFbA0Eit3x03Z89D24dUn0MBJ/bRIwO0I7dg="
    const val DEFAULT_APPLE_MUSIC_DEV_TOKEN = "eyJ0eXAiOiJKV1QiLCJhbGciOiJFUzI1NiIsImtpZCI6IldlYlBsYXlLaWQifQ.eyJpc3MiOiJBTVBXZWJQbGF5IiwiaWF0IjoxNzg2NjMyOTI0LCJleHAiOjE3OTI2ODA5MjQsInJvb3RfaHR0cHNfb3JpZ2luIjpbImFwcGxlLmNvbSJdfQ.hBgj61sZf-y7bmuvT-joXAUAcf7TVJ51732xnH5vFkLHOmsQHxVqGMYUuI4h8c0-RX3fRY3moylhLW8fewFJyw"
    private const val KEY_APPLE_MUSIC_USER_TOKEN = "apple_music_user_token"
    private const val KEY_APPLE_MUSIC_DEV_TOKEN = "apple_music_dev_token"

    private const val KEY_DISCORD_USERNAME = "discord_username"
    private const val KEY_DISCORD_NAME = "discord_name"
    private const val KEY_DISCORD_AVATAR = "discord_avatar"
    private const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
    private const val KEY_DISCORD_USE_DETAILS = "discord_use_details"
    private const val KEY_DISCORD_ADVANCED_MODE = "discord_advanced_mode"
    private const val KEY_DISCORD_STATUS = "discord_status"
    private const val KEY_DISCORD_ACTIVITY_TYPE = "discord_activity_type"
    private const val KEY_DISCORD_ACTIVITY_NAME = "discord_activity_name"
    private const val KEY_DISCORD_BUTTON_1_TEXT = "discord_button_1_text"
    private const val KEY_DISCORD_BUTTON_1_VISIBLE = "discord_button_1_visible"
    private const val KEY_DISCORD_BUTTON_2_TEXT = "discord_button_2_text"
    private const val KEY_DISCORD_BUTTON_2_VISIBLE = "discord_button_2_visible"
    private const val KEY_DISCORD_INFO_DISMISSED = "discord_info_dismissed"
    private const val KEY_LISTEN_TOGETHER_USERNAME = "listen_together_username"
    private const val KEY_LISTEN_TOGETHER_SERVER_URL = "listen_together_server_url"
    private const val KEY_LISTEN_TOGETHER_AUTO_APPROVAL = "listen_together_auto_approval"
    private const val KEY_LISTEN_TOGETHER_AUTO_APPROVE_SUGGESTIONS = "listen_together_auto_approve_suggestions"
    private const val KEY_LISTEN_TOGETHER_SYNC_VOLUME = "listen_together_sync_volume"
    private const val KEY_LISTEN_TOGETHER_SESSION_TOKEN = "listen_together_session_token"
    private const val KEY_LISTEN_TOGETHER_ROOM_CODE = "listen_together_room_code"
    private const val KEY_LISTEN_TOGETHER_USER_ID = "listen_together_user_id"
    private const val KEY_LISTEN_TOGETHER_IS_HOST = "listen_together_is_host"
    private const val KEY_LISTEN_TOGETHER_SESSION_TIMESTAMP = "listen_together_session_timestamp"
    private const val KEY_ANIMATED_CANVAS = "animated_canvas"
    private const val KEY_CANVAS_OVER_CELLULAR = "canvas_over_cellular"
    private const val KEY_CANVAS_PAUSE_WITH_AUDIO = "canvas_pause_with_audio"
    private const val KEY_PLAYER_DEFAULT_VIEW_MODE = "player_default_view_mode"
    private const val KEY_SYSTEM_DYNAMIC_ISLAND_ENABLED = "system_dynamic_island_enabled"
    private const val KEY_AUTO_DOWNLOAD_ON_PLAY = "auto_download_on_play"
    private const val KEY_AUTO_DOWNLOAD_LIKED = "auto_download_liked"
    private const val KEY_ARTIST_SIGNATURES_ENABLED = "artist_signatures_enabled"
    private const val KEY_CUSTOM_SIGNATURE_API_URL = "custom_signature_api_url"
    private const val KEY_LAST_VERSION_CODE = "last_version_code"
}

/**
 * Where one track stands in Automix's analysis.
 *
 * The three no-result states are kept apart because they call for different
 * reactions: [WAITING] resolves itself once bytes arrive, [ANALYSING] resolves
 * itself in a few seconds, and [FAILED] never resolves at all. From outside
 * they look identical, which is precisely why the line has to say which.
 */
enum class TrackAnalysisState {
    /** Nothing in flight and no result — usually waiting on bytes to arrive. */
    WAITING,

    /** Decode and inference running now; a result is a few seconds away. */
    ANALYSING,

    /** Measured, with a tempo the planner can actually use. */
    ANALYSED,

    /**
     * Measured off the track's opening, with the whole-track pass running now to
     * replace those numbers with better ones.
     *
     * Its own state rather than either neighbour, because it is genuinely both:
     * reporting [ANALYSING] made a track that was already usable look like it
     * had gone backwards, and reporting [ANALYSED] would hide that the cue and
     * the tempo are about to move.
     */
    REFINING,

    /**
     * Tried and came back with nothing usable — a decode error, or audio that
     * yielded no tempo. Distinct from [WAITING] because nothing further will
     * happen on its own: waiting is a matter of time, this is not.
     */
    FAILED,
}

/**
 * Both sides of the next transition, for stats for nerds.
 *
 * A transition needs *both* tracks measured before it can beat-match or cue the
 * incoming one into its arrangement, so reporting them separately is what makes
 * a plain crossfade explicable rather than mysterious.
 */
data class SmartAnalysis(
    val current: TrackAnalysisState = TrackAnalysisState.WAITING,
    val next: TrackAnalysisState = TrackAnalysisState.WAITING,
    val livePlanDetails: String? = null,
)

/**
 * A span of the playing track, in fractions of its duration, that the next
 * transition is planned to occupy.
 */
data class TransitionWindow(val start: Float, val end: Float)

/**
 * An Automix blend in flight, as the scrubber draws it: the beat it is running
 * on, and whether it is moving. Only republished when one of those changes.
 */
data class MixBlend(
    val beatMs: Float,
    val beatAnchorNanos: Long,
    val playing: Boolean,
)

/**
 * One side of an Automix blend as the mix popup draws it.
 */
class MixDeck(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val bpm: Double,
    val key: String,
    val durationMs: Long,
    val waveStart: Double,
    val waveEnd: Double,
    val low: FloatArray = FloatArray(0),
    val mid: FloatArray = FloatArray(0),
    val high: FloatArray = FloatArray(0),
    val analysing: Boolean = false,
    val decoding: Boolean = false,
) {
    fun withWave(low: FloatArray, mid: FloatArray, high: FloatArray, start: Double, end: Double) = MixDeck(
        title, artist, artworkUrl, bpm, key, durationMs, start, end, low, mid, high, analysing, decoding,
    )

    fun withDecoding(decoding: Boolean) = if (decoding == this.decoding) this else MixDeck(
        title, artist, artworkUrl, bpm, key, durationMs, waveStart, waveEnd, low, mid, high, analysing, decoding,
    )
}

/**
 * An Automix blend laid out for the mix popup.
 */
class MixTransitionView(
    val outgoing: MixDeck,
    val incoming: MixDeck,
    val outStart: Double,
    val outEnd: Double,
    val inStart: Double,
    val inEnd: Double,
    val beats: Int,
    val beatMarks: FloatArray,
    val fadeOut: FloatArray,
    val fadeIn: FloatArray,
    val bassSwapAt: Float = -1f,
) {
    fun withDecks(outgoing: MixDeck, incoming: MixDeck) = MixTransitionView(
        outgoing, incoming, outStart, outEnd, inStart, inEnd, beats, beatMarks, fadeOut, fadeIn, bassSwapAt,
    )
}
