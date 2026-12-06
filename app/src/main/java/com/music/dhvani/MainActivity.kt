package com.music.dhvani

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.music.dhvani.data.lyrics.LyricLine
import com.music.dhvani.ui.player.LyricsShareCardSheet
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.MoreHoriz
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.music.dhvani.auth.DiscordLoginScreen
import com.music.dhvani.data.AppUpdateChecker
import com.music.dhvani.data.LocalMediaRepository
import com.music.dhvani.data.NerdStats
import com.music.dhvani.data.TrackLog
import com.music.dhvani.data.innertube.InnertubeParser
import com.music.dhvani.data.model.BrowseType
import com.music.dhvani.data.model.HomeShelf
import com.music.dhvani.data.model.LikeStatus
import com.music.dhvani.data.model.SearchFilter
import com.music.dhvani.data.model.SearchResult
import com.music.dhvani.data.model.ShelfItem
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.model.UiState
import com.music.dhvani.data.model.durationMillis
import com.music.dhvani.data.scrobbling.LastFM
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.settings.ThemeMode
import com.music.dhvani.ui.screens.AccountAndScrobblingScreen
import com.music.dhvani.ui.screens.DiscordDialog
import com.music.dhvani.ui.screens.DiscordDialogHost
import com.music.dhvani.ui.screens.DiscordScreen
import com.music.dhvani.ui.screens.HistoryScreen
import com.music.dhvani.ui.screens.ListenTogetherScreen
import com.music.dhvani.listentogether.ListenTogetherManager
import com.music.dhvani.ui.screens.SettingsScreen
import com.music.dhvani.ui.screens.SettingsSubScreen
import com.music.dhvani.ui.screens.SourcesScreen
import com.music.dhvani.playback.LinkRequest
import com.music.dhvani.playback.MusicLink
import com.music.dhvani.playback.PlayerDeepLink
import com.music.dhvani.playback.QueueBuilder
import com.music.dhvani.playback.QueueShuffle
import com.music.dhvani.playback.autoplaySectionStart
import com.music.dhvani.playback.playSongs
import com.music.dhvani.playback.toMediaItem
import com.music.dhvani.playback.toDirectYouTubeMediaItem
import com.music.dhvani.playback.toHighQualityMediaItem
import com.music.dhvani.playback.OriginalVersion
import com.music.dhvani.playback.swapQuality
import com.music.dhvani.playback.toggleAutoplay
import com.music.dhvani.download.DownloadSession
import com.music.dhvani.download.DownloadStore
import com.music.dhvani.download.DownloadTarget
import com.music.dhvani.download.Downloads
import com.music.dhvani.data.model.PlaylistPrivacy
import com.music.dhvani.ui.components.BrowseActionsSheet
import com.music.dhvani.ui.components.BrowseTarget
import com.music.dhvani.ui.components.DownloadManagerSheet
import com.music.dhvani.ui.components.ExportPlaylistSheet
import com.music.dhvani.ui.components.ExportLibraryPlaylistSheet
import com.music.dhvani.ui.components.ImportPlaylistSheet
import com.music.dhvani.ui.components.PlaylistPickerSheet
import com.music.dhvani.ui.components.SongActionsSheet
import com.music.dhvani.ui.components.SongVersionsSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import com.music.dhvani.playback.changeAudioTrack
import com.music.dhvani.playback.rememberMediaController
import com.music.dhvani.playback.rememberPlayerState
import com.music.dhvani.playback.DynamicIslandOverlayManager
import com.music.dhvani.ui.MainViewModel
import com.music.dhvani.ui.components.BottomFadeScrim
import com.music.dhvani.ui.components.BottomTab
import com.music.dhvani.ui.components.FLOATING_BAR_MAX_WIDTH
import com.music.dhvani.ui.components.FloatingBottomBar
import com.music.dhvani.ui.components.FrostedTopBar
import com.music.dhvani.ui.components.GlassNavBar
import com.music.dhvani.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.music.dhvani.ui.components.LocalAppBackdrop
import com.music.dhvani.ui.components.liquidGlass
import com.music.dhvani.ui.components.LocalLiquidGlassEnabled
import com.music.dhvani.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.dhvani.ui.components.backdrop.backdrops.layerBackdrop
import com.music.dhvani.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.dhvani.ui.components.isGlassSupported
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.music.dhvani.ui.components.LastfmLoginAlert
import com.music.dhvani.data.sources.SourceRegistry
import com.music.dhvani.ui.components.ListenBrainzTokenAlert
import com.music.dhvani.ui.components.TextValueAlert
import com.music.dhvani.ui.components.MiniPlayer
import com.music.dhvani.ui.components.TopBarAccountButton
import com.music.dhvani.ui.components.TopBarDownloadButton
import com.music.dhvani.ui.components.TopFadeBlur
import com.music.dhvani.ui.components.topBarContentPadding
import com.music.dhvani.ui.components.topBarHeight
import com.music.dhvani.ui.components.AppLanguageDialog
import com.music.dhvani.ui.components.LyricsSourcesDialog
import com.music.dhvani.ui.components.TranslationLanguageDialog
import com.music.dhvani.ui.components.UpdateAvailableDialog
import com.music.dhvani.ui.components.EqualizerSheet
import com.music.dhvani.ui.components.FloatingDynamicIslandPermissionDialog
import android.provider.Settings
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.dhvani.ui.icons.DhvaniIcons
import androidx.media3.common.Player
import com.music.dhvani.data.YtMusicRepository
import com.music.dhvani.ui.player.NowPlayingScreen
import com.music.dhvani.ui.player.dockedPlayerAvailable
import com.music.dhvani.ui.player.dockedPlayerWidth
import com.music.dhvani.ui.screens.CachedSongsScreen
import com.music.dhvani.ui.screens.DetailScreen
import com.music.dhvani.ui.screens.LocalMusicScreen
import com.music.dhvani.ui.screens.HomeScreen
import com.music.dhvani.ui.screens.LibraryGridPage
import com.music.dhvani.ui.screens.AppearanceSettingsScreen
import com.music.dhvani.ui.screens.LibraryScreen
import com.music.dhvani.ui.screens.SearchScreen
import com.music.dhvani.ui.screens.CategoryScreen
import com.music.dhvani.ui.screens.ExploreScreen
import com.music.dhvani.ui.screens.MoodGenrePlaylistsScreen
import com.music.dhvani.ui.replay.ReplayScreen
import com.music.dhvani.ui.replay.cards
import com.music.dhvani.ui.replay.ReplayShareSheet
import com.music.dhvani.ui.replay.ReplayStories
import com.music.dhvani.ui.replay.ReplayStoryPage
import com.music.dhvani.ui.replay.rememberReplayState
import com.music.dhvani.ui.theme.DhvaniTheme
import com.music.dhvani.ui.theme.rememberArtworkPalette
import com.music.dhvani.ui.theme.SystemBarIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.dhvani.data.playlist.PlaylistSyncManager
import android.content.pm.ActivityInfo
import java.util.Locale

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()
        // Before the composition, so a cold launch from a widget's artwork has
        // the request already standing by the time DhvaniApp first reads it.
        PlayerDeepLink.consume(intent)
        // Likewise for a link tapped or shared from another app — see [MusicLink].
        MusicLink.consume(intent)
        setContent {
            val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
            val enableHighRefreshRate by AppSettings.enableHighRefreshRate.collectAsStateWithLifecycle()
            val densityScale by AppSettings.densityScale.collectAsStateWithLifecycle()

            androidx.compose.runtime.LaunchedEffect(enableHighRefreshRate) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        window.context.display
                    } else {
                        @Suppress("DEPRECATION")
                        window.windowManager.defaultDisplay
                    }
                    val modes = display?.supportedModes ?: emptyArray()
                    val params = window.attributes
                    if (enableHighRefreshRate && !AppSettings.isLowEndDevice()) {
                        val maxMode = modes.maxByOrNull { it.refreshRate }
                        if (maxMode != null && maxMode.refreshRate > 60f) {
                            params.preferredDisplayModeId = maxMode.modeId
                            params.preferredRefreshRate = maxMode.refreshRate
                        }
                    } else {
                        params.preferredDisplayModeId = 0
                        params.preferredRefreshRate = 0f
                    }
                    window.attributes = params
                }
            }

            val darkTheme = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DhvaniTheme(darkTheme = darkTheme) {
                val currentDensity = androidx.compose.ui.platform.LocalDensity.current
                val scaledDensity = androidx.compose.runtime.remember(currentDensity, densityScale) {
                    androidx.compose.ui.unit.Density(
                        density = currentDensity.density * densityScale,
                        fontScale = currentDensity.fontScale,
                    )
                }
                val windowBackground = MaterialTheme.colorScheme.background
                val paintBackdrop: androidx.compose.ui.graphics.drawscope.ContentDrawScope.() -> Unit = androidx.compose.runtime.remember(windowBackground) {
                    {
                        drawRect(windowBackground)
                        drawContent()
                    }
                }
                val appBackdrop = rememberLayerBackdrop(onDraw = paintBackdrop)
                val liquidGlassEnabled by AppSettings.liquidGlass.collectAsStateWithLifecycle()

                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides scaledDensity,
                    LocalLiquidGlassEnabled provides liquidGlassEnabled,
                    LocalAppBackdrop provides appBackdrop,
                ) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        DhvaniApp(darkTheme = darkTheme, windowWidth = maxWidth, appBackdrop = appBackdrop)
                    }
                }
            }
        }
        PlaylistSyncManager.init(this)
        lifecycleScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(15_000)
            PlaylistSyncManager.checkAllAsync(this@MainActivity, force = false)
        }
        if (intent?.getBooleanExtra("open_update_dialog", false) == true) {
            AppUpdateChecker.triggerDialog()
        }
        if (intent?.getBooleanExtra("test_update_notification", false) == true) {
            AppUpdateChecker.postUpdateNotification(
                this,
                AppUpdateChecker.UpdateInfo(
                    version = "2.0.8",
                    releaseUrl = "https://github.com/Kanaiya-rgb/Dhvani-Releases/releases",
                    apkUrl = null,
                    notes = "• Instant update alert on Wi-Fi & data connect\n• Background lyrics & audio prefetching for zero latency\n• Sleek Listen Together UI with front-screen sync\n• Seamless performance and battery optimizations",
                ),
            )
        }
    }

    /**
     * The other half of the relay. This activity is `singleTask`, so once it is
     * running a second tap on the widget does not rebuild anything — it arrives
     * here, and [onCreate] never runs again.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Replaces what getIntent() returns, so the extra this consumes is the
        // one that just arrived and not the one the task was started with.
        setIntent(intent)
        PlayerDeepLink.consume(intent)
        MusicLink.consume(intent)
        intent.data?.let { uri ->
            if ((uri.scheme == "mornye" || uri.scheme == "dhvani") && uri.host == "session-grant") {
                val grant = uri.getQueryParameter("grant")
                if (!grant.isNullOrBlank()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val ok = com.music.dhvani.data.sources.zarz.ZarzSessionManager.exchangeGrant(grant)
                        withContext(Dispatchers.Main) {
                            if (ok) Toast.makeText(this@MainActivity, "Lossless Session Verified!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        if (intent.getBooleanExtra("open_update_dialog", false)) {
            AppUpdateChecker.triggerDialog()
        }
        if (intent.getBooleanExtra("test_update_notification", false)) {
            AppUpdateChecker.postUpdateNotification(
                this,
                AppUpdateChecker.UpdateInfo(
                    version = "2.0.8",
                    releaseUrl = "https://github.com/Kanaiya-rgb/Dhvani-Releases/releases",
                    apkUrl = null,
                    notes = "• Instant update alert on Wi-Fi & data connect\n• Background lyrics & audio prefetching for zero latency\n• Sleek Listen Together UI with front-screen sync\n• Seamless performance and battery optimizations",
                ),
            )
        }
    }

    override fun onResume() {
        super.onResume()
        DynamicIslandOverlayManager.setAppForeground(true)
        com.music.dhvani.data.telemetry.TelemetryManager.onAppForeground()
        lifecycleScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(3000)
            Downloads.syncWithDisk(this@MainActivity)
        }
    }

    override fun onPause() {
        super.onPause()
        DynamicIslandOverlayManager.setAppForeground(false)
        com.music.dhvani.data.telemetry.TelemetryManager.onAppBackground()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        DynamicIslandOverlayManager.setAppForeground(false)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DhvaniApp(
    darkTheme: Boolean,
    /** The width of the window this is laid out in — see the call site. */
    windowWidth: Dp,
    appBackdrop: LayerBackdrop,
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val hazeState = remember { HazeState() }
    val liquidGlassEnabled by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val glassActive = liquidGlassEnabled && isGlassSupported()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glassSamplesBackdrop = glassActive && !reduceDynamicBlur
    val navBarScroll = rememberFloatingTabBarScrollConnection()
    var isTopBarVisible by rememberSaveable { mutableStateOf(true) }
    val topBarScrollConnection = remember {
        object : NestedScrollConnection {
            var accumulatedDelta = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                accumulatedDelta += delta
                if (accumulatedDelta < -48f) {
                    if (isTopBarVisible) isTopBarVisible = false
                    accumulatedDelta = 0f
                } else if (accumulatedDelta > 48f) {
                    if (!isTopBarVisible) isTopBarVisible = true
                    accumulatedDelta = 0f
                }
                return Offset.Zero
            }
        }
    }
    var notificationPromptDone by rememberSaveable {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { notificationPromptDone = true }
    )
    var floatingIslandPromptDone by rememberSaveable {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                Settings.canDrawOverlays(context) ||
                !AppSettings.shouldPromptFloatingIslandPermission(BuildConfig.VERSION_CODE)
        )
    }
    val hasPromptedUserName by AppSettings.hasPromptedUserName.collectAsStateWithLifecycle()
    val hasPromptedAutomixNotice by AppSettings.hasPromptedAutomixNotice.collectAsStateWithLifecycle()

    if (!hasPromptedUserName) {
        com.music.dhvani.ui.components.WelcomeNameDialog(
            onDismissOrCompleted = { /* Saved to AppSettings & Telemetry */ }
        )
    } else if (!floatingIslandPromptDone) {
        FloatingDynamicIslandPermissionDialog(
            onDismiss = {
                AppSettings.markFloatingIslandPrompted(BuildConfig.VERSION_CODE)
                floatingIslandPromptDone = true
            },
        )
    } else if (!notificationPromptDone) {
        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                notificationPromptDone = true
            }
        }
    } else if (!hasPromptedAutomixNotice) {
        com.music.dhvani.ui.components.AutomixNoticeDialog(
            onDismissOrAction = { /* Handled in component */ }
        )
    }
    var selectedTab by rememberSaveable {
        mutableIntStateOf(AppSettings.defaultOpenTab.value.coerceIn(0, 3))
    }
    var showAmbientCinemaMode by rememberSaveable { mutableStateOf(false) }
    // Whether there is room to keep the player open beside the page rather than
    // raising it over one. Only docked on genuine tablet/desktop screens (sw600dp+),
    // never on phones in landscape or during fullscreen cinema mode.
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val playerDocked = isTablet && !showAmbientCinemaMode && dockedPlayerAvailable(windowWidth)
    /**
     * Whether the player's *sheet* is up.
     *
     * Only ever set where there is a sheet to set it for. Docked, the player is
     * open whatever this says, and the things that read it — the light status
     * bar glyphs the artwork needs, the sheet itself — are all asking the one
     * question this used to answer on its own: is the player covering the page?
     */
    var showNowPlaying by remember { mutableStateOf(false) }
    val playerDock = remember { com.music.dhvani.ui.player.PlayerDock() }
    val playerSheetScope = rememberCoroutineScope()
    val playerSheetMotion = remember {
        com.music.dhvani.ui.player.PlayerSheetMotion(
            scope = playerSheetScope,
            dock = playerDock,
            shown = { showNowPlaying },
            setShown = { showNowPlaying = it },
        )
    }
    playerSheetMotion.fallbackTravelPx = LocalContext.current.resources.displayMetrics.heightPixels.toFloat()
    playerSheetMotion.flingVelocity = with(LocalDensity.current) { 500.dp.toPx() }
    // The far end of the relay from a widget's artwork. Cleared here rather than
    // where it was set, so the request is spent by being served — see
    // [PlayerDeepLink.handled]. The sheet itself is gated on there being a track,
    // so on a cold launch this simply arms it and it opens as the controller
    // connects. Docked there is nothing to raise: the player is already up, and
    // the tap has been honoured by the time it arrives.
    val openPlayerRequested by PlayerDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayerRequested) {
        if (openPlayerRequested) {
            if (!playerDocked) showNowPlaying = true
            PlayerDeepLink.handled()
        }
    }
    val hideStatusBarOnFullscreen by AppSettings.hideStatusBarOnFullscreen.collectAsStateWithLifecycle()
    LaunchedEffect(showNowPlaying, hideStatusBarOnFullscreen) {
        val activity = context as? android.app.Activity
        activity?.window?.let { win ->
            val insetsController = androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
            if (showNowPlaying && hideStatusBarOnFullscreen) {
                insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            } else {
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    // Replay: the page, the stories over it, and the share sheet over those.
    // Three states rather than one enum because they stack — the stories are
    // opened from the page and the share sheet from either, and closing one
    // has to reveal what it was opened from.
    var showReplay by remember { mutableStateOf(false) }
    var replayStory by remember { mutableStateOf<ReplayStoryPage?>(null) }
    var showReplayShare by remember { mutableStateOf(false) }
    /** Which story card the share sheet is for, or null for the whole Replay. */
    var replaySharePage by remember { mutableStateOf<ReplayStoryPage?>(null) }
    var showAccountScrobbling by remember { mutableStateOf(false) }
    var accountScrobblingFromListenTogether by rememberSaveable { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var showAppearanceSettings by remember { mutableStateOf(false) }
    var activeSettingsSubScreen by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }
    var settingsSubScreenTitle by remember { mutableStateOf<String?>(null) }
    var settingsSubScreenOnBack by remember { mutableStateOf<(() -> Unit)?>(null) }
    
    // Hosted here rather than inside SourcesScreen so its scrim covers the tab
    // bar and mini player, like every other alert in the app.
    var customModuleAlert by remember { mutableStateOf(false) }
    var customModuleInput by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    // A Library shelf's "Show all" — the shelf it was opened from, so its own
    // cards can be laid out again as a full-screen grid. See [LibraryGridPage].
    var libraryShowAll by remember { mutableStateOf<HomeShelf?>(null) }
    var showLyricsSources by remember { mutableStateOf(false) }
    var showTranslationLanguage by remember { mutableStateOf(false) }
    var showAppLanguage by remember { mutableStateOf(false) }
    var showListenBrainzLogin by remember { mutableStateOf(false) }
    var showLastfmLogin by remember { mutableStateOf(false) }
    /**
     * Whether the download manager is open.
     *
     * Not [rememberSaveable]: the list behind it does not survive the process
     * either (see [com.music.dhvani.download.DownloadSession]), and a sheet
     * restored over an empty one would be a manager with nothing to manage.
     */
    var showDownloadManager by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAudioEffectsSheet by remember { mutableStateOf(false) }
    var showLyricsOffsetSheet by remember { mutableStateOf(false) }
    var showAudioQualitySheet by remember { mutableStateOf(false) }
    var showAutomixOverviewPopup by remember { mutableStateOf(false) }
    var showSongDetails by remember { mutableStateOf(false) }
    /** The song whose details are currently being shown in [showSongDetails]. */
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var ringtoneTarget by remember { mutableStateOf<Song?>(null) }
    var ringtoneInitialPos by remember { mutableStateOf(0L) }
    var wasPlayingBeforeRingtone by remember { mutableStateOf(false) }
    // Discord Rich Presence: its own page under Account & integrations, its own
    // full-screen sign-in, and one slot for whichever of its alerts is open.
    // The alerts live out here rather than on the page because their scrim has
    // to cover the tab bar and mini player, which are drawn after it.
    var showDiscord by remember { mutableStateOf(false) }
    var showDiscordLogin by remember { mutableStateOf(false) }
    var discordDialog by remember { mutableStateOf<DiscordDialog?>(null) }
    var showListenTogether by remember { mutableStateOf(false) }
    var songActions by remember { mutableStateOf<Song?>(null) }
    var versionTarget by remember { mutableStateOf<Song?>(null) }
    var shareLyricsTarget by remember { mutableStateOf<Pair<Song, List<LyricLine>>?>(null) }
    /**
     * Whether the track menu that is up was opened from the player.
     *
     * Its copy of the menu carries rows nothing else offers — a sleep timer,
     * the track log, share — and until now "opened from the player" and "the
     * player is on screen" were the same sentence, because the player was a
     * sheet and nothing else could be up behind it. On a tablet the player is
     * never *the* thing on screen: it is always beside whatever is, so the
     * question has to be answered by whoever opened the menu.
     */
    var menuFromPlayer by remember { mutableStateOf(false) }
    /** Holding a row anywhere but the player — the menu without the player's rows. */
    val openSongMenu: (Song) -> Unit = { song ->
        menuFromPlayer = false
        songActions = song
    }
    // Whether the player's album/artist lookup (below, for the current track)
    // is still in flight — read by the long-press sheet so it can show a
    // loading row instead of the two just being absent while it waits.
    var linksLoading by remember { mutableStateOf(false) }
    // Which track the playlist picker is adding, or null when it's closed.
    // Separate from [songActions] so the menu can close behind it — the picker
    // is the next step, not a second sheet stacked on the first.
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    // The picker opened from the Library tab, where there is no track and
    // creating the playlist is the whole errand.
    var creatingPlaylist by remember { mutableStateOf(false) }
    var showImportPlaylist by remember { mutableStateOf(false) }
    var importPlaylistSource by remember { mutableStateOf<String?>(null) }
    var importPlaylistInitialUrl by remember { mutableStateOf<String?>(null) }
    var showExportLibraryPlaylist by remember { mutableStateOf(false) }
    var exportPlaylistTarget by remember { mutableStateOf<Pair<BrowseTarget, List<Song>>?>(null) }
    // Which album or playlist the collection menu is open on, or null when it
    // is shut. One slot for every surface that can open it — the shelves on
    // three tabs, the search rows, the artist page's carousels, the release
    // page's own overflow — because only one of them can be held at a time.
    var browseActions by remember { mutableStateOf<BrowseTarget?>(null) }
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
    // Incremented each time the search tab is re-tapped while already selected,
    // which SearchScreen uses as a signal to focus the input field.
    var searchFocusTrigger by remember { mutableIntStateOf(0) }
    var detailSearchTrigger by remember { mutableIntStateOf(0) }
    var detailSortTrigger by remember { mutableIntStateOf(0) }
    var detailMoreTrigger by remember { mutableIntStateOf(0) }

    // The player fills the screen with dark artwork whichever theme is on, so
    // it keeps light glyphs; every other surface follows the theme. Replay's
    // page and stories are the same case — dark artwork either way.
    SystemBarIcons(dark = !darkTheme && !showNowPlaying && !showAmbientCinemaMode && !showReplay && replayStory == null)

    val homeState by viewModel.home.collectAsStateWithLifecycle()
    val homeLoadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()

    // The top bar's icon is the quiet, always-there nudge; this is the
    // once-per-launch popup version of the same news. `updateDialogShown`
    // rides out configuration changes on rememberSaveable so a rotation
    // doesn't bring it back — only a fresh launch does.
    var updateDialogShown by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()

    /**
     * The single gate both surfaces read, so the icon can't announce the update
     * a beat before the popup does — they're one piece of news, and staggering
     * them made the top bar look like it had caught something the app hadn't.
     */
    val updateNotice = updateAvailable

    val promptUpdate by AppUpdateChecker.promptDialog.collectAsStateWithLifecycle()
    val latestKnownUpdate by AppUpdateChecker.latestKnown.collectAsStateWithLifecycle()
    LaunchedEffect(promptUpdate) {
        if (promptUpdate) {
            showUpdateDialog = true
            AppUpdateChecker.consumeDialog()
            if (latestKnownUpdate == null && updateNotice == null) {
                AppUpdateChecker.fetchLatest()
            }
        }
    }

    LaunchedEffect(updateNotice) {
        if (updateNotice != null && !updateDialogShown) {
            updateDialogShown = true
            showUpdateDialog = true
        }
    }

    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val exploreState by viewModel.explore.collectAsStateWithLifecycle()
    val selectedMoodGenre by viewModel.selectedMoodGenre.collectAsStateWithLifecycle()
    val moodGenreShelves by viewModel.moodGenreShelves.collectAsStateWithLifecycle()
    val libraryState by viewModel.library.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val historyState by viewModel.history.collectAsStateWithLifecycle()
    val lyrics by viewModel.activeLyrics.collectAsStateWithLifecycle()
    val isLyricsTranslated by viewModel.isLyricsTranslated.collectAsStateWithLifecycle()
    val lyricsTranslating by viewModel.lyricsTranslating.collectAsStateWithLifecycle()
    val lyricsSource by viewModel.lyricsSource.collectAsStateWithLifecycle()
    val lyricsSongwriters by viewModel.lyricsSongwriters.collectAsStateWithLifecycle()
    val lyricsChecked by viewModel.lyricsChecked.collectAsStateWithLifecycle()
    val probedLyricsSources by viewModel.probedLyricsSources.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val detailStack by viewModel.detailStack.collectAsStateWithLifecycle()
    val detail = detailStack.lastOrNull()
    val showPlayRandomButton by AppSettings.showPlayRandomButton.collectAsStateWithLifecycle()
    // Local Music has no artwork to wash the bar in, so it renders with a
    // plain status bar rather than the artwork-driven blur other detail
    // pages (album/artist/playlist) get. Downloads is the same page, and the
    // tab row it now carries sits directly under the bar, so it needs the same
    // treatment — an artwork blur over it would tint the tabs.
    //
    // A downloaded playlist's page is under `local:` too and is none of that: it
    // has a cover and a track list, so it takes the bar every other release page
    // takes. Hence the folder question rather than the prefix.
    val isLocalDetail = detail?.browseId.isDeviceFolder()
    val likeStatuses by viewModel.likeStatuses.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistsLoading by viewModel.playlistsLoading.collectAsStateWithLifecycle()
    val songVersions by viewModel.songVersions.collectAsStateWithLifecycle()
    val songVersionsLoading by viewModel.songVersionsLoading.collectAsStateWithLifecycle()

    // Settings has no tab of its own — it sits on top of whatever tab was
    // selected. A pushed album/artist page (from the player, search, etc.)
    // should surface above it rather than being hidden behind it.
    LaunchedEffect(detail) { if (detail != null) showSettings = false }
    LaunchedEffect(showSettings) {
        if (!showSettings) {
            showAccountScrobbling = false
            showSources = false
            showAppearanceSettings = false
            settingsSubScreenTitle = null
            settingsSubScreenOnBack = null
            activeSettingsSubScreen = null
        }
    }

    // The Downloads page is a snapshot of the folder, taken when it was opened.
    // Saving a track or deleting one while it is on screen changes what belongs
    // on it — and now that the page groups by artist and album, a stale list is
    // stale counts and a missing row in three places rather than one. So it is
    // taken again whenever the record of what's on disk changes.
    val savedDownloads by Downloads.saved.collectAsStateWithLifecycle()
    // The releases those files were asked for as — read here rather than in the
    // page so the Downloads folder recomposes when one is added, the same way it
    // does when a file is.
    val savedCollections by Downloads.collections.collectAsStateWithLifecycle()
    // The playlists among them, for the Library page's On Device shelf. Read off
    // both records: the collection record is what says a playlist was downloaded
    // as a playlist, and what is on disk is what says it still has anything left
    // to open.
    val downloadedPlaylists = remember(savedCollections, savedDownloads) {
        Downloads.savedPlaylists()
    }
    // What a browse id is recorded under in Downloads.collections, when it names
    // a release downloaded whole — see BrowseTarget.downloadId. A downloaded
    // playlist's own page and its card both carry the id under the
    // `local:playlist:` prefix; a release still reachable by its real id (an
    // album's own page, a search hit) is looked up directly under that instead.
    val downloadIdFor: (String?) -> String? = { id ->
        id?.let { Downloads.recordIdOf(it) ?: it }?.takeIf { it in savedCollections }
    }
    LaunchedEffect(savedDownloads, savedCollections, detail?.browseId) {
        val open = detail?.browseId ?: return@LaunchedEffect
        // A downloaded playlist's page is a snapshot of the same folder and goes
        // stale for the same reasons — and it is the one page a delete can empty
        // out entirely, which is worth saying rather than leaving rows behind
        // that play nothing.
        if (open == "local:downloads" || Downloads.recordIdOf(open) != null) {
            viewModel.reloadLocalDetail(open)
        }
    }

    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    val listenTogetherManager = remember { ListenTogetherManager.init(context) }
    LaunchedEffect(controller) {
        listenTogetherManager.setMediaController(controller)
    }
    val shuffleEnabled by QueueShuffle.enabled.collectAsStateWithLifecycle()

    // Lyrics follow whatever is playing; duration lands a beat after the track.
    // Keyed on the lyric settings too, so turning a source on or off applies to
    // the track already playing rather than only the next one.
    val syncedLyricsEnabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    LaunchedEffect(player.song?.videoId, player.durationMs, syncedLyricsEnabled, lyricsSources) {
        player.song?.let {
            viewModel.loadLyrics(
                it.videoId,
                it.title,
                it.artist,
                player.durationMs,
                it.albumName,
                it.localUri,
            )
        }
    }

    // Preload next 2 queue tracks in background (Audio stream URL, Cover Art, Video Canvas, Lyrics)
    // Ensures instant playback with zero wait time when the next song plays
    LaunchedEffect(player.song?.videoId, player.queueIndex, player.queue) {
        val nextSongs = if (player.queue.isNotEmpty() && player.queueIndex in player.queue.indices) {
            player.queue.drop(player.queueIndex + 1).take(2)
        } else emptyList()
        if (nextSongs.isNotEmpty()) {
            viewModel.prefetchNextTracks(nextSongs)
        }
    }

    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val moodGenreListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val historyListState = rememberLazyListState()
    val libraryShowAllGridState = rememberLazyGridState()
    val searchListState = rememberLazyListState()
    val currentListState = when (selectedTab) {
        TAB_HOME -> homeListState
        TAB_EXPLORE -> if (selectedMoodGenre != null) moodGenreListState else exploreListState
        TAB_SEARCH -> searchListState
        TAB_LIBRARY -> libraryListState
        else -> homeListState
    }

    // Pull-to-refresh: the drag lives with the feed, but the indicator is the
    // line under the top bar, so the state has to be visible to both.
    val homePull = rememberPullToRefreshState()
    val explorePull = rememberPullToRefreshState()
    val libraryPull = rememberPullToRefreshState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val currentFeed = when {
        showSettings || showAccountScrobbling || detail != null -> null
        selectedTab == TAB_HOME -> MainViewModel.Feed.HOME
        selectedTab == TAB_EXPLORE && selectedMoodGenre == null -> MainViewModel.Feed.EXPLORE
        selectedTab == TAB_LIBRARY -> MainViewModel.Feed.LIBRARY
        else -> null
    }
    // The lead shelf is listening history, so opening Home after playing
    // something is exactly when it needs re-fetching.
    LaunchedEffect(currentFeed) {
        if (currentFeed == MainViewModel.Feed.HOME) viewModel.onHomeShown()
        if (currentFeed == MainViewModel.Feed.EXPLORE) viewModel.onExploreShown()
        // Likewise for Library: a playlist created or a song liked since it
        // was last fetched is a change to exactly this page.
        if (currentFeed == MainViewModel.Feed.LIBRARY) viewModel.onLibraryShown()
    }

    val currentPull = when (currentFeed) {
        MainViewModel.Feed.HOME -> homePull
        MainViewModel.Feed.EXPLORE -> explorePull
        MainViewModel.Feed.LIBRARY -> libraryPull
        null -> null
    }
    val scrolled by remember(currentListState) {
        derivedStateOf {
            currentListState.firstVisibleItemIndex > 0 ||
                currentListState.firstVisibleItemScrollOffset > 24
        }
    }

    LaunchedEffect(currentListState) {
        snapshotFlow {
            currentListState.firstVisibleItemIndex == 0 &&
                currentListState.firstVisibleItemScrollOffset <= 24
        }
            .distinctUntilChanged()
            .collect { atTop ->
                if (atTop) isTopBarVisible = true
            }
    }

    LaunchedEffect(selectedTab) {
        isTopBarVisible = true
    }

    val currentPullFraction = currentPull?.distanceFraction ?: 0f
    LaunchedEffect(currentPullFraction) {
        if (currentPullFraction > 0.01f) {
            isTopBarVisible = true
        }
    }

    // A pushed album/artist/playlist page has a large header of its own — the
    // sleeve, or an artist's photo running edge to edge — which owns the title
    // until it is scrolled away, exactly as a tab's big heading does. The state
    // is hoisted because the bar lives beside that page rather than inside it,
    // and is rebuilt per page: pushing a second one must not inherit the
    // first's scroll offset.
    // As [detailListState], for Replay: its own large heading owns the title
    // until it is scrolled away, and the bar lives out here rather than on the
    // page. Rebuilt per opening so reopening starts at the top.
    val replayListState = rememberLazyListState()
    val replayScrolled by remember(replayListState) {
        derivedStateOf {
            replayListState.firstVisibleItemIndex > 0 ||
                replayListState.firstVisibleItemScrollOffset > 24
        }
    }

    val detailListState = remember(detail?.browseId) { LazyListState() }
    val detailTitleDrop = with(LocalDensity.current) { DETAIL_TITLE_DROP.toPx() }
    val detailScrolled by remember(detailListState, detailTitleDrop) {
        derivedStateOf {
            detailListState.firstVisibleItemIndex > 0 ||
                detailListState.firstVisibleItemScrollOffset > detailTitleDrop
        }
    }

    val currentLocale = try {
        val firstLocale = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0)
        firstLocale?.toLanguageTag() ?: firstLocale?.language
    } catch (_: Throwable) {
        null
    } ?: java.util.Locale.getDefault().toLanguageTag()

    val (tabSuno, tabExplore, tabSearch, tabLibrary) = when {
        currentLocale.startsWith("hi-Latn", ignoreCase = true) || currentLocale.equals("hinglish", ignoreCase = true) ->
            listOf("Home", "Explore", "Search", "Library")
        currentLocale.startsWith("hi", ignoreCase = true) ->
            listOf("होम", "एक्सप्लोर", "खोज", "संग्रह")
        currentLocale.startsWith("pa", ignoreCase = true) ->
            listOf("ਹੋਮ", "ਐਕਸਪਲੋਰ", "ਖੋਜ", "ਸੰਗ੍ਰਹਿ")
        else ->
            listOf("Home", "Explore", "Search", "Library")
    }

    val tabs = listOf(
        BottomTab(tabSuno, DhvaniIcons.Home),
        BottomTab(tabExplore, DhvaniIcons.Explore),
        BottomTab(tabLibrary, DhvaniIcons.Library),
        BottomTab(tabSearch, DhvaniIcons.Search),
    )

    val scope = rememberCoroutineScope()

    val play: (List<Song>, Int) -> Unit = { songs, index ->
        val safeIndex = index.coerceIn(0, (songs.size - 1).coerceAtLeast(0))
        val starting = songs.getOrNull(safeIndex)
        if (starting != null) {
            // Immediate zero-delay start
            controller?.playSongs(songs, safeIndex)
            if (AppSettings.openPlayerOnSongSelect.value && !playerDocked) showNowPlaying = true

            // Background conversion of video tracks to official album audio
            if (AppSettings.convertVideoToAudio.value) {
                scope.launch {
                    songs.forEachIndexed { i, song ->
                        if (!song.isVideo || com.music.dhvani.playback.AudioCache.findPlayableCachedRendition(song.videoId) != null) return@forEachIndexed
                        val resolved = YtMusicRepository.resolveAudio(song)
                        if (resolved.videoId != song.videoId) {
                            val c = controller ?: return@launch
                            val at = (0 until c.mediaItemCount)
                                .firstOrNull { c.getMediaItemAt(it).mediaId == song.videoId }
                                ?: return@launch
                            c.replaceMediaItem(at, resolved.toMediaItem())
                        }
                    }
                }
            }
        }
    }

    /**
     * A song picked on its own — off a home card or a search hit — starts a
     * station rather than queueing the list it was shown in. Searching
     * "Perfect" and tapping the top hit otherwise queues twenty covers and
     * remixes of the same song. Album, artist and playlist pages keep [play],
     * where the surrounding list *is* the thing the user asked for.
     */
    val playRadio: (Song) -> Unit = { song ->
        // Start playback immediately with ZERO latency
        controller?.playSongs(listOf(song), 0)
        if (AppSettings.openPlayerOnSongSelect.value && !playerDocked) showNowPlaying = true

        if (song.isVideo && AppSettings.convertVideoToAudio.value && com.music.dhvani.playback.AudioCache.findPlayableCachedRendition(song.videoId) == null) {
            scope.launch {
                val resolved = YtMusicRepository.resolveAudio(song)
                if (resolved.videoId != song.videoId) {
                    val c = controller ?: return@launch
                    val at = (0 until c.mediaItemCount)
                        .firstOrNull { c.getMediaItemAt(it).mediaId == song.videoId }
                        ?: return@launch
                    c.replaceMediaItem(at, resolved.toMediaItem())
                }
            }
        }
    }
    val addToQueue: (Song) -> Unit = { song ->
        controller?.let { it.addMediaItem(it.autoplaySectionStart(), song.toMediaItem()) }
        if (song.isVideo && AppSettings.convertVideoToAudio.value) {
            scope.launch {
                val resolved = YtMusicRepository.resolveAudio(song)
                if (resolved.videoId != song.videoId) {
                    val c = controller ?: return@launch
                    val at = (0 until c.mediaItemCount)
                        .firstOrNull { c.getMediaItemAt(it).mediaId == song.videoId }
                        ?: return@launch
                    c.replaceMediaItem(at, resolved.toMediaItem())
                }
            }
        }
    }
    val playNext: (Song) -> Unit = { song ->
        controller?.let { c ->
            if (c.mediaItemCount == 0 || c.currentMediaItem == null) {
                c.playSongs(listOf(song), 0)
                if (AppSettings.openPlayerOnSongSelect.value && !playerDocked) showNowPlaying = true
            } else {
                c.addMediaItem(
                    (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount),
                    song.toMediaItem(),
                )
            }
        }
        if (song.isVideo && AppSettings.convertVideoToAudio.value) {
            scope.launch {
                val resolved = YtMusicRepository.resolveAudio(song)
                if (resolved.videoId != song.videoId) {
                    val c = controller ?: return@launch
                    val at = (0 until c.mediaItemCount)
                        .firstOrNull { c.getMediaItemAt(it).mediaId == song.videoId }
                        ?: return@launch
                    c.replaceMediaItem(at, resolved.toMediaItem())
                }
            }
        }
    }
    val onSongSwipe: (Song) -> Unit = { song ->
        if (AppSettings.swipeToPlayNext.value) playNext(song) else addToQueue(song)
    }

    /**
     * Opens an artist or release page given its browse id — or, failing that,
     * its name.
     *
     * Replay's charts are the reason this exists. An artist there is counted by
     * *name*, because a name is the only thing every track carries: a browse id
     * rides along only when the row that queued the track happened to have one,
     * which for a home-feed card or an AutoPlay suggestion it does not. So half
     * the rows on a chart would have nothing to open, and a row that does
     * nothing when tapped is worse than a row that isn't tappable — it reads as
     * the app having failed rather than as the app not offering.
     *
     * Searching for the name is what the user would do next anyway, and it is
     * what the app already does to find a video's catalogue release (see
     * [YtMusicRepository.resolveAudio]). A search that finds nothing says so,
     * which is at least an answer.
     */
    fun openByName(
        browseId: String?,
        name: String,
        subtitle: String?,
        type: BrowseType,
        artwork: String? = null,
    ) {
        if (browseId != null) {
            val credit = subtitle ?: if (type == BrowseType.ARTIST) "Artist" else "Album"
            viewModel.openDetail(browseId, name, credit, artwork, type)
            return
        }
        scope.launch {
            val filter = if (type == BrowseType.ARTIST) {
                SearchFilter.ARTISTS
            } else {
                SearchFilter.ALBUMS
            }
            val query = listOfNotNull(name, subtitle).joinToString(" ")
            val hit = YtMusicRepository.search(query, filter).getOrNull()
                ?.filterIsInstance<SearchResult.Browse>()
                ?.firstOrNull()
                ?.item
            if (hit == null) {
                Toast.makeText(context, "Couldn't find $name", Toast.LENGTH_SHORT).show()
            } else {
                viewModel.openDetail(
                    hit.browseId,
                    hit.title,
                    hit.subtitle,
                    hit.thumbnailUrl ?: artwork,
                    hit.type,
                )
            }
        }
    }

    /**
     * A whole album, playlist or library list onto the queue in one go.
     *
     * [next] picks which of the two positions the single-track menu already
     * offers it lands in — straight after the current track, or behind
     * everything else the user queued but still ahead of AutoPlay (see
     * [addToQueue]). The list keeps its own running order either way: this
     * *adds* a release, it doesn't start one, so [QueueShuffle] has no say here.
     *
     * There is usually nothing on screen to show for it — the queue panel is
     * shut, the current track carries on — so the count is said out loud, the
     * same way a batch download is.
     */
    val queueSongs: (List<Song>, Boolean) -> Unit = { songs, next ->
        if (songs.isNotEmpty()) {
            scope.launch {
                val c = controller
                if (c == null || c.mediaItemCount == 0) {
                    // Nothing to queue behind. "Add to queue" on a silent
                    // player can only mean start here — and adding without
                    // preparing would leave the list sitting in a player that
                    // never gets round to it.
                    play(songs, 0)
                } else {
                    val at = if (next) {
                        (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
                    } else {
                        c.autoplaySectionStart()
                    }
                    c.addMediaItems(at, songs.map { it.toMediaItem() })
                    val count = "${songs.size} song" + if (songs.size == 1) "" else "s"
                    val message = if (next) "$count will play next" else "Added $count to queue"
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val addSongsToQueue: (List<Song>) -> Unit = { songs -> queueSongs(songs, false) }
    val playSongsNext: (List<Song>) -> Unit = { songs -> queueSongs(songs, true) }

    val onPlayRandom: () -> Unit = {
        val songs = (homeState as? UiState.Success)?.data
            ?.flatMap { it.items }
            ?.filter { !it.videoId.isNullOrBlank() }
            ?.map { item ->
                Song(
                    videoId = item.videoId!!,
                    title = item.title,
                    artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                    durationText = InnertubeParser.durationFromSubtitle(item.subtitle),
                    thumbnailUrl = item.thumbnailUrl,
                    isExplicit = item.isExplicit,
                )
            }
            ?.distinctBy { it.videoId }
            ?.shuffled()
            .orEmpty()

        if (songs.isNotEmpty()) {
            play(songs, 0)
            Toast.makeText(context, "Shuffling home mix (${songs.size} tracks)", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Loading recommendations...", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- Links from outside the app ----

    /**
     * A YouTube Music link tapped elsewhere on the device, a link shared into
     * Dhvani, or "play something" said to the assistant — see [MusicLink].
     *
     * Keyed on the controller as well as the request, because a link is as
     * often as not what cold-starts the app: the session it has to play into is
     * still connecting the first time this runs, and returning empty-handed
     * without spending the request is what lets the second run serve it.
     */
    val linkRequest by MusicLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(linkRequest, controller) {
        val request = linkRequest ?: return@LaunchedEffect
        // Nothing here can be served without somewhere to play it — even the
        // branches that only push a page are a beat away from a tap on one of
        // its rows, and half-serving a request would spend it.
        val session = controller ?: return@LaunchedEffect
        when (request) {
            is LinkRequest.Track -> {
                val song = YtMusicRepository.trackLinks(request.videoId).getOrNull()
                if (song == null) {
                    Toast.makeText(context, "Couldn't open that link", Toast.LENGTH_SHORT).show()
                } else {
                    // A link is one song named on purpose, which is exactly the
                    // case [playRadio] exists for: play it and let AutoPlay
                    // carry on, rather than queueing something around it.
                    playRadio(song)
                }
            }
            is LinkRequest.Page -> {
                showNowPlaying = false
                // Titled by the page itself once it lands — a link carries a
                // browse id and nothing else. See MainViewModel.openDetail.
                viewModel.openDetail(request.browseId, title = "")
            }
            is LinkRequest.Search -> {
                val songs = if (!request.play) null else {
                    YtMusicRepository.search(request.query, SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                }
                val top = songs?.firstOrNull()?.song
                if (top != null) {
                    playRadio(top)
                } else {
                    // Either the link was a search to look at, or "play X"
                    // found nothing to start — and the results are a better
                    // answer to a spoken request than silence is.
                    showNowPlaying = false
                    selectedTab = TAB_SEARCH
                    viewModel.searchFor(request.query)
                }
            }
            // "Play music", nothing named. The queue from last time is already
            // restored by the time the controller connects (see LastPlayed), so
            // this is the resume it sounds like. On a fresh install there is
            // nothing to resume and the app has just opened on Home, which is
            // as much as the request can honestly be given.
            LinkRequest.Resume -> if (session.mediaItemCount > 0) session.play()
            is LinkRequest.ImportPlaylist -> {
                showNowPlaying = false
                importPlaylistSource = request.source
                importPlaylistInitialUrl = request.url
                showImportPlaylist = true
            }
        }
        MusicLink.handled()
    }

    // ---- Album / playlist menu ----

    /**
     * Holding an album or playlist card, wherever one is drawn.
     *
     * Artists are left out. An artist page is a selection of their work rather
     * than a running order, and "add Radiohead to the queue" has no answer that
     * isn't a guess — so holding an artist card does nothing, as it did before.
     */
    val onBrowseLongPress: (ShelfItem) -> Unit = { item ->
        if (item.videoId != null && item.browseId == null) {
            openSongMenu(
                Song(
                    videoId = item.videoId,
                    title = item.title,
                    artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                    durationText = InnertubeParser.durationFromSubtitle(item.subtitle),
                    thumbnailUrl = item.thumbnailUrl,
                    isExplicit = item.isExplicit,
                )
            )
        } else {
            val id = item.browseId
            val type = id?.let { viewModel.browseTypeOf(it) }
            if (id != null && type != BrowseType.ARTIST) {
                val isCustom = id.startsWith("local:custom:")
                val localSongs = if (isCustom) {
                    AppSettings.getLocalPlaylist(id.removePrefix("local:custom:"))?.songs.orEmpty()
                } else {
                    emptyList()
                }
                browseActions = BrowseTarget(
                    browseId = id,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = type ?: BrowseType.OTHER,
                    songs = localSongs,
                    downloadId = downloadIdFor(id),
                )
            }
        }
    }

    /**
     * Hands [action] the target's whole track list.
     *
     * A card has no tracks behind it — its page was never opened — so the
     * listing is fetched first, all of it, and the menu that asked has already
     * closed by the time it lands. A release page's overflow passes the rows it
     * is already showing and this is immediate.
     *
     * Album rows arrive with no album name of their own, the same way they do on
     * the page (see `withAlbum` below), so the title is stamped on here too —
     * otherwise a track queued from an album card reaches the player and the
     * download folder with nothing to file it under.
     */
    val withBrowseSongs: (BrowseTarget, (List<Song>) -> Unit) -> Unit = { target, action ->
        val stamp: (List<Song>) -> Unit = { songs ->
            action(
                if (target.type == BrowseType.ALBUM) {
                    songs.map { it.copy(albumName = it.albumName ?: target.title) }
                } else {
                    songs
                },
            )
        }
        when {
            target.songs.isNotEmpty() -> stamp(target.songs)
            target.browseId == null ->
                Toast.makeText(context, "No tracks here", Toast.LENGTH_SHORT).show()
            else -> viewModel.collectSongs(target.browseId, target.thumbnailUrl) { result ->
                result.fold(
                    onSuccess = stamp,
                    onFailure = {
                        val message = it.message ?: "Couldn't load these tracks"
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    // ---- Downloads ----
    // Two permissions, and never both on one device: writing to the shared
    // Music folder needs storage access below API 29 and none at all from
    // 29 on, where MediaStore grants an app its own rows; notifications are
    // only asked for from API 33. So the branches below are mutually exclusive
    // by SDK level, and nothing here can stack two dialogs on each other.
    var downloadPending by remember { mutableStateOf<List<Song>>(emptyList()) }
    /**
     * What the pending batch was asked for as, held alongside it for the same
     * reason: the storage-permission dialog is a round trip through another
     * process, and the release has to survive it or a whole album granted
     * permission arrives as forty loose tracks.
     */
    var downloadPendingFrom by remember { mutableStateOf<DownloadTarget?>(null) }
    var showNotificationPermissionPrompt by remember { mutableStateOf(false) }

    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Refusing costs the progress notification, not the download. */ }

    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val songs = downloadPending
        val from = downloadPendingFrom
        downloadPending = emptyList()
        downloadPendingFrom = null
        when {
            songs.isEmpty() -> Unit
            granted -> {
                songs.forEach { Downloads.enqueue(context, it, from?.title) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
            // The one case where refusing is fatal: below API 29 there is no
            // other way to reach the Music folder.
            else -> Toast
                .makeText(context, "Storage access is needed to save songs", Toast.LENGTH_SHORT)
                .show()
        }
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.reloadLocalDetail("local:all")
        } else {
            Toast.makeText(context, "Storage permission is required to read local audio files", Toast.LENGTH_SHORT).show()
        }
    }
    // Shared by the Library tab itself and by a shelf's "Show all" page, so a
    // card opens the same way from either.
    val onLibraryItemClick: (ShelfItem) -> Unit = { item ->
        item.browseId?.let { id ->
            if (id == "local:all" && !LocalMediaRepository.hasStoragePermission(context)) {
                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }
                mediaPermissionLauncher.launch(perm)
            }
            // Left set rather than cleared: a card opened from a shelf's
            // "Show all" page stacks a detail page over it exactly as one
            // opened from the Library tab stacks over that, so back from the
            // release lands on the grid rather than skipping past it. Every
            // place that reads `libraryShowAll` alongside `detail` favours
            // `detail` while both are set — see the AnimatedContent below.
            viewModel.openDetail(
                browseId = id,
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
            )
        }
    }
    // Takes a list so a single tap on an album/playlist header can queue the
    // whole thing — the permission dance only needs to happen once for the
    // batch, not once per track.
    //
    // [from] is what the list *is*, when it is a release rather than a
    // selection: an album or a playlist. It is recorded whole, so the Downloads
    // page can offer the thing that was tapped back rather than the forty rows
    // it decomposed into — see [Downloads.rememberCollection]. Null for a single
    // track, which is not a release however many of them are asked for one at a
    // time.
    val startDownload: (List<Song>, DownloadTarget?) -> Unit = { requested, from ->
        val saved = Downloads.saved.value
        // Already on disk, and already queued or running: neither needs asking
        // again. What's left is what a tap on "Download" actually means.
        val songs = requested.filter { it.videoId !in saved }
        // Asked here as well as inside [Downloads.enqueue] — not instead of it.
        // Enqueue is the invariant and has to refuse whoever calls it, including
        // the storage-permission continuation below, which resumes long enough
        // after this check for the connection to have changed under it. This is
        // the one place that knows the tap was for forty tracks and can say so
        // once, rather than leaving forty identical failed rows to be read.
        val blocked = songs.isNotEmpty() && !AppSettings.downloadsAllowedNow
        if (songs.isNotEmpty() && !blocked) {
            val needsStorage = DownloadStore.needsLegacyPermission() &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED

            // Asked for here rather than at launch because here is where it means
            // something: a download is the first thing this app does that the user
            // is expected to walk away from.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }

            if (needsStorage) {
                downloadPending = songs
                downloadPendingFrom = from
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                songs.forEach { Downloads.enqueue(context, it, from?.title) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
        }
        // Recorded for everything that was asked for, not just what still has to
        // be fetched: a release whose tracks are already on the device is still
        // that release, and the point of the record is to group them. Skipped
        // only when the whole batch was refused, since then there will be
        // nothing on disk for it to group.
        if (from != null && !blocked) {
            Downloads.rememberCollection(from, requested)
        }
        when {
            // The row's own icon reports a queued download, so a single tap
            // normally needs no toast — but a refused one leaves the row exactly
            // as it was, and a button that visibly does nothing is worse than a
            // long message. So this one is said whatever the count.
            blocked -> {
                val msg = if (AppSettings.downloadNetwork.value == com.music.dhvani.data.settings.DownloadNetwork.WIFI_ONLY) {
                    "Downloads are set to Wi-Fi only — change to 'Mobile Data & Wi-Fi' in Settings to download now"
                } else if (AppSettings.downloadNetwork.value == com.music.dhvani.data.settings.DownloadNetwork.CELLULAR_ONLY) {
                    "Downloads are set to Mobile Data only"
                } else {
                    "Waiting for network connection to download"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            requested.size > 1 -> {
                val message = if (songs.isEmpty()) {
                    "Already downloaded"
                } else {
                    "Downloading ${songs.size} song" + if (songs.size == 1) "" else "s"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    /**
     * One track on its own, which is never a release.
     *
     * A track reached through AutoPlay or a radio queue often has no duration
     * string at all — YouTube's watch-queue rows don't always send
     * `lengthText` — while the player itself knows exactly how long the same
     * track runs once it has loaded. Backfilled from there when it's the song
     * on screen, so downloading it isn't handed a duration of zero and
     * silently skipped for lyrics — see [LyricsTag.forTrack].
     */
    val downloadSong: (Song) -> Unit = { song ->
        val withDuration = if (song.durationMillis() <= 0L &&
            player.song?.videoId == song.videoId && player.durationMs > 0L
        ) {
            song.copy(durationText = formatDurationText(player.durationMs))
        } else {
            song
        }
        startDownload(listOf(withDuration), null)
    }

    // Content padding leaves room for the frosted bar above and the tab bar
    // (plus mini player) below, so nothing is ever trapped under the glass.
    //
    // The top is measured off the bar rather than guessed at: the bar is pinned
    // under the status bar inset, and that inset varies by device and by window,
    // so a fixed number only ever lines up on the one device it was picked on.
    val topPadding = topBarContentPadding()
    val hasSong = player.song != null
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listPadding = remember(topPadding, hasSong, playerDocked, navBarBottom) {
        val baseBottom = if (hasSong && !playerDocked) 220.dp else 145.dp
        PaddingValues(
            top = topPadding,
            bottom = baseBottom + navBarBottom + 20.dp,
        )
    }

    // What colour the page currently under the bars is. The fades either end
    // of the screen are flat colour wherever their blur has least to say, so
    // handing them the theme's background puts a black band on a page that is
    // washed in an artwork's colour instead. Off a detail page this resolves
    // to the theme's background anyway, which is exactly right there.
    val detailPalette = rememberArtworkPalette(detail?.thumbnailUrl)

    // One set of numbers for the cards, the page, the stories and the shared
    // picture, so they cannot disagree. Read while any of them is on screen —
    // which includes the Library tab, since the cards live at the top of it.
    // See [rememberReplayState].
    val replayOpen = showReplay || replayStory != null || showReplayShare ||
        (selectedTab == TAB_LIBRARY && detail == null && !showSettings)
    val (replay, setReplayPeriod) = rememberReplayState(true)
    var yearStoryOpen by rememberSaveable { mutableStateOf(false) }
    val replayYear = com.music.dhvani.ui.replay.year.rememberReplayYear(
        active = true,
    )
    LaunchedEffect(yearStoryOpen) { if (yearStoryOpen) controller?.pause() }
    val replayCards = remember(replay.summary) {
        replay.summary?.takeUnless { it.isEmpty }?.cards().orEmpty()
    }

    // ---- The track in the player ----
    // Whatever started this track knew its title and its artwork, but rarely
    // which album or artist page it belongs to. Fill that in while the player
    // is actually up: on a tablet that is from the moment the track starts,
    // since the pane never goes down; on a phone it is when the sheet is
    // raised, so playing an album from the mini player still costs nothing.
    val playerShowing = playerDocked || showNowPlaying
    var links by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(player.song?.videoId, playerShowing) {
        links = null
        linksLoading = false
        if (!playerShowing) return@LaunchedEffect
        val current = player.song ?: return@LaunchedEffect
        if (current.albumId != null && current.artistId != null) return@LaunchedEffect
        linksLoading = true
        links = YtMusicRepository.trackLinks(current.videoId).getOrNull()
        linksLoading = false
    }
    val playerSong = player.song?.let { current ->
        val extra = links?.takeIf { it.videoId == current.videoId } ?: return@let current
        current.copy(
            artistId = current.artistId ?: extra.artistId,
            albumId = current.albumId ?: extra.albumId,
            albumName = current.albumName ?: extra.albumName,
        )
    }
    // The three-dot menu snapshots the track into songActions when it's opened,
    // so a menu opened before the lookup above resolves would otherwise be
    // stuck without album/artist rows even after the ids come in. Keep it in
    // sync while it's showing this track.
    LaunchedEffect(playerSong) {
        if (playerSong != null && songActions?.videoId == playerSong.videoId) {
            songActions = playerSong
        }
    }

    // Prefetch next 2 songs' lyrics and artwork in the background
    // so transitioning to upcoming songs happens seamlessly with zero wait time.
    LaunchedEffect(player.song?.videoId, player.queueIndex, player.queue.size) {
        val currentIdx = player.queueIndex
        if (currentIdx >= 0 && currentIdx + 1 < player.queue.size) {
            val upcoming = player.queue.subList(currentIdx + 1, (currentIdx + 3).coerceAtMost(player.queue.size))
            if (upcoming.isNotEmpty()) {
                viewModel.prefetchNextTracks(upcoming)
            }
        }
    }
    LaunchedEffect(player.song?.videoId, player.durationMs) {
        val s = player.song ?: return@LaunchedEffect
        val effectiveDuration = if (player.durationMs > 0L) {
            player.durationMs
        } else {
            s.durationMillis().takeIf { it > 0L } ?: return@LaunchedEffect
        }
        viewModel.probeLyricsSources(
            title = s.title,
            artist = s.artist,
            durationMs = effectiveDuration,
            album = s.albumName,
            videoId = s.videoId,
        )
    }

    LaunchedEffect(player.song?.videoId, lyrics) {
        val id = player.song?.videoId
        if (id != null && !lyrics.isNullOrEmpty()) {
            com.music.dhvani.playback.DynamicIslandOverlayManager.updateActiveLyrics(id, lyrics)
        }
    }

    // The player's whole parameter list, in one place because there are two
    // places it can be mounted: the sheet a phone raises over the page, and
    // the pane a tablet keeps beside it. [docked] is the only difference
    // between the two, and only ever one of them is in the tree.
    val playerTheme by com.music.dhvani.data.settings.AppSettings.playerTheme.collectAsStateWithLifecycle()
    val nowPlaying: @Composable (Song, Boolean) -> Unit = { song, docked ->
        androidx.compose.runtime.CompositionLocalProvider(
            com.music.dhvani.ui.player.LocalPlayerChrome provides (playerTheme == com.music.dhvani.data.settings.PlayerTheme.DEFAULT),
            com.music.dhvani.ui.player.LocalChromeSoftened provides true,
            com.music.dhvani.ui.player.LocalPlaybackPositionMs provides { player.position.positionMs },
        ) {
        NowPlayingScreen(
            song = song,
            windowWidth = windowWidth,
            isPlaying = player.isPlaying,
            isLoading = player.isLoading,
            positionMs = 0L,
            bufferedPositionMs = player.position.bufferedPositionMs,
            durationMs = player.durationMs,
            onPlayPause = {
                controller?.let { if (it.isPlaying) it.pause() else it.play() }
            },
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = { controller?.seekToPrevious() },
            onSeekFraction = { fraction ->
                controller?.let { player ->
                    // Read at the moment of the seek, not from the
                    // polled snapshot the screen draws with: a track
                    // change updates the current item before it updates
                    // the duration, so a fraction dropped seconds after
                    // a transition would otherwise be scaled by the
                    // previous song's length.
                    val duration = player.duration
                    if (duration > 0) {
                        player.seekTo(
                            (fraction * duration).toLong()
                                .coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L)),
                        )
                    }
                }
            },
            onSeek = { target ->
                controller?.let { player ->
                    // Clamped here rather than at each caller because
                    // not every caller can clamp. The scrubber's target
                    // is a fraction of the duration and cannot overrun,
                    // but a tapped lyric line seeks to a timestamp from
                    // whichever transcription matched on title, artist
                    // and duration — and a match against a slightly
                    // longer master puts every line late, so a tap near
                    // the end asks for a position past the end of this
                    // stream. Media3 answers that by clamping to the
                    // final millisecond, which ends the track and starts
                    // the next one: tapping the last line of a song
                    // skipped it.
                    val duration = player.duration
                    player.seekTo(
                        if (duration > 0) {
                            target.coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L))
                        } else {
                            target.coerceAtLeast(0L)
                        },
                    )
                }
            },
            queue = player.queue,
            queueIndex = player.queueIndex,
            hasPrevious = player.hasPrevious,
            hasNext = player.hasNext,
            repeatMode = player.repeatMode,
            shuffleEnabled = shuffleEnabled,
            autoplayEnabled = autoplay,
            signedIn = signedIn,
            likeStatus = likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT,
            onToggleLike = { viewModel.toggleLike(song.videoId, song) },
            onToggleShuffle = { controller?.let(QueueShuffle::toggle) },
            onCycleRepeat = {
                controller?.let {
                    val next = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    // Nothing else to do here: PlaybackService watches the
                    // repeat mode itself and takes AutoPlay's tracks out of
                    // the queue for the duration of repeat-all — and, unlike
                    // this screen, is still around to put them back when the
                    // loop ends.
                    it.repeatMode = next
                }
            },
            onToggleAutoplay = {
                // PlaybackService owns the setting and queue extension so
                // this path and the notification use exactly one loader.
                controller?.toggleAutoplay()
            },
            onJumpTo = { controller?.seekToDefaultPosition(it) },
            onRemoveFromQueue = { controller?.removeMediaItem(it) },
            onMoveInQueue = { from, to -> controller?.moveMediaItem(from, to) },
            // The enriched copy, not player.song — otherwise the menu
            // hides the album and artist rows even once their browse
            // ids have been resolved.
            onOpenMenu = {
                menuFromPlayer = true
                songActions = song
            },
            onOpenAlbum = { id ->
                showNowPlaying = false
                viewModel.openDetail(
                    id,
                    song.albumName ?: song.title,
                    song.artist,
                    song.thumbnailUrl,
                    BrowseType.ALBUM,
                )
            },
            onOpenArtist = { id ->
                showNowPlaying = false
                if (id.startsWith("name:")) {
                    viewModel.openArtistByName(id.removePrefix("name:"))
                } else {
                    viewModel.openDetail(id, song.artist, "Artist", null, BrowseType.ARTIST)
                }
            },
            lyrics = lyrics,
            lyricsSource = lyricsSource,
            lyricsSongwriters = lyricsSongwriters,
            lyricsUnavailable = lyricsChecked && lyrics.isNullOrEmpty(),
            availableLyricsSources = probedLyricsSources,
            onSelectLyricsSource = { source ->
                viewModel.switchLyricsSource(
                    source = source,
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = player.durationMs,
                    album = song.albumName,
                )
            },
            onDislikeAndSkip = {
                viewModel.dislikeAndSkipCurrentTrack(song.videoId, controller)
                Toast.makeText(context, "Disliked track — skipping to next track", Toast.LENGTH_SHORT).show()
            },
            onEnterAmbientCinemaMode = {
                showNowPlaying = false
                showAmbientCinemaMode = true
            },
            onReloadLyrics = {
                viewModel.reloadLyrics(
                    song.videoId,
                    song.title,
                    song.artist,
                    player.durationMs,
                    song.albumName,
                    song.localUri,
                )
                viewModel.probeLyricsSources(
                    title = song.title,
                    artist = song.artist,
                    durationMs = player.durationMs,
                    album = song.albumName,
                    videoId = song.videoId,
                )
            },
            onListenTogether = {
                showNowPlaying = false
                showListenTogether = true
            },
            onOpenAudioEffects = {
                showAudioEffectsSheet = true
            },
            docked = docked,
            onClearQueue = {
                // Keep what's playing; drop everything queued after it.
                controller?.let { c ->
                    if (c.mediaItemCount > c.currentMediaItemIndex + 1) {
                        c.removeMediaItems(c.currentMediaItemIndex + 1, c.mediaItemCount)
                    }
                }
            },
        )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // A pushed album/artist/playlist page replaces the tab content but
        BackHandler(enabled = showAmbientCinemaMode) {
            showAmbientCinemaMode = false
            showNowPlaying = true
        }
        // Replay's three layers unwind in the order they were opened. Ahead of
        // every other handler because they are drawn over everything else.
        BackHandler(enabled = showReplayShare) { showReplayShare = false }
        BackHandler(enabled = replayStory != null && !showReplayShare) { replayStory = null }
        BackHandler(
            enabled = showReplay && !showSettings && replayStory == null && !showReplayShare,
        ) {
            showReplay = false
        }
        BackHandler(
            enabled = detail != null && !showSettings && !showAccountScrobbling && !showSources &&
                !showReplay,
        ) { viewModel.closeDetail() }
        BackHandler(enabled = showDiscord) {
            showDiscord = false
        }
        BackHandler(enabled = showAccountScrobbling && !showDiscord) {
            showAccountScrobbling = false
            if (accountScrobblingFromListenTogether) {
                accountScrobblingFromListenTogether = false
                showListenTogether = true
            }
        }
        BackHandler(enabled = showSources) {
            showSources = false
        }
        BackHandler(enabled = showAppearanceSettings) {
            showAppearanceSettings = false
        }
        // One back step out of Settings, or out of any tab but Home, lands on
        // Home rather than exiting — only Home itself hands back to the system,
        // which is what actually closes/minimizes the app.
        BackHandler(enabled = showSettings && !showAccountScrobbling && !showSources && !showAppearanceSettings && settingsSubScreenTitle == null) {
            showSettings = false
            activeSettingsSubScreen = null
            // Only when Settings was the whole of what was on screen. Opened
            // over Replay or over a release page, closing it reveals that again
            // rather than throwing both away.
            if (detail == null && !showReplay) selectedTab = TAB_HOME
        }
        BackHandler(enabled = selectedMoodGenre != null && !showNowPlaying && !showSettings && detail == null) {
            viewModel.closeMoodGenre()
        }
        val defaultHomeTab = AppSettings.defaultOpenTab.value.coerceIn(0, 3)
        BackHandler(
            enabled = selectedMoodGenre == null && detail == null && !showSettings && !showAccountScrobbling &&
                !showSources && !showAppearanceSettings && settingsSubScreenTitle == null && !showReplay && selectedTab != defaultHomeTab,
        ) {
            selectedTab = defaultHomeTab
        }
        BackHandler(enabled = showUpdateDialog) { showUpdateDialog = false }
        BackHandler(enabled = showListenBrainzLogin) { showListenBrainzLogin = false }
        BackHandler(enabled = showLastfmLogin) { showLastfmLogin = false }
        BackHandler(enabled = discordDialog != null) { discordDialog = null }
        BackHandler(enabled = customModuleAlert) { customModuleAlert = false }
        BackHandler(enabled = showHistory) { showHistory = false }
        // Disabled while a detail page is open over the grid: that one's own
        // BackHandler below has to close first, or back would skip past it
        // straight to Library. See [onLibraryItemClick].
        BackHandler(enabled = libraryShowAll != null && detail == null) { libraryShowAll = null }

        val onHomeItemClick: (ShelfItem) -> Unit = remember(playRadio, viewModel) {
            { item ->
                when {
                    item.videoId != null -> playRadio(
                        Song(
                            videoId = item.videoId,
                            title = item.title,
                            artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                            durationText = InnertubeParser.durationFromSubtitle(item.subtitle),
                            thumbnailUrl = item.thumbnailUrl,
                            isExplicit = item.isExplicit,
                        ),
                    )
                    item.browseId != null -> viewModel.openDetail(
                        browseId = item.browseId,
                        title = item.title,
                        subtitle = item.subtitle,
                        thumbnailUrl = item.thumbnailUrl,
                    )
                }
            }
        }
        val onHomeRefresh: () -> Unit = remember(viewModel) {
            { viewModel.refresh(MainViewModel.Feed.HOME) }
        }
        val onOpenReplayAction: () -> Unit = remember(replayYear, replay) {
            {
                if (replayYear != null) {
                    yearStoryOpen = true
                } else if (replay.summary?.isEmpty == false) {
                    replayStory = com.music.dhvani.ui.replay.ReplayStoryPage.ordered.first()
                } else {
                    showReplay = true
                }
            }
        }
        val onSignInAction: () -> Unit = remember { {} }

        // On a tablet the page and the player stand side by side rather than
        // one over the other: everything a phone stacks in a single column —
        // the feed, the frosted bars, the tab row — becomes the left half of
        // a row, and the player is the right. Off a tablet the row has the
        // one child it always had and changes nothing.
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    targetState = when {
                        showDiscord -> "discord"
                        showHistory -> "history"
                        // `&& detail == null`: a card opened from the grid
                        // stacks a detail page over it exactly as one opened
                        // from the Library tab does — see
                        // [onLibraryItemClick] — so with both set this must
                        // give way to the `detail != null` branch below it
                        // rather than keep showing the grid underneath.
                        libraryShowAll != null && detail == null -> "library_show_all"
                        showAccountScrobbling -> "account_scrobbling"
                        showSources -> "sources"
                        showAppearanceSettings -> "appearance_settings"
                        // Above Replay, not below it. The top bar's account
                        // button sets `showSettings` from every page including
                        // this one, so with Replay winning the tie the button
                        // was live, hit, and changed nothing on screen.
                        showSettings -> "settings"
                        showReplay -> "replay"
                        detail != null -> detail.browseId
                        else -> "$TAB_KEY$selectedTab"
                    },
                    // Tabs swap outright; everything else crossfades.
                    //
                    // A tab is not a place you travel to — the bar is the whole
                    // navigation and it carries its own movement — so a fade
                    // between two of them only ever reads as a stutter. And it
                    // cannot read as anything else: neither page paints a
                    // background, so a crossfade dissolves both through to the
                    // window and the switch dips through a dimmer frame in the
                    // middle. Pushing a page or raising Settings is a real
                    // change of context and keeps the fade.
                    //
                    // "Show all" swapping with the Library tab underneath it is
                    // the same case as a tab swap, not a pushed page: it's still
                    // that tab, just laid out as a grid instead of a row, sharing
                    // its background rather than painting its own — so this one
                    // pair gets the tab's no-fade swap too, in both directions, or
                    // the dip through a dim frame shows up on every hold of a
                    // card there. A card opened *from* the grid is a real page
                    // and keeps the fade, same as one opened from the row.
                    transitionSpec = {
                        val tabSwap = initialState.startsWith(TAB_KEY) && targetState.startsWith(TAB_KEY)
                        val libraryTabKey = "$TAB_KEY$TAB_LIBRARY"
                        val libraryShowAllSwap = (initialState == "library_show_all" && targetState == libraryTabKey) ||
                            (targetState == "library_show_all" && initialState == libraryTabKey)
                        if (tabSwap || libraryShowAllSwap) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(180))
                        }
                    },
                    modifier = (if (!reduceDynamicBlur && !AppSettings.isLowEndDevice() && !(glassActive && glassSamplesBackdrop)) Modifier.hazeSource(hazeState) else Modifier)
                        .nestedScroll(topBarScrollConnection)
                        .then(
                            if (glassActive) {
                                Modifier
                                    .then(
                                        if (glassSamplesBackdrop) {
                                            Modifier.layerBackdrop(appBackdrop)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .nestedScroll(navBarScroll)
                            } else {
                                Modifier
                            },
                        ),
                    label = "content",
                ) { key ->
                    // Every branch below reads `key` rather than the state that
                    // produced it. The two are the same thing only for the page
                    // being entered: the one on its way out is still composed,
                    // and asking it what is selected *now* has it redraw itself
                    // as its own replacement — which then fades out from under
                    // the identical copy fading in behind it.
                    val live = detailStack.lastOrNull()?.takeIf {
                        it.browseId == key && key != "settings" && key != "account_scrobbling" &&
                            key != "sources" && key != "appearance_settings" &&
                            key != "discord" && key != "replay" && key != "history" &&
                            key != "library_show_all"
                    }
                    // Held for the same reason, one step further on: a popped
                    // page is off the stack before it has finished animating
                    // out, so `live` goes null under it and it would spend its
                    // exit drawing whatever is underneath instead of itself.
                    // Per slot, since each is remembered against its own key.
                    val held = remember(key) { mutableStateOf(live) }
                    if (live != null) held.value = live
                    val page = held.value
                    if (key == "history") {
                        HistoryScreen(
                            state = historyState,
                            listState = historyListState,
                            onSongClick = play,
                            onSongLongPress = openSongMenu,
                            onSongSwipe = onSongSwipe,
                            onRetry = viewModel::loadHistory,
                            contentPadding = listPadding,
                        )
                    } else if (key == "library_show_all") {
                        libraryShowAll?.let { shelf ->
                            LibraryGridPage(
                                shelf = shelf,
                                gridState = libraryShowAllGridState,
                                onItemClick = onLibraryItemClick,
                                onItemLongPress = onBrowseLongPress,
                                // Only the Playlists shelf can grow one — see
                                // [PlaylistShelf].
                                onNewPlaylist = if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                                    { creatingPlaylist = true }
                                } else {
                                    null
                                },
                                onImportPlaylist = if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF || shelf.title == com.music.dhvani.ui.screens.YOUTUBE_PLAYLISTS || shelf.title == com.music.dhvani.ui.screens.SPOTIFY_PLAYLISTS || shelf.title == com.music.dhvani.ui.screens.SPOTIFY_PROFILES || shelf.title == com.music.dhvani.ui.screens.IMPORTED_ALBUMS) {
                                    {
                                        importPlaylistSource = when (shelf.title) {
                                            com.music.dhvani.ui.screens.SPOTIFY_PLAYLISTS -> "SPOTIFY"
                                            com.music.dhvani.ui.screens.SPOTIFY_PROFILES -> "SPOTIFY_PROFILE"
                                            com.music.dhvani.ui.screens.YOUTUBE_PLAYLISTS -> "YOUTUBE"
                                            com.music.dhvani.ui.screens.IMPORTED_ALBUMS -> "ALBUM"
                                            else -> null
                                        }
                                        showImportPlaylist = true
                                    }
                                } else {
                                    null
                                },
                                contentPadding = listPadding,
                            )
                        }
                    } else if (key == "replay") {
                        ReplayScreen(
                            state = replay,
                            holder = account?.name.orEmpty(),
                            onPeriodChange = setReplayPeriod,
                            onOpenStory = { replayStory = it },
                            // A track tapped on a chart is one the user already
                            // knows they like, so it starts a station off itself
                            // rather than queueing the chart it was on — the
                            // same reading [playRadio] makes of a search hit.
                            onPlaySong = playRadio,
                            onOpenArtist = { id, name ->
                                showReplay = false
                                openByName(id, name, null, BrowseType.ARTIST)
                            },
                            onOpenAlbum = { id, title, artist, art ->
                                showReplay = false
                                openByName(id, title, artist, BrowseType.ALBUM, art)
                            },
                            onShare = {
                                replaySharePage = null
                                showReplayShare = true
                            },
                            contentPadding = listPadding,
                            listState = replayListState,
                        )
                    } else if (key == "discord") {
                        DiscordScreen(
                            song = player.song,
                            positionMs = player.position.positionMs,
                            durationMs = player.durationMs,
                            onOpenLogin = { showDiscordLogin = true },
                            onOpenDialog = { discordDialog = it },
                            contentPadding = listPadding,
                        )
                    } else if (key == "account_scrobbling") {
                        AccountAndScrobblingScreen(
                            signedIn = signedIn,
                            account = account,
                            onSignIn = {},
                            onSignOut = { viewModel.signOut() },
                            onOpenListenBrainzLogin = { showListenBrainzLogin = true },
                            onOpenLastfmLogin = { showLastfmLogin = true },
                            onOpenDiscord = {
                                showNowPlaying = false
                                showDiscord = true
                            },
                            onOpenListenTogether = {
                                accountScrobblingFromListenTogether = false
                                showAccountScrobbling = false
                                showListenTogether = true
                            },
                            contentPadding = listPadding,
                        )
                    } else if (key == "sources") {
                        SourcesScreen(
                            contentPadding = listPadding,
                            onBack = { showSources = false },
                            onEditCustomModule = {
                                customModuleInput = SourceRegistry.customModule()?.baseUrl.orEmpty()
                                customModuleAlert = true
                            },
                        )
                    } else if (key == "appearance_settings") {
                        AppearanceSettingsScreen(
                            windowWidth = windowWidth,
                            onBack = { showAppearanceSettings = false },
                            contentPadding = listPadding,
                        )
                    } else if (key == "settings") {
                        SettingsScreen(
                            windowWidth = windowWidth,
                            signedIn = signedIn,
                            account = account,
                            onSignIn = {},
                            onSignOut = { viewModel.signOut() },
                            onAccountScrobbling = {
                                showNowPlaying = false
                                showAccountScrobbling = true
                            },
                            onOpenReplay = {
                                showSettings = false
                                showNowPlaying = false
                                showReplay = true
                            },
                            onLyricsSources = { showLyricsSources = true },
                            onTranslationLanguage = { showTranslationLanguage = true },
                            onSources = {
                                showNowPlaying = false
                                showSources = true
                            },
                            onOpenAppearance = {
                                showNowPlaying = false
                                showAppearanceSettings = true
                            },
                            onAppLanguage = { showAppLanguage = true },
                            onSubScreenChange = { title, onBackAction ->
                                settingsSubScreenTitle = title
                                settingsSubScreenOnBack = onBackAction
                            },
                            onCheckForUpdates = {
                                scope.launch {
                                    Toast.makeText(context, "Checking for updates...", Toast.LENGTH_SHORT).show()
                                    when (val res = AppUpdateChecker.check(context)) {
                                        is AppUpdateChecker.CheckResult.UpdateAvailable -> {
                                            showUpdateDialog = true
                                        }
                                        is AppUpdateChecker.CheckResult.UpToDate -> {
                                            Toast.makeText(
                                                context,
                                                "Dhvani Music is up to date (v${BuildConfig.VERSION_NAME})",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        is AppUpdateChecker.CheckResult.Error -> {
                                            Toast.makeText(
                                                context,
                                                "Couldn't check for updates: ${res.message}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                }
                            },
                            contentPadding = listPadding,
                            initialSubScreen = activeSettingsSubScreen,
                            onSubScreenSelected = { activeSettingsSubScreen = it },
                        )
                    } else if (page != null && page.browseId == "local:cached") {
                        val localState = page.songs
                        val localSongs = (localState as? com.music.dhvani.data.model.UiState.Success)
                            ?.data.orEmpty()
                        CachedSongsScreen(
                            songs = localSongs,
                            onSongClick = play,
                            onSongLongPress = openSongMenu,
                            onSongSwipe = onSongSwipe,
                            onShuffle = { songs ->
                                QueueShuffle.enableForNextQueue()
                                play(songs, songs.indices.random())
                            },
                            onBack = {
                                viewModel.closeDetail()
                            },
                            onProfileClick = {
                                showSettings = true
                            },
                            contentPadding = listPadding,
                        )
                    } else if (page != null && page.browseId.isDeviceFolder()) {
                        // Local Music and Downloads — both the tabbed Songs / Artists /
                        // Albums view. Two folders of tracks already on the device, so
                        // there is nothing to tell them apart on screen beyond what is
                        // in them and what to say when that is nothing.
                        //
                        // A single downloaded playlist is not one of these: it has one
                        // running order and nothing to tab through, so it falls to the
                        // release page below.
                        val localState = page.songs
                        val localSongs = (localState as? com.music.dhvani.data.model.UiState.Success)
                            ?.data.orEmpty()
                        // Only the Downloads folder has releases behind it: Local
                        // Music is files this app never asked for, so there is
                        // nothing on record about how they were grouped. Keyed on
                        // the record as well as the list, so downloading an album
                        // while its folder is open adds the folder rather than
                        // waiting for the page to be reopened.
                        val downloadCollections = remember(localSongs, savedCollections) {
                            if (page.browseId == "local:downloads") {
                                Downloads.collectionsAmong(localSongs)
                            } else {
                                emptyList()
                            }
                        }
                        LocalMusicScreen(
                            title = page.title,
                            songs = localSongs,
                            collections = downloadCollections,
                            onSongClick = play,
                            onSongLongPress = openSongMenu,
                            onSongSwipe = onSongSwipe,
                            onShuffle = { songs ->
                                QueueShuffle.enableForNextQueue()
                                play(songs, songs.indices.random())
                            },
                            emptyMessage = if (page.browseId == "local:cached") {
                                "No cached songs in song cache. Stream any track to automatically cache it here."
                            } else {
                                (localState as? com.music.dhvani.data.model.UiState.Error)?.message
                            },
                            // An album or artist here is a grouping of rows rather than
                            // a page, so the menu is handed the rows themselves — there
                            // is no id anything could be fetched with.
                            onCollectionLongPress = { label, grouped ->
                                // An artist grouping is never one of these — only a
                                // release downloaded whole has a record to match,
                                // which is exactly the distinction `asked` draws in
                                // `albumEntries`.
                                val downloadId = downloadCollections.firstOrNull {
                                    it.title == label && it.songs == grouped
                                }?.id
                                browseActions = BrowseTarget(
                                    browseId = null,
                                    title = label,
                                    subtitle = grouped.firstOrNull()?.artist.orEmpty()
                                        .takeUnless { it == label }
                                        .orEmpty(),
                                    thumbnailUrl = grouped.firstOrNull()?.thumbnailUrl,
                                    songs = grouped,
                                    downloadId = downloadId,
                                )
                            },
                            onExplore = {
                                viewModel.closeDetail()
                                selectedTab = TAB_SEARCH
                            },
                            onImport = {
                                showImportPlaylist = true
                            },
                            onBack = {
                                viewModel.closeDetail()
                            },
                            onProfileClick = {
                                showSettings = true
                            },
                            contentPadding = listPadding,
                        )
                    } else if (page != null) {
                        // An album page's rows carry no album name of their own — the
                        // release is billed once, in the header the rows hang under — so
                        // the page title is stamped on as they leave for the download
                        // queue or the track menu. Without it every track saved from an
                        // album arrives in the Downloads folder with nothing to group it
                        // under, and its Albums tab stays empty however much is in it.
                        val withAlbum: (Song) -> Song = { song ->
                            if (page.type == BrowseType.ALBUM) {
                                song.copy(albumName = song.albumName ?: page.title)
                            } else {
                                song
                            }
                        }
                        DetailScreen(
                            searchTrigger = detailSearchTrigger,
                            sortTrigger = detailSortTrigger,
                            moreTrigger = detailMoreTrigger,
                            page = page,
                            listState = detailListState,
                            onSongClick = play,
                            onSongLongPress = { openSongMenu(withAlbum(it)) },
                            onSongSwipe = onSongSwipe,
                            onShuffle = { songs ->
                                // Shuffle goes on first so the queue is built shuffled
                                // as it is set — the random pick here only decides
                                // which track leads it.
                                QueueShuffle.enableForNextQueue()
                                play(songs, songs.indices.random())
                            },
                            onSectionItemClick = { item ->
                                item.browseId?.let { id ->
                                    viewModel.openDetail(
                                        browseId = id,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        type = BrowseType.ALBUM,
                                    )
                                }
                            },
                            onSectionItemLongPress = onBrowseLongPress,
                            // The page's own tracks, so the sheet has them already and
                            // Play, Shuffle and Open are the buttons beside the one that
                            // opened it rather than rows on it. Download is the other
                            // way round: the header no longer carries it, so the sheet
                            // is where a whole release is asked for — and the tracks
                            // arrive stamped with the album they came off, which is what
                            // the download record groups them under.
                            onMore = { songs ->
                                browseActions = BrowseTarget(
                                    browseId = page.browseId,
                                    title = page.title,
                                    subtitle = page.subtitle,
                                    thumbnailUrl = page.thumbnailUrl,
                                    type = page.type,
                                    songs = songs.map(withAlbum),
                                    fromCard = false,
                                    downloadId = downloadIdFor(page.browseId),
                                )
                            },
                            onArtistClick = { id, name ->
                                viewModel.openDetail(id, name, "Artist", null, BrowseType.ARTIST)
                            },
                            onAddSuggested = { song -> viewModel.addSuggestedSong(page.browseId, song) },
                            // Saving is an account action, so it isn't offered to a
                            // guest at all — same as the like and add-to-playlist rows
                            // in the track menu.
                            onToggleLibrary = if (signedIn) {
                                { viewModel.toggleLibrary(page.browseId) }
                            } else {
                                null
                            },
                            contentPadding = listPadding,
                        )
                    } else when (key.removePrefix(TAB_KEY).toIntOrNull() ?: selectedTab) {
                        TAB_HOME -> HomeScreen(
                            state = homeState,
                            listState = homeListState,
                            signedIn = signedIn,
                            onSignIn = onSignInAction,
                            replayCard = replayCards.firstOrNull(),
                            onOpenReplay = onOpenReplayAction,
                            onItemClick = onHomeItemClick,
                            onItemLongPress = onBrowseLongPress,
                            onRetry = viewModel::loadHome,
                            refreshing = MainViewModel.Feed.HOME in refreshing,
                            onRefresh = onHomeRefresh,
                            pullState = homePull,
                            contentPadding = listPadding,
                            onLoadMore = viewModel::loadMoreHome,
                            loadingMore = homeLoadingMore,
                            selectedCategory = selectedCategory,
                            onCategorySelected = viewModel::setHomeCategory,
                            onPlayRandom = onPlayRandom,
                        )
                        TAB_EXPLORE -> selectedMoodGenre?.let { category ->
                            MoodGenrePlaylistsScreen(
                                title = category.title,
                                state = moodGenreShelves,
                                listState = moodGenreListState,
                                onItemClick = { item ->
                                    when {
                                        item.videoId != null -> {
                                            val song = Song(
                                                videoId = item.videoId,
                                                title = item.title,
                                                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                                durationText = InnertubeParser.durationFromSubtitle(item.subtitle),
                                                thumbnailUrl = item.thumbnailUrl,
                                                isExplicit = item.isExplicit,
                                            )
                                            playRadio(song)
                                        }
                                        item.browseId != null -> viewModel.openDetail(
                                            browseId = item.browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                        )
                                    }
                                },
                                onRetry = { viewModel.openMoodGenre(category) },
                                contentPadding = listPadding,
                            )
                        } ?: ExploreScreen(
                            state = exploreState,
                            listState = exploreListState,
                            onCategoryClick = viewModel::openMoodGenre,
                            onRetry = viewModel::loadExplore,
                            refreshing = MainViewModel.Feed.EXPLORE in refreshing,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.EXPLORE) },
                            pullState = explorePull,
                            contentPadding = listPadding,
                        )
                        TAB_SEARCH -> SearchScreen(
                            topEndAction = {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1A1C24).copy(alpha = 0.88f), CircleShape)
                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TopBarAccountButton(
                                        account = account,
                                        onClick = { showSettings = true },
                                    )
                                }
                            },
                            query = query,
                            onQueryChange = viewModel::onQueryChange,
                            filter = filter,
                            onFilterChange = viewModel::onFilterChange,
                            results = results,
                            listState = searchListState,
                            focusTrigger = searchFocusTrigger,
                            // Search hits are alternatives to each other, not a running
                            // order — play the one tapped and build a station from it.
                            onSongClick = { songs, index ->
                                songs.getOrNull(index)?.let {
                                    // Acting on a hit is what makes the query worth
                                    // keeping — see MainViewModel.recordSearch.
                                    viewModel.recordSearch()
                                    playRadio(it)
                                }
                            },
                            onSongLongPress = openSongMenu,
                            onSongSwipe = onSongSwipe,
                            onPlayNext = { song ->
                                if (song.videoId.isBlank()) {
                                    Toast.makeText(context, "Track unavailable", Toast.LENGTH_SHORT).show()
                                } else if (controller?.currentMediaItem?.mediaId == song.videoId) {
                                    Toast.makeText(context, "Already playing · ${song.title}", Toast.LENGTH_SHORT).show()
                                } else {
                                    playNext(song)
                                    Toast.makeText(context, "Playing next · ${song.title}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onAddToQueue = { song ->
                                if (song.videoId.isBlank()) {
                                    Toast.makeText(context, "Track unavailable", Toast.LENGTH_SHORT).show()
                                } else if (controller?.currentMediaItem?.mediaId == song.videoId) {
                                    Toast.makeText(context, "Already playing · ${song.title}", Toast.LENGTH_SHORT).show()
                                } else {
                                    addToQueue(song)
                                    Toast.makeText(context, "Added to queue · ${song.title}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onAddToPlaylist = { song ->
                                if (song.videoId.isBlank()) {
                                    Toast.makeText(context, "Track unavailable", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.loadPlaylists()
                                    playlistTarget = song
                                }
                            },
                            onBrowseClick = { item ->
                                viewModel.recordSearch()
                                viewModel.openDetail(
                                    browseId = item.browseId,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    type = item.type,
                                )
                            },
                            onBrowseLongPress = { item ->
                                // A search row does say what it is, so its own type is
                                // better than what the browse id can be read to mean.
                                if (item.type != BrowseType.ARTIST) {
                                    browseActions = BrowseTarget(
                                        browseId = item.browseId,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        type = item.type,
                                        downloadId = downloadIdFor(item.browseId),
                                    )
                                }
                            },
                            history = searchHistory,
                            suggestions = searchSuggestions,
                            onSubmit = viewModel::submitSearch,
                            // A suggestion and a recent search are the same act — a
                            // term picked out of a list rather than typed — so they run
                            // through the same path and both land in the history.
                            onSuggestionClick = viewModel::searchFor,
                            onHistoryClick = viewModel::searchFor,
                            onHistoryRemove = viewModel::removeSearch,
                            onHistoryClear = viewModel::clearSearchHistory,
                            contentPadding = listPadding,
                        )
                        else -> LibraryScreen(
                            signedIn = signedIn,
                            state = libraryState,
                            listState = libraryListState,
                            onShelfItemClick = onLibraryItemClick,
                            // Every shelf here has a menu behind it now — the account's
                            // own playlists get rename and delete on top of what a saved
                            // album or a Liked Music card gets. Holding an artist still
                            // does nothing; see [onBrowseLongPress].
                            onShelfItemLongPress = onBrowseLongPress,
                            onNewPlaylist = { creatingPlaylist = true },
                            onImportPlaylist = { source ->
                                importPlaylistSource = source
                                showImportPlaylist = true
                            },
                            onExportPlaylist = { showExportLibraryPlaylist = true },
                            onShowAll = { shelf -> libraryShowAll = shelf },
                            replayCard = replayCards.firstOrNull(),
                            onOpenReplay = { showReplay = true },
                            onSignIn = {},
                            onRetry = viewModel::loadLibrary,
                            refreshing = MainViewModel.Feed.LIBRARY in refreshing,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.LIBRARY) },
                            pullState = libraryPull,
                            contentPadding = listPadding,
                            downloadedPlaylists = downloadedPlaylists,
                        )
                    }
                }

                // Every top bar is a fade rather than a pane — see [TopFadeBlur].
                // Drawn before the bar so the bar's own content sits on top of it.
                val isSearchTab = selectedTab == TAB_SEARCH && detail == null && !showSettings &&
                    !showAccountScrobbling && !showSources && !showAppearanceSettings &&
                    settingsSubScreenTitle == null && !showDiscord && !showHistory &&
                    libraryShowAll == null && !showReplay
                val isDetailVisible = detail != null && !isLocalDetail && !showSettings &&
                    !showAccountScrobbling && !showSources && !showReplay
                if (!isSearchTab) {
                    val isTopScrolled = when {
                        showSettings || showAccountScrobbling || showSources || showAppearanceSettings ||
                            settingsSubScreenTitle != null || showDiscord || showHistory ||
                            (libraryShowAll != null && detail == null) -> true
                        // The page leads with its own large "Replay", so the bar
                        // stays out of the way until that has been scrolled off.
                        showReplay -> replayScrolled
                        detail != null -> detailScrolled
                        selectedTab == TAB_SEARCH -> false
                        else -> scrolled
                    }

                    val isSubScreen = showSettings || showAccountScrobbling || showSources || showAppearanceSettings ||
                        settingsSubScreenTitle != null || showDiscord || showHistory ||
                        (libraryShowAll != null && detail == null) || detail != null || showReplay ||
                        (selectedTab == TAB_EXPLORE && selectedMoodGenre != null)
                    val shouldShowTopBar = isTopBarVisible || isSubScreen

                    val topBarSlideAnim = remember { androidx.compose.animation.core.Animatable(if (shouldShowTopBar) 0f else -1f) }
                    LaunchedEffect(shouldShowTopBar) {
                        topBarSlideAnim.animateTo(
                            targetValue = if (shouldShowTopBar) 0f else -1f,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        )
                    }
                    val topBarHideDistancePx = with(LocalDensity.current) { (topBarHeight() + 16.dp).toPx() }

                    TopFadeBlur(
                        hazeState = hazeState,
                        // Replay paints its own full-bleed black backdrop up under the
                        // status bar, exactly as a release page's artwork does.
                        pageColor = when {
                            showReplay -> Color.Black
                            isDetailVisible -> detailPalette.wash
                            selectedTab == TAB_HOME && !isSubScreen -> Color.Transparent
                            else -> MaterialTheme.colorScheme.background
                        },
                        scrimColor = when {
                            showReplay -> Color.Black
                            isDetailVisible -> detailPalette.background
                            selectedTab == TAB_HOME && !isSubScreen -> Color.Transparent
                            else -> MaterialTheme.colorScheme.background
                        },
                        scrolled = isTopScrolled,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                val fraction = topBarSlideAnim.value
                                translationY = topBarHideDistancePx * fraction
                                alpha = (1f + fraction).coerceIn(0f, 1f)
                            },
                    )

                    if (detail?.browseId != "local:cached" && !detail?.browseId.isDeviceFolder()) {
                    FrostedTopBar(
                        isHome = selectedTab == TAB_HOME && !isSubScreen,
                        title = when {
                            showDiscord -> "Discord"
                            showHistory -> "History"
                            libraryShowAll != null && detail == null -> libraryShowAll?.title.orEmpty()
                            showAccountScrobbling -> "Account & scrobbling"
                            showSources -> "Sources & Modules"
                            showAppearanceSettings -> stringResource(R.string.appearance)
                            settingsSubScreenTitle != null -> settingsSubScreenTitle.orEmpty()
                            showSettings -> "Settings"
                            showReplay -> "Replay"
                            detail != null -> detail.title
                            selectedTab == TAB_SEARCH -> ""
                            selectedTab == TAB_LIBRARY -> stringResource(R.string.library)
                            selectedTab == TAB_EXPLORE -> if (selectedMoodGenre != null) "" else stringResource(R.string.explore)
                            else -> tabs[selectedTab].let {
                                if (it.label == "Play") "Listen Now" else it.label
                            }
                        },
                        scrolled = isTopScrolled,
                        refreshing = currentFeed != null && currentFeed in refreshing,
                        pullFraction = { currentPull?.distanceFraction ?: 0f },
                    onBack = when {
                        showDiscord -> ({ showDiscord = false })
                        showHistory -> ({ showHistory = false })
                        libraryShowAll != null && detail == null -> ({ libraryShowAll = null })
                        showAccountScrobbling -> ({
                            showAccountScrobbling = false
                            if (accountScrobblingFromListenTogether) {
                                accountScrobblingFromListenTogether = false
                                showListenTogether = true
                            }
                        })
                        showSources -> ({ showSources = false })
                        showAppearanceSettings -> ({ showAppearanceSettings = false })
                        settingsSubScreenOnBack != null -> settingsSubScreenOnBack
                        showSettings -> ({ showSettings = false })
                        showReplay -> ({ showReplay = false })
                        detail != null -> ({ viewModel.closeDetail(); Unit })
                        selectedTab == TAB_EXPLORE && selectedMoodGenre != null -> ({ viewModel.closeMoodGenre(); Unit })
                        else -> null
                    },
                    onLanguageClick = { showAppLanguage = true },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            val fraction = topBarSlideAnim.value
                            translationY = topBarHideDistancePx * fraction
                            alpha = (1f + fraction).coerceIn(0f, 1f)
                        },
                    actions = {
                        // Only worth surfacing where there's room for it and it won't
                        // be mistaken for a per-page action — Home, at rest.
                        if (!showSettings && !showAccountScrobbling && !showSources && !showAppearanceSettings && settingsSubScreenTitle == null && detail == null && selectedTab == TAB_HOME) {
                            updateNotice?.let { update ->
                                IconButton(onClick = { showUpdateDialog = true }) {
                                    Icon(
                                        Icons.Rounded.SystemUpdate,
                                        contentDescription = "Update available: v${update.version}",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (!showSettings && !showAccountScrobbling && !showSources && !showAppearanceSettings && settingsSubScreenTitle == null) {
                            // Left of the account photo, and only there while
                            // there is a batch to report on — see
                            // [TopBarDownloadButton], which decides that for
                            // itself rather than being told.
                            TopBarDownloadButton(onClick = { showDownloadManager = true })
                            val pillShape = RoundedCornerShape(percent = 50)
                            val pillModifier = Modifier
                                .height(44.dp)
                                .clip(pillShape)
                                .then(
                                    if (reduceDynamicBlur) {
                                        Modifier
                                            .background(Color.Black.copy(alpha = 0.85f), pillShape)
                                            .border(0.75.dp, Color.White.copy(alpha = 0.08f), pillShape)
                                    } else if (com.music.dhvani.ui.components.LocalLiquidGlassEnabled.current &&
                                        com.music.dhvani.ui.components.isGlassSupported()
                                    ) {
                                        Modifier.liquidGlass(shape = pillShape)
                                    } else {
                                        Modifier
                                            .hazeEffect(
                                                state = hazeState,
                                                style = dev.chrisbanes.haze.materials.HazeMaterials.thin(
                                                    Color(0xFF161922).copy(alpha = 0.55f),
                                                ),
                                            )
                                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), pillShape)
                                    },
                                )
                                .padding(horizontal = 6.dp)
                            if (detail != null) {
                                val shareContext = LocalContext.current
                                val isArtistDetail = detail.browseId.startsWith("UC")
                                Row(
                                    modifier = pillModifier,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            val url = if (isArtistDetail) {
                                                "https://music.youtube.com/channel/${detail.browseId}"
                                            } else {
                                                "https://music.youtube.com/playlist?list=${detail.browseId.removePrefix("VL")}"
                                            }
                                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(android.content.Intent.EXTRA_TEXT, url)
                                            }
                                            shareContext.startActivity(android.content.Intent.createChooser(intent, "Share"))
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_share_ios),
                                            contentDescription = "Share",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TopBarAccountButton(
                                        account = account,
                                        onClick = { showSettings = true },
                                    )
                                }
                            } else if (selectedTab == TAB_HOME && !showHistory && !showReplay && !showDiscord && !showListenTogether && libraryShowAll == null && selectedMoodGenre == null) {
                                val currentRoomState by listenTogetherManager.roomState.collectAsStateWithLifecycle()
                                Row(
                                    modifier = pillModifier,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val ltInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                    val ltPressed by ltInteraction.collectIsPressedAsState()
                                    val ltScale by animateFloatAsState(
                                        targetValue = if (ltPressed) 0.85f else 1f,
                                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f),
                                        label = "ltScale",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .graphicsLayer {
                                                scaleX = ltScale
                                                scaleY = ltScale
                                            }
                                            .clickable(
                                                interactionSource = ltInteraction,
                                                indication = null,
                                                onClick = { showListenTogether = true },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(contentAlignment = Alignment.TopEnd) {
                                            Icon(
                                                androidx.compose.material.icons.Icons.Rounded.Group,
                                                contentDescription = "Listen Together",
                                                tint = if (currentRoomState != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            if (currentRoomState != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF4CAF50))
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    val historyInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                    val historyPressed by historyInteraction.collectIsPressedAsState()
                                    val historyScale by animateFloatAsState(
                                        targetValue = if (historyPressed) 0.85f else 1f,
                                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f),
                                        label = "historyScale",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .graphicsLayer {
                                                scaleX = historyScale
                                                scaleY = historyScale
                                            }
                                            .clickable(
                                                interactionSource = historyInteraction,
                                                indication = null,
                                                onClick = {
                                                    showHistory = true
                                                    viewModel.loadHistory()
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.History,
                                            contentDescription = "History",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    TopBarAccountButton(
                                        account = account,
                                        onClick = { showSettings = true },
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (com.music.dhvani.ui.components.isGlassSupported()) {
                                                Modifier.liquidGlass(shape = CircleShape)
                                            } else {
                                                Modifier
                                                    .background(Color(0xFF1A1C24).copy(alpha = 0.88f), CircleShape)
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TopBarAccountButton(
                                        account = account,
                                        onClick = { showSettings = true },
                                    )
                                }
                            }
                        }
                    },
                )
                }
            }

                val hideBottomBar = showDiscord

                // Drawn before the bars so their own glass reads on top of it.
                if (!hideBottomBar || (player.song != null && !playerDocked)) {
                    BottomFadeScrim(
                        withMiniPlayer = player.song != null && !playerDocked,
                        // Not the wash: by the foot of the screen the page has finished
                        // easing out of it and into this, so this is what is actually
                        // under the tab bar.
                        pageColor = if (isDetailVisible) detailPalette.background else MaterialTheme.colorScheme.background,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                val isSettingsOpen = showSettings || showAppearanceSettings || showSources || showAccountScrobbling
                val isOverlayOpen = detail != null || isSettingsOpen || showHistory || showDiscord || showListenTogether || showReplay

                val onTabSelected: (Int) -> Unit = onTabSelected@{ index ->
                    // Only re-tapping the search tab while already on the root search page focuses the input field or clears query
                    if (index == TAB_SEARCH) {
                        if (selectedTab == TAB_SEARCH && !isOverlayOpen) {
                            searchFocusTrigger++
                            if (query.isNotEmpty()) {
                                viewModel.onQueryChange("")
                            }
                            return@onTabSelected
                        }
                    } else {
                        searchFocusTrigger = 0
                    }
                    viewModel.clearDetail()
                    showSettings = false
                    showAppearanceSettings = false
                    showSources = false
                    showAccountScrobbling = false
                    accountScrobblingFromListenTogether = false
                    showDiscord = false
                    showListenTogether = false
                    showReplay = false
                    showHistory = false
                    libraryShowAll = null
                    selectedTab = index
                }

                val effectiveTabIndex = if (isSettingsOpen) -1 else selectedTab

                if (glassActive && !hideBottomBar) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.music.dhvani.ui.player.LocalMiniPlayerPull provides playerSheetMotion,
                        com.music.dhvani.ui.player.LocalPlayerDock provides playerDock,
                    ) {
                        GlassNavBar(
                            tabs = tabs,
                            selectedIndex = effectiveTabIndex,
                            onTabSelected = onTabSelected,
                            scrollConnection = navBarScroll,
                            song = player.song?.takeUnless { playerDocked },
                            isPlaying = player.isPlaying,
                            isLoading = player.isLoading,
                            onPlayPause = {
                                controller?.let { if (it.isPlaying) it.pause() else it.play() }
                            },
                            onNext = { controller?.seekToNextMediaItem() },
                            onPrevious = { controller?.seekToPrevious() },
                            onExpand = { playerSheetMotion.open() },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val pos = playerSheetMotion.position()
                                    val h = playerDock.sheetTravel.takeIf { it > 0f } ?: 1f
                                    val openF = if (!pos.isNaN() && showNowPlaying) (1f - (pos / h)).coerceIn(0f, 1f) else 0f
                                    alpha = (1f - openF * 2.5f).coerceIn(0f, 1f)
                                },
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        player.song?.takeUnless { playerDocked }?.let { song ->
                            MiniPlayer(
                                song = song,
                                isPlaying = player.isPlaying,
                                isLoading = player.isLoading,
                                hazeState = hazeState,
                                onPlayPause = {
                                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                                },
                                onNext = { controller?.seekToNextMediaItem() },
                                onPrevious = { controller?.seekToPrevious() },
                                onExpand = { showNowPlaying = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (hideBottomBar) Modifier
                                            .navigationBarsPadding()
                                            .padding(bottom = 12.dp)
                                        else Modifier
                                    ),
                                position = player.position,
                                durationMs = player.durationMs,
                            )
                        }
                        AnimatedVisibility(
                            visible = !hideBottomBar,
                            enter = slideInVertically(tween(durationMillis = 280)) { it } + fadeIn(tween(durationMillis = 200)),
                            exit = slideOutVertically(tween(durationMillis = 240)) { it } + fadeOut(tween(durationMillis = 180)),
                        ) {
                            FloatingBottomBar(
                                tabs = tabs,
                                selectedIndex = effectiveTabIndex,
                                hazeState = hazeState,
                                onTabSelected = onTabSelected,
                            )
                        }
                    }
                }

                // Floating Quick Shuffle Button (Positioned at bottom-right right above Mini Player)
                val showFloatingShuffle = showPlayRandomButton &&
                    selectedTab == TAB_HOME &&
                    !showNowPlaying &&
                    detail == null &&
                    !showSettings &&
                    !showAppearanceSettings &&
                    !showSources &&
                    !showAccountScrobbling &&
                    !showHistory &&
                    !showDiscord &&
                    !showReplay
                androidx.compose.animation.AnimatedVisibility(
                    visible = showFloatingShuffle && isTopBarVisible,
                    enter = scaleIn(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 2 },
                    exit = scaleOut(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(
                            end = 18.dp,
                            bottom = if (player.song != null && !playerDocked) 152.dp else 84.dp,
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(
                                elevation = 12.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.6f),
                                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            )
                            .clip(CircleShape)
                            .background(Color(0xE614161C)) // Frosted Obsidian Glass
                            .border(
                                width = 1.8.dp,
                                brush = Brush.sweepGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
                                        MaterialTheme.colorScheme.primary,
                                    ),
                                ),
                                shape = CircleShape,
                            )
                            .clickable { onPlayRandom() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DhvaniIcons.Shuffle,
                            contentDescription = "Quick Shuffle",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // The player, open for as long as the app is. There is no way to
            // put it away and nothing to put it away for — the pane is its
            // own space rather than something borrowed from the page.
            if (playerDocked) {
                DockedPlayer(
                    song = playerSong,
                    width = dockedPlayerWidth(windowWidth),
                    content = { current -> nowPlaying(current, true) },
                )
            }
        }

        // ---- Now Playing ----
        // Only raised where it isn't already open beside the page.
        if (!playerDocked && showNowPlaying && !showAmbientCinemaMode && playerSong != null) {
            androidx.activity.compose.BackHandler {
                playerSheetMotion.close()
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { playerSheetMotion.onSheetGone() }
            }
            val screenHeightPx = LocalContext.current.resources.displayMetrics.heightPixels.toFloat()
            val sheetOpenFraction: () -> Float = {
                val pos = playerSheetMotion.position()
                if (!pos.isNaN() && screenHeightPx > 0f) {
                    (1f - (pos / screenHeightPx)).coerceIn(0f, 1f)
                } else {
                    1f
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        playerDock.sheetTravel = size.height.toFloat()
                        playerSheetMotion.laidOut = true
                    }
                    .pointerInput(playerSheetMotion) {
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                playerSheetMotion.dragDown(dragAmount)
                            },
                            onDragEnd = {
                                playerSheetMotion.release(tracker.calculateVelocity().y)
                            },
                            onDragCancel = {
                                playerSheetMotion.release(0f)
                            },
                        )
                    }
                    .graphicsLayer {
                        val f = sheetOpenFraction()
                        alpha = f
                        val s = 0.94f + 0.06f * f
                        scaleX = s
                        scaleY = s
                    },
            ) {
                playerDock.sheetOffset = { playerSheetMotion.position() }
                androidx.compose.runtime.CompositionLocalProvider(
                    com.music.dhvani.ui.player.LocalSheetFraction provides sheetOpenFraction(),
                    com.music.dhvani.ui.player.LocalPlayerDock provides playerDock,
                ) {
                    nowPlaying(playerSong, false)
                }
            }
        }

        // ---- Replay stories ----
        // Mounted out here rather than inside the pane above, because a story
        // covers the window: on a tablet the page is only the left half of the
        // row, and a story laid out inside it would run alongside the player
        // instead of over it.
        replayStory?.let { start ->
            replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                ReplayStories(
                    summary = summary,
                    start = start,
                    onClose = { replayStory = null },
                    onShare = { card ->
                        replaySharePage = card
                        showReplayShare = true
                    },
                    paused = showReplayShare,
                )
            }
        }

        com.music.dhvani.ui.replay.year.ReplayYearHost(
            year = replayYear,
            open = yearStoryOpen,
            onClose = { yearStoryOpen = false },
        )

        // ---- Share the Replay ----
        if (showReplayShare) {
            replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                ModalBottomSheet(
                    onDismissRequest = { showReplayShare = false },
                    // Straight to full height. The sheet is a picture and two
                    // buttons, and half-open it showed the picture with both
                    // buttons below the fold — a sheet whose only two controls
                    // need a drag to reach.
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    ReplayShareSheet(
                        summary = summary,
                        holder = account?.name.orEmpty(),
                        memberSince = replay.memberSince,
                        page = replaySharePage,
                        onDismiss = { showReplayShare = false },
                    )
                }
            }
        }

        // ---- Album / playlist detail ----
        // ---- Long-press track actions ----
        songActions?.let { song ->
            // Set by whoever opened it — see [menuFromPlayer]. It cannot be
            // read off the player's own visibility any more, because on a
            // tablet the player is visible whatever the menu was opened from.
            val fromPlayer = menuFromPlayer
            val share: () -> Unit = {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.videoId}")
                }
                context.startActivity(Intent.createChooser(sendIntent, song.title))
                songActions = null
            }
            val shareLyrics: () -> Unit = {
                val targetSong = song
                songActions = null
                val curLines = if (player.song?.videoId == targetSong.videoId && !lyrics.isNullOrEmpty()) {
                    lyrics
                } else {
                    com.music.dhvani.data.lyrics.LyricsRepository.getCached(targetSong.videoId)?.lines
                }
                if (!curLines.isNullOrEmpty()) {
                    shareLyricsTarget = targetSong to curLines
                } else {
                    Toast.makeText(context, "Fetching lyrics for sharing...", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val result = com.music.dhvani.data.lyrics.LyricsRepository.lyrics(
                            videoId = targetSong.videoId,
                            title = targetSong.title,
                            artist = targetSong.artist,
                            durationMs = if (player.song?.videoId == targetSong.videoId && player.durationMs > 0L) player.durationMs else targetSong.durationMillis(),
                            album = targetSong.albumName,
                        )
                        val fetchedLines = result?.lines
                        if (!fetchedLines.isNullOrEmpty()) {
                            shareLyricsTarget = targetSong to fetchedLines
                        } else {
                            Toast.makeText(context, "No lyrics available for this song", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            // Navigating has to take the player down with the sheet, or the
            // page it opens lands behind a still-covering player.
            // The track's cover stands in for an album's, but never for an
            // artist's picture — that page loads its own.
            val openPage: (String, String, String, BrowseType) -> Unit = { id, title, sub, type ->
                songActions = null
                showNowPlaying = false
                val art = song.thumbnailUrl.takeUnless { type == BrowseType.ARTIST }
                viewModel.openDetail(id, title, sub, art, type)
            }
            // The library toggle needs tokens only YouTube can mint, and the
            // rating it comes back with is more authoritative than anything
            // the library feed knew — so the menu asks as it opens.
            LaunchedEffect(song.videoId) { viewModel.loadSongMenu(song.videoId) }
            // "Remove from this playlist" is only a sentence on a playlist
            // page the account can actually edit, and only for a row that
            // carries the per-entry id a removal is expressed in.
            val editable = viewModel.editablePlaylist(detail?.browseId)
                ?.takeIf { !fromPlayer && song.setVideoId != null }

            val isCurrentPlayingTrack = fromPlayer ||
                (player.song?.videoId == song.videoId) ||
                (controller?.currentMediaItem?.mediaId == song.videoId)

            ModalBottomSheet(
                onDismissRequest = { songActions = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                // The sheet paints itself in the track's own colours, corners
                // and drag handle included — see SongActionsSheet.
                containerColor = Color.Transparent,
                dragHandle = null,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = { songActions = null },
                        ),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                SongActionsSheet(
                    song = song,
                    signedIn = signedIn,
                    likeStatus = likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT,
                    onStartRadio = {
                        songActions = null
                        playRadio(song)
                    },
                    onPlayNext = if (!fromPlayer || !isCurrentPlayingTrack) {
                        {
                            playNext(song)
                            songActions = null
                            Toast.makeText(context, "Playing next · ${song.title}", Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                    onAddToQueue = if (!fromPlayer || !isCurrentPlayingTrack) {
                        {
                            addToQueue(song)
                            songActions = null
                            Toast.makeText(context, "Added to queue · ${song.title}", Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                    // Stays open: the row it replaces itself with is the
                    // progress, and closing the sheet would hide the only
                    // answer to "did that work?".
                    onDownload = { downloadSong(song) },
                    onToggleLike = if (fromPlayer) {
                        { viewModel.toggleLike(song.videoId, song) }
                    } else null,
                    onToggleDislike = null,
                    onDislikeAndSkip = null,
                    onAddToPlaylist = {
                        songActions = null
                        viewModel.loadPlaylists()
                        playlistTarget = song
                    },
                    onRemoveFromPlaylist = editable?.let {
                        {
                            songActions = null
                            viewModel.removeFromPlaylist(it.browseId, song)
                        }
                    },
                    onOpenAlbum = { id ->
                        openPage(
                            id,
                            song.albumName ?: song.title,
                            song.artist,
                            BrowseType.ALBUM,
                        )
                    },
                    onOpenArtist = { id ->
                        openPage(id, song.artist, "Artist", BrowseType.ARTIST)
                    },
                    // Only the player's copy of a track is ever missing these
                    // and backfilling — a row opened from a list already has
                    // whatever ids it's ever going to have.
                    resolvingLinks = fromPlayer && linksLoading,
                    showSleepTimer = fromPlayer,
                    onOpenAudioQuality = if (fromPlayer && song.localUri == null) {
                        {
                            songActions = null
                            showAudioQualitySheet = true
                        }
                    } else null,
                    onOpenVersions = if (fromPlayer && song.localUri == null) {
                        {
                            val target = song
                            songActions = null
                            versionTarget = target
                            viewModel.loadSongVersions(target)
                        }
                    } else null,
                    onOpenEqualizer = if (fromPlayer) {
                        {
                            songActions = null
                            showEqualizerSheet = true
                        }
                    } else null,
                    onOpenAutomixOverview = if (fromPlayer) {
                        {
                            songActions = null
                            com.music.dhvani.ui.player.MixViewRequest.open = true
                        }
                    } else null,
                    onOpenAudioEffects = if (fromPlayer) {
                        {
                            songActions = null
                            showAudioEffectsSheet = true
                        }
                    } else null,
                    onOpenLyricsOffset = if (fromPlayer) {
                        {
                            songActions = null
                            showLyricsOffsetSheet = true
                        }
                    } else null,
                    lyricsOffsetMs = com.music.dhvani.data.settings.AppSettings.getLyricsOffset(song.videoId),
                    onEnterAmbientCinemaMode = if (fromPlayer) {
                        {
                            songActions = null
                            showNowPlaying = false
                            showAmbientCinemaMode = true
                        }
                    } else null,
                    onSetAsRingtone = if (fromPlayer) {
                        {
                            val target = song
                            songActions = null
                            ringtoneInitialPos = if (player.song?.videoId == target.videoId) {
                                (controller?.currentPosition ?: 0L).coerceAtLeast(0L)
                            } else 0L
                            wasPlayingBeforeRingtone = controller?.isPlaying == true
                            controller?.pause()
                            ringtoneTarget = target
                        }
                    } else null,
                    // Hidden outright when there's no real YouTube id behind
                    // this row to build a link from — SongActionsSheet already
                    // drops it for a local file via `isOffline`, this catches
                    // the rest.
                    onShare = share.takeIf { song.videoId.isNotBlank() },
                    onShareLyrics = shareLyrics.takeIf { song.videoId.isNotBlank() },
                    onCopyLog = if (fromPlayer) {
                        {
                            songActions = null
                            scope.launch {
                                val text = TrackLog.forTrack(song, NerdStats.current.value)
                                clipboard.setText(AnnotatedString(text))
                                // The line count, not just "copied": it is the
                                // one thing the system's own paste confirmation
                                // doesn't say, and an empty log is a real
                                // outcome worth seeing rather than a silent one.
                                Toast.makeText(
                                    context,
                                    "Log copied · ${text.lineSequence().count()} lines",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    } else {
                        null
                    },
                    onOpenDetails = {
                        detailsSong = song
                        songActions = null
                        showSongDetails = true
                    },
                )
                }
            }
        }

        shareLyricsTarget?.let { (targetSong, lines) ->
            LyricsShareCardSheet(
                song = targetSong,
                lines = lines,
                onDismiss = { shareLyricsTarget = null },
            )
        }

        // ---- Other versions & languages ----
        versionTarget?.let { targetSong ->
            ModalBottomSheet(
                onDismissRequest = {
                    versionTarget = null
                    viewModel.clearSongVersions()
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color.Transparent,
                dragHandle = null,
            ) {
                SongVersionsSheet(
                    song = targetSong,
                    versions = songVersions,
                    isLoading = songVersionsLoading,
                    onSelectVersion = { selectedSong ->
                        versionTarget = null
                        viewModel.clearSongVersions()
                        if (selectedSong.videoId != targetSong.videoId) {
                            val currentPlaying = player.song
                            val c = controller
                            if (c != null && (currentPlaying?.videoId == targetSong.videoId || currentPlaying?.title.equals(targetSong.title, ignoreCase = true))) {
                                c.changeAudioTrack(selectedSong)
                            } else {
                                val currentPos = c?.currentPosition ?: 0L
                                val wasPlaying = c?.isPlaying == true
                                val idx = c?.currentMediaItemIndex ?: -1
                                if (c != null && idx in 0 until c.mediaItemCount) {
                                    c.replaceMediaItem(idx, selectedSong.toMediaItem())
                                    if (currentPos > 0L) {
                                        c.seekTo(idx, currentPos)
                                    }
                                    if (wasPlaying) c.play()
                                } else {
                                    playRadio(selectedSong)
                                }
                            }
                        }
                    },
                    onDismiss = {
                        versionTarget = null
                        viewModel.clearSongVersions()
                    },
                )
            }
        }

        // ---- Download manager ----
        // The batch view of what the top-bar indicator is counting. Dismissing
        // it is what marks the batch seen, and marking it on the way *out*
        // rather than on the way in is deliberate: it is the outcome the user is
        // signing off on, and while the sheet is up there may not be one yet.
        if (showDownloadManager) {
            val closeDownloadManager = {
                showDownloadManager = false
                DownloadSession.markSeen()
            }
            BackHandler(onBack = closeDownloadManager)
            ModalBottomSheet(
                onDismissRequest = closeDownloadManager,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                DownloadManagerSheet(onDismiss = closeDownloadManager)
            }
        }

        if (showEqualizerSheet) {
            EqualizerSheet(onDismiss = { showEqualizerSheet = false })
        }

        if (showAudioEffectsSheet) {
            com.music.dhvani.ui.player.AudioEffectsSheet(
                song = player.song,
                onDismiss = { showAudioEffectsSheet = false },
            )
        }

        if (showLyricsOffsetSheet) {
            val offsetSong = player.song
            if (offsetSong != null) {
                com.music.dhvani.ui.player.LyricsOffsetSheet(
                    song = offsetSong,
                    currentOffsetMs = com.music.dhvani.data.settings.AppSettings.getLyricsOffset(offsetSong.videoId),
                    onOffsetChanged = { /* updated directly in AppSettings */ },
                    onDismiss = { showLyricsOffsetSheet = false },
                )
            }
        }

        ringtoneTarget?.let { s ->
            com.music.dhvani.ui.components.RingtoneTrimmerSheet(
                song = s,
                initialPositionMs = ringtoneInitialPos,
                onPauseMainPlayer = { controller?.pause() },
                onDismiss = {
                    ringtoneTarget = null
                    ringtoneInitialPos = 0L
                    if (wasPlayingBeforeRingtone) {
                        controller?.play()
                        wasPlayingBeforeRingtone = false
                    }
                },
            )
        }



        var pendingLosslessOption by remember { mutableStateOf<com.music.dhvani.ui.player.PlaybackSourceOption?>(null) }
        var pendingHighOption by remember { mutableStateOf<com.music.dhvani.ui.player.PlaybackSourceOption?>(null) }

        if (showAudioQualitySheet) {
            val currentNerdStats by com.music.dhvani.data.NerdStats.current.collectAsStateWithLifecycle()
            val preferredSource by com.music.dhvani.data.settings.AppSettings.preferredPlaybackSource.collectAsStateWithLifecycle()
            val sourceConfigs by com.music.dhvani.data.sources.SourceRegistry.configs.collectAsStateWithLifecycle()

            com.music.dhvani.ui.player.AudioQualityPickerSheet(
                song = player.song,
                nerdStats = currentNerdStats,
                preferredSource = preferredSource,
                sourceConfigs = sourceConfigs,
                onSelectSource = { option ->
                    showAudioQualitySheet = false
                    val s = player.song
                    if (s != null) {
                        when {
                            option.id == "YOUTUBE" -> {
                                com.music.dhvani.playback.OriginalVersion.pin(s.videoId)
                                com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource("YOUTUBE")
                                controller?.swapQuality("YOUTUBE")
                            }
                            option.id == "JIOSAAVN" -> {
                                if (com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality == com.music.dhvani.data.settings.AudioQuality.LOW) {
                                    pendingHighOption = option
                                } else {
                                    com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                    com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource("JIOSAAVN")
                                    controller?.swapQuality("JIOSAAVN")
                                }
                            }
                            option.isLossless || option.id == "LOSSLESS" || option.sourceConfig?.kind?.canServeLossless == true -> {
                                if (com.music.dhvani.data.settings.AppSettings.autoLosslessByOutput.value &&
                                    !com.music.dhvani.data.settings.AppSettings.isOutputHiResCapable.value
                                ) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Needs a lossless output · connect a Dolby, Wired, or Bluetooth device",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                } else if (com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality == com.music.dhvani.data.settings.AudioQuality.LOSSLESS) {
                                    com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                    com.music.dhvani.playback.StreamChoice.allowSubstitutes(s.videoId)
                                    com.music.dhvani.playback.QualityUpgrade.allowUpgrades(s.videoId)
                                    com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource(option.id)
                                    option.sourceConfig?.let { cfg ->
                                        if (!cfg.enabled) com.music.dhvani.data.sources.SourceRegistry.setEnabled(cfg.id, true)
                                    }
                                    controller?.swapQuality(option.id)
                                } else {
                                    pendingLosslessOption = option
                                }
                            }
                            else -> {
                                com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource(option.id)
                                controller?.swapQuality(option.id)
                            }
                        }
                    }
                },
                onConfigureSources = {
                    showAudioQualitySheet = false
                    showSources = true
                },
                onDismiss = { showAudioQualitySheet = false },
            )
        }

        pendingHighOption?.let { option ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingHighOption = null },
                title = { androidx.compose.material3.Text("Upgrade to High Quality?") },
                text = {
                    androidx.compose.material3.Text(
                        "Your current audio quality is set to Low. Streaming High Quality (320 kbps) from ${option.title} uses more data (~77 MB/hr).",
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val s = player.song
                            if (s != null) {
                                com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource(option.id)
                                com.music.dhvani.data.settings.AppSettings.setAudioQualityWifi(com.music.dhvani.data.settings.AudioQuality.HIGH)
                                com.music.dhvani.data.settings.AppSettings.setAudioQualityCellular(com.music.dhvani.data.settings.AudioQuality.HIGH)
                                controller?.swapQuality(option.id)
                            }
                            pendingHighOption = null
                        },
                    ) {
                        androidx.compose.material3.Text("Upgrade Always")
                    }
                },
                dismissButton = {
                    androidx.compose.foundation.layout.Row {
                        androidx.compose.material3.TextButton(onClick = { pendingHighOption = null }) {
                            androidx.compose.material3.Text("Cancel")
                        }
                        androidx.compose.material3.TextButton(
                            onClick = {
                                val s = player.song
                                if (s != null) {
                                    com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                    controller?.swapQuality(option.id)
                                }
                                pendingHighOption = null
                            },
                        ) {
                            androidx.compose.material3.Text("This Song Only")
                        }
                    }
                },
            )
        }

        pendingLosslessOption?.let { option ->
            val currentQualityLabel = com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality.label
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingLosslessOption = null },
                title = { androidx.compose.material3.Text("Upgrade to Lossless?") },
                text = {
                    androidx.compose.material3.Text(
                        "Your current audio quality is set to $currentQualityLabel. Streaming Lossless/Hi-Res from ${option.title} uses more data (~350 MB/hr).",
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val s = player.song
                            if (s != null) {
                                com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                com.music.dhvani.playback.StreamChoice.allowSubstitutes(s.videoId)
                                com.music.dhvani.playback.QualityUpgrade.allowUpgrades(s.videoId)
                                com.music.dhvani.data.settings.AppSettings.setPreferredPlaybackSource(option.id)
                                com.music.dhvani.data.settings.AppSettings.setAudioQualityWifi(com.music.dhvani.data.settings.AudioQuality.LOSSLESS)
                                com.music.dhvani.data.settings.AppSettings.setAudioQualityCellular(com.music.dhvani.data.settings.AudioQuality.LOSSLESS)
                                option.sourceConfig?.let { cfg ->
                                    if (!cfg.enabled) com.music.dhvani.data.sources.SourceRegistry.setEnabled(cfg.id, true)
                                }
                                controller?.swapQuality(option.id)
                            }
                            pendingLosslessOption = null
                        },
                    ) {
                        androidx.compose.material3.Text("Upgrade Always")
                    }
                },
                dismissButton = {
                    androidx.compose.foundation.layout.Row {
                        androidx.compose.material3.TextButton(onClick = { pendingLosslessOption = null }) {
                            androidx.compose.material3.Text("Cancel")
                        }
                        androidx.compose.material3.TextButton(
                            onClick = {
                                val s = player.song
                                if (s != null) {
                                    com.music.dhvani.playback.OriginalVersion.unpin(s.videoId)
                                    com.music.dhvani.playback.StreamChoice.allowSubstitutes(s.videoId)
                                    com.music.dhvani.playback.QualityUpgrade.allowUpgrades(s.videoId)
                                    option.sourceConfig?.let { cfg ->
                                        if (!cfg.enabled) com.music.dhvani.data.sources.SourceRegistry.setEnabled(cfg.id, true)
                                    }
                                    controller?.swapQuality(option.id)
                                }
                                pendingLosslessOption = null
                            },
                        ) {
                            androidx.compose.material3.Text("This Song Only")
                        }
                    }
                },
            )
        }



        // ---- Song Details sheet ----
        if (showSongDetails && detailsSong != null) {
            val detailNerdStats by NerdStats.current.collectAsStateWithLifecycle()
            BackHandler { showSongDetails = false }
            ModalBottomSheet(
                onDismissRequest = { showSongDetails = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color.Transparent,
                dragHandle = null,
            ) {
                com.music.dhvani.ui.screens.SongDetailsSheet(
                    song = detailsSong!!,
                    nerdStats = detailNerdStats,
                    volume = controller?.volume ?: 1f,
                )
            }
        }

        // ---- Add to playlist / new playlist ----
        // One sheet for both, because they are one decision: the list of
        // playlists with a way to make another. `creatingPlaylist` opens it
        // straight onto the form, which is what the Library tile means.
        if (playlistTarget != null || creatingPlaylist) {
            val target = playlistTarget
            val dismiss = {
                playlistTarget = null
                creatingPlaylist = false
            }
            ModalBottomSheet(
                onDismissRequest = dismiss,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                PlaylistPickerSheet(
                    playlists = playlists,
                    loading = playlistsLoading,
                    song = target,
                    startCreating = target == null,
                    onPick = { playlist ->
                        target?.let { viewModel.addToPlaylist(playlist, it) }
                        dismiss()
                    },
                    onCreate = { title, privacy ->
                        viewModel.createPlaylist(title, privacy, target)
                        dismiss()
                    },
                    onImport = {
                        dismiss()
                        showImportPlaylist = true
                    },
                    signedIn = signedIn,
                )
            }
        }

        // ---- Album / playlist actions ----
        // Opened by holding a card on any tab, or from the release page's own
        // overflow. What a track's long-press menu is to one song, this is to
        // the whole release — the queue rows above all.
        browseActions?.let { target ->
            // Every row here closes the menu first: the tracks may still have to
            // be fetched, and leaving the sheet up over a request nothing on it
            // reports on reads as a tap that didn't land.
            val act: ((List<Song>) -> Unit) -> () -> Unit = { action ->
                {
                    browseActions = null
                    withBrowseSongs(target, action)
                }
            }
            // Whose playlist this is, asked here rather than carried in by
            // whatever opened the sheet.
            //
            // Only the playlist's own page states it (see
            // InnertubeParser.parsePlaylistOwned), so a card has to send for the
            // answer and the sheet is already up by the time it lands — hence
            // read as state rather than settled once when the target was built.
            // Rename and Delete are absent until the answer says they apply, so
            // the sheet's worst moment is a beat without them on the user's own
            // playlist, rather than offering to delete a stranger's.
            LaunchedEffect(target.browseId) {
                viewModel.resolvePlaylistOwnership(target.browseId)
            }
            // Spelt out here rather than left to MainViewModel.editablePlaylist,
            // which is the same rule over the same two lists: that reads them as
            // plain values, which is right for a click handler and invisible to
            // Compose. Both are read from collected state so this sheet actually
            // recomposes when the answer arrives.
            val ownedPlaylists by viewModel.playlistOwned.collectAsStateWithLifecycle()
            val playlist = target.browseId
                ?.takeIf { signedIn && ownedPlaylists[it] == true }
                ?.let { id -> playlists.firstOrNull { it.browseId == id } }
            val remote = target.browseId?.startsWith("local:") == false
            val pinnedPlaylists by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
            val pinnableId = target.browseId?.takeIf { target.type == BrowseType.PLAYLIST }
            val isCustomLocal = target.browseId?.startsWith("local:custom:") == true
            ModalBottomSheet(
                onDismissRequest = { browseActions = null },
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                BrowseActionsSheet(
                    // The live answer, not the one the target was built with.
                    target = target.copy(playlist = playlist),
                    onPlayNext = act(playSongsNext),
                    onAddToQueue = act(addSongsToQueue),
                    onPlay = act { songs -> play(songs, 0) }.takeIf { target.fromCard },
                    onShuffle = act { songs ->
                        // As on a release page: shuffle goes on before the queue
                        // is built, so it is built shuffled rather than played
                        // out of order.
                        QueueShuffle.enableForNextQueue()
                        play(songs, songs.indices.random())
                    }.takeIf { target.fromCard },
                    onOpen = target.browseId
                        ?.takeIf { target.fromCard }
                        ?.let { id ->
                            {
                                browseActions = null
                                viewModel.openDetail(
                                    browseId = id,
                                    title = target.title,
                                    subtitle = target.subtitle,
                                    thumbnailUrl = target.thumbnailUrl,
                                    type = target.type,
                                )
                            }
                        },
                    // The one place a whole release is asked for, from a card and
                    // from the release's own page alike — its header spends that
                    // spot on the search now. Nothing on this device needs
                    // fetching to be on it, so a local page is the exception.
                    // What the target carries that the tracks don't is the
                    // release's own name and cover, which is exactly what the
                    // record wants.
                    onDownloadAll = act { songs ->
                        startDownload(
                            songs,
                            target.browseId
                                ?.takeIf { target.type != BrowseType.ARTIST }
                                ?.let { id ->
                                    DownloadTarget(
                                        id = id,
                                        title = target.title,
                                        subtitle = target.subtitle,
                                        thumbnailUrl = target.thumbnailUrl,
                                        playlist = target.type == BrowseType.PLAYLIST,
                                    )
                                },
                        )
                    }.takeIf { remote },
                    isPinned = pinnableId != null && pinnableId in pinnedPlaylists,
                    onTogglePin = pinnableId?.let { id ->
                        {
                            val nowPinned = AppSettings.togglePinnedPlaylist(id)
                            if (!nowPinned && id !in pinnedPlaylists) {
                                Toast.makeText(
                                    context,
                                    "Only ${AppSettings.MAX_PINNED_PLAYLISTS} playlists can be pinned",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            browseActions = null
                        }
                    },
                    onExportPlaylist = if (target.type == BrowseType.PLAYLIST) {
                        act { songs -> exportPlaylistTarget = target to songs }
                    } else null,
                    onRename = when {
                        isCustomLocal -> {
                            { name: String ->
                                browseActions = null
                                target.browseId.removePrefix("local:custom:").let { id ->
                                    AppSettings.renameLocalPlaylist(id, name)
                                }
                            }
                        }
                        playlist != null -> {
                            { name: String ->
                                browseActions = null
                                viewModel.renamePlaylist(playlist, name)
                            }
                        }
                        else -> null
                    },
                    onDelete = when {
                        isCustomLocal -> {
                            {
                                browseActions = null
                                target.browseId.removePrefix("local:custom:").let { id ->
                                    AppSettings.deleteLocalPlaylist(id)
                                }
                            }
                        }
                        playlist != null -> {
                            {
                                browseActions = null
                                viewModel.deletePlaylist(playlist)
                            }
                        }
                        else -> null
                    },
                    onDeleteDownload = target.downloadId?.let { id ->
                        {
                            browseActions = null
                            scope.launch { Downloads.deleteCollection(context, id) }
                        }
                    },
                )
            }
        }

        // ---- Export playlist ----
        exportPlaylistTarget?.let { (target, songs) ->
            ModalBottomSheet(
                onDismissRequest = { exportPlaylistTarget = null },
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                ExportPlaylistSheet(
                    title = target.title,
                    songs = songs,
                    onDismiss = { exportPlaylistTarget = null },
                )
            }
        }

        // ---- Import playlist ----
        if (showImportPlaylist) {
            ModalBottomSheet(
                onDismissRequest = {
                    showImportPlaylist = false
                    importPlaylistSource = null
                    importPlaylistInitialUrl = null
                },
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                ImportPlaylistSheet(
                    initialSource = importPlaylistSource,
                    initialUrl = importPlaylistInitialUrl,
                    onDismiss = {
                        showImportPlaylist = false
                        importPlaylistSource = null
                        importPlaylistInitialUrl = null
                    },
                    onImportSuccess = { title: String, songs: List<Song>, source: String, author: String?, authorAvatarUrl: String?, coverUrl: String?, isAlbum: Boolean ->
                        val effectiveAuthor = author ?: if (source == "SPOTIFY_PROFILE" && title.contains(" • ")) {
                            title.split(" • ", limit = 2)[0].trim()
                        } else null
                        viewModel.createPlaylistWithSongs(
                            title = title,
                            privacy = PlaylistPrivacy.PRIVATE,
                            songs = songs,
                            source = source,
                            author = effectiveAuthor,
                            authorAvatarUrl = authorAvatarUrl,
                            coverUrl = coverUrl,
                            isAlbum = isAlbum,
                            onSuccess = {
                                // Handled with professional in-app success modal in ImportPlaylistSheet
                            },
                            onFailure = { err ->
                                Toast.makeText(context, "Failed to import playlist: $err", Toast.LENGTH_LONG).show()
                            },
                        )
                    },
                    onPlayNow = { song ->
                        play(listOf(song), 0)
                    },
                )
            }
        }

        // ---- Export library playlists ----
        if (showExportLibraryPlaylist) {
            val localPlaylists by AppSettings.localCustomPlaylists.collectAsStateWithLifecycle()
            ModalBottomSheet(
                onDismissRequest = { showExportLibraryPlaylist = false },
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                ExportLibraryPlaylistSheet(
                    playlists = localPlaylists,
                    onDismiss = { showExportLibraryPlaylist = false },
                )
            }
        }


        // ---- Update available (once per launch or manual preview) ----
        if (showUpdateDialog) {
            val update = updateNotice
                ?: latestKnownUpdate?.takeIf { AppUpdateChecker.isNewer(it.version, BuildConfig.VERSION_NAME) }
            if (update != null) {
                UpdateAvailableDialog(
                    version = update.version,
                    notes = update.notes,
                    hazeState = hazeState,
                    apkSizeBytes = update.apkSizeBytes,
                    // A download in progress keeps running behind the closed
                    // sheet — only the sheet itself goes away. The top bar's
                    // update icon reopens it onto whatever state it reached.
                    onDismiss = { showUpdateDialog = false },
                    onDownload = {
                        scope.launch { AppUpdateChecker.downloadApk(context, update) }
                    },
                    onCancelDownload = {
                        AppUpdateChecker.cancelDownload()
                    },
                    onInstall = {
                        val ready = AppUpdateChecker.download.value as? AppUpdateChecker.DownloadState.Ready
                        ready?.let { AppUpdateChecker.installApk(context, it.file) }
                    },
                )
            } else {
                showUpdateDialog = false
            }
        }

        if (showNotificationPermissionPrompt) {
            AlertDialog(
                onDismissRequest = { showNotificationPermissionPrompt = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                title = {
                    Text(
                        text = "Enable Notifications",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Text(
                        text = "Allow notifications to receive instant alerts when a new update is released on GitHub, and to control music playback from your lockscreen.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showNotificationPermissionPrompt = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    ) {
                        Text("Allow")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showNotificationPermissionPrompt = false },
                    ) {
                        Text("Not Now")
                    }
                },
            )
        }

        if (showLyricsSources) {
            BackHandler { showLyricsSources = false }
            LyricsSourcesDialog(
                hazeState = hazeState,
                onDismiss = { showLyricsSources = false },
            )
        }

        if (showTranslationLanguage) {
            BackHandler { showTranslationLanguage = false }
            TranslationLanguageDialog(
                hazeState = hazeState,
                onDismiss = { showTranslationLanguage = false },
            )
        }



        if (showListenTogether) {
            Dialog(
                onDismissRequest = { showListenTogether = false },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
                ListenTogetherScreen(
                    onBack = {
                        showListenTogether = false
                        accountScrobblingFromListenTogether = false
                    },
                    onOpenSettings = {
                        accountScrobblingFromListenTogether = true
                        showListenTogether = false
                        showNowPlaying = false
                        showAccountScrobbling = true
                    },
                )
            }
        }

        if (showAppLanguage) {
            BackHandler { showAppLanguage = false }
            AppLanguageDialog(
                hazeState = hazeState,
                onDismiss = { showAppLanguage = false },
            )
        }

        if (showListenBrainzLogin) {
            var tokenInput by remember { mutableStateOf(listenBrainzToken) }
            ListenBrainzTokenAlert(
                hazeState = hazeState,
                tokenInput = tokenInput,
                onTokenInputChange = { tokenInput = it },
                onSave = {
                    AppSettings.setListenBrainzToken(tokenInput.trim())
                    showListenBrainzLogin = false
                },
                onDismiss = { showListenBrainzLogin = false },
            )
        }

        if (showLastfmLogin) {
            var usernameInput by remember { mutableStateOf("") }
            var passwordInput by remember { mutableStateOf("") }
            var lastfmError by remember { mutableStateOf<String?>(null) }
            var lastfmLoading by remember { mutableStateOf(false) }
            LastfmLoginAlert(
                hazeState = hazeState,
                usernameInput = usernameInput,
                onUsernameInputChange = { usernameInput = it },
                passwordInput = passwordInput,
                onPasswordInputChange = { passwordInput = it },
                error = lastfmError,
                loading = lastfmLoading,
                onSignIn = {
                    lastfmLoading = true
                    lastfmError = null
                    scope.launch {
                        try {
                            LastFM.initialize(
                                apiKey = AppSettings.lastfmApiKey.value,
                                secret = AppSettings.lastfmSecret.value,
                            )
                            LastFM.getMobileSession(usernameInput.trim(), passwordInput)
                                .onSuccess { auth ->
                                    AppSettings.setLastfmSessionKey(auth.session.key)
                                    AppSettings.setLastfmUsername(auth.session.name)
                                    AppSettings.setLastfmEnabled(true)
                                    showLastfmLogin = false
                                }
                                .onFailure { e ->
                                    lastfmError = e.message ?: "Login failed"
                                }
                        } catch (e: Exception) {
                            lastfmError = e.message ?: "Login failed"
                        } finally {
                            lastfmLoading = false
                        }
                    }
                },
                onDismiss = { if (!lastfmLoading) showLastfmLogin = false },
            )
        }

        // ---- Discord sign-in (full screen WebView) ----
        if (showDiscordLogin) {
            BackHandler { showDiscordLogin = false }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { showDiscordLogin = false }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Text(
                            "Sign in to Discord",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DiscordLoginScreen(
                        onTokenCaptured = { token ->
                            AppSettings.setDiscordToken(token)
                            showDiscordLogin = false
                        },
                    )
                }
            }
        }

        discordDialog?.let { which ->
            DiscordDialogHost(
                which = which,
                hazeState = hazeState,
                onDismiss = { discordDialog = null },
            )
        }

        if (customModuleAlert) {
            val existing = SourceRegistry.customModule()
            TextValueAlert(
                hazeState = hazeState,
                title = "Custom module or addon",
                message = "Enter a compatible module index (index.json) or streaming plugin URL (manifest.json). " +
                    "Tried ahead of built-in sources for 24-bit Hi-Res FLAC streaming.",
                placeholder = "https://.../manifest.json",
                value = customModuleInput,
                onValueChange = { customModuleInput = it },
                saveEnabled = customModuleInput.isNotBlank(),
                onSave = {
                    SourceRegistry.setCustomModule(customModuleInput)
                    customModuleAlert = false
                },
                onRemove = if (existing != null) {
                    {
                        SourceRegistry.setCustomModule("")
                        customModuleAlert = false
                    }
                } else {
                    null
                },
                onDismiss = { customModuleAlert = false },
            )
        }

        // ---- Ambient Cinema Landscape Overlay (Movie-style Fullscreen) ----
        val cinemaSong = player.song
        if (showAmbientCinemaMode && cinemaSong != null) {
            com.music.dhvani.ui.player.AmbientCinemaLandscapeOverlay(
                song = cinemaSong,
                isPlaying = player.isPlaying,
                isLoading = player.isLoading,
                positionMs = player.position.positionMs,
                bufferedPositionMs = player.position.bufferedPositionMs,
                durationMs = player.durationMs,
                lyrics = lyrics,
                queue = player.queue,
                queueIndex = player.queueIndex,
                onPlayPause = {
                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                },
                onNext = { controller?.seekToNextMediaItem() },
                onPrevious = { controller?.seekToPrevious() },
                onSeek = { target -> controller?.seekTo(target) },
                onJumpTo = { index -> controller?.seekToDefaultPosition(index) },
                onRemoveFromQueue = { index -> controller?.removeMediaItem(index) },
                onDismiss = {
                    showAmbientCinemaMode = false
                    showNowPlaying = true
                },
            )
        }

        com.music.dhvani.ui.player.MixViewOverlay(hazeState = hazeState)
    }
}

private fun tween(durationMillis: Int) =
    androidx.compose.animation.core.tween<Float>(durationMillis)

/**
 * Whether this page id is one of the two device folders — `local:downloads` and
 * `local:all`, the tabbed Songs / Artists / Albums view.
 *
 * Asked rather than `startsWith("local:")` because that prefix now covers two
 * unlike pages: a folder, and one downloaded playlist, which is a plain track
 * listing under its own cover and wants the same chrome every other release page
 * gets. See [Downloads.PLAYLIST_PREFIX] for why they share a namespace at all.
 */
private fun String?.isDeviceFolder(): Boolean =
    this != null && startsWith("local:") &&
    !startsWith(Downloads.PLAYLIST_PREFIX) &&
    !startsWith("local:custom:") &&
    this != "local:liked"

/** `M:SS`/`H:MM:SS`, the same shape [String?.durationMillis] parses back. */
private fun formatDurationText(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(Locale.ROOT, minutes, seconds)
}

/**
 * The pane a wide window keeps the player in, down the right-hand edge.
 *
 * It is a fixed [width] rather than a share of the row because the player has a
 * width it wants and a page does not: past a point the sleeve and the transport
 * stop being improved by more room and the feed beside them still is, so the
 * pane takes what it needs and the page has the rest — see [dockedPlayerWidth].
 *
 * The pane is there whether or not anything is playing. A player that appears
 * and disappears would take a third of the page's width with it every time
 * something started or stopped, which is the layout jumping under the finger
 * rather than the app reacting to it; so with nothing to show it says so.
 */
@Composable
private fun DockedPlayer(
    song: Song?,
    width: Dp,
    content: @Composable (Song) -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (song != null) {
            content(song)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = DhvaniIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Nothing playing",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Pick something and it turns up here",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        // The status bar runs across both panes and its glyphs can only be one
        // colour, and that colour follows the page: in a light theme they are
        // dark ink, which over a plain surface is a clock nobody can read. Only
        // painted for the empty state, where the pane really is flat
        // [colorScheme.surface] behind the placeholder copy.
        //
        // A song mounts [NowPlayingScreen] instead, and that already runs its
        // own backdrop — the mesh gradient, and the hero banner's artwork —
        // up behind the inset, with its own scrim once the banner settles (see
        // its [heroT] scrim). Painting flat over that here was covering the
        // player's own backdrop with a solid rectangle every frame, which is
        // the black bar across the top of a playing dock: the artwork stopped
        // at this box instead of running to the edge like it does on a phone.
        if (song == null) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

/**
 * How far short of the end a seek is allowed to land.
 *
 * Seeking to the final millisecond is indistinguishable from the track running
 * out, so it starts the next song — which is not what anyone dragging to the end
 * of the bar, or tapping the last line of a lyric, is asking for. A second back
 * from the end plays the outro instead.
 */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * How far a detail page scrolls before its title moves up into the bar.
 *
 * Roughly the height of the sleeve and the credit stacked above the Play pair,
 * so the two titles hand over as the header one leaves rather than sitting on
 * screen together. The bar cross-fades over 220ms, which absorbs the difference
 * between that estimate and a particular page's real header.
 */
private val DETAIL_TITLE_DROP = 320.dp

private const val TAB_HOME = 0
private const val TAB_EXPLORE = 1
private const val TAB_CATEGORY = 1
private const val TAB_LIBRARY = 2
private const val TAB_SEARCH = 3

/**
 * What a tab's key is prefixed with in the content switcher above.
 *
 * The index is read back off it there rather than off `selectedTab`, so the
 * prefix has to be the one thing both the writing and the reading agree on.
 */
private const val TAB_KEY = "tab:"
