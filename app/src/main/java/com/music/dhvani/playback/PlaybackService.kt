package com.music.dhvani.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.music.dhvani.data.settings.EqualizerMode
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.dhvani.playback.audio.LosslessStallWatchdogAudioProcessor
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.music.dhvani.MainActivity
import com.music.dhvani.R
import com.music.dhvani.data.Http
import com.music.dhvani.data.LikeState
import com.music.dhvani.data.NerdStats
import com.music.dhvani.data.TrackLog
import com.music.dhvani.data.YtMusicRepository
import com.music.dhvani.data.discord.DiscordRPC
import com.music.dhvani.data.innertube.PlaybackTracker
import com.music.dhvani.data.stats.ListeningRecorder
import com.music.dhvani.data.innertube.PlayerClient
import com.music.dhvani.data.innertube.StreamResolver
import com.music.dhvani.data.model.LikeStatus
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.scrobbling.LastFM
import com.music.dhvani.data.scrobbling.ListenBrainzManager
import com.music.dhvani.data.scrobbling.ScrobbleManager
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.settings.AudioListeningMode
import com.music.dhvani.data.sources.SourceResolver
import com.music.dhvani.data.sources.SourceRegistry
import com.music.dhvani.data.sources.SourceKind
import com.music.dhvani.data.sources.SourceStream
import com.music.dhvani.data.sources.StreamFormat
import com.music.dhvani.data.sources.StreamRequest
import com.music.dhvani.data.sources.TrackMatcher
import com.music.dhvani.download.Downloads
import com.music.dhvani.widget.MediaWidget
import com.music.dhvani.widget.MediaWidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlinx.coroutines.TimeoutCancellationException
import java.util.Locale

/** Past this point in a track, back restarts it instead of skipping to the previous one. */
const val BACK_RESTARTS_AFTER_MS = 10_000L

/** Session command used by both the player UI and the media notification. */
const val ACTION_TOGGLE_AUTOPLAY = "com.music.dhvani.action.TOGGLE_AUTOPLAY"

/** Session command used by the media notification's Shuffle button. */
const val ACTION_TOGGLE_SHUFFLE = "com.music.dhvani.action.TOGGLE_SHUFFLE"

/**
 * Background playback via Media3. A [MediaSessionService] gives us the media
 * notification, lockscreen/Bluetooth controls, and Android Auto surface for
 * free; UI processes attach with a MediaController.
 *
 * Queue items carry a `flux://watch?v=<videoId>` URI. The actual stream
 * URL is resolved lazily by [ResolvingDataSource] the moment ExoPlayer opens
 * the item — stream URLs expire after a few hours, so resolving at play time
 * (on Media3's loader thread, hence runBlocking is safe) keeps queues valid.
 *
 * A single ExoPlayer owns the queue and backs the session for the service's
 * whole life; [CrossfadeController] rides on top of it as volume automation.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    /**
     * The player the session is on. Swaps with [spare] at every crossfade — see
     * [adoptPlayer] — so anything reading it must read it *now* rather than
     * capturing it.
     */
    private var player: ExoPlayer? = null

    /**
     * The idle player. Between transitions it holds nothing; to arm one,
     * [CrossfadeController] loads it with the queue positioned on the incoming
     * track.
     */
    private var spare: ExoPlayer? = null

    private var crossfade: CrossfadeController? = null
    private var overlayManager: DynamicIslandOverlayManager? = null

    private var audioDeviceCallback: AudioDeviceCallback? = null

    /**
     * One audio-processor set per player, because both carry per-sink state — a
     * delay line, filter memory — that two sinks cannot share.
     *
     * The `A`/`B` pair is fixed to the players that own them; [activeFilter] and
     * [spareFilter] are the *roles*, and they trade places at every handoff
     * along with the players. Everything downstream talks in roles.
     */
    private val spatialAudioProcessorA = SpatialAudioProcessor()
    private val spatialAudioProcessorB = SpatialAudioProcessor()
    private val transitionFilterA = TransitionFilterProcessor()
    private val transitionFilterB = TransitionFilterProcessor()
    private val equalizerProcessorA = EqualizerProcessor()
    private val equalizerProcessorB = EqualizerProcessor()
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var currentLoudnessSessionId: Int = 0
    private val reverbAudioProcessorA = com.music.dhvani.playback.audio.ReverbAudioProcessor()
    private val reverbAudioProcessorB = com.music.dhvani.playback.audio.ReverbAudioProcessor()
    private fun onLosslessStallDetected(watchdogSource: String) {
        val active = player ?: return
        val item = active.currentMediaItem ?: return
        val mediaId = item.mediaId
        if (mediaId.startsWith("file://") || mediaId.startsWith("content://") || OriginalVersion.isPinned(mediaId)) return

        // Guard: quiet intros or paused/preparing playback should never trigger a stall fallback
        if (!active.isPlaying || active.currentPosition < 25_000L) {
            return
        }

        val position = active.currentPosition.coerceAtLeast(0L)
        TrackLog.w("DhvaniMusic", "Lossless silent stall detected by $watchdogSource on $mediaId at ${position}ms; immediately falling back to safe stream", about = mediaId)

        StreamChoice.refuseSubstitutes(mediaId)
        QualityUpgrade.refuseUpgrades(mediaId)
        StreamChoice.forget(mediaId)
        QualityUpgrade.forget(mediaId)
        NerdStats.clearDeclared(mediaId)

        scope.launch(Dispatchers.Main) {
            if (player?.currentMediaItem?.mediaId == mediaId) {
                val song = item.toSong()
                val targetItem = song.toDirectYouTubeMediaItem()
                val currentIdx = active.currentMediaItemIndex
                if (currentIdx in 0 until active.mediaItemCount) {
                    active.replaceMediaItem(currentIdx, targetItem)
                    active.seekTo(currentIdx, position)
                } else {
                    active.setMediaItem(targetItem, position)
                }
                active.prepare()
                if (active.playWhenReady) active.play()
            }
        }
    }

    private val losslessWatchdogA = LosslessStallWatchdogAudioProcessor {
        onLosslessStallDetected("player A")
    }.apply { armed = false }
    private val losslessWatchdogB = LosslessStallWatchdogAudioProcessor {
        onLosslessStallDetected("player B")
    }.apply { armed = false }

    private var activeFilter: TransitionFilterProcessor = transitionFilterA
    private var spareFilter: TransitionFilterProcessor = transitionFilterB

    /** Automix's DSP analyzer — see [com.music.dhvani.playback.smart.TrackAnalyzer]. */
    private val trackAnalyzer = com.music.dhvani.playback.smart.TrackAnalyzer(this, AudioCache)

    /** Shared with the crossfade's tail player, so both read the same disk cache. */
    private var mediaSourceFactory: DefaultMediaSourceFactory? = null

    /** Last sampled position of the playing track, in seconds. */
    private var lastPositionSeconds = 0L

    /** When the current track was chosen, for the time-to-first-audio log. */
    private var trackSelectedAt: Long? = null

    private var scrobbleManager: ScrobbleManager? = null
    private var listenBrainzSong: Song? = null

    private var listenBrainzStartMs: Long = 0L

    private var listenBrainzDurationMs: Long? = null

    /**
     * The gateway connection publishing what's playing to Discord, or null when
     * the feature is off or no account is connected. See [DiscordRPC].
     */
    private var discordRpc: DiscordRPC? = null

    /**
     * The in-flight presence push. Held so the next one can cancel it: the
     * pushes hit the network — the artwork has to be mirrored onto Discord's CDN
     * before the activity can name it — and a skipped-through queue would
     * otherwise land its presences in whatever order the requests happened to
     * finish in, leaving the profile on a track the listener passed seconds ago.
     */
    private var discordUpdateJob: Job? = null

    /**
     * Whether a presence has been published and not yet taken down.
     *
     * Tracked because [KizzyRPC.close] — which is what clears the card — opens a
     * gateway connection first if one isn't already up. Clearing unconditionally
     * would therefore dial Discord for the sole purpose of sending it nothing,
     * every time playback paused without a presence ever having been set.
     */
    private var discordPresenceUp = false

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** Commands exposed as the secondary buttons on the media notification. */
    private val favoriteCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
    private val autoplayCommand = SessionCommand(ACTION_TOGGLE_AUTOPLAY, Bundle.EMPTY)
    private val shuffleCommand = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)

    private var favoriteActionJob: Job? = null
    private var bufferingStallJob: Job? = null
    private var autoplayLoadJob: Job? = null
    private var autoplaySeed: String? = null

    /**
     * What AutoPlay had queued when repeat-all was switched on, held so
     * switching it off again puts back the same tracks rather than a fresh
     * mix.
     *
     * Repeat-all loops the queue as it stands, so AutoPlay's endless supply of
     * new tracks comes out of it first — see [onRepeatModeChanged]. Fetching a
     * replacement mix afterwards is the obvious thing to do and the wrong one:
     * the track that was queued next has usually been analysed for the
     * transition into it by then (see
     * [com.music.dhvani.playback.smart.TrackAnalyzer]), and a different track
     * in its place means that several-second decode is spent again, on a song
     * that is now much closer than it was. Turning repeat on and back off
     * should leave the queue where it found it.
     */
    private var repeatAllStash: List<MediaItem> = emptyList()

    /**
     * The track that was playing when [repeatAllStash] was taken. The stash
     * describes what came after *that* track, so it is only put back if the
     * queue has not moved on in the meantime.
     */
    private var repeatAllStashSeed: String? = null

    /**
     * The last repeat mode seen, so [onRepeatModeChanged] can tell which
     * direction the change went in: the callback reports where the player has
     * arrived, and leaving repeat-all is the half that has to restore.
     */
    private var lastRepeatMode = Player.REPEAT_MODE_OFF

    /**
     * Every song AutoPlay has offered or played this service instance, kept
     * only so "don't repeat suggestions" has something to check against once
     * a song scrolls out of the live queue or the queue itself is replaced.
     * Never persisted — a fresh process means a fresh session.
     */
    private val sessionSongHistory = mutableListOf<Song>()

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            // The media notification controller is a normal Media3 controller. Its custom
            // buttons are omitted unless their commands are explicitly available.
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(favoriteCommand)
                .add(autoplayCommand)
                .add(shuffleCommand)
                .add(SessionCommand(ACTION_SWAP_QUALITY, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CHANGE_AUDIO_TRACK, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(commands)
                .setMediaButtonPreferences(notificationButtons())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TOGGLE_AUTOPLAY -> toggleAutoplayFromNotification()
                ACTION_TOGGLE_SHUFFLE -> toggleShuffleFromNotification()
                ACTION_TOGGLE_FAVORITE -> session.player.currentMediaItem?.mediaId?.let {
                    toggleFavoriteFromNotification(it)
                }
                ACTION_SWAP_QUALITY -> {
                    val mode = args.getString("mode") ?: if (args.getBoolean("toHighQuality", true)) "HIGH_QUALITY" else "ORIGINAL_YT"
                    swapCurrentQuality(mode)
                }
                ACTION_CHANGE_AUDIO_TRACK -> {
                    val videoId = args.getString("videoId")
                    if (videoId != null) {
                        val newSong = Song(
                            videoId = videoId,
                            title = args.getString("title").orEmpty(),
                            artist = args.getString("artist").orEmpty(),
                            thumbnailUrl = args.getString("thumbnailUrl"),
                            durationText = args.getString("durationText"),
                            artistId = args.getString("artistId"),
                            albumId = args.getString("albumId"),
                            albumName = args.getString("albumName"),
                            sourceQuality = args.getString("sourceQuality"),
                            isExplicit = args.getBoolean("isExplicit", false) ||
                                com.music.dhvani.data.ExplicitDetector.isExplicit(
                                    false,
                                    args.getString("title").orEmpty(),
                                    args.getString("artist").orEmpty(),
                                    args.getString("albumName")
                                ),
                        )
                        // Pin version so audio language tracks always resolve directly without 3rd-party misidentification
                        OriginalVersion.pin(newSong.videoId)
                        swapAudioTrack(newSong)
                    }
                }
                else -> return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
            // The actual YouTube rating is asynchronous. The command itself has been accepted;
            // the notification is refreshed when the network write completes.
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /**
     * Everything the service books against the player it is currently on.
     *
     * A field rather than an anonymous object registered once, because the
     * session moves between two players at every crossfade — see [adoptPlayer]
     * — and this has to move with it. It is attached to exactly one player at a
     * time: the one [player] names.
     */
    private var lastReportedPlayingId: String? = null

    private val playbackListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // The player this fired on, which is by definition the one the
            // session is currently pointed at.
            val exoPlayer = player ?: return
            val currentItem = exoPlayer.currentMediaItem
            val currentId = currentItem?.mediaId
            if (isPlaying && currentId != null && currentId != lastReportedPlayingId) {
                lastReportedPlayingId = currentId
                com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "PLAYBACK_STARTED",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.SUCCESS,
                    title = currentItem.mediaMetadata.title?.toString(),
                    description = "Playback started successfully",
                    mediaId = currentId,
                )
            } else if (!isPlaying && exoPlayer.playbackState == Player.STATE_READY && currentId != null) {
                lastReportedPlayingId = null
                com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "PLAYBACK_PAUSED",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.INFO,
                    title = currentItem.mediaMetadata.title?.toString(),
                    description = "Playback paused",
                    mediaId = currentId,
                )
            }
            // The only number that describes what a listener actually
            // waits through. Every other timing in this app measures one
            // leg of getting a track started — a resolve, a client walk, an
            // extraction — and a leg being fast has repeatedly turned out
            // to say nothing about whether sound arrived quickly, because
            // the legs that were measured were the ones running in the
            // background for tracks nobody was waiting on.
            if (isPlaying) {
                trackSelectedAt?.let {
                    TrackLog.d(
                        "DhvaniMusic",
                        "TIMING first audio: ${SystemClock.elapsedRealtime() - it}ms since track selected",
                        about = exoPlayer.currentMediaItem?.mediaId,
                    )
                    trackSelectedAt = null
                }
            }
            if (isPlaying) {
                cancelBufferingStallWatchdog()
                registerCurrentPlay()
                com.music.dhvani.data.telemetry.TelemetryManager.onPlaybackStateChanged(true)
            } else {
                com.music.dhvani.data.telemetry.TelemetryManager.onPlaybackStateChanged(false)
                com.music.dhvani.data.telemetry.TelemetryManager.reportBackgroundHeartbeat(null, isPlaying = false)
            }
            // Nothing to read ahead for while paused, and a pause is often
            // the last thing that happens before the process goes idle.
            if (isPlaying) prefetchAround(exoPlayer) else AudioCache.cancel()
            if (isPlaying) lookForBetterCopy(exoPlayer)
            saveQueue()
            // Not strictly needed for the glyph — onPlayWhenReadyChanged has
            // already flipped that — but this is where hasNext/hasPrevious and
            // the artwork are known to be settled.
            publishWidgetState()

            val song = exoPlayer.currentMediaItem?.toSong()
            val durationMs = exoPlayer.duration.takeIf { it > 0 }
            scrobbleManager?.onPlayerStateChanged(isPlaying, song, durationMs)

            // The listening record has to be told a pause happened, not merely
            // stop being told about play: its sampler measures the gap between
            // ticks, and an unclosed one across a pause is an afternoon on the
            // lock screen arriving as an afternoon of listening.
            if (!isPlaying) ListeningRecorder.onStopped()

            // ListenBrainz: "now playing" on play/resume too, not just on
            // transition — a track started from idle or resumed from pause
            // otherwise stays silent on the site.
            if (isPlaying && song != null) {
                triggerAutoDownloadIfEnabled(song)
                if (listenBrainzSong?.videoId != song.videoId || listenBrainzStartMs == 0L) {
                    listenBrainzSong = song
                    listenBrainzStartMs = System.currentTimeMillis()
                    listenBrainzDurationMs = durationMs
                } else if (listenBrainzDurationMs == null) {
                    listenBrainzDurationMs = durationMs
                }
                submitListenBrainzPlayingNow(song, exoPlayer.currentPosition, durationMs)
            }

            // Discord: a pause has to clear the presence, not just stop
            // refreshing it. Discord's countdown runs on its own clock from the
            // timestamps it was given, so a presence left up while paused goes
            // on advancing through a song that has stopped — and finishes it.
            if (isPlaying) {
                pushDiscordPresence(exoPlayer)
            } else {
                clearDiscordPresence()
            }
            updateStatusBarNotification()
            overlayManager?.onIsPlayingChanged(isPlaying)
            overlayManager?.onSongChanged(exoPlayer.currentMediaItem?.toSong())
        }

        /**
         * The one callback the home-screen widget can be driven from.
         *
         * `onIsPlayingChanged` is too late by seconds: this app resolves a
         * stream before it can buffer one, and for a YouTube track that means a
         * NewPipe extraction, all of which happens with `isPlaying` still false.
         * A widget keyed on that answers a tap on play by leaving the play glyph
         * exactly where it was — the control reads as broken, and the obvious
         * response is to tap it again. `playWhenReady` flips on the command, not
         * on the audio, which is what the media notification shows too.
         */
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val exoPlayer = player
            if (!playWhenReady) {
                cancelBufferingStallWatchdog()
            } else if (exoPlayer != null && exoPlayer.playbackState == Player.STATE_BUFFERING) {
                scheduleBufferingStallWatchdog(exoPlayer)
            }
            publishWidgetState(playing = playWhenReady)
            overlayManager?.onPlayWhenReadyChanged(playWhenReady)
        }

        /**
         * A seek is the one change to a playing track that no other callback
         * reports, and the only one Discord cannot work out for itself: its bar
         * is drawn from two absolute instants, so moving the playhead without
         * sending new ones leaves the profile counting down from where the
         * listener no longer is.
         */
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            val exoPlayer = player ?: return
            if (reason == Player.DISCONTINUITY_REASON_SEEK && exoPlayer.isPlaying) {
                pushDiscordPresence(exoPlayer)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            cancelBufferingStallWatchdog()
            losslessWatchdogA.resetForNewTrack()
            losslessWatchdogB.resetForNewTrack()
            // The player this fired on, which is by definition the one the
            // session is currently pointed at.
            val exoPlayer = player ?: return
            // A quality swap replaces the playing item, which Media3
            // reports here as a playlist change — indistinguishable, from
            // this callback's point of view, from the queue moving on. It
            // is not the queue moving on: it is the same song, at the same
            // position, from a better source. Letting the bookkeeping below
            // run for it scrobbled the track twice, wrote a second history
            // entry, resubmitted it to ListenBrainz and closed out its
            // play count mid-play — all of which happened, and all of which
            // are invisible until someone reads their listening history.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                mediaItem?.mediaId != null &&
                mediaItem.mediaId == swappingMediaId
            ) {
                swappingMediaId = null
                return
            }
            mediaItem?.mediaId?.let { id ->
                com.music.dhvani.ui.screens.PlaybackReportStore.startNewSession()
                val (evType, desc) = when (reason) {
                    Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "TRACK_SKIPPED" to "User skipped to another track"
                    Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "TRACK_SELECTED" to "Advanced to next track in queue"
                    else -> "PLAYBACK_REQUESTED" to "Playback requested"
                }
                com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = evType,
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.INFO,
                    title = mediaItem.mediaMetadata.title?.toString(),
                    description = desc,
                    mediaId = id,
                )
            }
            overlayManager?.onSongChanged(mediaItem?.toSong())

            // No crossfade case to allow for here any more. A blended advance
            // never reaches this callback — the incoming track starts as the
            // *first* item of the other player — so it is booked by
            // [adoptPlayer] instead, and what is left arriving here is only ever
            // ExoPlayer moving the queue on by itself, a repeat, or a skip.
            onTrackBecameCurrent(
                mediaItem,
                previousEnded = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                reason = reason,
            )
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            loadAutoplayForCurrentTrack()
            updateNotificationButtons()
        }

        /**
         * A failed stream is not a failed track: nothing else in this
         * service ever calls [Player.prepare] again, so before this
         * existed a single read error left the player in `STATE_IDLE` for
         * good. The notification kept the song on it, the play button kept
         * being pressed, and nothing happened — which is exactly what a
         * broken app looks like from the outside.
         */
        override fun onPlayerError(error: PlaybackException) {
            cancelBufferingStallWatchdog()
            // The player this fired on, which is by definition the one the
            // session is currently pointed at.
            val exoPlayer = player ?: return
            com.music.dhvani.ui.screens.PlaybackReportStore.record(
                eventType = "LOAD_ERROR",
                severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.ERROR,
                title = exoPlayer.currentMediaItem?.mediaMetadata?.title?.toString(),
                description = "Playback failed",
                mediaId = exoPlayer.currentMediaItem?.mediaId,
                technicalDetail = "${error.errorCodeName}: ${error.cause?.javaClass?.simpleName ?: error.message ?: "Playback error"}",
            )
            overlayManager?.onPlayerError(error.message ?: "Playback error")
            recoverFrom(error, exoPlayer)
        }

        // Nothing follows the last track, so there is no transition to
        // pause on — the queue simply runs out and the timer is spent.
        override fun onPlaybackStateChanged(state: Int) {
            // The player this fired on, which is by definition the one the
            // session is currently pointed at.
            val exoPlayer = player ?: return
            overlayManager?.onPlaybackStateChanged(state)
            val currentItem = exoPlayer.currentMediaItem
            when (state) {
                Player.STATE_BUFFERING -> com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "BUFFERING",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.WARNING,
                    title = currentItem?.mediaMetadata?.title?.toString(),
                    description = "Buffering audio stream",
                    mediaId = currentItem?.mediaId,
                )
                Player.STATE_READY -> {
                    com.music.dhvani.ui.screens.PlaybackReportStore.record(
                        eventType = "AUDIO_LOADED",
                        severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.INFO,
                        title = currentItem?.mediaMetadata?.title?.toString(),
                        description = "Audio ready to play",
                        mediaId = currentItem?.mediaId,
                    )
                    val readyId = currentItem?.mediaId
                    if (exoPlayer.playWhenReady && readyId != null && readyId != lastReportedPlayingId) {
                        lastReportedPlayingId = readyId
                        com.music.dhvani.ui.screens.PlaybackReportStore.record(
                            eventType = "PLAYBACK_STARTED",
                            severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.SUCCESS,
                            title = currentItem.mediaMetadata.title?.toString(),
                            description = "Playback started successfully",
                            mediaId = readyId,
                        )
                    }
                }
                Player.STATE_ENDED -> com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "PLAYBACK_COMPLETED",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.SUCCESS,
                    title = currentItem?.mediaMetadata?.title?.toString(),
                    description = "Playback completed",
                    mediaId = currentItem?.mediaId,
                )
                else -> Unit
            }
            if (state == Player.STATE_BUFFERING && exoPlayer.playWhenReady) {
                scheduleBufferingStallWatchdog(exoPlayer)
            } else {
                cancelBufferingStallWatchdog()
            }
            if (state == Player.STATE_ENDED) {
                SleepTimer.cancel()
                // The queue ran dry, so no transition will ever close the last
                // track out. Without this its history entry keeps whatever
                // watchtime the 30-second sampler happened to have reported and
                // is never marked finished — so the one play most likely to be
                // a full, deliberate listen is the one recorded as abandoned.
                PlaybackTracker.onPlaybackFinished(lastPositionSeconds)
                lastPositionSeconds = 0
                // The last track finished with nothing after it, so no
                // transition will ever close it out. Scrobble it now.
                val lastSong = listenBrainzSong
                if (lastSong != null && listenBrainzStartMs > 0L) {
                    val lastStart = listenBrainzStartMs
                    val lastDuration = listenBrainzDurationMs
                        ?: exoPlayer.duration.takeIf { it > 0 }
                    submitListenBrainzFinished(lastSong, lastStart, lastDuration)
                }
                listenBrainzSong = null
                listenBrainzStartMs = 0L
                listenBrainzDurationMs = null
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val previous = lastRepeatMode
            lastRepeatMode = repeatMode
            // Repeat-all loops the queue as it stands; AutoPlay's tracks are the
            // opposite of that — an endless supply of new ones — so they come
            // back out first, and native REPEAT_MODE_ALL then wraps a plain
            // queue exactly as it should. [loadAutoplayForCurrentTrack] leaves
            // it alone for as long as repeat-all stays on.
            //
            // Done here rather than in the UI that used to do it because this is
            // the only place that sees the *previous* mode, and taking the
            // tracks back is only half the job: they have to go in again when
            // the loop ends, or a listener who cycles repeat on and straight
            // back off is left with a queue that simply stops after the playing
            // track.
            when {
                repeatMode == Player.REPEAT_MODE_ALL -> stashAutoplayTracks()
                previous == Player.REPEAT_MODE_ALL -> restoreAutoplayTracks()
            }
            // Turning repeat-all back off can leave the current item at the end
            // of the queue, which is the same trigger as a normal transition.
            loadAutoplayForCurrentTrack()
        }
        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val exoPlayer = player ?: return
            overlayManager?.onSongChanged(exoPlayer.currentMediaItem?.toSong())
        }

        /**
         * AutoPlay appends to the queue after the transition that ran it
         * dry, so the track to read ahead for often only exists once the
         * timeline has changed.
         */
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // The player this fired on, which is by definition the one the
            // session is currently pointed at.
            val exoPlayer = player ?: return
            if (exoPlayer.isPlaying) prefetchAround(exoPlayer)
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                updateNotificationButtons()
            }
            overlayManager?.onQueueChanged()
        }
    }


    /** Registered alongside [playbackListener], and moved with it. */
    private val formatListener = object : AnalyticsListener {
        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            // Taken off the event's own window rather than off the player,
            // so it names the track this format arrived for even if the
            // queue has moved on again since. See [audioFormatFor].
            audioFormatFor = eventTime.mediaId()
            currentAudioInputFormat = format
            // Ground truth for a real-device listening test: this is the
            // renderer's own Format, straight off the decoder with none of
            // the app's caching/upgrade logic in between, so it's the one
            // line that can prove a "hi-res" session never quietly slid
            // onto a lower-rate stream mid-track. `adb logcat -s DECODE:I`.
            val khz = format.sampleRate.takeIf { it != Format.NO_VALUE && it > 0 }
                ?.let { "%.1fkHz".format(Locale.ROOT, it / 1000.0) } ?: "?kHz"
            val kbps = format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }
                ?.let { "${it / 1000}kbps" } ?: "bitrate n/a"
            val depth = bitDepthOf(format.pcmEncoding)?.let { "${it}-bit" } ?: "?-bit"
            TrackLog.i(
                "DECODE",
                "$audioFormatFor <- ${format.sampleMimeType} $khz $kbps $depth ${format.channelCount}ch",
                about = audioFormatFor,
            )
            val sampleRate = format.sampleRate.takeIf { it != Format.NO_VALUE && it > 0 }
                ?: AudioOutputStatus.current.value.actualSampleRateHz?.takeIf { it > 0 }
                ?: 44100
            val pcmEncoding = format.pcmEncoding.takeIf { it != Format.NO_VALUE && it > 0 } ?: android.media.AudioFormat.ENCODING_PCM_16BIT
            AudioOutputStatus.publishAudioTrack(pcmEncoding, sampleRate)
            publishNerdStats()
        }

        override fun onAudioSessionIdChanged(
            eventTime: AnalyticsListener.EventTime,
            audioSessionId: Int,
        ) {
            if (audioSessionId > 0) {
                AppSettings.audioSessionId.value = audioSessionId
                applyLoudnessBooster(sessionId = audioSessionId)
            }
        }

        /**
         * The seam, measured rather than described. This fires when the
         * audio track starts putting samples out again after the sink was
         * flushed, which for a quality swap is the exact instant the music
         * comes back — and the gap between it and the swap is the only
         * number that says whether any of the work above paid off. Every
         * other timing here brackets a fetch, and a fetch being fast has
         * repeatedly said nothing about whether the listener heard a hole.
         */
        override fun onAudioPositionAdvancing(
            eventTime: AnalyticsListener.EventTime,
            playoutStartSystemTimeMs: Long,
        ) {
            val cutAt = swapCutAt ?: return
            swapCutAt = null
            TrackLog.d(
                "DhvaniMusic",
                "swap seam: ${SystemClock.elapsedRealtime() - cutAt}ms of silence",
                about = eventTime.mediaId(),
            )
        }

        /**
         * The three legs the seam breaks into, logged separately because
         * they have entirely different fixes: getting the new source
         * loaded and past the load control's gate, standing a decoder up,
         * and opening an audio track. Only the first is ours to shorten.
         */
        override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
            val cutAt = swapCutAt ?: return
            if (state == Player.STATE_READY) {
                TrackLog.d(
                    "DhvaniMusic",
                    "swap leg: ready ${SystemClock.elapsedRealtime() - cutAt}ms after the cut",
                    about = eventTime.mediaId(),
                )
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            currentDecoderName = decoderName
            AudioOutputStatus.publishDecoder(decoderName)
            publishNerdStats()
            val cutAt = swapCutAt ?: return
            TrackLog.d(
                "DhvaniMusic",
                "swap leg: $decoderName stood up in ${initializationDurationMs}ms, " +
                    "${SystemClock.elapsedRealtime() - cutAt}ms after the cut",
                about = eventTime.mediaId(),
            )
        }
    }

    /**
     * Which track an analytics event is about, taken off the event's own window.
     *
     * The player has moved on by the time some of these arrive — a format
     * change for the outgoing track lands after the transition — so its
     * `currentMediaItem` names the wrong one. The event carries the timeline it
     * was raised against, which does not.
     */
    private fun AnalyticsListener.EventTime.mediaId(): String? = timeline
        .takeIf { windowIndex < it.windowCount }
        ?.getWindow(windowIndex, Timeline.Window())
        ?.mediaItem
        ?.mediaId

    override fun onCreate() {
        super.onCreate()

        // Ensure critical playback stores are ready even if service was restarted by Android OS directly
        AudioCache.init(this)
        OutputDeviceCapability.init(this)
        LastPlayed.init(this)
        OriginalVersion.init(this)

        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            com.music.dhvani.data.settings.AppSettings.continueOnBluetoothDisconnect.collect { continueOnDisconnect ->
                player?.setHandleAudioBecomingNoisy(!continueOnDisconnect)
            }
        }

        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            var lastCapable = com.music.dhvani.data.settings.AppSettings.isOutputHiResCapable.value
            com.music.dhvani.data.settings.AppSettings.isOutputHiResCapable.collect { capable ->
                if (capable != lastCapable) {
                    lastCapable = capable
                    val rawQuality = when {
                        com.music.dhvani.data.settings.AppSettings.isWifiConnected.value == true ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityWifi.value
                        com.music.dhvani.data.settings.AppSettings.isCellularConnected.value == true ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityCellular.value
                        com.music.dhvani.data.settings.AppSettings.meteredConnection.value == false ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityWifi.value
                        else -> com.music.dhvani.data.settings.AppSettings.audioQualityCellular.value
                    }
                    if (rawQuality == com.music.dhvani.data.settings.AudioQuality.LOSSLESS &&
                        com.music.dhvani.data.settings.AppSettings.autoLosslessByOutput.value &&
                        player?.currentMediaItem != null
                    ) {
                        swapCurrentQuality(if (capable) "LOSSLESS" else "HIGH_QUALITY")
                    }
                }
            }
        }

        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            com.music.dhvani.data.settings.AppSettings.continueOnBluetoothDisconnect.collect { continueOnDisconnect ->
                player?.setHandleAudioBecomingNoisy(!continueOnDisconnect)
            }
        }

        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            var lastCapable = com.music.dhvani.data.settings.AppSettings.isOutputHiResCapable.value
            com.music.dhvani.data.settings.AppSettings.isOutputHiResCapable.collect { capable ->
                if (capable != lastCapable) {
                    lastCapable = capable
                    val rawQuality = when {
                        com.music.dhvani.data.settings.AppSettings.isWifiConnected.value == true ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityWifi.value
                        com.music.dhvani.data.settings.AppSettings.isCellularConnected.value == true ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityCellular.value
                        com.music.dhvani.data.settings.AppSettings.meteredConnection.value == false ->
                            com.music.dhvani.data.settings.AppSettings.audioQualityWifi.value
                        else -> com.music.dhvani.data.settings.AppSettings.audioQualityCellular.value
                    }
                    if (rawQuality == com.music.dhvani.data.settings.AudioQuality.LOSSLESS &&
                        com.music.dhvani.data.settings.AppSettings.autoLosslessByOutput.value &&
                        player?.currentMediaItem != null
                    ) {
                        swapCurrentQuality(if (capable) "LOSSLESS" else "HIGH_QUALITY")
                    }
                }
            }
        }

        // First, because everything below assumes it is standing up fresh and
        // one of the two ways this service starts does not give it that.
        //
        // A cold start runs in a new process, where the session-scoped state
        // these two hold is empty anyway. A *warm* one doesn't: closing the app
        // destroys the service while Android keeps the process to reuse, so
        // without this a second service inherits the first one's idea of what
        // was playing and what has already been asked about. That cost the
        // reported bug all three of its symptoms — a badge reading "Lossless"
        // over a player holding no bytes, and a track that had been upgraded to
        // FLAC playing its cached Opus with no second look, permanently, because
        // its id was still recorded as answered. Both are documented where the
        // state lives.
        NerdStats.forgetLastSession()
        QualityUpgrade.forgetLastSession()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Playback controls and status bar notification"
                setShowBadge(true)
                setSound(null, null)
                enableLights(false)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(channel)
        }

        // Cancel any obsolete separate status bar notification
        (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(STATUS_BAR_NOTIF_ID)

        val defaultNotificationProvider = DefaultMediaNotificationProvider.Builder(this@PlaybackService)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
            .apply { setSmallIcon(R.drawable.ic_notification_logo) }

        setMediaNotificationProvider(
            object : androidx.media3.session.MediaNotification.Provider {
                override fun createNotification(
                    mediaSession: MediaSession,
                    customLayout: com.google.common.collect.ImmutableList<CommandButton>,
                    actionFactory: androidx.media3.session.MediaNotification.ActionFactory,
                    onNotificationChangedCallback: androidx.media3.session.MediaNotification.Provider.Callback,
                ): androidx.media3.session.MediaNotification {
                    val wrappedCallback = androidx.media3.session.MediaNotification.Provider.Callback { updatedNotification ->
                        applyDhvaniNotificationStyling(updatedNotification.notification)
                        onNotificationChangedCallback.onNotificationChanged(updatedNotification)
                    }
                    val mediaNotification = defaultNotificationProvider.createNotification(
                        mediaSession,
                        customLayout,
                        actionFactory,
                        wrappedCallback,
                    )
                    applyDhvaniNotificationStyling(mediaNotification.notification)
                    return mediaNotification
                }

                override fun handleCustomCommand(
                    mediaSession: MediaSession,
                    action: String,
                    extras: android.os.Bundle,
                ): Boolean = defaultNotificationProvider.handleCustomCommand(mediaSession, action, extras)

                override fun getNotificationChannelInfo(): androidx.media3.session.MediaNotification.Provider.NotificationChannelInfo =
                    defaultNotificationProvider.getNotificationChannelInfo()

                private fun applyDhvaniNotificationStyling(notification: android.app.Notification) {
                    notification.extras?.putCharSequence(
                        android.app.Notification.EXTRA_SUB_TEXT,
                        getString(R.string.app_name),
                    )
                    notification.color = 0xFFF97316.toInt()
                }
            },
        )

        // Observe the shared state here so the notification's Shuffle icon and
        // label follow that toggle immediately as well.
        scope.launch {
            QueueShuffle.enabled
                .collectLatest {
                    updateNotificationButtons()
                }
        }
        scope.launch {
            LikeState.overrides.collectLatest {
                updateNotificationButtons()
            }
        }

        registerAudioDeviceCallback()

        // No user agent on the factory: the right one depends on which client
        // minted the URL, so it is set per request below. Setting it here as
        // well would not override that — OkHttpDataSource *appends* the
        // factory's agent after the request's, and the fetch would go out
        // carrying two contradictory User-Agent headers.
        val resolvingFactory = ResolvingDataSource.Factory(
            // Innermost, so it chunks the real googlevideo URL the resolver
            // below has already substituted in — see [ChunkedDataSource] for
            // why an open-ended read of one is worth avoiding.
            ChunkedDataSource.Factory(
                OkHttpDataSource.Factory(Http.client),
                STREAM_CHUNK_BYTES
            ),
        ) { dataSpec ->
            // Which track everything below is for, said once, because none of
            // it would otherwise know: this runs on ExoPlayer's loader thread
            // with a DataSpec and nothing else, and the work it starts — the
            // source ladder, the module sandbox, a client walk — logs from
            // places several layers deep that have no idea whose bytes they
            // are fetching. Read-ahead means the track being resolved here is
            // usually *not* the one playing, which is exactly why the lines
            // have to say. See [TrackLog.about].
            val about = TrackLog.about(mediaIdIn(dataSpec.uri))
            // A source-backed track is resolved by whichever source can serve
            // it, which is not necessarily the one it was queued from — see
            // [SourceResolver.resolve]. Handled ahead of the YouTube path
            // because these carry no `v` parameter and would otherwise fall
            // straight through unresolved.
            if (dataSpec.uri.authority == "source") {
                val stream = runBlocking(about) {
                    withTimeout(RESOLVE_TIMEOUT_MS) { SourceResolver.resolve(dataSpec.uri) }
                } ?: throw java.io.IOException("No enabled source could serve ${dataSpec.uri.getQueryParameter("n")}")
                val trackKey = dataSpec.uri.getQueryParameter("t") ?: ""
                if (trackKey.isNotBlank()) {
                    StreamChoice.remember(trackKey, stream, substituted = true)
                }
                NerdStats.onSourceStream(dataSpec.uri.getQueryParameter("t"), stream.format)
                return@Factory dataSpec.buildUpon()
                    .setUri(Uri.parse(stream.url))
                    .setHttpRequestHeaders(stream.headers)
                    .build()
            }
            val videoId = dataSpec.uri.getQueryParameter("v")
                ?: return@Factory dataSpec

            // An upgraded item carries a marker and its stream has already
            // been found — see [QualityUpgrade]. Answered before anything
            // else, and without re-resolving: this exact URL is what the
            // player was told it was getting when it agreed to the swap.
            QualityUpgrade.forcedStream(dataSpec.uri)?.let { upgraded ->
                val proving = QualityUpgrade.isAuditioning(videoId)
                if (!proving) NerdStats.onSourceStream(videoId, upgraded.format)
                TrackLog.d(
                    "DhvaniMusic",
                    "${if (proving) "auditioning" else "serving"} upgraded $videoId " +
                        "from ${Uri.parse(upgraded.url).host} " +
                        "at ${dataSpec.position} (${upgraded.format.summary})",
                    about = videoId,
                )
                val targetUri = if (upgraded.format.isLossless == true && !upgraded.url.substringAfterLast('/').contains('.')) {
                    Uri.parse("${upgraded.url}#.flac")
                } else {
                    Uri.parse(upgraded.url)
                }
                return@Factory dataSpec.buildUpon()
                    .setUri(targetUri)
                    .setHttpRequestHeaders(upgraded.headers)
                    .build()
            }

            val isExplicitOriginal = dataSpec.uri.getQueryParameter(DIRECT_YOUTUBE_PARAMETER) == "1" ||
                dataSpec.uri.getQueryParameter("q") == "original" ||
                OriginalVersion.isPinned(videoId)
            val isExplicitHifi = dataSpec.uri.getQueryParameter("q") == "hifi"
            val isExplicitLossless = dataSpec.uri.getQueryParameter("q") == "lossless"

            // An explicit rollback or pinned YouTube track is not a preference for a different
            // candidate: it means this exact YouTube rendition, immediately.
            if (isExplicitOriginal) {
                QualityUpgrade.forget(videoId)
                StreamChoice.forget(videoId)
                NerdStats.clearDeclared(videoId)
                NerdStats.onLosslessRaceEnd(videoId)
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Stream resolution timed out for $videoId", e)
                }
                val headers = PlayerClient.forStreamUrl(streamUrl).mediaHeaders()
                val ytFormat = StreamFormat(source = "Standard Opus", codec = "opus", kbps = 160)
                NerdStats.onSourceStream(videoId, ytFormat)
                StreamChoice.remember(videoId, SourceStream(streamUrl, headers = headers, format = ytFormat), substituted = false)
                return@Factory dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }

            val targetSourceId = dataSpec.uri.getQueryParameter("src")

            if (isExplicitHifi || isExplicitLossless) {
                QualityUpgrade.forget(videoId)
                StreamChoice.forget(videoId)
                StreamChoice.allowSubstitutes(videoId)
                OriginalVersion.unpin(videoId)
                val won = runBlocking(about) {
                    resolveWithModulePriority(
                        videoId = videoId,
                        target = SourceResolver.targetIn(dataSpec.uri),
                        forceHighQuality = isExplicitHifi,
                        forceLossless = isExplicitLossless,
                        targetSourceId = targetSourceId,
                    )
                }
                if (!QualityUpgrade.isPending(videoId)) {
                    NerdStats.onLosslessRaceEnd(videoId)
                }
                when (won) {
                    is Resolved.Module -> {
                        NerdStats.onSourceStream(videoId, won.stream.format)
                        StreamChoice.remember(videoId, won.stream, substituted = true)
                        val streamUri = if (won.stream.format.isLossless == true && !won.stream.url.substringAfterLast('/').contains('.')) {
                            Uri.parse("${won.stream.url}#.flac")
                        } else {
                            Uri.parse(won.stream.url)
                        }
                        return@Factory dataSpec.buildUpon()
                            .setUri(streamUri)
                            .setHttpRequestHeaders(won.stream.headers)
                            .build()
                    }
                    is Resolved.YouTube -> {
                        val headers = PlayerClient.forStreamUrl(won.url).mediaHeaders()
                        val choice = StreamChoice.of(videoId)
                        if (choice == null || choice.format.isLossless != true) {
                            val ytFormat = StreamFormat(source = "Standard Opus", codec = "opus", kbps = 160)
                            NerdStats.onSourceStream(videoId, ytFormat)
                            StreamChoice.remember(videoId, SourceStream(won.url, headers = headers, format = ytFormat), substituted = false)
                        }
                        return@Factory dataSpec.buildUpon()
                            .setUri(Uri.parse(won.url))
                            .setHttpRequestHeaders(headers)
                            .build()
                    }
                }
            }
            // A downloaded copy is *not* substituted here, deliberately. This
            // point is inside the HTTP-only half of the chain — below
            // DefaultDataSource, which has already given up on dispatching by
            // scheme, and below the cache bypass that keeps local files from
            // being written to disk a second time. A content:// URI returned
            // from here reaches OkHttp, which refuses it as a malformed URL.
            // Which copy of a track to play is settled where the item is built
            // instead: see [Song.toMediaItem].
            // Whoever is already filling this track's cache entry keeps it.
            // Everything below decides between servers holding *different
            // files*, and this method is called again for every re-open of a
            // track — including the continuation fetch when playback runs off
            // the end of the cached bytes. Deciding afresh each time is how
            // the middle of an MP4 ended up appended to a WebM. See
            // [StreamChoice].
            StreamChoice.of(videoId)?.let { serving ->
                val ceiling = com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality
                val preferred = com.music.dhvani.data.settings.AppSettings.preferredPlaybackSource.value
                val wantsLossless = isExplicitLossless ||
                    ceiling == com.music.dhvani.data.settings.AudioQuality.LOSSLESS ||
                    preferred == "LOSSLESS" ||
                    com.music.dhvani.data.sources.SourceRegistry.configs.value.any { it.id == preferred && it.kind.canServeLossless }
                val isOverBudget = when (ceiling) {
                    com.music.dhvani.data.settings.AudioQuality.LOSSLESS -> {
                        wantsLossless && serving.format.isLossless != true
                    }
                    com.music.dhvani.data.settings.AudioQuality.HIGH -> serving.format.isLossless == true
                    com.music.dhvani.data.settings.AudioQuality.MEDIUM, com.music.dhvani.data.settings.AudioQuality.LOW ->
                        serving.format.isLossless == true || (serving.format.kbps != null && serving.format.kbps > ceiling.maxKbps)
                }
                if (isOverBudget && dataSpec.position == 0L) {
                    StreamChoice.forget(videoId)
                } else {
                    if (serving.format != StreamFormat()) {
                        NerdStats.onSourceStream(videoId, serving.format)
                    }
                    val isDash = serving.url.contains(".mpd") || serving.format.codec.equals("dash", ignoreCase = true)
                    val isHls = serving.url.contains(".m3u8") || serving.format.codec.equals("hls", ignoreCase = true)
                    if (isDash || isHls) {
                        scope.launch(Dispatchers.Main) {
                            val curr = player ?: return@launch
                            val index = (0 until curr.mediaItemCount).firstOrNull { curr.getMediaItemAt(it).mediaId == videoId }
                                ?: if (curr.currentMediaItem?.mediaId == videoId) curr.currentMediaItemIndex else -1
                            if (index >= 0) {
                                val currentItem = curr.getMediaItemAt(index)
                                val expectedMime = if (isHls) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD
                                if (currentItem.localConfiguration?.mimeType != expectedMime) {
                                    val manifestItem = currentItem.buildUpon()
                                        .setUri(Uri.parse(serving.url))
                                        .setMimeType(expectedMime)
                                        .build()
                                    curr.replaceMediaItem(index, manifestItem)
                                }
                            }
                        }
                    }
                    val targetUri = if (isDash || isHls) {
                        Uri.parse(serving.url)
                    } else if (serving.format.isLossless == true && !serving.url.substringAfterLast('/').contains('.')) {
                        Uri.parse("${serving.url}#.flac")
                    } else {
                        Uri.parse(serving.url)
                    }
                    return@Factory dataSpec.buildUpon()
                        .setUri(targetUri)
                        .setHttpRequestHeaders(serving.headers)
                        .build()
                }
            }
            // Automix owns a base-cache Opus rendition. It must bypass the
            // playback race winner (JioSaavn, a module, or a lossless upgrade)
            // and resolve directly to YouTube for this analysis-only request.
            if (com.music.dhvani.playback.smart.AutomixAnalysisSource.requestsYouTubeOpus(
                    dataSpec.uri.getQueryParameter(com.music.dhvani.playback.smart.AutomixAnalysisSource.OPUS_QUERY_PARAMETER),
                )
            ) {
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Automix Opus resolution timed out for $videoId", e)
                }
                val headers = PlayerClient.forStreamUrl(streamUrl).mediaHeaders()
                return@Factory dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            // A track queued from YouTube may be held by a source the user
            // ranked above it — see [SourceResolver.substituteForYouTube] and
            // [raceYouTubeOrModule]. Only worth the extra lookup when
            // something actually outranks YouTube; otherwise this is the
            // plain resolve every build before this one made.
            if (!SourceResolver.canSubstituteForYouTube()) {
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Stream resolution timed out for $videoId", e)
                }
                // googlevideo names the client that minted the URL inside the
                // URL itself, and compares it against the request that comes
                // back for the bytes. A mismatch is answered with a throttled
                // trickle or a 403 rather than an error worth the name, so the
                // fetch is dressed as whatever the URL says it should be.
                val headers = PlayerClient.forStreamUrl(streamUrl).mediaHeaders()
                // Recorded even though only one server can answer here: a
                // source enabled from Settings mid-track flips the branch
                // above under a half-filled cache entry, and the entry would
                // then be finished by a different file.
                StreamChoice.remember(videoId, SourceStream(streamUrl, headers = headers), substituted = false)
                return@Factory dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            val won = runBlocking(about) {
                resolveWithModulePriority(
                    videoId = videoId,
                    target = SourceResolver.targetIn(dataSpec.uri),
                    targetSourceId = targetSourceId,
                )
            }
            when (won) {
                is Resolved.Module -> {
                    NerdStats.onSourceStream(videoId, won.stream.format)
                    StreamChoice.remember(videoId, won.stream, substituted = true)
                    val streamUri = if (won.stream.format.isLossless == true && !won.stream.url.substringAfterLast('/').contains('.')) {
                        Uri.parse("${won.stream.url}#.flac")
                    } else {
                        Uri.parse(won.stream.url)
                    }
                    dataSpec.buildUpon()
                        .setUri(streamUri)
                        .setHttpRequestHeaders(won.stream.headers)
                        .build()
                }
                // A module could have served this and didn't — it missed, its
                // server was slow, or the lookup ran out of budget. The last
                // of those is worth chasing rather than accepting: measured
                // here, a module's stream URL arrived 66ms after the live path
                // gave up on it, and the difference between a FLAC and a
                // YouTube Opus stream came down to that. The second look has
                // no such deadline, so what was nearly in hand is asked for
                // again while the fallback plays.
                is Resolved.YouTube -> {
                    val headers = PlayerClient.forStreamUrl(won.url).mediaHeaders()
                    val choice = StreamChoice.of(videoId)
                    if (choice == null || choice.format.isLossless != true) {
                        val ytBitrate = NerdStats.pickedBitrateKbps(videoId) ?: 160
                        val ytFormat = StreamFormat(source = "Standard Opus", codec = "opus", kbps = ytBitrate)
                        NerdStats.onSourceStream(videoId, ytFormat)
                        StreamChoice.remember(videoId, SourceStream(won.url, headers = headers, format = ytFormat), substituted = false)
                    }
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(won.url))
                        .setHttpRequestHeaders(headers)
                        .build()
                }
            }
        }
        // Read-ahead resolves streams through the same chain the player does.
        val defaultDataSourceFactory = DefaultDataSource.Factory(this, resolvingFactory)
        AudioCache.setUpstream(defaultDataSourceFactory)
        mediaSourceFactory = DefaultMediaSourceFactory(AudioCache.playbackFactory(defaultDataSourceFactory))
            .setLoadErrorHandlingPolicy(PermanentAwareLoadErrorPolicy())

        val exoPlayer = buildPlayer(spatialAudioProcessorA, transitionFilterA, equalizerProcessorA, reverbAudioProcessorA, losslessWatchdogA, ownsSession = true)
        val sparePlayer = buildPlayer(spatialAudioProcessorB, transitionFilterB, equalizerProcessorB, reverbAudioProcessorB, losslessWatchdogB, ownsSession = false)
        player = exoPlayer
        spare = sparePlayer



        // Both sinks feed the same session id, so the system equalizer and any
        // other effect attached to the app applies to whichever player happens
        // to be audible. Without it a crossfade would audibly change EQ halfway
        // through, and again at every handoff.
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val generatedSessionId = audioManager?.generateAudioSessionId()?.takeIf { it > 0 }
            ?: exoPlayer.audioSessionId
        if (generatedSessionId > 0) {
            exoPlayer.audioSessionId = generatedSessionId
            sparePlayer.audioSessionId = generatedSessionId
            AppSettings.audioSessionId.value = generatedSessionId
        } else {
            sparePlayer.audioSessionId = exoPlayer.audioSessionId
            AppSettings.audioSessionId.value = exoPlayer.audioSessionId
        }
        applySettings(exoPlayer)
        applySettings(sparePlayer)
        observeSettings()
        observeScrobbling()
        observeDiscord()
        watchSleepTimer()
        // Before the listener below is attached, so loading the queue doesn't
        // read as a track change and set the read-ahead going.
        restoreLastQueue(exoPlayer)
        // …but the widgets do want to know: a service woken by a widget's own
        // play button has just recovered the track they should be showing, and
        // nothing else in this class will mention it until playback starts.
        publishWidgetState()

        // History pings fire once a track is actually audible — both when
        // playback starts and when the queue moves on while already playing.
        lastRepeatMode = exoPlayer.repeatMode
        exoPlayer.addListener(playbackListener)
        loadAutoplayForCurrentTrack()

        // Only the analytics listener reports the format the audio renderer was
        // configured with. Treated as a trigger rather than a source: the
        // publisher reads the format off the player, so it can't go stale
        // against the track the bitrate is looked up for.
        exoPlayer.addAnalyticsListener(formatListener)

        reportProgress()

        val controller = CrossfadeController(
            scope,
            active = { requireNotNull(player) },
            standby = { requireNotNull(spare) },
            onHandoff = ::adoptPlayer,
            analysisFor = { item -> trackAnalyzer.analysisFor(item.mediaId) },
            requestAnalysis = { item, durationMs ->
                item.localConfiguration?.uri?.let { uri ->
                    trackAnalyzer.request(item.mediaId, uri, durationMs / 1000.0)
                }
            },
            // "Incoming" and "outgoing" are roles, not players. The controller
            // only ever filters after the handoff, by which point the incoming
            // track is on the session player and the outgoing one is on the
            // spare — so these read the role fields fresh on every call rather
            // than closing over an instance that will have changed hands.
            filters = object : TransitionFilters {
                override fun incoming(lowPassHz: Float, highPassHz: Float) =
                    activeFilter.setCutoffs(lowPassHz, highPassHz)

                override fun outgoing(lowPassHz: Float, highPassHz: Float) =
                    spareFilter.setCutoffs(lowPassHz, highPassHz)
            },
            analysisRunningFor = { item -> trackAnalyzer.isAnalysing(item.mediaId) },
            mixWaveform = { item, durationMs, from, to, bins ->
                item.localConfiguration?.uri?.let { uri ->
                    trackAnalyzer.mixWaveform(item.mediaId, uri, durationMs / 1000.0, from, to, bins)
                }
            },
        )
        crossfade = controller
        controller.start()
        overlayManager = DynamicIslandOverlayManager(this) { player }

        val coilBitmapLoader = CoilBitmapLoader(this, scope)
        mediaSession = MediaSession.Builder(
            this,
            SessionPlayer(exoPlayer, controller) { loadAutoplayForCurrentTrack() },
        )
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivity())
            .setCallback(sessionCallback)
            .setBitmapLoader(coilBitmapLoader)
            .setMediaButtonPreferences(notificationButtons())
            .build()
        activeMediaSession = mediaSession
        updateNotificationButtons()
    }

    /**
     * Updates media button preferences and legacy custom layout for all MediaSession controllers.
     */
    private fun updateNotificationButtons() {
        val buttons = notificationButtons()
        mediaSession?.let { session ->
            session.setMediaButtonPreferences(buttons)
            session.setCustomLayout(buttons)
        }
    }

    /**
     * The one custom layout advertised to all Media3 control surfaces.
     *
     * AutoPlay is deliberately not here. It stays a player-screen control: the
     * session command remains available so [toggleAutoplay] still routes through
     * this service, it just isn't offered as a notification button.
     */
    private fun notificationButtons(): List<CommandButton> {
        val favorite = CommandButton.Builder(
            if (LikeState.overrides.value[player?.currentMediaItem?.mediaId] == LikeStatus.LIKE) {
                CommandButton.ICON_HEART_FILLED
            } else {
                CommandButton.ICON_HEART_UNFILLED
            },
        )
            .setSessionCommand(favoriteCommand)
            .setDisplayName("Favorite")
            .build()
        val shuffleEnabled = QueueShuffle.enabled.value
        val shuffle = CommandButton.Builder(
            if (shuffleEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            },
        )
            .setSessionCommand(shuffleCommand)
            .setDisplayName(if (shuffleEnabled) "Shuffle off" else "Shuffle on")
            .build()
        return listOf(favorite, shuffle)
    }

    private fun toggleShuffleFromNotification() {
        player?.let(QueueShuffle::toggle)
        updateNotificationButtons()
    }

    private fun toggleAutoplayFromNotification() {
        val enabled = !AppSettings.autoplay.value
        AppSettings.setAutoplay(enabled)
        if (enabled) {
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            loadAutoplayForCurrentTrack()
        } else {
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            dropAutoplayTracksFromQueue()
            // Switching AutoPlay off is the listener saying they don't want
            // those tracks; leaving a stash behind would put them back the next
            // time repeat-all ended.
            repeatAllStash = emptyList()
            repeatAllStashSeed = null
        }
        updateNotificationButtons()
    }

    /**
     * Tops the queue back up to [MAX_QUEUED_AUTOPLAY] AutoPlay-suggested tracks
     * ahead of whatever is currently playing. Run on every track change rather
     * than only once the queue runs dry, so a freshly played suggestion is
     * replaced by a new one appended after the ones still waiting instead of
     * everything arriving in one burst at the end of the queue.
     */
    private fun loadAutoplayForCurrentTrack() {
        val exoPlayer = player ?: return
        if (!AppSettings.autoplay.value || exoPlayer.repeatMode == Player.REPEAT_MODE_ALL) {
            return
        }
        val current = exoPlayer.currentMediaItem?.toSong() ?: return
        if (AppSettings.dontRepeatSuggestions.value) sessionSongHistory += current
        val queuedAutoplay = (exoPlayer.currentMediaItemIndex + 1 until exoPlayer.mediaItemCount)
            .count { exoPlayer.getMediaItemAt(it).fromAutoplay }
        val needed = MAX_QUEUED_AUTOPLAY - queuedAutoplay
        if (needed <= 0) return
        if (autoplaySeed == current.videoId) return
        autoplaySeed = current.videoId
        autoplayLoadJob = scope.launch {
            val queueSongs = (0 until exoPlayer.mediaItemCount)
                .map { exoPlayer.getMediaItemAt(it).toSong() }
            val existing = if (AppSettings.dontRepeatSuggestions.value) {
                queueSongs + sessionSongHistory
            } else {
                queueSongs
            }
            var result = loadAutoplayTracks(existing, current, needed).getOrNull()
            // Fallback: If deduplication against history filtered out all candidates, relax session history filter
            // so the queue never runs dry at the end of a 20-track playlist or station.
            if (result.isNullOrEmpty()) {
                result = loadAutoplayTracks(queueSongs, current, needed).getOrNull()
            }
            val resolved = result
            if (!resolved.isNullOrEmpty()) {
                val activePlayer = player ?: return@launch
                if (!AppSettings.autoplay.value ||
                    activePlayer.currentMediaItem?.mediaId != current.videoId
                ) {
                    return@launch
                }
                activePlayer.addMediaItems(resolved.map { it.toMediaItem() })
                if (AppSettings.dontRepeatSuggestions.value) sessionSongHistory += resolved
            } else {
                autoplaySeed = null
                TrackLog.w("DhvaniMusic", "notification autoplay returned empty candidates for ${current.title}", about = current.videoId)
            }
        }
    }

    /**
     * Takes back what AutoPlay queued and hasn't played yet — what switching
     * AutoPlay off means for a queue it has already been extending. Removed
     * from the bottom up so the indexes ahead of each removal still hold, and
     * handed back in queue order for the one caller that intends to put them
     * in again.
     */
    private fun dropAutoplayTracksFromQueue(): List<MediaItem> {
        val exoPlayer = player ?: return emptyList()
        val dropped = mutableListOf<MediaItem>()
        for (index in exoPlayer.mediaItemCount - 1 downTo exoPlayer.currentMediaItemIndex + 1) {
            val item = exoPlayer.getMediaItemAt(index)
            if (!item.fromAutoplay) continue
            dropped += item
            exoPlayer.removeMediaItem(index)
        }
        return dropped.reversed()
    }

    /** Clears the queue's AutoPlay tail for the duration of repeat-all, keeping it to put back. */
    private fun stashAutoplayTracks() {
        val exoPlayer = player ?: return
        // Only ever taken once per stretch of repeat-all: cycling
        // OFF -> ALL -> ONE -> OFF sets the mode three times, and the second
        // and third of those must not overwrite a full stash with the empty
        // queue tail the first one left behind.
        if (repeatAllStash.isNotEmpty()) return
        val dropped = dropAutoplayTracksFromQueue()
        if (dropped.isEmpty()) return
        repeatAllStash = dropped
        repeatAllStashSeed = exoPlayer.currentMediaItem?.mediaId
    }

    /**
     * Puts the stashed AutoPlay tracks back when repeat-all ends.
     *
     * Refused, rather than forced, in the cases where the stash no longer
     * describes the queue: AutoPlay switched off while the loop ran, or the
     * loop played on past the track the stash was taken behind. Both leave
     * [loadAutoplayForCurrentTrack] to fill the queue the ordinary way.
     */
    private fun restoreAutoplayTracks() {
        val exoPlayer = player ?: return
        val stashed = repeatAllStash
        val seed = repeatAllStashSeed
        repeatAllStash = emptyList()
        repeatAllStashSeed = null
        // The seed is stale now either way, so the queue can be topped up again
        // for this track — without this the guard in [loadAutoplayForCurrentTrack]
        // reads a track it has already loaded for and returns, which is how a
        // queue whose stash was refused ended up with nothing after it at all.
        autoplayLoadJob?.cancel()
        autoplayLoadJob = null
        autoplaySeed = null
        if (stashed.isEmpty() || !AppSettings.autoplay.value) return
        if (exoPlayer.currentMediaItem?.mediaId != seed) return
        // A track the listener queued by hand during the loop is not queued
        // twice for having been in the mix before it.
        val present = (0 until exoPlayer.mediaItemCount)
            .mapTo(mutableSetOf()) { exoPlayer.getMediaItemAt(it).mediaId }
        val restored = stashed.filter { it.mediaId !in present }
        if (restored.isEmpty()) return
        exoPlayer.addMediaItems(restored)
    }

    private fun toggleFavoriteFromNotification(videoId: String) {
        favoriteActionJob?.cancel()
        val previous = LikeState.overrides.value[videoId] ?: LikeStatus.INDIFFERENT
        val target = if (previous == LikeStatus.LIKE) {
            LikeStatus.INDIFFERENT
        } else {
            LikeStatus.LIKE
        }

        // Match the player UI: update both surfaces immediately, then reconcile
        // the optimistic state with YouTube in the background.
        val cur = player?.currentMediaItem?.toSong()
        if (target == LikeStatus.LIKE && cur != null && cur.videoId == videoId) {
            LikeState.addLiked(cur)
        } else {
            LikeState.set(videoId, target)
        }
        updateNotificationButtons()
        favoriteActionJob = scope.launch {
            YtMusicRepository.rate(videoId, target)
                .onFailure {
                    LikeState.set(videoId, previous)
                    updateNotificationButtons()
                    TrackLog.w("DhvaniMusic", "notification favorite failed: ${it.message}", about = videoId)
                }
        }
    }

    /**
     * Both players, built identically. Only [ownsSession] differs, and only at
     * construction — it moves at every handoff, see [setSessionOwner].
     *
     * They share the media source factory, so whichever one is arming reads from
     * the same on-disk cache the other is playing out of rather than
     * re-resolving a stream URL for audio that is already local.
     */
    private fun buildPlayer(
        spatial: SpatialAudioProcessor,
        filter: TransitionFilterProcessor,
        equalizer: EqualizerProcessor,
        reverb: com.music.dhvani.playback.audio.ReverbAudioProcessor,
        watchdog: LosslessStallWatchdogAudioProcessor,
        ownsSession: Boolean,
    ): ExoPlayer = ExoPlayer.Builder(this)
        .setRenderersFactory(silenceSkippingRenderers(spatial, filter, equalizer, reverb, watchdog))
        .setMediaSourceFactory(requireNotNull(mediaSourceFactory))
        .setLoadControl(farBufferingLoadControl())
        .setAudioAttributes(AUDIO_ATTRIBUTES, /* handleAudioFocus = */ ownsSession)
        .setHandleAudioBecomingNoisy(ownsSession && !com.music.dhvani.data.settings.AppSettings.continueOnBluetoothDisconnect.value)
        // Back restarts the track once you're this far into it; only a
        // press before that steps to the previous one.
        .setMaxSeekToPreviousPositionMs(BACK_RESTARTS_AFTER_MS)
        .build()
        .apply { volume = HEADROOM_VOLUME }

    /**
     * Moves the session onto the player the crossfade has just started the
     * incoming track on. This is the whole of the handoff: no seek, no
     * re-buffer, and no audio rendered twice.
     *
     * Order matters in one place — focus is released on the outgoing player
     * *before* the incoming one asks for it, so the app never holds two focus
     * requests at once and never briefly holds none.
     */
    private fun adoptPlayer(outgoing: ExoPlayer, incoming: ExoPlayer) {
        adoptPlayer(outgoing, incoming, isQualitySwap = false)
    }

    private fun adoptPlayer(outgoing: ExoPlayer, incoming: ExoPlayer, isQualitySwap: Boolean) {
        setSessionOwner(outgoing, owns = false)
        setSessionOwner(incoming, owns = true)
        incoming.volume = HEADROOM_VOLUME

        if (isQualitySwap) {
            crossfade?.onQualitySwapAdopted(outgoing, incoming)
        } else {
            val nextItem = incoming.currentMediaItem
            val nextId = nextItem?.mediaId
            if (nextId != null && nextId != lastReportedPlayingId) {
                lastReportedPlayingId = nextId
                com.music.dhvani.ui.screens.PlaybackReportStore.startNewSession()
                com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "TRACK_SELECTED",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.INFO,
                    title = nextItem.mediaMetadata.title?.toString(),
                    description = "Automix / crossfade to next track",
                    mediaId = nextId,
                )
                com.music.dhvani.ui.screens.PlaybackReportStore.record(
                    eventType = "PLAYBACK_STARTED",
                    severity = com.music.dhvani.ui.screens.PlaybackEventSeverity.SUCCESS,
                    title = nextItem.mediaMetadata.title?.toString(),
                    description = "Playback started successfully",
                    mediaId = nextId,
                )
            }
        }

        outgoing.removeListener(playbackListener)
        outgoing.removeAnalyticsListener(formatListener)
        // The fields move before the listeners are attached, so anything the
        // first callback reads already describes the new arrangement.
        player = incoming
        spare = outgoing
        val heldFilter = activeFilter
        activeFilter = spareFilter
        spareFilter = heldFilter
        incoming.addListener(playbackListener)
        incoming.addAnalyticsListener(formatListener)

        mediaSession?.player = SessionPlayer(incoming, requireNotNull(crossfade)) { loadAutoplayForCurrentTrack() }

        if (!isQualitySwap) {
            onTrackBecameCurrent(
                incoming.currentMediaItem,
                previousEnded = true,
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                alreadyAudible = true,
            )
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            loadAutoplayForCurrentTrack()
            updateNotificationButtons()
            overlayManager?.onSongChanged(incoming.currentMediaItem?.toSong())
        } else {
            currentAudioInputFormat = null
        currentDecoderName = null
            AudioOutputStatus.publishDecoder(null)
            publishNerdStats()
            reportProgress()
            publishWidgetState()
            updateNotificationButtons()
            overlayManager?.onSongChanged(incoming.currentMediaItem?.toSong())
        }
    }

    private var qualitySwapJob: Job? = null

    private fun swapCurrentQuality(toHighQuality: Boolean) {
        swapCurrentQuality(if (toHighQuality) "HIGH_QUALITY" else "ORIGINAL_YT")
    }

    private fun swapCurrentQuality(mode: String) {
        qualitySwapJob?.cancel()
        upgradeJob?.cancel()
        qualitySwapJob = scope.launch(Dispatchers.Main) {
            val active = player ?: return@launch
            val standby = spare ?: return@launch
            crossfade?.abortForManualSwap()
            val currIdx = active.currentMediaItemIndex
            if (currIdx !in 0 until active.mediaItemCount) return@launch
            val currItem = active.currentMediaItem ?: return@launch
            val song = currItem.toSong()
            val videoId = song.videoId
            val currentPos = active.currentPosition
            val wasPlaying = active.playWhenReady

            val isLosslessMode = mode == "LOSSLESS" ||
                SourceRegistry.configs.value.any { it.id == mode && it.kind.canServeLossless } ||
                mode.contains("lossless", ignoreCase = true) ||
                mode.contains("qobuz", ignoreCase = true) ||
                mode.contains("addon", ignoreCase = true)

            val resolvedStream: SourceStream? = if (mode == "ORIGINAL_YT" || mode == "YOUTUBE") {
                null
            } else {
                withContext(Dispatchers.IO) {
                    val target = SourceResolver.targetIn(song)
                    val req = if (isLosslessMode) StreamRequest.Lossless else StreamRequest.Best
                    SourceResolver.substituteForYouTube(target, req, targetSourceId = mode)
                }
            }

            val targetItem = when {
                mode == "ORIGINAL_YT" || mode == "YOUTUBE" -> {
                    OriginalVersion.pin(videoId)
                    AppSettings.setPreferredPlaybackSource("YOUTUBE")
                    StreamChoice.refuseSubstitutes(videoId)
                    StreamChoice.forget(videoId)
                    QualityUpgrade.forget(videoId)
                    NerdStats.onSourceStream(videoId, StreamFormat(source = "Standard Opus", codec = "opus", kbps = 160))
                    song.toDirectYouTubeMediaItem()
                }
                isLosslessMode -> {
                    OriginalVersion.unpin(videoId)
                    StreamChoice.allowSubstitutes(videoId)
                    QualityUpgrade.allowUpgrades(videoId)
                    AppSettings.setPreferredPlaybackSource(mode)
                    val targetConfig = SourceRegistry.configs.value.firstOrNull { it.id == mode }
                        ?: SourceRegistry.configs.value.firstOrNull { it.kind.canServeLossless }
                    if (targetConfig != null && !targetConfig.enabled) {
                        SourceRegistry.setEnabled(targetConfig.id, true)
                    }
                    StreamChoice.allowSubstitutes(videoId)
                    StreamChoice.forget(videoId)
                    QualityUpgrade.forget(videoId)
                    val losslessLabel = targetConfig?.displayName?.takeIf { it.isNotBlank() } ?: "Lossless FLAC"
                    val finalFormat = resolvedStream?.format ?: StreamFormat(source = losslessLabel, codec = "flac", bitDepth = 16, sampleRateHz = 44100)
                    NerdStats.onSourceStream(videoId, finalFormat)
                    if (resolvedStream != null) {
                        StreamChoice.remember(videoId, resolvedStream, substituted = true)
                        val isDash = resolvedStream.url.contains(".mpd") || resolvedStream.format.codec.equals("dash", ignoreCase = true)
                        val isHls = resolvedStream.url.contains(".m3u8") || resolvedStream.format.codec.equals("hls", ignoreCase = true)
                        val isFlac = resolvedStream.format.isLossless == true || resolvedStream.format.codec.equals("flac", ignoreCase = true) || resolvedStream.url.contains(".flac")
                        val isMp4 = resolvedStream.format.codec.equals("mp4", ignoreCase = true) || resolvedStream.format.codec.equals("m4a", ignoreCase = true) || resolvedStream.url.contains(".mp4") || resolvedStream.url.contains(".m4a")
                        val isAac = resolvedStream.format.codec.equals("aac", ignoreCase = true) || resolvedStream.url.contains(".aac")
                        val isMp3 = resolvedStream.format.codec.equals("mp3", ignoreCase = true) || resolvedStream.url.contains(".mp3")
                        val isOpus = resolvedStream.format.codec.equals("opus", ignoreCase = true) || resolvedStream.url.contains(".opus") || resolvedStream.url.contains(".webm")

                        val resolvedMime = when {
                            isDash -> MimeTypes.APPLICATION_MPD
                            isHls -> MimeTypes.APPLICATION_M3U8
                            isFlac -> MimeTypes.AUDIO_FLAC
                            isMp4 -> MimeTypes.AUDIO_MP4
                            isAac -> MimeTypes.AUDIO_AAC
                            isMp3 -> MimeTypes.AUDIO_MPEG
                            isOpus -> MimeTypes.AUDIO_OPUS
                            else -> null
                        }

                        val builder = currItem.buildUpon()
                            .setMediaId(videoId)
                            .setUri(Uri.parse(resolvedStream.url))
                            .setMimeType(resolvedMime)
                        builder.build()
                    } else {
                        song.toLosslessMediaItem(targetConfig?.id ?: mode)
                    }
                }
                else -> { // HIGH_QUALITY / JIOSAAVN
                    OriginalVersion.unpin(videoId)
                    StreamChoice.allowSubstitutes(videoId)
                    QualityUpgrade.allowUpgrades(videoId)
                    AppSettings.setPreferredPlaybackSource("JIOSAAVN")
                    val jio = SourceRegistry.configs.value.firstOrNull { it.kind == SourceKind.JIOSAAVN }
                    if (jio != null && !jio.enabled) {
                        SourceRegistry.setEnabled(jio.id, true)
                    }
                    StreamChoice.allowSubstitutes(videoId)
                    StreamChoice.forget(videoId)
                    QualityUpgrade.forget(videoId)
                    val finalFormat = resolvedStream?.format ?: StreamFormat(source = "High Quality AAC", codec = "aac", kbps = 320)
                    NerdStats.onSourceStream(videoId, finalFormat)
                    if (resolvedStream != null) {
                        StreamChoice.remember(videoId, resolvedStream, substituted = true)
                        val isDash = resolvedStream.url.contains(".mpd") || resolvedStream.format.codec.equals("dash", ignoreCase = true)
                        val isHls = resolvedStream.url.contains(".m3u8") || resolvedStream.format.codec.equals("hls", ignoreCase = true)
                        val isFlac = resolvedStream.format.isLossless == true || resolvedStream.format.codec.equals("flac", ignoreCase = true) || resolvedStream.url.contains(".flac")
                        val isMp4 = resolvedStream.format.codec.equals("mp4", ignoreCase = true) || resolvedStream.format.codec.equals("m4a", ignoreCase = true) || resolvedStream.url.contains(".mp4") || resolvedStream.url.contains(".m4a")
                        val isAac = resolvedStream.format.codec.equals("aac", ignoreCase = true) || resolvedStream.url.contains(".aac")
                        val isMp3 = resolvedStream.format.codec.equals("mp3", ignoreCase = true) || resolvedStream.url.contains(".mp3")
                        val isOpus = resolvedStream.format.codec.equals("opus", ignoreCase = true) || resolvedStream.url.contains(".opus") || resolvedStream.url.contains(".webm")

                        val resolvedMime = when {
                            isDash -> MimeTypes.APPLICATION_MPD
                            isHls -> MimeTypes.APPLICATION_M3U8
                            isFlac -> MimeTypes.AUDIO_FLAC
                            isMp4 -> MimeTypes.AUDIO_MP4
                            isAac -> MimeTypes.AUDIO_AAC
                            isMp3 -> MimeTypes.AUDIO_MPEG
                            isOpus -> MimeTypes.AUDIO_OPUS
                            else -> null
                        }

                        val builder = currItem.buildUpon()
                            .setMediaId(videoId)
                            .setUri(Uri.parse(resolvedStream.url))
                            .setMimeType(resolvedMime)
                        builder.build()
                    } else {
                        song.toHighQualityMediaItem("JIOSAAVN")
                    }
                }
            }

            TrackLog.d("DhvaniMusic", "swapCurrentQuality: mode=$mode targetUri=${targetItem.localConfiguration?.uri}")

            val queueItems = (0 until active.mediaItemCount).map { i ->
                if (i == currIdx) {
                    targetItem
                } else {
                    val oldItem = active.getMediaItemAt(i)
                    val s = oldItem.toSong()
                    when {
                        mode == "ORIGINAL_YT" || mode == "YOUTUBE" -> s.toDirectYouTubeMediaItem()
                        isLosslessMode -> s.toLosslessMediaItem(mode)
                        else -> s.toHighQualityMediaItem("JIOSAAVN")
                    }
                }
            }

            standby.stop()
            standby.clearMediaItems()
            losslessWatchdogB.armed = false
            standby.skipSilenceEnabled = active.skipSilenceEnabled
            standby.repeatMode = active.repeatMode
            standby.shuffleModeEnabled = active.shuffleModeEnabled
            standby.playbackParameters = active.playbackParameters
            // Mute standby so it resolves and buffers in parallel silently
            standby.volume = 0f
            standby.setMediaItems(queueItems, currIdx, currentPos)
            standby.playWhenReady = wasPlaying
            standby.prepare()

            val startTime = SystemClock.elapsedRealtime()
            val isDashStream = resolvedStream?.let { it.url.contains(".mpd") || it.format.codec.equals("dash", ignoreCase = true) } == true
            val isHlsStream = resolvedStream?.let { it.url.contains(".m3u8") || it.format.codec.equals("hls", ignoreCase = true) } == true
            val isManifestStream = isDashStream || isHlsStream
            while (isActive && standby.playbackState != Player.STATE_READY && standby.playerError == null) {
                if (isManifestStream && (standby.bufferedPosition >= standby.currentPosition + 1_500L || standby.playbackState == Player.STATE_READY)) {
                    break
                }
                if (active.currentMediaItemIndex != currIdx || active.currentMediaItem?.mediaId != videoId) {
                    TrackLog.d("DhvaniMusic", "swapCurrentQuality cancelled: active track moved on")
                    standby.stop()
                    standby.clearMediaItems()
                    standby.volume = HEADROOM_VOLUME
                    return@launch
                }
                if (SystemClock.elapsedRealtime() - startTime > 12000L) {
                    TrackLog.w("DhvaniMusic", "swapCurrentQuality timed out waiting for standby player")
                    standby.stop()
                    standby.clearMediaItems()
                    standby.volume = HEADROOM_VOLUME
                    active.volume = HEADROOM_VOLUME
                    if (wasPlaying && !active.isPlaying && active.playbackState == Player.STATE_READY) {
                        active.play()
                    }
                    withContext(Dispatchers.Main) {
                        val msg = if (isLosslessMode) {
                            "Lossless stream unavailable, remaining on active audio"
                        } else {
                            "Stream unavailable, remaining on active audio"
                        }
                        android.widget.Toast.makeText(applicationContext, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    val activeMime = active.audioFormat?.sampleMimeType
                    if (activeMime?.contains("opus", ignoreCase = true) == true) {
                        val ytBitrate = NerdStats.pickedBitrateKbps(videoId) ?: 160
                        NerdStats.onSourceStream(videoId, StreamFormat(source = "Standard Opus", codec = "opus", kbps = ytBitrate))
                    }
                    publishNerdStats()
                    return@launch
                }
                delay(25)
            }

            if (!isActive || standby.playerError != null) {
                TrackLog.w("DhvaniMusic", "swapCurrentQuality aborted: standby error=${standby.playerError?.message}")
                standby.stop()
                standby.clearMediaItems()
                standby.volume = HEADROOM_VOLUME
                active.volume = HEADROOM_VOLUME
                if (wasPlaying && !active.isPlaying && active.playbackState == Player.STATE_READY) {
                    active.play()
                }
                withContext(Dispatchers.Main) {
                    val msg = if (isLosslessMode) {
                        "Selected FLAC stream currently unavailable"
                    } else {
                        "Selected stream currently unavailable"
                    }
                    android.widget.Toast.makeText(applicationContext, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
                val activeMime = active.audioFormat?.sampleMimeType
                if (activeMime?.contains("opus", ignoreCase = true) == true) {
                    val ytBitrate = NerdStats.pickedBitrateKbps(videoId) ?: 160
                    NerdStats.onSourceStream(videoId, StreamFormat(source = "Standard Opus", codec = "opus", kbps = ytBitrate))
                }
                publishNerdStats()
                return@launch
            }

            // Standby is ready with audio!
            if (wasPlaying && active.isPlaying) {
                val activePos = active.currentPosition
                val standbyPos = standby.currentPosition
                if (kotlin.math.abs(activePos - standbyPos) > 150L) {
                    standby.seekTo(currIdx, activePos)
                    delay(35)
                }

                // Smooth 200ms crossfade between the two players
                val fadeSteps = 10
                val stepDelay = 20L
                for (step in 1..fadeSteps) {
                    if (!isActive) break
                    val progress = step.toFloat() / fadeSteps.toFloat()
                    active.volume = ((1f - progress) * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                    standby.volume = (progress * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                    delay(stepDelay)
                }
            }

            standby.volume = HEADROOM_VOLUME
            active.volume = 0f

            adoptPlayer(outgoing = active, incoming = standby, isQualitySwap = true)

            active.stop()
            active.clearMediaItems()
            active.volume = HEADROOM_VOLUME

            publishNerdStats()
        }
    }

    /**
     * Seamlessly swaps the active playing song's audio track (different language / version)
     * at the exact current position without restarting playback, matching YouTube multi-track audio.
     */
    private fun swapAudioTrack(newSong: Song) {
        qualitySwapJob?.cancel()
        upgradeJob?.cancel()
        qualitySwapJob = scope.launch(Dispatchers.Main) {
            val active = player ?: return@launch
            val currIdx = active.currentMediaItemIndex
            if (currIdx !in 0 until active.mediaItemCount) return@launch
            val currentPos = active.currentPosition
            val wasPlaying = active.playWhenReady

            val targetItem = newSong.toMediaItem()

            val standby = spare
            if (standby == null) {
                // Fallback direct replace with position seek
                active.replaceMediaItem(currIdx, targetItem)
                active.seekTo(currIdx, currentPos)
                active.prepare()
                if (wasPlaying) active.play()
                overlayManager?.onSongChanged(newSong)
                updateNotificationButtons()
                pushDiscordPresence(active)
                return@launch
            }

            val queueItems = (0 until active.mediaItemCount).map { i ->
                if (i == currIdx) targetItem else active.getMediaItemAt(i)
            }

            standby.stop()
            standby.clearMediaItems()
            losslessWatchdogB.armed = false
            standby.skipSilenceEnabled = active.skipSilenceEnabled
            standby.repeatMode = active.repeatMode
            standby.shuffleModeEnabled = active.shuffleModeEnabled
            standby.playbackParameters = active.playbackParameters
            standby.volume = 0f
            standby.setMediaItems(queueItems, currIdx, currentPos)
            standby.playWhenReady = wasPlaying
            standby.prepare()

            val startTime = SystemClock.elapsedRealtime()
            while (isActive && standby.playbackState != Player.STATE_READY && standby.playerError == null) {
                if (active.currentMediaItemIndex != currIdx) {
                    standby.stop()
                    standby.clearMediaItems()
                    standby.volume = HEADROOM_VOLUME
                    return@launch
                }
                if (SystemClock.elapsedRealtime() - startTime > 12000L) {
                    standby.stop()
                    standby.clearMediaItems()
                    standby.volume = HEADROOM_VOLUME
                    return@launch
                }
                delay(25)
            }

            if (!isActive || standby.playerError != null) {
                TrackLog.w("DhvaniMusic", "Standby player error during audio track swap: ${standby.playerError?.errorCodeName}; falling back to active player")
                standby.stop()
                standby.clearMediaItems()
                standby.volume = HEADROOM_VOLUME
                active.replaceMediaItem(currIdx, targetItem)
                active.seekTo(currIdx, currentPos)
                active.prepare()
                if (wasPlaying) active.play()
                overlayManager?.onSongChanged(newSong)
                updateNotificationButtons()
                pushDiscordPresence(active)
                return@launch
            }

            if (wasPlaying && active.isPlaying) {
                val activePos = active.currentPosition
                val standbyPos = standby.currentPosition
                if (kotlin.math.abs(activePos - standbyPos) > 150L) {
                    standby.seekTo(currIdx, activePos)
                    delay(35)
                }

                val fadeSteps = 10
                val stepDelay = 20L
                for (step in 1..fadeSteps) {
                    if (!isActive) break
                    val progress = step.toFloat() / fadeSteps.toFloat()
                    active.volume = ((1f - progress) * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                    standby.volume = (progress * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                    delay(stepDelay)
                }
            }

            standby.volume = HEADROOM_VOLUME
            active.volume = 0f

            adoptPlayer(outgoing = active, incoming = standby, isQualitySwap = true)

            active.stop()
            active.clearMediaItems()
            active.volume = HEADROOM_VOLUME

            if (wasPlaying) {
                standby.play()
            }
            overlayManager?.onSongChanged(newSong)
            updateNotificationButtons()
            pushDiscordPresence(standby)
            publishNerdStats()
        }
    }

    /**
     * Only one player may handle audio focus at a time.
     *
     * Two focus-handling players in one process fight each other: the standby
     * taking focus as it starts would have Media3 pause the player that lost it,
     * cutting the outgoing track dead instead of fading it. Focus follows the
     * session, and so does "becoming noisy" — unplugging headphones should pause
     * the song you are listening to, which is whichever one the session is on.
     */
    private fun setSessionOwner(target: ExoPlayer, owns: Boolean) {
        target.setAudioAttributes(AUDIO_ATTRIBUTES, /* handleAudioFocus = */ owns)
        target.setHandleAudioBecomingNoisy(owns && !com.music.dhvani.data.settings.AppSettings.continueOnBluetoothDisconnect.value)
        if (target == player) {
            losslessWatchdogA.armed = owns
        } else if (target == spare) {
            losslessWatchdogB.armed = owns
        }
    }

    /**
     * Where a tap on the session lands. Media3 uses this both as the media
     * notification's contentIntent and as the session activity handed to the
     * platform MediaSession.
     *
     * This is not cosmetic on One UI: Samsung's Now Bar / Live Notification
     * chip is a launcher for the session, so a session that advertises nowhere
     * to go is skipped and only the plain shade notification survives. Same
     * reason the notification itself was previously un-tappable.
     */
    private fun sessionActivity(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            setAction(Intent.ACTION_MAIN)
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            player?.currentMediaItem?.toSong()?.let { s ->
                putExtra("title", s.title)
                putExtra("artist", s.artist)
                putExtra("thumbnailUrl", s.thumbnailUrl)
            }
            putExtra("durationMs", player?.duration ?: 0L)
            putExtra("positionMs", player?.currentPosition ?: 0L)
            putExtra("isPlaying", player?.isPlaying ?: true)
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun registerCurrentPlay() {
        val currentSong = player?.currentMediaItem?.toSong()
        player?.currentMediaItem?.mediaId?.let(PlaybackTracker::onPlaying)
        if (currentSong != null) {
            com.music.dhvani.data.history.PlaybackHistory.record(currentSong)
            AudioCache.registerSong(currentSong)
            com.music.dhvani.data.telemetry.TelemetryManager.reportBackgroundHeartbeat(currentSong, isPlaying = true)
        }
    }

    /**
     * Everything that has to happen when a different song becomes the one
     * playing: history, scrobbles, ListenBrainz, the sleep timer, read-ahead
     * and the second look for a better copy.
     *
     * Called from two places, and it has to be, because there are now two ways
     * for the current song to change. ExoPlayer's own item transition covers
     * the ordinary ones — the queue advancing, a skip, a repeat. A crossfade
     * covers none of them: the incoming track starts life as the *first* item
     * of the other player, which fires a transition on a player nothing is
     * listening to yet, so [adoptPlayer] calls this by hand at the handoff.
     * Before that split existed this logic lived inside the callback, and
     * moving to two players would have silently stopped every crossfaded track
     * from being scrobbled, recorded, or read ahead for.
     *
     * @param previousEnded whether the song being replaced ran to its end, as
     *   opposed to being skipped past. Only an ended song is a listen.
     * @param alreadyAudible whether the track was already sounding when it
     *   became current, which is only true of a crossfade handoff.
     */
    private fun onTrackBecameCurrent(
        mediaItem: MediaItem?,
        previousEnded: Boolean,
        reason: Int,
        alreadyAudible: Boolean = false,
    ) {
        val exoPlayer = player ?: return
        // A *different* track is a clean slate for [recoverFrom], and so is the
        // same track becoming current for any reason other than that method's
        // own retry. The distinction is the whole of the reported loading loop.
        //
        // This was an unconditional clear, on the reasoning that the count exists
        // to stop one broken stream looping rather than to hold a grudge for the
        // session — and that reasoning is right about the listener pressing play
        // again, which is why it is kept below. What it missed is that "a track
        // became current" is not the same event as "something other than the
        // retry happened": ExoPlayer fires a transition for PLAYLIST_CHANGED and
        // for SEEK, and [recoverFrom]'s recovery *is* a seek — so the counter was
        // reset by the very retries it was counting. The report shows four resets
        // in 2m41s, each followed by a fresh "attempt 1", eight failures against
        // a budget of two, and roughly twenty-seven full resolve walks for one
        // unplayable track. [retryingMediaId] is the one case that must not
        // reset; everything else still does.
        val becameCurrent = mediaItem?.mediaId
        if (becameCurrent == null || becameCurrent != retryingMediaId) {
            recoveries.clear()
        }
        retryingMediaId = null

        // Where the wait starts, for the log in onIsPlayingChanged — unless
        // there was no wait. A crossfaded track has been audible for as long as
        // it has been current, so `onIsPlayingChanged` will never fire for it
        // and an armed timer would sit there until some unrelated buffering
        // blip tripped it, reporting a wait of seconds for a track that started
        // instantly. Measured one at 16871ms.
        trackSelectedAt = if (alreadyAudible) null else SystemClock.elapsedRealtime()
        if (alreadyAudible) {
            TrackLog.d(
                "DhvaniMusic",
                "TIMING first audio: 0ms, the crossfade covered it",
                about = mediaItem?.mediaId,
            )
        }
        // And the same instant on the wall clock, which is the one
        // logcat stamps its lines with — see [TrackLog].
        mediaItem?.mediaId?.let(TrackLog::onTrackStarted)
        TrackLog.d(
            "DhvaniMusic",
            "TIMING track selected: ${mediaItem?.mediaId} (reason=$reason)",
            about = mediaItem?.mediaId,
        )

        // currentPosition already belongs to the new item by now, so
        // the outgoing track is closed out on the last sampled value.
        PlaybackTracker.onTrackChanged(lastPositionSeconds)
        lastPositionSeconds = 0

        // Scrobbling: stop old song, start new song
        scrobbleManager?.onSongStop()
        // And the local record, which needs the transition even when the track
        // id doesn't change: repeat-one plays the same song again, and without
        // this the second play through is a continuation of the first and is
        // never counted.
        ListeningRecorder.onStopped()
        val newSong = mediaItem?.toSong()
        val durationMs = exoPlayer.duration.takeIf { it > 0 }
        if (exoPlayer.isPlaying) {
            scrobbleManager?.onSongStart(newSong, durationMs)
        }

        // ListenBrainz: submit finished for old song, playing_now for new song.
        // The finished listen only counts when the track actually ended —
        // an auto-advance, a repeat, or a crossfade at the very end. A
        // manual skip (SEEK) means the song wasn't listened to, so it must
        // not be scrobbled.
        val ended = previousEnded
        val prevSong = listenBrainzSong
        val prevStart = listenBrainzStartMs
        if (prevSong != null && ended && prevStart > 0L) {
            submitListenBrainzFinished(prevSong, prevStart, listenBrainzDurationMs)
        }
        listenBrainzSong = newSong
        listenBrainzStartMs = if (exoPlayer.isPlaying) System.currentTimeMillis() else 0L
        listenBrainzDurationMs = durationMs
        if (newSong != null && exoPlayer.isPlaying) {
            submitListenBrainzPlayingNow(newSong, 0L, durationMs)
        }

        // Discord: the whole of "live updating" for a card whose bar Discord
        // draws itself. Only a track change needs a new presence; the countdown
        // in between is Discord's own arithmetic.
        if (exoPlayer.isPlaying) pushDiscordPresence(exoPlayer)

        // "Sleep after this song": the queue moving on by itself is the
        // moment the track the user meant has finished. REPEAT counts
        // too, or the timer would never fire with repeat-one on.
        if (ended && SleepTimer.afterTrack.value) {
            exoPlayer.pause()
            SleepTimer.cancel()
        }
        if (exoPlayer.isPlaying) {
            registerCurrentPlay()
            newSong?.let { song ->
                com.music.dhvani.data.analytics.AppAnalytics.logSongPlayed(song.title, song.artist)
                triggerAutoDownloadIfEnabled(song)
            }
        }
        prefetchAround(exoPlayer)
        // The second look belongs to the track it was started for; the
        // queue moving on ends it, whatever it had found — and starts
        // the new track's own, which nothing else here would. The
        // track arriving has usually been resolved already, by
        // ExoPlayer preparing the next item while this one played, so
        // it is pending by now; the ones that aren't are picked up by
        // the sampler in [reportProgress].
        val previousMediaId = audioFormatFor
        if (previousMediaId != null && previousMediaId != newSong?.videoId) {
            QualityUpgrade.forget(previousMediaId)
            NerdStats.clearDeclared(previousMediaId)
            NerdStats.clearPicked(previousMediaId)
        }
        currentAudioInputFormat = null
        currentDecoderName = null
        AudioOutputStatus.publishDecoder(null)
        upgradeJob?.cancel()
        lookForBetterCopy(exoPlayer)
        saveQueue()
        // Covers crossfades too: a blended advance never reaches
        // onMediaItemTransition, and [adoptPlayer] calls this handler by hand.
        publishWidgetState()
        updateStatusBarNotification()
        overlayManager?.onSongChanged(newSong)
        // Cleared rather than re-published. The renderer is still
        // configured for the track that just ended at this point, so
        // reading the format here reports the *previous* song — which
        // is how a lossy track spent its whole resolve showing the
        // "Hi-Res Lossless" badge the track before it had earned.
        // Nothing measured is better than something wrong, and the
        // gap is exactly when "Loading lossless" should be showing
        // instead. The periodic sampler below and
        // onAudioInputFormatChanged both re-publish once the decoder
        // has actually settled on this track, so the same-format case
        // the old call was here to cover is still covered.
        NerdStats.current.value = null
    }

    /**
     * Automatically downloads the given track in the background when auto-download is enabled.
     */
    private fun triggerAutoDownloadIfEnabled(song: Song?) {
        if (song == null) return
        if (!AppSettings.autoDownloadOnPlay.value) return
        val id = song.videoId
        if (id.isBlank() || id.startsWith("local:") || song.localUri != null || song.localPath != null) return
        if (id in Downloads.saved.value || id in Downloads.active.value) return
        if (!AppSettings.downloadsAllowedNow) return

        scope.launch(Dispatchers.IO) {
            runCatching {
                Downloads.enqueue(applicationContext, song)
            }
        }
    }

    /**
     * Loads the queue from the last session so the app opens on the track it
     * was left on, rather than with nothing in the mini player.
     *
     * Deliberately no `prepare()`. Preparing would resolve the stream — a
     * NewPipe extraction over the network — on every cold start, for a track
     * that may never be played, and would post a media notification for a
     * session nobody has touched yet (Media3 shows one as soon as the player
     * leaves IDLE with a non-empty queue). Left idle, restoring costs nothing:
     * [MediaSession] routes every play request through
     * `Util.handlePlayButtonAction`, which prepares an idle player first, so
     * the mini player, the notification and Bluetooth all resume from here
     * without knowing the queue was cold.
     */
    private fun restoreLastQueue(player: ExoPlayer) {
        val last = LastPlayed.load() ?: return
        player.setMediaItems(
            last.songs.map { it.toMediaItem() },
            last.index,
            last.positionMs,
        )
    }

    /** The background hunt for a better copy of whatever is playing. */
    private var upgradeJob: Job? = null

    /** Which track [upgradeJob] is hunting for — see [lookForBetterCopy]. */
    private var upgradeFor: String? = null

    /**
     * How many times each track has been picked up off the floor, so a stream
     * that fails the same way every time stops rather than loops. Reset when
     * the queue genuinely moves on, not when a track merely re-prepares.
     */
    private val recoveries = mutableMapOf<String, Int>()

    /**
     * The track [recoverFrom] is about to seek-and-prepare, so that the
     * transition its own retry may fire can be told from the queue moving on or
     * the listener asking again — see [onTrackBecameCurrent]. Cleared by the
     * transition it describes, the same way [swappingMediaId] is.
     */
    private var retryingMediaId: String? = null

    /**
     * Media3's retry budget, with one thing added: a load error that cannot
     * succeed on a second attempt does not get one.
     *
     * There was no policy here at all, which meant
     * [DefaultLoadErrorHandlingPolicy] — three tries at a 1s/2s/3s backoff,
     * against *any* IOException. Stacked on top of this service's own
     * [MAX_RECOVERIES] counter and read-ahead's independent resolves, that is
     * where the "infinite loading" came from: the app logged
     * "leaving it alone" after its third attempt, and then Media3 quietly
     * started a fourth on its own schedule — visible in the report as a full
     * resolve walk beginning with no track selection before it, forty seconds
     * after the app had given up. Nothing in the log named it, because nothing
     * in the app had asked for it.
     *
     * Only [StreamResolver.PermanentlyUnplayableException] is refused, and it is
     * refused rather than delayed because the resolver has already established
     * the answer cannot change — it is the type it uses to say exactly that.
     * Everything else keeps the default behaviour, which is right: a shaped
     * response or a dropped connection is worth another go.
     */
    private class PermanentAwareLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            if (isPermanent(loadErrorInfo.exception)) return C.TIME_UNSET
            return super.getRetryDelayMsFor(loadErrorInfo)
        }

        private fun isPermanent(error: Throwable?): Boolean {
            var cause = error
            var depth = 0
            while (cause != null && depth++ < CAUSE_DEPTH) {
                if (cause is StreamResolver.PermanentlyUnplayableException) return true
                cause = cause.cause?.takeIf { it !== cause }
            }
            return false
        }

        private companion object {
            /** Media3 and the coroutine machinery both wrap; nothing nests deeper than this. */
            const val CAUSE_DEPTH = 8
        }
    }

    /**
     * Puts a track that died mid-read back on its feet.
     *
     * Two things get thrown away before trying again, because both have been
     * seen to be the actual fault and neither is visible from the exception:
     *
     *  - The cached bytes. An entry filled from two different files reads
     *    fine until playback reaches the seam and then throws forever, and no
     *    number of retries against the same entry will do anything else.
     *  - The choice of who serves the track. If the source that was picked is
     *    the one handing over something unreadable, resolving again from
     *    scratch is the only way to land anywhere else.
     *
     * The position is kept: this should look like a hiccup, not like the song
     * starting over.
     */
    private fun recoverFrom(error: PlaybackException, player: ExoPlayer) {
        val item = player.currentMediaItem ?: return
        val mediaId = item.mediaId
        val uri = item.localConfiguration?.uri
        val position = player.currentPosition.coerceAtLeast(0L)
        val attempts = recoveries.getOrDefault(mediaId, 0) + 1
        recoveries[mediaId] = attempts
        TrackLog.w(
            "DhvaniMusic",
            "playback failed for $mediaId at ${position}ms (${error.errorCodeName}), attempt $attempts",
            error,
            about = mediaId,
        )
        // A local file that is not there is the one failure retrying cannot
        // touch, and the only one where the fix is to stop asking for the file.
        //
        // Everything below this point recovers a *stream*: it discards cached
        // bytes, releases the choice of who serves the track, and prepares the
        // same item again. Against `file:///…/Drake - Janice STFU.m4a` that is
        // all wasted — the uri is baked into the item already in the timeline,
        // so `prepare()` reopens the identical dead path and fails identically.
        // Observed as eight `ERROR_CODE_IO_FILE_NOT_FOUND`s in three seconds
        // against a download whose file had been deleted from a file manager,
        // ending in a track that simply refused to play.
        //
        // Rebuilding the item without its local uri is what turns that into a
        // stream, and dropping the record is what stops the next play walking
        // into the same hole. Deliberately ahead of the verdict and the attempt
        // budget below: this is not an attempt spent, it is a different source.
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND &&
            restreamMissingLocalFile(player, item, uri, position)
        ) {
            return
        }
        val isCorruptedOrBlocked = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.cause is androidx.media3.exoplayer.source.UnrecognizedInputFormatException
        if (isCorruptedOrBlocked && fallbackHttp403Stream(player, item, position)) {
            return
        }
        // Giving up on the *retry*, not on everything below it.
        //
        // A track that has exhausted its attempts is not finished with.
        // [recoveries] is cleared the moment any track becomes current, so the
        // listener who presses play again gets a fresh count — and used to get,
        // along with it, the exact URL that had just failed three times.
        // [StreamChoice] outlives this method by [StreamChoice.TTL_MS], and the
        // resolving factory reads it *before* it resolves anything, so the
        // replay failed instantly and in silence: no resolve logged, no lookup
        // attempted, and none of the refusals recorded below ever consulted,
        // because reaching them means getting as far as resolving. Fifteen
        // minutes of a track that cannot be played and does not even try, which
        // to the listener is a track that is permanently broken. Reported as
        // "sometimes songs don't play even if I've played it before", and the
        // 1.4 log of one shows it exactly — a selection, five seconds, a 404,
        // and not one resolver line in between.
        //
        // So everything from here to the discard runs either way, and only the
        // seek-and-prepare at the end is skipped.
        //
        // A verdict counts as exhausting the attempts immediately. The resolver
        // only throws [StreamResolver.PermanentlyUnplayableException] once it has
        // established that no client, no session and no extraction can serve the
        // track, so the two further attempts this would otherwise spend are two
        // more full walks for an answer already in hand — and in the report they
        // were exactly that, at roughly seventeen youtubei requests each.
        val verdict = permanentReason(error)
        val givingUp = verdict != null || attempts > MAX_RECOVERIES
        if (verdict != null) {
            TrackLog.w("DhvaniMusic", "$mediaId cannot be played: $verdict", about = mediaId)
        } else if (givingUp) {
            TrackLog.w("DhvaniMusic", "$mediaId has failed $attempts times; leaving it alone", about = mediaId)
        }
        // The upgraded rendition goes with the cache entry it lived in, so the
        // marker on the URI would otherwise point at nothing.
        QualityUpgrade.forget(mediaId)
        // A track that died on an upgraded URI died on the *upgrade*, and it
        // must not be offered that same swap again the moment it recovers.
        // Left unrecorded, the second look starts over on the retry, finds the
        // same FLAC at the same dead URL, cuts the audio for it again, and
        // fails again — twice more before [MAX_RECOVERIES] stops it. Observed
        // on a Tidal URL answering ERROR_CODE_IO_BAD_HTTP_STATUS.
        if (uri?.let(QualityUpgrade::cacheTag) != null) {
            QualityUpgrade.refuseUpgrades(mediaId)
        }
        // Whatever failed took its claimed format with it. The stream that
        // recovers is a different one and has not promised anything yet, so
        // leaving the old claim behind is how a badge earned by a FLAC ends up
        // sitting over the Opus that replaced it.
        NerdStats.clearDeclared(mediaId)
        // A track that died on a substituted stream died on the *substitution*,
        // and the retry must not be free to make the same one again. The lookup
        // behind it is deterministic and, by the second attempt, cached — so it
        // wins the race against YouTube by the same margin it won it the first
        // time and hands back the identical dead URL, until [MAX_RECOVERIES]
        // stops trying. That is a track that never plays at all while a working
        // YouTube URL sits in [StreamResolver]'s cache, resolved and unused.
        // The same reasoning as [QualityUpgrade.refuseUpgrades] above, for the
        // substitution that happens *before* the first note rather than after.
        // Read before the forget below, which is what clears the evidence.
        uri?.getQueryParameter("v")?.takeIf(StreamChoice::isSubstitute)?.let { videoId ->
            StreamChoice.refuseSubstitutes(videoId)
            TrackLog.w(
                "DhvaniMusic",
                "$videoId broke on a substituted stream; YouTube serves it for now",
                about = mediaId,
            )
            // And no swapping back to it mid-song either: the second look asks
            // the same catalogues the same question and would cut the audio that
            // just recovered to land on the same refusal.
            QualityUpgrade.refuseUpgrades(videoId)
        }
        uri?.getQueryParameter("v")?.let(StreamChoice::forget)
        scope.launch(TrackLog.about(mediaId)) {
            // Long enough for the released source to let go of the cache keys
            // about to be removed, short enough to read as a stutter.
            delay(RECOVERY_DELAY_MS)
            uri?.let { withContext(Dispatchers.IO) { AudioCache.discard(it) } }
            // The bytes go even when nothing is going to be prepared after
            // them. A half-filled entry whose owner has just been forgotten is
            // the seam this file's [StreamChoice] note is about: the next play
            // resolves freely, lands on a different source, and streams it into
            // the middle of the last one. Releasing the choice without dropping
            // the bytes would trade one stuck track for a corrupt one.
            if (givingUp) {
                val reason = verdict ?: "Playback attempts exhausted"
                withContext(Dispatchers.Main) { skipPastUnplayable(mediaId, reason) }
                return@launch
            }
            withContext(Dispatchers.Main) {
                val player = this@PlaybackService.player ?: return@withContext
                if (player.currentMediaItem?.mediaId != mediaId) return@withContext
                TrackLog.d("DhvaniMusic", "retrying $mediaId from ${position}ms")
                // Claimed before the seek, so the transition it may fire is
                // recognised as this retry rather than read as a fresh start and
                // handed a fresh attempt budget.
                retryingMediaId = mediaId
                player.seekTo(player.currentMediaItemIndex, position)
                player.prepare()
            if (player.playWhenReady) {
                player.play()
            }
            }
        }
    }

    private fun scheduleBufferingStallWatchdog(player: ExoPlayer) {
        cancelBufferingStallWatchdog()
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val startBuffered = player.bufferedPosition
        bufferingStallJob = scope.launch(TrackLog.about(mediaId)) {
            delay(BUFFERING_STALL_TIMEOUT_MS)
            val current = this@PlaybackService.player ?: return@launch
            if (current !== player) return@launch
            if (current.currentMediaItem?.mediaId != mediaId) return@launch
            if (!current.playWhenReady || current.playbackState != Player.STATE_BUFFERING) return@launch
            // If the buffer hasn't progressed by even 500ms over 6 seconds, the socket/stream is stalled or hung
            if (current.bufferedPosition <= startBuffered + 500L) {
                TrackLog.w(
                    "DhvaniMusic",
                    "Buffering stall detected for $mediaId (buffered=$startBuffered -> ${current.bufferedPosition}ms); recovering",
                    about = mediaId,
                )
                val stallError = PlaybackException(
                    "Buffering timeout: stream stalled",
                    null,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                )
                recoverFrom(stallError, current)
            }
        }
    }

    private fun cancelBufferingStallWatchdog() {
        bufferingStallJob?.cancel()
        bufferingStallJob = null
    }

    /**
     * Swaps a track whose downloaded file has gone missing back onto a stream,
     * in place and at the same position.
     *
     * The file was downloaded and then deleted from under the app — a file
     * manager, a cleaner, a wiped SD card — leaving [Downloads]' record pointing
     * at nothing. [Song.toMediaItem] checks that record before it builds an
     * item, but only at build time: an item already sitting in the timeline was
     * built when the file was still there, and a queue restored by [LastPlayed]
     * carries the same stale uri back across a restart. This is the other end of
     * that, and the only one that can see the file is gone rather than guess.
     *
     * The record goes first, then the item is rebuilt from its own metadata with
     * the local uri stripped, which sends [Song.toMediaItem] down its streaming
     * branch. Position is kept, so this reads as the hiccup [recoverFrom] is
     * written around rather than the song starting over.
     *
     * @return false when this is not that situation and the caller should carry
     *   on with its ordinary stream recovery — including the case where stripping
     *   the local uri changes nothing, which is a device-library track whose
     *   mediaId *is* the missing file and for which there is no stream to fall
     *   back to. Returning true there would be a swap that fixes nothing, on a
     *   loop.
     */
    private fun restreamMissingLocalFile(
        player: ExoPlayer,
        item: MediaItem,
        uri: Uri?,
        position: Long,
    ): Boolean {
        val scheme = uri?.scheme
        if (scheme != "file" && scheme != "content") return false
        val mediaId = item.mediaId

        Downloads.forgetMissing(mediaId)
        val restreamed = item.toSong().copy(localUri = null, localPath = null).toMediaItem()
        if (restreamed.localConfiguration?.uri == uri) {
            TrackLog.w(
                "DhvaniMusic",
                "$mediaId is a local file that is gone and has no stream behind it",
                about = mediaId,
            )
            return false
        }

        TrackLog.w(
            "DhvaniMusic",
            "$mediaId was downloaded but $uri is gone; streaming it instead",
            about = mediaId,
        )
        // Not claimed as [retryingMediaId], unlike the seek-and-prepare retry
        // below: that flag exists to stop a retry against the *same* stream
        // refilling its own attempt budget, and this is a different source
        // entirely. Letting the transition clear the count is the right answer
        // here — a stream that has never been tried deserves the full budget.
        recoveries.remove(mediaId)
        player.replaceMediaItem(player.currentMediaItemIndex, restreamed)
        player.seekTo(player.currentMediaItemIndex, position)
        player.prepare()
        return true
    }

    /**
     * Seamlessly recovers from HTTP 403 / IO Bad HTTP Status errors by invoking
     * InnerTubeX multi-client rotation fallback (iOS, Web/TV, Android TestSuite)
     * and replacing the stream in place without disturbing the playback queue.
     */
    private fun fallbackHttp403Stream(
        player: ExoPlayer,
        item: MediaItem,
        position: Long,
    ): Boolean {
        val mediaId = item.mediaId
        if (mediaId.startsWith("file://") || mediaId.startsWith("content://")) return false

        scope.launch(Dispatchers.IO) {
            TrackLog.w(
                "DhvaniMusic",
                "HTTP 403 detected for $mediaId; resolving with InnerTubeX multi-client fallback",
                about = mediaId,
            )
            val fallback = runCatching {
                com.music.dhvani.data.innertube.Innertube.resolveStreamWithFallback(mediaId)
            }.getOrNull()
            com.music.dhvani.ui.screens.PlaybackReportStore.record(
                eventType = if (fallback != null) "SOURCE_RESOLVED" else "SOURCE_FAILED",
                severity = if (fallback != null) com.music.dhvani.ui.screens.PlaybackEventSeverity.SUCCESS else com.music.dhvani.ui.screens.PlaybackEventSeverity.ERROR,
                title = item.mediaMetadata.title?.toString(),
                description = if (fallback != null) "Audio source resolved via fallback" else "Audio source resolution failed",
                mediaId = mediaId,
            )

            if (fallback != null) {
                withContext(Dispatchers.Main) {
                    val currentIdx = player.currentMediaItemIndex
                    if (player.currentMediaItem?.mediaId == mediaId) {
                        val newItem = item.buildUpon()
                            .setUri(Uri.parse(fallback.url))
                            .build()
                        recoveries.remove(mediaId)
                        player.replaceMediaItem(currentIdx, newItem)
                        player.seekTo(currentIdx, position)
                        player.prepare()
                        if (player.playWhenReady) {
                            player.play()
                        }
                        player.play()
                        TrackLog.d(
                            "DhvaniMusic",
                            "Seamlessly recovered $mediaId via ${fallback.client.clientName} client",
                            about = mediaId,
                        )
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    if (player.currentMediaItem?.mediaId == mediaId) {
                        skipPastUnplayable(mediaId, "HTTP 403 fallback exhausted")
                    }
                }
            }
        }
        return true
    }

    /**
     * Leave a track the resolver has ruled out and carry on down the queue.
     *
     * The item is left in place rather than removed: the listener queued it, and
     * the reason it cannot be played is usually temporary in a way this service
     * cannot see the end of — signing in clears an age gate, and travelling
     * clears a region block. Removing it would quietly rewrite a queue on the
     * strength of a ten-minute verdict.
     *
     * With nothing after it there is nowhere to go, and stopping is then the
     * correct end state rather than a failure to recover: the error stays on the
     * player, which is what puts a message in front of the listener — see
     * `rememberPlayerState` in
     * [PlayerConnection][com.music.dhvani.playback.PlayerConnection].
     */
    private fun skipPastUnplayable(mediaId: String, reason: String) {
        val exoPlayer = player ?: return
        if (exoPlayer.currentMediaItem?.mediaId != mediaId) return
        if (!exoPlayer.hasNextMediaItem()) {
            TrackLog.w("DhvaniMusic", "$reason — and nothing after it in the queue", about = mediaId)
            if (AppSettings.autoplay.value) {
                autoplayLoadJob?.cancel()
                autoplayLoadJob = null
                autoplaySeed = null
                loadAutoplayForCurrentTrack()
            }
            return
        }
        TrackLog.w("DhvaniMusic", "$reason — skipping to the next track", about = mediaId)
        exoPlayer.seekToNextMediaItem()
        // No play() here: an error does not clear playWhenReady, so prepare()
        // resumes exactly as far as the listener had asked for. Calling play()
        // would un-pause a queue they had paused.
        exoPlayer.prepare()
    }

    /**
     * Why [error] means "never", or null if it only means "not just now".
     *
     * Unwrapped by hand because the classification is the resolver's and the
     * exception has been through Media3's loader by the time it arrives:
     * `ExoPlaybackException` wrapping `Loader.UnexpectedLoaderException` wrapping
     * what the resolver actually threw. A shallow `is` check sees only the
     * outermost of those three.
     */
    private fun permanentReason(error: Throwable?): String? {
        var cause = error
        var depth = 0
        while (cause != null && depth++ < PERMANENT_CAUSE_DEPTH) {
            if (cause is StreamResolver.PermanentlyUnplayableException) {
                return cause.message ?: "This track cannot be played"
            }
            cause = cause.cause?.takeIf { it !== cause }
        }
        return null
    }

    /**
     * The track whose item this service is about to replace under it, so that
     * [Player.Listener.onMediaItemTransition] can tell a quality swap from the
     * queue actually moving on. Cleared by the transition it describes.
     */
    private var swappingMediaId: String? = null

    /**
     * When the audio was last cut for a quality swap, so the analytics listener
     * can say how long it stayed cut. Null except across a swap.
     */
    private var swapCutAt: Long? = null

    /**
     * The track [ExoPlayer.getAudioFormat] is currently describing.
     *
     * `audioFormat` is a property of the *renderer*, not of the queue item, and
     * it keeps naming the outgoing track's codec until the renderer has read a
     * sample of the incoming one. Anything that asks "what is playing right
     * now" in the moments after a transition is therefore told about the track
     * before it, and [adoptCachedTrack] is asked exactly there — a queue
     * advance is one of the places [lookForBetterCopy] runs from.
     *
     * Observed: 'Harleys In Hawaii' came up fifteen milliseconds after the
     * queue moved onto it, twenty seconds after the previous track had been
     * upgraded to FLAC. The renderer still said `audio/flac`, so a WebM Opus
     * stream — verified by the `1A 45 DF A3` on its cache entry — was written
     * off as "already lossless from cache" and, because that verdict is
     * recorded once and for good, never offered an upgrade again for the rest
     * of the session.
     */
    private var audioFormatFor: String? = null
    private var currentAudioInputFormat: Format? = null
    private var currentDecoderName: String? = null

    /**
     * Starts the second look for the playing track, if it settled for less
     * than was asked for — see [QualityUpgrade].
     *
     * Runs at most once per track: [QualityUpgrade.lookAgain] drops the track
     * from its pending set whatever the answer, so the repeated calls this
     * gets cost nothing after the first. It needs to be called from several
     * places for that reason — a track becomes eligible at a different moment
     * depending on how it was reached. Called only from
     * `onIsPlayingChanged`, it fired for the first track of a session and for
     * nothing after it: the queue advancing while already playing is not a
     * change in `isPlaying`, so every track but the first kept a lookup that
     * had already found its FLAC and was never asked for it.
     *
     * Eligibility has two sources, because being resolved and being played are
     * not the same event. A track the resolver saw is already marked; a track
     * served from the disk cache was never resolved at all and is judged here
     * instead — see [adoptCachedTrack] and [QualityUpgrade.adoptUnresolved].
     */
    private fun lookForBetterCopy(player: ExoPlayer) {
        val item = player.currentMediaItem ?: return
        val mediaId = item.mediaId
        val uri = item.localConfiguration?.uri
        val isDowngraded = NerdStats.current.value?.downgraded == true
        val alreadyPending = QualityUpgrade.isPending(mediaId)
        val shelved = QualityUpgrade.shelvedFor(mediaId)
        val ceiling = com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality
        val isShelvedOverBudget = shelved != null && when (ceiling) {
            com.music.dhvani.data.settings.AudioQuality.LOSSLESS -> false
            com.music.dhvani.data.settings.AudioQuality.HIGH -> shelved.format.isLossless == true
            com.music.dhvani.data.settings.AudioQuality.MEDIUM, com.music.dhvani.data.settings.AudioQuality.LOW ->
                shelved.format.isLossless == true || (shelved.format.kbps != null && shelved.format.kbps > ceiling.maxKbps)
        }
        val validShelved = if (isShelvedOverBudget) {
            QualityUpgrade.unshelve(mediaId)
            null
        } else {
            shelved
        }

        if (!alreadyPending && validShelved == null && !QualityUpgrade.couldStillUpgrade(mediaId, uri, isDowngraded)) return
        if (upgradeJob?.isActive == true) {
            if (upgradeFor == mediaId) return
            upgradeJob?.cancel()
        }
        upgradeFor = mediaId
        if (alreadyPending) {
            TrackLog.d("DhvaniMusic", "looking again for a better copy of $mediaId", about = mediaId)
        }
        upgradeJob = scope.launch(TrackLog.about(mediaId)) {
            if (validShelved != null) {
                TrackLog.d("DhvaniMusic", "re-offering the upgrade already proved for $mediaId")
                NerdStats.onLosslessRaceStart(mediaId)
                try {
                    swapIn(mediaId, validShelved)
                } finally {
                    NerdStats.onLosslessRaceEnd(mediaId)
                }
                return@launch
            }
            val knownTargetDuration = uri?.let { SourceResolver.targetIn(it).durationSec }
                ?: QualityUpgrade.targetFor(mediaId)?.durationSec
            val playingSeconds = withTimeoutOrNull(if (knownTargetDuration != null && knownTargetDuration > 0) 400L else 1_000L) {
                while (true) {
                    val ms = withContext(Dispatchers.Main) {
                        this@PlaybackService.player
                            ?.takeIf { it.currentMediaItem?.mediaId == mediaId }
                            ?.duration
                            ?: 0L
                    }
                    if (ms > 0) return@withTimeoutOrNull (ms / 1000).toInt()
                    delay(50L)
                }
                @Suppress("UNREACHABLE_CODE") null
            } ?: knownTargetDuration
            if (!QualityUpgrade.isPending(mediaId) &&
                (uri == null || !adoptCachedTrack(mediaId, uri, playingSeconds))
            ) {
                return@launch
            }
            val better = withContext(Dispatchers.IO) {
                QualityUpgrade.lookAgain(mediaId, playingSeconds)
            } ?: return@launch
            try {
                swapIn(mediaId, better)
            } finally {
                NerdStats.onLosslessRaceEnd(mediaId)
            }
        }
    }

    /**
     * Decides whether a track nothing resolved is worth a second look, now that
     * the decoder has settled enough to say what it is playing.
     *
     * Two questions that need the player rather than the queue entry:
     *
     *  - **What codec is actually coming out.** A cache entry can already hold
     *    the FLAC a previous session upgraded to, and hunting a lossless copy
     *    of a track that is already lossless buys a break in the audio for
     *    nothing. An unknown codec is not read as "lossy": it means the
     *    renderer has not been configured yet, so the track is left un-adopted
     *    and the progress sampler asks again a few seconds later. A codec the
     *    renderer is reporting for *some other track* gets the same treatment,
     *    and has to, because it is indistinguishable from an answer — see
     *    [audioFormatFor] for what it cost to read one on trust.
     *  - **Whether the listener owns the file.** A downloaded track resolves to
     *    its own copy on disk — see the resolving data source above, which
     *    answers it before the module race is ever reached, so a download has
     *    never been a candidate for substitution. Reproduced here because this
     *    path skips that resolver entirely; without it the second look would
     *    spend data replacing a file the user deliberately saved.
     *
     * @param durationSec the runtime the decoder reports, waited for by the
     *   caller — needed here to turn the size of the cache entry into a
     *   bitrate. See [cachedFloor].
     */
    private suspend fun adoptCachedTrack(mediaId: String, uri: Uri, durationSec: Int?): Boolean {
        val format = withContext(Dispatchers.Main) {
            player
                ?.takeIf { it.currentMediaItem?.mediaId == mediaId && audioFormatFor == mediaId }
                ?.audioFormat
        } ?: return false
        val mime = format.sampleMimeType ?: return false
        val videoId = uri.getQueryParameter("v") ?: return false
        val downloaded = com.music.dhvani.download.Downloads.savedUri(this, videoId) != null
        if (downloaded) return false
        val isDowngraded = NerdStats.current.value?.downgraded == true
        return QualityUpgrade.adoptUnresolved(
            mediaId = mediaId,
            uri = uri,
            target = SourceResolver.targetIn(uri),
            playingMime = mime,
            playing = withContext(Dispatchers.IO) { cachedFloor(uri, format, durationSec) },
            isDowngraded = isDowngraded,
        )
    }

    /**
     * How good the bytes already on disk are, in the only terms a track nothing
     * resolved can be measured in.
     *
     * Two measurements, in order of directness:
     *
     *  - **What the decoder says.** `Format.bitrate` is populated for the
     *    containers that carry the field, which for what Dhvani plays means
     *    MP4/AAC — the 320kbps copy a module served last session reports itself
     *    exactly.
     *  - **What the cache entry weighs.** Opus in WebM, which is what YouTube
     *    serves and so what most base entries hold, states no bitrate at all;
     *    but the rendition's full length is recorded in the cache index, and
     *    bytes over seconds *is* a bitrate. Slightly high, because container
     *    overhead counts toward the byte total and not toward the audio — which
     *    errs toward leaving the track alone, the right direction for a figure
     *    that decides whether to cut into playing audio.
     *
     * Null only when neither is available: an entry whose content length was
     * never recorded, or a runtime the decoder never reported. That is the old
     * behaviour of this path, and it is now the exception rather than the rule.
     *
     * The codec is deliberately not filled in. [StreamFormat.isLossless] reads
     * it, and a name carried over from the decoder's mime type would have to be
     * translated to be recognised — where being wrong means claiming a cached
     * stream is already lossless and abandoning the upgrade. Only the bitrate
     * is wanted here; [QualityUpgrade.adoptUnresolved] settles the lossless
     * question separately, from the mime type itself.
     */
    private fun cachedFloor(uri: Uri, format: Format, durationSec: Int?): StreamFormat? {
        format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }?.let {
            return StreamFormat(kbps = it / 1000)
        }
        val seconds = durationSec?.takeIf { it > 0 } ?: return null
        val bytes = AudioCache.contentLengthOf(uri).takeIf { it > 0 } ?: return null
        return StreamFormat(kbps = (bytes * 8 / seconds / 1000).toInt())
    }

    /** Where the playing track stands, read off the player in one hop. */
    private class SwapPoint(
        val item: MediaItem,
        val uri: String,
        val position: Long,
        val duration: Long,
    )

    /**
     * Replaces the playing track's audio with [stream], keeping the position.
     *
     * The break this causes is the whole cost of the feature, so the guards
     * are worth more than the swap is:
     *
     *  - The track must still be the one the search was started for. A skip
     *    during the lookup makes the answer worthless, not merely late.
     *  - There has to be enough of it left to be worth interrupting. Cutting
     *    the last few seconds of a song to improve the last few seconds of a
     *    song is a straight loss.
     *  - **The replacement has to be ready before anything is taken away.**
     *    See [auditionUpgrade]; this is what the break costs, so it is what
     *    the cut is bought against.
     *
     * The mechanism is [MediaItem.buildUpon] with a marked URI rather than a
     * new item: Media3 only rebuilds a media source when the replacement's
     * playback URI differs, so an item rebuilt identically would be accepted
     * and quietly keep playing the old stream.
     */


    private suspend fun swapIn(mediaId: String, stream: SourceStream) {
        val at = withContext(Dispatchers.Main) { swapPointFor(mediaId) } ?: return
        if (at.duration > 0 && at.duration - at.position < UPGRADE_MIN_REMAINING_MS) {
            TrackLog.d("DhvaniMusic", "upgrade abandoned: only ${at.duration - at.position}ms of the track left")
            return
        }

        val isDash = stream.url.contains(".mpd") || stream.format.codec.equals("dash", ignoreCase = true)
        val isHls = stream.url.contains(".m3u8") || stream.format.codec.equals("hls", ignoreCase = true)
        val isManifest = isDash || isHls

        if (withContext(Dispatchers.Main) { crossfade?.isTransitioning() } == true) {
            TrackLog.d("DhvaniMusic", "swapIn deferred for $mediaId: crossfade transition in progress")
            QualityUpgrade.shelve(mediaId, stream)
            return
        }

        // Ultra-smooth standby dual-player crossfade (zero break in audio)
        val standbySwapped = withContext(Dispatchers.Main) {
            val standby = spare
            val active = player
            val isTransitioning = crossfade?.isTransitioning() == true
            if (!isTransitioning && standby != null && active != null && !isManifest) {
                val currIdx = active.currentMediaItemIndex
                if (currIdx in 0 until active.mediaItemCount && active.currentMediaItem?.mediaId == mediaId) {
                    val wasPlaying = active.playWhenReady
                    val currentPos = active.currentPosition

                    val isDash = stream.url.contains(".mpd") || stream.format.codec.equals("dash", ignoreCase = true)
                    val isHls = stream.url.contains(".m3u8") || stream.format.codec.equals("hls", ignoreCase = true)
                    val isFlac = stream.format.isLossless == true || stream.format.codec.equals("flac", ignoreCase = true) || stream.url.contains(".flac")
                    val isMp4 = stream.format.codec.equals("mp4", ignoreCase = true) || stream.format.codec.equals("m4a", ignoreCase = true) || stream.url.contains(".mp4") || stream.url.contains(".m4a")
                    val isAac = stream.format.codec.equals("aac", ignoreCase = true) || stream.url.contains(".aac")
                    val isMp3 = stream.format.codec.equals("mp3", ignoreCase = true) || stream.url.contains(".mp3")
                    val isOpus = stream.format.codec.equals("opus", ignoreCase = true) || stream.url.contains(".opus") || stream.url.contains(".webm")

                    val resolvedMime = when {
                        isDash -> MimeTypes.APPLICATION_MPD
                        isHls -> MimeTypes.APPLICATION_M3U8
                        isFlac -> MimeTypes.AUDIO_FLAC
                        isMp4 -> MimeTypes.AUDIO_MP4
                        isAac -> MimeTypes.AUDIO_AAC
                        isMp3 -> MimeTypes.AUDIO_MPEG
                        isOpus -> MimeTypes.AUDIO_OPUS
                        else -> null
                    }

                    val builder = at.item.buildUpon()
                        .setMediaId(mediaId)
                        .setUri(Uri.parse(stream.url))
                        .setMimeType(resolvedMime)
                    val targetItem = builder.build()
                    val queueItems = (0 until active.mediaItemCount).map { i ->
                        if (i == currIdx) targetItem else active.getMediaItemAt(i)
                    }

                    standby.stop()
                    standby.clearMediaItems()
                    losslessWatchdogB.armed = false
                    standby.skipSilenceEnabled = active.skipSilenceEnabled
                    standby.repeatMode = active.repeatMode
                    standby.shuffleModeEnabled = active.shuffleModeEnabled
                    standby.playbackParameters = active.playbackParameters
                    standby.volume = 0f
                    standby.setMediaItems(queueItems, currIdx, currentPos)
                    standby.playWhenReady = wasPlaying
                    standby.prepare()
                    true
                } else false
            } else false
        }

        if (standbySwapped) {
            val standby = spare
            val active = player
            if (standby != null && active != null) {
                val startReady = SystemClock.elapsedRealtime()
                while (standby.playbackState != Player.STATE_READY && standby.playerError == null) {
                    if (SystemClock.elapsedRealtime() - startReady > 4000L) break
                    delay(25)
                }

                if (standby.playbackState == Player.STATE_READY && standby.playerError == null) {
                    withContext(Dispatchers.Main) {
                        val currActive = player ?: return@withContext
                        val currStandby = spare ?: return@withContext
                        val wasPlaying = currActive.playWhenReady
                        if (wasPlaying && currActive.isPlaying) {
                            val activePos = currActive.currentPosition
                            val standbyPos = currStandby.currentPosition
                            if (kotlin.math.abs(activePos - standbyPos) > 150L) {
                                currStandby.seekTo(currActive.currentMediaItemIndex, activePos)
                                delay(30)
                            }
                            val fadeSteps = 10
                            val stepDelay = 20L
                            for (step in 1..fadeSteps) {
                                val progress = step.toFloat() / fadeSteps.toFloat()
                                currActive.volume = ((1f - progress) * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                                currStandby.volume = (progress * HEADROOM_VOLUME).coerceIn(0f, HEADROOM_VOLUME)
                                delay(stepDelay)
                            }
                        }
                        currStandby.volume = HEADROOM_VOLUME
                        currActive.volume = 0f
                        adoptPlayer(outgoing = currActive, incoming = currStandby, isQualitySwap = true)
                        currActive.stop()
                        currActive.clearMediaItems()
                        currActive.volume = HEADROOM_VOLUME

                        QualityUpgrade.unshelve(mediaId)
                        NerdStats.onSourceStream(mediaId, stream.format)
                        StreamChoice.remember(mediaId, stream, substituted = true)
                        publishNerdStats()
                        TrackLog.d("DhvaniMusic", "auto-upgraded seamlessly via standby crossfade to ${stream.format.summary}")
                    }
                    return
                } else {
                    withContext(Dispatchers.Main) {
                        spare?.stop()
                        spare?.clearMediaItems()
                        spare?.volume = HEADROOM_VOLUME
                        active.volume = HEADROOM_VOLUME
                        if (active.playWhenReady && !active.isPlaying && active.playbackState == Player.STATE_READY) {
                            active.play()
                        }
                        QualityUpgrade.unshelve(mediaId)
                        TrackLog.d("DhvaniMusic", "standby swap timed out or errored; continuing current playback without interruption")
                    }
                    return
                }
            }
        }

        val upgradedUri = QualityUpgrade.upgradedUri(at.uri)
        val alreadyFilled = QualityUpgrade.forcedStream(Uri.parse(upgradedUri))?.url == stream.url
        QualityUpgrade.force(mediaId, stream)
        val warmedThrough = auditionUpgrade(mediaId, at, upgradedUri, stream, alreadyFilled)
            ?: (at.position + 2_000L)

        var waitedForCrossfade = 0L
        while (withContext(Dispatchers.Main) { crossfade?.isTransitioning() } == true &&
            waitedForCrossfade < UPGRADE_CROSSFADE_WAIT_TIMEOUT_MS
        ) {
            delay(UPGRADE_CROSSFADE_POLL_MS)
            waitedForCrossfade += UPGRADE_CROSSFADE_POLL_MS
        }

        withContext(Dispatchers.Main) { crossfade?.msSinceTransition() }?.let { since ->
            if (since < UPGRADE_AFTER_CROSSFADE_MS) {
                val settle = UPGRADE_AFTER_CROSSFADE_MS - since
                TrackLog.d("DhvaniMusic", "upgrade for $mediaId holding ${settle}ms; a transition just ended")
                delay(settle)
            }
        }

        withContext(Dispatchers.Main) {
            val now = swapPointFor(mediaId)
            if (crossfade?.isTransitioning() == true) {
                QualityUpgrade.shelve(mediaId, stream)
                TrackLog.d("DhvaniMusic", "upgrade for $mediaId shelved: a crossfade was still running")
                return@withContext
            }
            if (now == null) {
                QualityUpgrade.shelve(mediaId, stream)
                TrackLog.d("DhvaniMusic", "upgrade for $mediaId proved but the queue moved on; shelved")
                return@withContext
            }
            val player = player ?: return@withContext
            if (now.duration > 0 && now.duration - now.position < UPGRADE_MIN_REMAINING_MS) {
                TrackLog.d("DhvaniMusic", "upgrade abandoned: only ${now.duration - now.position}ms of the track left")
                QualityUpgrade.forget(mediaId)
                return@withContext
            }
            val isDash = stream.url.contains(".mpd") || stream.format.codec.equals("dash", ignoreCase = true)
            val isHls = stream.url.contains(".m3u8") || stream.format.codec.equals("hls", ignoreCase = true)
            val isManifest = isDash || isHls
            if (!isManifest && QualityUpgrade.forcedStream(Uri.parse(upgradedUri)) == null) {
                TrackLog.d("DhvaniMusic", "upgrade abandoned: its stream was dropped while it was being proved")
                return@withContext
            }
            if (!isManifest && now.position > warmedThrough) {
                TrackLog.d(
                    "DhvaniMusic",
                    "upgrade landing at ${now.position}ms, past warmed ${warmedThrough}ms; may buffer briefly",
                    about = mediaId,
                )
            }

            val previousFormat = NerdStats.declaredFormat(mediaId)
            swappingMediaId = mediaId
            swapCutAt = SystemClock.elapsedRealtime()
            val replacementItem = if (isDash) {
                now.item.buildUpon()
                    .setUri(Uri.parse(stream.url))
                    .setMimeType(MimeTypes.APPLICATION_MPD)
                    .build()
            } else if (isHls) {
                now.item.buildUpon()
                    .setUri(Uri.parse(stream.url))
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
            } else {
                now.item.buildUpon().setUri(upgradedUri).build()
            }
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                replacementItem,
            )
            player.seekTo(player.currentMediaItemIndex, now.position)
            player.prepare()
            if (player.playWhenReady) {
                player.play()
            }
            QualityUpgrade.unshelve(mediaId)
            TrackLog.d("DhvaniMusic", "upgraded to ${stream.format.summary} at ${now.position}ms")
            watchUpgrade(mediaId, now.uri, now.position, now.duration, previousFormat)
            if (QualityUpgrade.continueAfterLossySwap(mediaId)) {
                val firstPass = upgradeJob
                scope.launch {
                    firstPass?.join()
                    lookForBetterCopy(player)
                }
            }
            launch(Dispatchers.IO) {
                AudioCache.warmRange(Uri.parse(upgradedUri), 0, ANALYSIS_HEAD_BYTES)
            }
        }
    }

    /** Main thread. Null unless [mediaId] is still current and still un-upgraded. */
    private fun swapPointFor(mediaId: String): SwapPoint? {
        val player = player ?: return null
        val item = player.currentMediaItem ?: return null
        if (item.mediaId != mediaId) return null
        val uri = item.localConfiguration?.uri?.toString() ?: return null
        // One mid-track lossy/CD improvement must not prevent the requested lossless copy from replacing it.
        // Two marked URIs get distinct cache entries through [QualityUpgrade.upgradedUri].
        if (uri.contains("${QualityUpgrade.MARKER}=true-")) return null
        return SwapPoint(item, uri, player.currentPosition, player.duration)
    }

    /**
     * Proves the upgraded stream on a second, silent player before a note of
     * the one playing is touched.
     *
     * This is the difference between a swap that is heard and one that is not.
     * `replaceMediaItem` + `prepare` tears the old source down first and builds
     * the new one from nothing: a connection to the CDN, a container header, a
     * range request for wherever the seek lands, a decoder configured, and only
     * then audio. Measured on this device that ran to about a second of silence
     * every time, and the whole of it was spent doing work that had no reason to
     * wait for the music to stop.
     *
     * So it doesn't. A throwaway player opens the same upgraded URI, seeked to
     * where the listener is, and fills the *same on-disk cache entry* the real
     * player will read from — [QualityUpgrade.MARKER] keys that entry apart from
     * the rendition being replaced, which is what makes this safe. When the swap
     * finally happens the bytes are already local, the container is already
     * known to parse, and what is left is a decoder init. The old stream plays
     * through all of it.
     *
     * The second thing it buys is that a failed upgrade stops costing anything.
     * Every way this can go wrong — a dead URL, a 403, a truncated body, a
     * catalogue that matched the wrong cut of the song, a source that promised
     * FLAC and serves Opus — now happens to a player nobody is listening to, and
     * the answer is simply that no swap occurs. Before, all of them were
     * discovered *after* the audio had been cut, and cost a break, several
     * seconds of silence in `STATE_BUFFERING`, and a second break putting the
     * old stream back. See [watchUpgrade], which is now the backstop for this
     * rather than the first line of defence.
     *
     * Silent by construction rather than by volume: with `playWhenReady` false
     * the renderers are enabled and decode — which is all the proof needed —
     * but nothing is started and no second `AudioTrack` is ever opened. It takes
     * no audio focus and backs no session, so nothing else in the app can see it.
     *
     * @return how far into the track the upgrade is buffered and ready, or null
     *   if it never got there.
     */
    private suspend fun auditionUpgrade(
        mediaId: String,
        at: SwapPoint,
        upgradedUri: String,
        stream: SourceStream,
        renditionAlreadyFilled: Boolean,
    ): Long? {
        QualityUpgrade.beginAudition(mediaId)
        val startedAt = SystemClock.elapsedRealtime()
        val isDash = stream.url.contains(".mpd") || stream.format.codec.equals("dash", ignoreCase = true)
        val isHls = stream.url.contains(".m3u8") || stream.format.codec.equals("hls", ignoreCase = true)
        val isManifest = isDash || isHls
        if (!isManifest) {
            withContext(Dispatchers.IO) {
                // A clean entry first, because `#hifi` names a *slot* and not a
                // file. Every audition is a fresh candidate — a different catalogue,
                // a different master, a different length — and anything left under
                // that key by an earlier attempt at the same track belongs to a
                // different one of those. Media3 will happily read the two as one
                // stream, which is how a whole contiguous 32MB entry ended up
                // decoding to this:
                //
                // ```
                //   Target buffer size reached with less than 500ms of buffered media
                //   IllegalStateException: Playback stuck buffering and not loading
                // ```
                //
                // — a spliced file that cost the swap, the recovery, and seven
                // seconds of silence. The cost of being wrong the other way is one
                // re-download of a track being upgraded twice in a session, which
                // is why a re-offered upgrade is exempt: there the bytes under the
                // key are known to have come from the URL about to be used again.
                if (!renditionAlreadyFilled) AudioCache.discardRendition(Uri.parse(upgradedUri))
                // Then the opening, on its own, because the audition will not cache
                // it: a progressive source parses the container from byte zero and
                // then *seeks away*, leaving behind only the handful of bytes it
                // read before jumping. The real player has to parse the same header
                // from scratch after the swap, and it was reaching the network to do
                // it — the one read nothing can start without. Ahead of the audition
                // rather than beside it, since Media3 locks a cache entry to a
                // single writer.
                AudioCache.warmRange(Uri.parse(upgradedUri), 0, UPGRADE_HEADER_BYTES)
            }
        }
        val auditionItem = if (isDash) {
            at.item.buildUpon()
                .setUri(Uri.parse(stream.url))
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .build()
        } else if (isHls) {
            at.item.buildUpon()
                .setUri(Uri.parse(stream.url))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        } else {
            at.item.buildUpon().setUri(upgradedUri).build()
        }
        val audition = withContext(Dispatchers.Main) {
            buildAuditionPlayer().apply {
                setMediaItem(auditionItem)
                seekTo(at.position)
                prepare()
            }
        }
        val warmedThrough: Long?
        try {
            warmedThrough = withTimeoutOrNull(UPGRADE_AUDITION_MS) {
                while (true) {
                    val verdict = withContext(Dispatchers.Main) {
                        auditionVerdict(audition, at.duration, stream)
                    }
                    when (verdict) {
                        is Audition.Ready -> return@withTimeoutOrNull verdict.bufferedTo
                        is Audition.Rejected -> {
                            TrackLog.w("DhvaniMusic", "upgrade dropped before it was heard: ${verdict.why}")
                            return@withTimeoutOrNull null
                        }
                        Audition.Waiting -> delay(UPGRADE_PROVE_STEP_MS)
                    }
                }
                @Suppress("UNREACHABLE_CODE") null
            }
        } finally {
            // Not optional and not cancellable: a queue that moves on cancels
            // this job, and a player left behind holds an audio decoder and a
            // write lock on a cache entry for the rest of the session.
            withContext(NonCancellable + Dispatchers.Main) { audition.release() }
            QualityUpgrade.endAudition(mediaId)
        }
        val took = SystemClock.elapsedRealtime() - startedAt
        if (warmedThrough == null) {
            TrackLog.d("DhvaniMusic", "upgrade for $mediaId never proved itself in ${took}ms")
            return null
        }
        TrackLog.d(
            "DhvaniMusic",
            "upgrade to ${stream.format.summary} proved in ${took}ms, buffered through ${warmedThrough}ms",
        )
        // Media3 locks a cache entry to one writer, and the audition lets go of
        // its hold as the sources are released rather than as `release()`
        // returns. Swapping onto a key still held would have the real player
        // stream bytes it has already paid to cache, or block behind the lock —
        // the stall [AudioCache]'s key factory documents. Free to wait for: the
        // old stream is still playing.
        delay(AUDITION_RELEASE_MS)
        TrackLog.d("DhvaniMusic", AudioCache.cachedSummary(Uri.parse(upgradedUri)))
        return warmedThrough
    }

    /** How an audition in progress is coming along — see [auditionUpgrade]. */
    private sealed interface Audition {
        data object Waiting : Audition

        /** Good, and buffered through this position in the track. */
        class Ready(val bufferedTo: Long) : Audition

        class Rejected(val why: String) : Audition
    }

    /**
     * Main thread. Everything that has to be true before the audio is cut,
     * asked of the audition player rather than of the catalogue that made the
     * claims.
     */
    private fun auditionVerdict(
        audition: ExoPlayer,
        previousDuration: Long,
        stream: SourceStream,
    ): Audition {
        audition.playerError?.let {
            return Audition.Rejected("${it.errorCodeName} opening ${stream.format.summary}")
        }
        // The failure a mid-track swap cannot survive, and the one that never
        // raises an error: a replacement that came up short does not fail, it
        // reaches the end of what it has and reports the track as over. Caught
        // here it costs nothing at all; caught after the swap it costs the
        // listener their song. See [watchUpgrade].
        if (audition.playbackState == Player.STATE_ENDED) {
            return Audition.Rejected("replacement ended immediately")
        }
        if (audition.playbackState != Player.STATE_READY) return Audition.Waiting
        val length = audition.duration
        if (length <= 0) return Audition.Waiting
        if (previousDuration > 0) {
            val diff = abs(length - previousDuration)
            val diffOk = diff <= UPGRADE_LENGTH_SLACK_MS || (diff.toDouble() / previousDuration <= 0.15)
            if (!diffOk) {
                return Audition.Rejected("replacement is ${length}ms against ${previousDuration}ms")
            }
        }
        // What the decoder was actually configured with, against what the
        // source said it was sending. The one failure mode a claim cannot
        // catch, because the claim is the thing that is wrong: a catalogue
        // advertising FLAC and serving a transcode buys a break in the audio
        // for no gain whatsoever.
        val isDash = stream.url.contains(".mpd") || stream.format.codec.equals("dash", ignoreCase = true)
        val isHls = stream.url.contains(".m3u8") || stream.format.codec.equals("hls", ignoreCase = true)
        val mime = audition.audioFormat?.sampleMimeType
        if (mime != null && stream.format.isLossless == true && !NerdStats.isLosslessMime(mime) && !isDash && !isHls) {
            return Audition.Rejected("promised ${stream.format.summary}, decoder was handed $mime")
        }
        val buffered = audition.bufferedPosition
        return Audition.Ready(buffered)
    }

    /**
     * The throwaway player an upgrade is proved on.
     *
     * Shares the media source factory, and therefore the disk cache, with the
     * real one — which is the entire point: what this fetches is what the real
     * player reads a moment later. Deliberately plainer than the two players
     * [buildPlayer] builds, because nothing here is ever heard: stock
     * renderers, no spatial processor, no audio session, no focus, no session.
     *
     * The one thing it does not share is the load control. [farBufferingLoadControl]
     * stops at [FAR_BUFFER_BYTES], which is sized for a player that only has to
     * stay ahead of itself; this one has to buffer past a *moving* target —
     * [UPGRADE_PREBUFFER_MS] beyond wherever the listener has got to by the time
     * it finishes — and eight megabytes is under fifteen seconds of hi-res FLAC,
     * which the drift alone can eat. Held for seconds and then released with the
     * player.
     */
    private fun buildAuditionPlayer(): ExoPlayer = ExoPlayer.Builder(this)
        .setMediaSourceFactory(requireNotNull(mediaSourceFactory))
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ AUDITION_BUFFER_MS,
                    /* maxBufferMs = */ AUDITION_BUFFER_MS,
                    /* bufferForPlaybackMs = */ START_PLAYBACK_MS,
                    /* bufferForPlaybackAfterRebufferMs = */ START_PLAYBACK_MS,
                )
                .setTargetBufferBytes(AUDITION_BUFFER_BYTES)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        .build()
        .apply {
            playWhenReady = false
            volume = 0f
        }

    /**
     * Puts the old stream back if the upgraded one turns out to be broken.
     *
     * Learned the hard way: a swapped-in source that comes up short — a
     * truncated body, a CDN that answers a range request with something other
     * than the file — does not raise an error. It reports no duration, plays
     * for a few seconds and hits end-of-stream, and ExoPlayer does the correct
     * thing with a track that has ended, which is to advance to the next one.
     * The listener's song simply vanishes eight seconds in. That is a far worse
     * outcome than the lossy stream this was trying to improve on, so the new
     * source has to prove itself against the length the old one already knew
     * before it is allowed to keep the track.
     */
    private fun watchUpgrade(
        mediaId: String,
        previousUri: String,
        position: Long,
        previousDuration: Long,
        previousFormat: StreamFormat?,
    ) {
        if (previousDuration <= 0) return
        scope.launch(TrackLog.about(mediaId)) {
            val agreed = withTimeoutOrNull(UPGRADE_PROVE_MS) {
                while (true) {
                    val current = player?.takeIf { it.currentMediaItem?.mediaId == mediaId }
                        ?: return@withTimeoutOrNull false
                    val now = current.duration
                    if (now > 0) {
                        val diff = abs(now - previousDuration)
                        val lengthOk = diff <= UPGRADE_LENGTH_SLACK_MS || (previousDuration > 0 && diff.toDouble() / previousDuration <= 0.15)
                        if (!lengthOk) return@withTimeoutOrNull false
                        return@withTimeoutOrNull true
                    }
                    // The failure this whole check exists for, caught when it
                    // happens rather than at the ceiling: a replacement that
                    // came up short does not raise an error, it reaches the
                    // end of what it has and reports the track as over. That
                    // is a decisive no, and waiting out the rest of the window
                    // for it only delays the old stream coming back.
                    if (current.playbackState == Player.STATE_ENDED) return@withTimeoutOrNull false
                    delay(UPGRADE_PROVE_STEP_MS)
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (agreed == true) return@launch
            val player = player ?: return@launch
            val item = player.currentMediaItem ?: return@launch
            if (item.mediaId != mediaId) return@launch
            // State and buffered position alongside the length: a replacement
            // that loaded and disagreed about the track looks identical here
            // to one that never loaded at all, and only the second is a fault
            // in the stream rather than a wrong match.
            TrackLog.w(
                "DhvaniMusic",
                "upgrade reverted: replacement reports ${player.duration}ms against " +
                    "${previousDuration}ms (state=${player.playbackState}, " +
                    "buffered=${player.bufferedPosition}ms)",
            )
            QualityUpgrade.forget(mediaId)
            // The FLAC/whatever claim recorded when the swap went out is no
            // longer what's playing — restore what was declared before it
            // (or clear it, if nothing was), so "stats for nerds" doesn't
            // keep calling the fallback lossless after the upgrade it
            // borrowed that claim from got reverted.
            if (previousFormat != null) {
                NerdStats.onSourceStream(mediaId, previousFormat)
            } else {
                NerdStats.clearDeclared(mediaId)
            }
            swappingMediaId = mediaId
            val abandoned = item.localConfiguration?.uri
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                item.buildUpon().setUri(previousUri).build(),
            )
            player.seekTo(player.currentMediaItemIndex, position)
            player.prepare()
            if (player.playWhenReady) {
                player.play()
            }
            // Whatever the replacement wrote is a prefix of a file nothing will
            // ever finish, under a key the *next* upgrade of this track would
            // key to as well — see [AudioCache.discardRendition]. Off the main
            // thread and behind the same pause a recovery takes, because the
            // source just released still holds the entry for a moment.
            abandoned?.let {
                launch(Dispatchers.IO) {
                    delay(RECOVERY_DELAY_MS)
                    AudioCache.discardRendition(it)
                }
            }
        }
    }

    /** What [resolveWithModulePriority] settled on. */
    private sealed interface Resolved {
        data class Module(val stream: SourceStream) : Resolved
        data class YouTube(val url: String) : Resolved
    }

    /**
     * Resolves a YouTube-queued track by racing the higher-ranked modules
     * against YouTube itself, and handing whatever the modules are still doing
     * to [QualityUpgrade] if YouTube gets there first.
     *
     * Nobody gets a head start. An earlier version gave the modules six
     * seconds of silence to answer in before the fallback was even *asked*
     * for, on the reasoning that a module answering inside that window plays
     * with no seam in it. What that actually bought, on every track the
     * modules were slow on, was six seconds of nothing followed by a YouTube
     * client walk starting from cold — the wait and the seam, rather than one
     * or the other. Starting both at once removes the first of those: the
     * track begins as soon as *anything* can serve it.
     *
     * The speculative resolve this reinstates was dropped once before, for a
     * real reason — it is several round trips to `youtubei.googleapis.com`
     * competing for the same radio and connection pool as the lookup beside
     * it, and on a track the modules do have, that work is thrown away. What
     * changed is that it is no longer speculative: YouTube is now the expected
     * outcome for anything the modules don't answer quickly, so its walk is on
     * the critical path rather than hedging one. It is also coalesced and
     * cached — see [StreamResolver.resolve] — so even a discarded walk warms
     * the URL this track will want if the upgrade later falls through.
     *
     * A module that wins the race outright still wins the track, which is the
     * one thing worth keeping from the old head start: the lossless copy plays
     * from the first note and there is no swap at all. That is a narrower
     * window than it sounds, and deliberately so — read-ahead warms the
     * YouTube URL for the queue (see [AudioCache.prefetchQueue]), so on a
     * track that was read ahead the fallback answers in milliseconds and
     * almost always wins. The swap is the ordinary path now; playing from the
     * first note is the prize for a module quick enough to beat a cached URL.
     *
     * A lookup that loses is not cancelled. It is handed over still running,
     * because it is not wrong, only late, and the thing it is about to return
     * is exactly the stream that would have played seamlessly had it been
     * quicker. It finishes on its own time and the track swaps up to it
     * mid-song, which is the trade this whole path exists to make: a short
     * break in the audio, in exchange for the listener hearing something now
     * rather than waiting in silence for the good copy.
     */
    private suspend fun resolveWithModulePriority(
        videoId: String,
        target: TrackMatcher.Target,
        forceHighQuality: Boolean = false,
        forceLossless: Boolean = false,
        targetSourceId: String? = null,
    ): Resolved {
        // A substitute already broke this track once — see
        // [StreamChoice.refuseSubstitutes]. Racing the modules again would find
        // the same catalogue holding the same unplayable URL, so there is
        // nothing to race: YouTube is the one answer here that hasn't failed.
        // Skipped entirely rather than merely deprioritised, because a lookup
        // that loses is handed to [QualityUpgrade] rather than dropped, and
        // handing over the search that just cost three attempts would only
        // schedule a fourth.
        val ceiling = com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality
        val preferredSource = com.music.dhvani.data.settings.AppSettings.preferredPlaybackSource.value
        val wantsLosslessSetting = ceiling == com.music.dhvani.data.settings.AudioQuality.LOSSLESS
        val isExplicitManualForce = forceLossless || forceHighQuality || !targetSourceId.isNullOrBlank()
        if (isExplicitManualForce) {
            StreamChoice.allowSubstitutes(videoId)
            QualityUpgrade.allowUpgrades(videoId)
            OriginalVersion.unpin(videoId)
        } else if (StreamChoice.substitutesRefused(videoId) || OriginalVersion.isPinned(videoId)) {
            return Resolved.YouTube(StreamResolver.resolve(videoId))
        }
        // Check if an upgraded stream was already proved or shelved for this track
        QualityUpgrade.shelvedFor(videoId)?.let { shelved ->
            val isOverBudget = when (ceiling) {
                com.music.dhvani.data.settings.AudioQuality.LOSSLESS -> false
                com.music.dhvani.data.settings.AudioQuality.HIGH -> shelved.format.isLossless == true
                com.music.dhvani.data.settings.AudioQuality.MEDIUM, com.music.dhvani.data.settings.AudioQuality.LOW ->
                    shelved.format.isLossless == true || (shelved.format.kbps != null && shelved.format.kbps > ceiling.maxKbps)
            }
            if (isOverBudget) {
                QualityUpgrade.unshelve(videoId)
            } else {
                TrackLog.d("DhvaniMusic", "Using shelved upgrade for $videoId directly at track start", about = videoId)
                NerdStats.onSourceStream(videoId, shelved.format)
                StreamChoice.remember(videoId, shelved, substituted = true)
                return Resolved.Module(shelved)
            }
        }

        // Check if a pre-warmed or pre-chosen stream already exists from prefetch
        if (targetSourceId.isNullOrBlank()) {
            StreamChoice.of(videoId)?.let { chosen ->
                val isLosslessChoice = chosen.format.isLossless == true
                if (isLosslessChoice || !wantsLosslessSetting) {
                    TrackLog.d("DhvaniMusic", "Using pre-warmed StreamChoice for $videoId: ${chosen.format.summary}", about = videoId)
                    NerdStats.onSourceStream(videoId, chosen.format)
                    return Resolved.Module(chosen)
                }
            }
        }

        NerdStats.onLosslessRaceStart(videoId)
        // Both legs are parented to the service's scope rather than to the
        // caller, so neither inherits whose track this is — see
        // [TrackLog.about]. Without it the module walk and the client walk both
        // log from a scope that knows nothing, which is most of what a resolve
        // has to say about itself.
        val allowLossless = ceiling == com.music.dhvani.data.settings.AudioQuality.LOSSLESS
        val req = when {
            forceLossless -> StreamRequest.Lossless
            forceHighQuality -> StreamRequest.Best
            else -> SourceResolver.requestForNow()
        }
        val isOriginalPinned = OriginalVersion.isPinned(videoId)
        val wantsHighQuality = !isOriginalPinned && (
            ceiling == com.music.dhvani.data.settings.AudioQuality.LOSSLESS ||
            ceiling == com.music.dhvani.data.settings.AudioQuality.HIGH ||
            preferredSource == "JIOSAAVN" ||
            preferredSource == "LOSSLESS" ||
            !targetSourceId.isNullOrBlank() ||
            SourceRegistry.configs.value.any { it.id == preferredSource }
        )

        val isManualChoice = forceLossless || forceHighQuality || !targetSourceId.isNullOrBlank()
        val timeoutMs = if (isManualChoice) 12000L else 8000L
        val lookup = scope.async(Dispatchers.IO + TrackLog.about(videoId)) {
            withTimeoutOrNull(timeoutMs) { SourceResolver.substituteForYouTube(target, req, targetSourceId) }
        }
        // Fast start: YouTube starts immediately with zero delay
        val fallback = scope.async(Dispatchers.IO + TrackLog.about(videoId)) {
            runCatching { StreamResolver.resolve(videoId) }
        }

        // Fast Start (Instant Play + Background Lossless Upgrade):
        // If lossless lookup answers in <300ms, start directly on it.
        // If it takes longer (e.g. Kuwo oiapi takes 1-3s), start playback immediately on fallback
        // and let QualityUpgrade seamlessly upgrade to FLAC in the background!
        val quick: SourceStream? = select<SourceStream?> {
            lookup.onAwait { it }
            fallback.onAwait { resolved -> if (resolved.isSuccess) null else lookup.await() }
        }

        if (quick != null) {
            val isDash = quick.url.contains(".mpd") || quick.format.codec.equals("dash", ignoreCase = true)
            val isHls = quick.url.contains(".m3u8") || quick.format.codec.equals("hls", ignoreCase = true)
            if (isDash || isHls) {
                // DASH or HLS manifest cannot be fed directly into ProgressiveMediaSource via ResolvingDataSource.
                // Shelve the proved DASH/HLS stream and immediately cut active player over to Dash/HlsMediaSource.
                fallback.cancel()
                NerdStats.onLosslessRaceEnd(videoId)
                NerdStats.onSourceStream(videoId, quick.format)
                StreamChoice.remember(videoId, quick, substituted = true)
                QualityUpgrade.forget(videoId)
                scope.launch(Dispatchers.Main) {
                    val curr = player ?: return@launch
                    val index = (0 until curr.mediaItemCount).firstOrNull { curr.getMediaItemAt(it).mediaId == videoId }
                        ?: if (curr.currentMediaItem?.mediaId == videoId) curr.currentMediaItemIndex else -1
                    if (index >= 0) {
                        val currentItem = curr.getMediaItemAt(index)
                        val manifestMime = if (isHls) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD
                        val manifestItem = currentItem.buildUpon()
                            .setUri(Uri.parse(quick.url))
                            .setMimeType(manifestMime)
                            .build()
                        curr.replaceMediaItem(index, manifestItem)
                        if (index == curr.currentMediaItemIndex) {
                            curr.prepare()
                            curr.play()
                        }
                    }
                }
                // Return fallback URL to allow ProgressiveMediaSource to die gracefully while manifest replaces it
                val dummyUrl = runCatching { fallback.await().getOrNull() }.getOrNull() ?: quick.url
                return Resolved.YouTube(dummyUrl)
            } else {
                fallback.cancel()
                val reqIsLossless = req is StreamRequest.Lossless || com.music.dhvani.data.settings.AppSettings.effectiveAudioQuality == com.music.dhvani.data.settings.AudioQuality.LOSSLESS
                val hasHiResSource = com.music.dhvani.data.sources.SourceRegistry.active().any {
                    (it.kind == com.music.dhvani.data.sources.SourceKind.CUSTOM_MODULE ||
                     it.kind == com.music.dhvani.data.sources.SourceKind.MODULE ||
                     it.kind == com.music.dhvani.data.sources.SourceKind.TIDAL ||
                     it.kind == com.music.dhvani.data.sources.SourceKind.KUWO ||
                     it.kind == com.music.dhvani.data.sources.SourceKind.MONOCHROME) && it.kind.canServeLossless
                }
                val isBelow = quick.belowRequest ||
                    (reqIsLossless && quick.format.isLossless != true) ||
                    (reqIsLossless && !quick.format.isHiRes && hasHiResSource)
                if (isBelow) {
                    val settled = QualityUpgrade.settledForLess(
                        mediaId = videoId,
                        target = target,
                        inFlight = null,
                        playing = quick.format,
                    )
                    if (!settled) NerdStats.onLosslessRaceEnd(videoId)
                } else {
                    NerdStats.onLosslessRaceEnd(videoId)
                }
                return Resolved.Module(quick)
            }
        }

        val url = fallback.await().getOrThrow()
        // Fast start: YouTube won the quick race.
        // Start playback promptly while parallel search continues for a better version of the same recording.
        val ytBitrate = NerdStats.pickedBitrateKbps(videoId) ?: 160
        val playingFormat = StreamFormat(source = "Standard Opus", codec = "opus", kbps = ytBitrate)
        val pending = QualityUpgrade.settledForLess(
            mediaId = videoId,
            target = target,
            inFlight = lookup.takeIf { lookup.isActive },
            playing = playingFormat,
        )
        if (!pending) NerdStats.onLosslessRaceEnd(videoId)
        return Resolved.YouTube(url)
    }

    /**
     * Publishes what the decoder is really being fed, for "stats for nerds".
     *
     * Bitrate is the awkward one: YouTube's WebM and MP4 containers carry no
     * bitrate field, so [Format.bitrate] arrives as `NO_VALUE` and the honest
     * figure is whatever named this stream instead. The source's own figure
     * comes ahead of YouTube's because a track can have both: one resolved
     * through YouTube and then upgraded to a module stream mid-song has a
     * stale 160 sitting in [NerdStats.pickedBitrateKbps] describing audio that
     * stopped playing several seconds ago. Anything still unknown is left null
     * for the UI to omit — better a shorter line than a made-up number.
     */
    private fun publishNerdStats() {
        val player = player ?: return
        val format = player.audioFormat
        val mediaId = player.currentMediaItem?.mediaId
        val streamChoice = mediaId?.let { StreamChoice.of(it) }
        val declared = NerdStats.declaredFormat(mediaId) ?: streamChoice?.format
        val uri = player.currentMediaItem?.localConfiguration?.uri
        val actualStreamUrl = streamChoice?.url
            ?: (uri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString())
        val streamUri = actualStreamUrl?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: uri
        val host = streamUri?.host.orEmpty().lowercase()

        val inputFormat = currentAudioInputFormat.takeIf { audioFormatFor == mediaId }
        val streamMime = inputFormat?.sampleMimeType
            ?: player.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }?.let { it.getTrackFormat(0).sampleMimeType }
            ?: format?.sampleMimeType

        val isOpusActual = streamMime?.contains("opus", ignoreCase = true) == true ||
            declared?.codec?.contains("opus", ignoreCase = true) == true ||
            declared?.source?.contains("Opus", ignoreCase = true) == true ||
            host.contains("googlevideo") || host.contains("youtube")

        val isAacActual = !isOpusActual && (
            streamMime?.contains("mp4", ignoreCase = true) == true ||
            streamMime?.contains("aac", ignoreCase = true) == true ||
            declared?.codec?.contains("aac", ignoreCase = true) == true ||
            declared?.source?.contains("AAC", ignoreCase = true) == true ||
            declared?.source?.contains("Saavn", ignoreCase = true) == true ||
            host.contains("saavn") || host.contains("jiosaavn")
        )

        val isFlacActual = !isOpusActual && !isAacActual && (
            streamMime?.contains("flac", ignoreCase = true) == true ||
            declared?.isLossless == true ||
            declared?.codec?.contains("flac", ignoreCase = true) == true ||
            declared?.source?.contains("flac", ignoreCase = true) == true ||
            declared?.source?.contains("qobuz", ignoreCase = true) == true ||
            declared?.source?.contains("lossless", ignoreCase = true) == true ||
            declared?.source?.contains("hi-res", ignoreCase = true) == true ||
            host.contains("qobuz") || host.contains("akamaized") ||
            host.contains("kuwo") || host.contains("tidal")
        )

        val matchingAddon = SourceRegistry.configs.value.firstOrNull { cfg ->
            cfg.enabled && cfg.baseUrl.isNotBlank() && runCatching {
                val addonHost = Uri.parse(cfg.baseUrl).host.orEmpty().lowercase()
                addonHost.isNotBlank() && host.contains(addonHost)
            }.getOrDefault(false)
        }

        val resolvedSource = when {
            isOpusActual -> {
                if (streamUri?.scheme == "file" || streamUri?.scheme == "content" || mediaId?.startsWith("local_") == true) "Local Audio"
                else "Standard Opus"
            }
            isAacActual -> {
                if (streamUri?.scheme == "file" || streamUri?.scheme == "content" || mediaId?.startsWith("local_") == true) "Local Audio"
                else "High Quality AAC"
            }
            isFlacActual -> {
                val depth = format?.pcmEncoding?.takeIf { it != Format.NO_VALUE && it > 0 }?.let(::bitDepthOf) ?: declared?.bitDepth ?: 16
                val rate = format?.sampleRate?.takeIf { it != Format.NO_VALUE && it > 0 } ?: declared?.sampleRateHz?.takeIf { it > 0 } ?: 44100
                val isHiRes = depth > 16 || rate > 48000

                when {
                    declared != null && !declared.source.isNullOrBlank() -> {
                        val s = declared.source
                        if (isHiRes && !s.contains("Hi-Res", ignoreCase = true) && !s.contains("Studio Master", ignoreCase = true)) {
                            "$s Hi-Res"
                        } else s
                    }
                    matchingAddon != null -> {
                        if (isHiRes) "${matchingAddon.displayName} Hi-Res" else "${matchingAddon.displayName} Lossless"
                    }
                    host.contains("qobuz") || host.contains("akamaized") -> {
                        if (isHiRes) "Qobuz Studio Master Hi-Res" else "Qobuz Studio Master Lossless"
                    }
                    host.contains("kuwo") -> "Kuwo FLAC Master"
                    host.contains("tidal") -> "TIDAL HiFi"
                    else -> {
                        val activeLossless = SourceRegistry.configs.value.firstOrNull { it.enabled && it.kind.canServeLossless && it.displayName.isNotBlank() }
                        val baseName = activeLossless?.displayName ?: "Lossless FLAC"
                        if (isHiRes) "$baseName Hi-Res" else baseName
                    }
                }
            }
            declared != null && !declared.source.isNullOrBlank() -> declared.source
            matchingAddon != null -> matchingAddon.displayName
            host.contains("qobuz") || host.contains("akamaized") -> "Qobuz Studio Master"
            host.contains("kuwo") -> "Kuwo FLAC Master"
            host.contains("tidal") -> "TIDAL HiFi"
            host.contains("saavn") || host.contains("jiosaavn") -> "High Quality AAC"
            streamUri?.scheme == "file" || streamUri?.scheme == "content" || mediaId?.startsWith("local_") == true -> "Local Audio"
            host.contains("googlevideo") || host.contains("youtube") -> "Standard Opus"
            else -> "Standard Opus"
        }

        val isFlacOrLossless = isFlacActual

        val resolvedDepth = when {
            isFlacOrLossless -> {
                format?.pcmEncoding?.takeIf { it != Format.NO_VALUE && it > 0 }?.let(::bitDepthOf)
                    ?: declared?.bitDepth
                    ?: if (resolvedSource.contains("Hi-Res", ignoreCase = true) || resolvedSource.contains("Studio Master", ignoreCase = true)) 24
                    else 16
            }
            isOpusActual || isAacActual -> 16
            else -> format?.pcmEncoding?.takeIf { it != Format.NO_VALUE && it > 0 }?.let(::bitDepthOf) ?: declared?.bitDepth ?: 16
        }

        val resolvedChannels = format?.channelCount?.takeIf { it != Format.NO_VALUE && it > 0 } ?: 2

        val resolvedSampleRate = when {
            isOpusActual -> 48000
            isAacActual -> format?.sampleRate?.takeIf { it != Format.NO_VALUE && it > 0 } ?: declared?.sampleRateHz?.takeIf { it > 0 } ?: 44100
            isFlacOrLossless -> format?.sampleRate?.takeIf { it != Format.NO_VALUE && it > 0 } ?: declared?.sampleRateHz?.takeIf { it > 0 } ?: 44100
            else -> format?.sampleRate?.takeIf { it != Format.NO_VALUE && it > 0 } ?: 44100
        }

        val streamContentLength = streamChoice?.contentLength
            ?: (if (uri != null) AudioCache.contentLengthOf(uri).takeIf { it > 0 } else null)

        var flacBitrate: Int? = null
        if (isFlacOrLossless) {
            val durationMs = player.duration.takeIf { it > 0 }
                ?: (streamChoice?.durationSec?.toLong()?.times(1000L))
            if (durationMs != null && streamContentLength != null && durationMs > 0) {
                val calcKbps = ((streamContentLength * 8L) / durationMs).toInt()
                if (calcKbps in 300..15000) {
                    flacBitrate = calcKbps
                }
            }
            if (flacBitrate == null) {
                val declaredKbps = declared?.kbps?.takeIf { it in 400..1800 }
                if (declaredKbps != null) {
                    flacBitrate = declaredKbps
                } else {
                    val depth = resolvedDepth ?: 16
                    val pcmRateKbps = (resolvedSampleRate.toLong() * resolvedChannels.toLong() * depth.toLong()) / 1000L
                    val ratio = if (depth >= 24) 52L else 58L
                    flacBitrate = (pcmRateKbps * ratio / 100L).toInt()
                }
            }
        }

        val resolvedBitrateKbps = when {
            isFlacOrLossless -> {
                flacBitrate
                    ?: format?.bitrate?.takeIf { it != Format.NO_VALUE && it >= 500_000 }?.div(1000)
                    ?: declared?.kbps?.takeIf { it in 400..1800 }
            }
            isOpusActual -> {
                format?.bitrate?.takeIf { it != Format.NO_VALUE && it in 50_000..320_000 }?.div(1000)
                    ?: NerdStats.pickedBitrateKbps(mediaId)?.takeIf { it in 50..320 }
                    ?: 160
            }
            isAacActual -> {
                format?.bitrate?.takeIf { it != Format.NO_VALUE && it in 64_000..320_000 }?.div(1000)
                    ?: declared?.kbps?.takeIf { it in 64..320 }
                    ?: NerdStats.pickedBitrateKbps(mediaId)?.takeIf { it in 64..320 }
                    ?: 320
            }
            else -> {
                format?.bitrate?.takeIf { it != Format.NO_VALUE && it in 50_000..320_000 }?.div(1000)
                    ?: declared?.kbps?.takeIf { it in 50..320 }
                    ?: NerdStats.pickedBitrateKbps(mediaId)?.takeIf { it in 50..320 }
            }
        }

        val activeDecoder = AudioDecoderResolver.resolveDecoderName(
            currentDecoder = currentDecoderName ?: AudioOutputStatus.current.value.decoderName,
            mimeType = if (isFlacOrLossless) "audio/flac" else if (isAacActual) "audio/mp4a-latm" else if (isOpusActual) "audio/opus" else format?.sampleMimeType,
            isLossless = isFlacOrLossless,
        )

        currentDecoderName = activeDecoder
        if (AudioOutputStatus.current.value.decoderName != activeDecoder) {
            AudioOutputStatus.publishDecoder(activeDecoder)
        }

        val isSearching = mediaId != null && (mediaId in NerdStats.racingLossless.value || QualityUpgrade.isPending(mediaId))
        NerdStats.current.value = NerdStats.Snapshot(
            mimeType = if (isFlacOrLossless) "audio/flac" else if (isAacActual) "audio/mp4a-latm" else if (isOpusActual) "audio/opus" else format?.sampleMimeType,
            bitrateKbps = resolvedBitrateKbps,
            sampleRateHz = resolvedSampleRate,
            channels = resolvedChannels,
            bitDepth = resolvedDepth,
            claimed = declared,
            sourceName = resolvedSource,
            decoderName = activeDecoder,
            isSearchingBetterQuality = isSearching,
            fileSizeBytes = streamContentLength,
        )
    }

    /**
     * PCM sample depth the renderer settled on, in bits.
     *
     * This is the figure that decides whether a hi-res file is being played as
     * one. A 24-bit FLAC whose renderer reports 16-bit PCM has been truncated
     * somewhere between the decoder and the sink, and no other number on the
     * stats line would show it — the sample rate and the codec both survive
     * that unharmed.
     *
     * `ENCODING_INVALID` and `NO_VALUE` mean the renderer hasn't said, which is
     * common for pass-through and for formats decoded straight to float, and
     * is reported as unknown rather than as a failure.
     */
    private fun bitDepthOf(pcmEncoding: Int): Int? = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
        C.ENCODING_PCM_FLOAT -> 32
        else -> null
    }

    /** Snapshot the queue so the next launch can open where this one stopped. */
    private fun saveQueue() {
        val player = player ?: return
        if (player.mediaItemCount == 0) return
        LastPlayed.save(
            songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() },
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
        )
    }

    /**
     * Tell the home-screen widgets what is playing.
     *
     * Kept out of [saveQueue] even though every caller does both: that one also
     * runs from the per-second sampler in [reportProgress], and pushing a bitmap
     * to the launcher once a second would be a lot of work to redraw the same
     * picture.
     *
     * [playing] overrides what the player reports, for the one caller that knows
     * better than it does — teardown, where the player is still nominally set to
     * play right up to the moment it is released.
     */
    private var widgetLyricsTickerJob: kotlinx.coroutines.Job? = null
    private var lastWidgetLyricKey: String? = null

    private fun ensureWidgetLyricsTicker(playing: Boolean) {
        if (!playing) {
            widgetLyricsTickerJob?.cancel()
            widgetLyricsTickerJob = null
            return
        }
        if (widgetLyricsTickerJob?.isActive == true) return
        widgetLyricsTickerJob = scope.launch {
            while (isActive) {
                kotlinx.coroutines.delay(500L)
                val exoPlayer = player ?: break
                if (!exoPlayer.isPlaying) break
                val song = exoPlayer.currentMediaItem?.toSong() ?: continue
                val cachedLyrics = com.music.dhvani.data.lyrics.LyricsRepository.getCached(song.videoId)?.lines.orEmpty()
                if (cachedLyrics.isEmpty()) continue
                val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val activeIdx = cachedLyrics.indexOfLast { it.timeMs <= posMs && it.text.isNotBlank() }.coerceAtLeast(0)
                val key = "${song.videoId}#$activeIdx"
                if (key != lastWidgetLyricKey) {
                    lastWidgetLyricKey = key
                    publishWidgetState()
                }
            }
        }
    }

    private fun publishWidgetState(playing: Boolean? = null) {
        val exoPlayer = player ?: return
        val song = exoPlayer.currentMediaItem?.toSong() ?: return
        val cachedLyrics = com.music.dhvani.data.lyrics.LyricsRepository.getCached(song.videoId)?.lines.orEmpty()
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val activeIdx = cachedLyrics.indexOfLast { it.timeMs <= posMs && it.text.isNotBlank() }.coerceAtLeast(0)
        lastWidgetLyricKey = "${song.videoId}#$activeIdx"
        val widgetLyrics = cachedLyrics.drop(activeIdx).filter { it.text.isNotBlank() }.take(4).map { it.text }
        val isNowPlaying = playing ?: exoPlayer.playWhenReady
        ensureWidgetLyricsTicker(isNowPlaying)
        MediaWidgetSnapshot.save(
            this,
            MediaWidgetSnapshot(
                mediaId = song.videoId,
                title = song.title,
                artist = song.artist,
                artworkUrl = song.thumbnailUrl,
                // playWhenReady, not isPlaying — see MediaWidgetSnapshot.isPlaying.
                isPlaying = isNowPlaying,
                hasPrevious = exoPlayer.hasPreviousMediaItem(),
                hasNext = exoPlayer.hasNextMediaItem(),
                lyric1 = widgetLyrics.getOrElse(0) { "" },
                lyric2 = widgetLyrics.getOrElse(1) { "" },
                lyric3 = widgetLyrics.getOrElse(2) { "" },
                lyric4 = widgetLyrics.getOrElse(3) { "" },
            ),
        )
        MediaWidget.refresh(this)
        com.music.dhvani.widget.PlaybackTile.refresh(this)
    }

    /**
     * Hands the cache the queue ahead of the one playing: [AudioCache.QUEUE_DEPTH]
     * tracks is more than it does anything with, but it decides that, not this.
     */
    private fun prefetchAround(player: ExoPlayer) {
        val nextIndex = player.nextMediaItemIndex
        val upcoming = if (nextIndex != C.INDEX_UNSET) {
            val end = (nextIndex + AudioCache.QUEUE_DEPTH - 1).coerceAtMost(player.mediaItemCount - 1)
            (nextIndex..end).map { index ->
                val item = player.getMediaItemAt(index)
                // The title, artist and runtime the item was built with — see
                // [Song.toMediaItem]. Read here, on the player's own thread,
                // because read-ahead runs off the queue rather than off the
                // session and has no other way to reach the track's metadata.
                AudioCache.Upcoming(
                    mediaId = item.mediaId,
                    target = item.localConfiguration?.uri
                        ?.let(SourceResolver::targetIn)
                        ?: TrackMatcher.Target("", ""),
                )
            }
        } else {
            emptyList()
        }
        AudioCache.prefetchQueue(upcoming)
    }

    /**
     * Feeds played-seconds to [PlaybackTracker]. The tracker can't read the
     * player itself — ExoPlayer is confined to this thread — and a history
     * entry with no watchtime behind it barely registers as a listen, so the
     * sampling has to come from here.
     */
    private fun reportProgress() {
        scope.launch {
            var lastHeartbeatTime = 0L
            while (isActive) {
                // Re-read every tick rather than captured once: the session
                // moves between two players, and a sampler pinned to the one
                // that happened to be first would go on reporting a player that
                // has been silent since the last crossfade.
                val player = this@PlaybackService.player
                if (player != null && player.isPlaying) {
                    lastPositionSeconds = player.currentPosition / 1000
                    player.currentMediaItem?.mediaId?.let {
                        PlaybackTracker.onProgress(it, lastPositionSeconds)
                    }
                    // The device's own listening record — see [ListeningRecorder],
                    // which counts wall-clock time between ticks rather than
                    // reading the position. This loop is the only place in the app
                    // that ticks exactly while audio is coming out, which is what
                    // makes it the right place to count from.
                    val song = player.currentMediaItem?.toSong()
                    song?.let {
                        ListeningRecorder.onSample(it, player.duration)
                    }
                    // Same cadence for the resume point: the process can be
                    // killed at any moment without another callback arriving.
                    saveQueue()
                    // The renderer can settle on its format a moment after the
                    // track change, which no callback of ours follows up on.
                    publishNerdStats()
                    // The backstop for the second look. The callbacks that
                    // start it fire at moments a track may not be resolved
                    // yet — the resolve happens on the loader thread when the
                    // source is opened, which for a track skipped to directly
                    // is after its own transition has been and gone. Cheap to
                    // repeat: it returns immediately unless the track is
                    // pending and nothing is already looking.
                    lookForBetterCopy(player)

                    // Continuous background telemetry heartbeat every 2 minutes (120 seconds)
                    // Keeps active status online and current playing track up to date
                    // even if the user cleared the app from recent apps.
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastHeartbeatTime >= 120_000L) {
                        lastHeartbeatTime = now
                        com.music.dhvani.data.telemetry.TelemetryManager.reportBackgroundHeartbeat(song, isPlaying = true)
                    }
                }
                delay(PROGRESS_SAMPLE_MS)
            }
        }
    }

    /**
     * Pause when the sleep timer runs out.
     *
     * `collectLatest` is what makes re-setting the timer work: the pending wait
     * is cancelled and restarted on the new deadline instead of both firing.
     */
    private fun watchSleepTimer() {
        scope.launch {
            SleepTimer.deadline.collectLatest { deadline ->
                if (deadline == null) return@collectLatest
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining > 0) delay(remaining)
                player?.pause()
                SleepTimer.cancel()
            }
        }
    }

    /**
     * Buffers as far ahead as a whole track rather than a rolling window.
     *
     * Media3's audio default stops loading at 13 buffer segments — around 830kB,
     * or 40 seconds of a 160kbps stream — and everything past that is fetched
     * only as playback consumes it. Since the data source writes through to
     * [AudioCache], how far ahead the player loads is also how much of the
     * track ends up on disk, and a seek past the buffered part is the one that
     * has to wait on the network.
     *
     * This matters for the track playback *starts* on. Everything after it is
     * on disk in full before it is reached, read ahead while it was still the
     * queued track — a first track has had no such chance.
     *
     * The byte ceiling is what governs; the duration is set past any song so
     * that it never becomes the binding constraint.
     *
     * Two further departures from the defaults, both about how long the
     * listener waits for sound:
     *
     *  - **Back buffer.** Media3 keeps nothing behind the playhead, so a seek
     *    *backwards* drops the buffer and reloads, while a seek forwards lands
     *    in samples already held. Half a minute of history closes that gap for
     *    the seek people actually make — nudging back a few seconds to catch a
     *    lyric — and it is deliberately no longer than that. The byte ceiling
     *    above counts *everything* the player holds, history included, so a
     *    back buffer wide enough to keep a whole track would spend the entire
     *    read-ahead budget on audio already heard: past the ceiling, loading
     *    stops, and since every second played moves a second from the front of
     *    the buffer to the back, the total never falls again and it never
     *    restarts. Read-ahead collapses and the track stalls every couple of
     *    seconds for the rest of its length. Seeking further back than this
     *    window is a disk read anyway, not a network one — [AudioCache] has
     *    written every byte already played.
     *  - **Thresholds to (re)start playback.** The defaults — 2.5s of audio
     *    before starting, 5s before resuming after a rebuffer — are sized for
     *    streaming video over a network that might stall again. Here the bytes
     *    are usually already on disk, so those seconds are spent waiting on a
     *    buffer that fills instantly and are simply dead air after a seek.
     *    Resuming is given more room than starting: a stall means the network
     *    is genuinely struggling, and coming back with a second of audio in
     *    hand only buys the next stall.
     */
    private fun farBufferingLoadControl() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 20_000,
            /* maxBufferMs = */ FAR_BUFFER_MS,
            /* bufferForPlaybackMs = */ START_PLAYBACK_MS,
            /* bufferForPlaybackAfterRebufferMs = */ RESUME_PLAYBACK_MS,
        )
        .setTargetBufferBytes(FAR_BUFFER_BYTES)
        .setPrioritizeTimeOverSizeThresholds(false)
        .setBackBuffer(/* backBufferDurationMs = */ BACK_BUFFER_MS, /* retainBackBufferFromKeyframe = */ true)
        .build()

    /**
     * Renderers whose audio sink only skips silence worth skipping.
     *
     * Media3's stock threshold is 100ms, which eats the breaths, rests and
     * pre-chorus beats *inside* a song — the setting reads as "make the music
     * sound rushed" rather than "trim dead air". A second-long floor leaves
     * musical pauses alone and still collapses the run-in and run-out of a
     * track. Everything else about the chain stays default, so
     * `skipSilenceEnabled` keeps driving it as before.
     */
    private fun silenceSkippingRenderers(
        spatial: SpatialAudioProcessor,
        transition: TransitionFilterProcessor,
        equalizer: EqualizerProcessor,
        reverb: com.music.dhvani.playback.audio.ReverbAudioProcessor,
        watchdog: LosslessStallWatchdogAudioProcessor,
    ) = object : DefaultRenderersFactory(this) {
        init {
            val configuredFloatOutput = shouldEnableFloatOutput()
            setEnableAudioFloatOutput(configuredFloatOutput)
            // Always prefer clean software FLAC decoding over buggy OEM/c2 hardware decoders that discard buffers
            setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val selector = if (mimeType == MimeTypes.AUDIO_FLAC) {
                    MediaCodecSelector.PREFER_SOFTWARE
                } else {
                    MediaCodecSelector.DEFAULT
                }
                val candidates = selector.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
                if (mimeType == MimeTypes.AUDIO_FLAC) {
                    candidates.filterNot { AudioOutputPolicy.isUnsafeFloatFlacDecoder(it.name) }
                } else {
                    candidates
                }
            }
        }

        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioTrackProvider(object : DefaultAudioSink.AudioTrackProvider {
                private val defaultProvider = androidx.media3.exoplayer.audio.DefaultAudioTrackProvider()
                override fun getAudioTrack(
                    audioTrackConfig: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig,
                    audioAttributes: androidx.media3.common.AudioAttributes,
                    audioSessionId: Int,
                    context: Context?,
                ): android.media.AudioTrack {
                    val track = defaultProvider.getAudioTrack(audioTrackConfig, audioAttributes, audioSessionId, context)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        preferredAudioDeviceInfo?.let { dev ->
                            val set = track.setPreferredDevice(dev)
                            Log.d("MediaOutput", "Newly created AudioTrack.setPreferredDevice(${dev.productName}, type=${dev.type}) returned: $set")
                        }
                    }
                    attachRoutingListener(track)
                    return track
                }
            })
            .setAudioProcessorChain(
                DefaultAudioSink.DefaultAudioProcessorChain(
                    // Equalizer and reverb run before spatial widening and transition filtering
                    arrayOf(equalizer, spatial, reverb, transition, watchdog),
                    SilenceSkippingAudioProcessor(
                        MIN_SILENCE_US,
                        SilenceSkippingAudioProcessor.DEFAULT_SILENCE_RETENTION_RATIO,
                        SilenceSkippingAudioProcessor.DEFAULT_MAX_SILENCE_TO_KEEP_DURATION_US,
                        SilenceSkippingAudioProcessor.DEFAULT_MIN_VOLUME_TO_KEEP_PERCENTAGE,
                        SilenceSkippingAudioProcessor.DEFAULT_SILENCE_THRESHOLD_LEVEL,
                    ),
                    SonicAudioProcessor(),
                ),
            )
            .build()
    }

    private var preferredAudioDeviceInfo: android.media.AudioDeviceInfo? = null
    private var isApplyingAudioRoute: Boolean = false
    private var activeAudioTrack: android.media.AudioTrack? = null

    private fun attachRoutingListener(track: android.media.AudioTrack) {
        activeAudioTrack = track
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val listener = android.media.AudioRouting.OnRoutingChangedListener { router ->
                val routedDev = router.routedDevice
                Log.d("MediaOutput", "Hardware AudioTrack routing changed: name=${routedDev?.productName}, type=${routedDev?.type}")
                AudioOutputStatus.onActiveDeviceConfirmed(applicationContext, routedDev)
            }
            track.addOnRoutingChangedListener(listener, Handler(Looper.getMainLooper()))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            track.routedDevice?.let { dev ->
                Log.d("MediaOutput", "Initial hardware AudioTrack routed to: name=${dev.productName}, type=${dev.type}")
                AudioOutputStatus.onActiveDeviceConfirmed(applicationContext, dev)
            }
        }
    }

    /**
     * Push current settings onto a player. Called for both: whichever one is
     * idle right now is the one the next transition will start a song on, so it
     * cannot be left on stale settings.
     */
    private fun applySettings(player: ExoPlayer) {
        player.skipSilenceEnabled = AppSettings.skipSilence.value
        player.playbackParameters = androidx.media3.common.PlaybackParameters(
            AppSettings.playbackSpeed.value,
            AppSettings.playbackPitch.value
        )
    }

    /** Runs [body] against both players, in whichever roles they currently hold. */
    private inline fun eachPlayer(body: (ExoPlayer) -> Unit) {
        player?.let(body)
        spare?.let(body)
    }

    private fun observeSettings() {
        scope.launch {
            AppSettings.skipSilence.collect { on -> eachPlayer { it.skipSilenceEnabled = on } }
        }
        scope.launch {
            // Observe speed & pitch together and update playback parameters
            combine(AppSettings.playbackSpeed, AppSettings.playbackPitch) { speed, pitch ->
                speed to pitch
            }.collect { (speed, pitch) ->
                if (crossfade?.isTransitioning() == true) return@collect
                eachPlayer { it.playbackParameters = androidx.media3.common.PlaybackParameters(speed, pitch) }
            }
        }
        scope.launch {
            AppSettings.reverbDepth.collect { depth ->
                val active = depth > 0.001f || AppSettings.lofiWarmth.value > 0.001f
                reverbAudioProcessorA.wet = depth
                reverbAudioProcessorA.enabled = active
                reverbAudioProcessorB.wet = depth
                reverbAudioProcessorB.enabled = active
            }
        }
        scope.launch {
            AppSettings.lofiWarmth.collect { warmth ->
                val active = warmth > 0.001f || AppSettings.reverbDepth.value > 0.001f
                reverbAudioProcessorA.lofiWarmth = warmth
                reverbAudioProcessorA.enabled = active
                reverbAudioProcessorB.lofiWarmth = warmth
                reverbAudioProcessorB.enabled = active
            }
        }
        scope.launch {
            combine(AppSettings.spatialAudio, AppSettings.dolbyAtmosEnabled) { spatial, dolby ->
                spatial || dolby
            }.collect { active ->
                spatialAudioProcessorA.enabled = active
                spatialAudioProcessorB.enabled = active
                applyDolbyAudioSessionEffect(active)
            }
        }
        scope.launch {
            AudioRouting.selectedId.drop(1).collect { applyOutputRoute() }
        }
        scope.launch {
            AppSettings.preferUsbDac.drop(1).collect { applyOutputRoute() }
        }
        scope.launch {
            combine<Any, Unit>(
                AppSettings.equalizerEnabled,
                AppSettings.equalizerMode,
                AppSettings.equalizerToneX,
                AppSettings.equalizerToneY,
                AppSettings.equalizerFocused,
                AppSettings.equalizerBalance,
                AppSettings.equalizerBands,
            ) { }.collect { applyEqualizer() }
        }
        scope.launch {
            combine(
                com.music.dhvani.playback.eq.EqualizerManager.loudnessEnabled,
                com.music.dhvani.playback.eq.EqualizerManager.loudnessBoostMb,
                AppSettings.audioSessionId,
            ) { enabled, boostMb, sessionId ->
                Triple(enabled, boostMb, sessionId)
            }.collect { (enabled, boostMb, sessionId) ->
                applyLoudnessBooster(enabled, boostMb, sessionId)
            }
        }
    }

    private fun applyEqualizer() {
        val enabled = AppSettings.equalizerEnabled.value
        val curve = when (AppSettings.equalizerMode.value) {
            EqualizerMode.DYNAMIC -> toneCurve(
                x = AppSettings.equalizerToneX.value,
                y = AppSettings.equalizerToneY.value,
                focused = AppSettings.equalizerFocused.value,
            )
            EqualizerMode.MANUAL -> manualCurve(AppSettings.equalizerBands.value)
        }
        val balance = AppSettings.equalizerBalance.value
        equalizerProcessorA.setTuning(enabled, curve, balance)
        equalizerProcessorB.setTuning(enabled, curve, balance)
    }

    private fun applyLoudnessBooster(
        enabled: Boolean = false,
        boostMb: Int = 0,
        sessionId: Int = player?.audioSessionId?.takeIf { it > 0 } ?: AppSettings.audioSessionId.value,
    ) {
        // Guarantee software booster gain on PCM processor is strictly zero to prevent clipping distortion
        equalizerProcessorA.boosterGainDb = 0f
        equalizerProcessorB.boosterGainDb = 0f

        // Sound booster is completely disabled/removed across the app
        try {
            loudnessEnhancer?.setTargetGain(0)
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        } catch (_: Exception) {}
        loudnessEnhancer = null
        currentLoudnessSessionId = 0
    }

    private fun applyDolbyAudioSessionEffect(active: Boolean) {
        val sessionId = player?.audioSessionId ?: return
        if (sessionId == 0) return
        try {
            val intent = Intent(
                if (active) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
                else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
            ).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            sendBroadcast(intent)
        } catch (e: Exception) {
            Log.w("PlaybackService", "Failed to broadcast audio effect session", e)
        }
    }

    private fun observeScrobbling() {
        // Keep the manager alive while its timing settings change, so updating
        // a preference does not cancel the current track's scrobble timer.
        scope.launch {
            // Explicit <Any, _>: these flows have mixed element types, and letting
            // the reified vararg combine() infer T lands on an intersection type.
            combine<Any, ScrobblingSnapshot>(
                AppSettings.lastfmEnabled,
                AppSettings.lastfmScrobbleEnabled,
                AppSettings.lastfmNowPlaying,
                AppSettings.lastfmSessionKey,
                AppSettings.lastfmApiKey,
                AppSettings.lastfmSecret,
                AppSettings.lastfmEndpoint,
                AppSettings.scrobbleMinDuration,
                AppSettings.scrobbleDelayPercent,
                AppSettings.scrobbleDelaySeconds,
            ) { values ->
                ScrobblingSnapshot(
                    lastfmEnabled = values[0] as Boolean,
                    scrobbleEnabled = values[1] as Boolean,
                    nowPlaying = values[2] as Boolean,
                    sessionKey = values[3] as String,
                    apiKey = values[4] as String,
                    secret = values[5] as String,
                    endpoint = values[6] as String,
                    minDuration = values[7] as Int,
                    delayPercent = values[8] as Float,
                    delaySeconds = values[9] as Int,
                )
            }.collectLatest { snapshot ->
                val shouldEnable = AppSettings.scrobblingAvailable &&
                    snapshot.lastfmEnabled &&
                    snapshot.scrobbleEnabled &&
                    snapshot.sessionKey.isNotBlank() &&
                    snapshot.apiKey.isNotBlank() &&
                    snapshot.secret.isNotBlank()

                if (!shouldEnable) {
                    scrobbleManager?.destroy()
                    scrobbleManager = null
                    return@collectLatest
                }

                LastFM.configure(
                    endpoint = snapshot.endpoint.ifBlank { LastFM.DEFAULT_API_ENDPOINT },
                    apiKey = snapshot.apiKey,
                    secret = snapshot.secret,
                    sessionKey = snapshot.sessionKey,
                )
                val manager = scrobbleManager ?: ScrobbleManager(scope).also {
                    scrobbleManager = it
                }
                manager.minSongDuration = snapshot.minDuration
                manager.scrobbleDelayPercent = snapshot.delayPercent
                manager.scrobbleDelaySeconds = snapshot.delaySeconds
                manager.useNowPlaying = snapshot.nowPlaying

                player?.let { exoPlayer ->
                    if (exoPlayer.isPlaying) {
                        manager.onPlayerStateChanged(
                            isPlaying = true,
                            song = exoPlayer.currentMediaItem?.toSong(),
                            durationMs = exoPlayer.duration.takeIf { it > 0 },
                        )
                    }
                }
            }
        }
    }

    private data class ScrobblingSnapshot(
        val lastfmEnabled: Boolean,
        val scrobbleEnabled: Boolean,
        val nowPlaying: Boolean,
        val sessionKey: String,
        val apiKey: String,
        val secret: String,
        val endpoint: String,
        val minDuration: Int,
        val delayPercent: Float,
        val delaySeconds: Int,
    )

    // ---- Discord Rich Presence -------------------------------------------------

    /**
     * Keeps the gateway connection in step with the settings that decide whether
     * there should be one, and re-pushes the presence when the settings that
     * decide what it *says* change.
     *
     * Two collectors rather than one because the two do different work. The
     * account and the master switch can only be honoured by building or tearing
     * down a connection; everything else is a field in a payload that can be
     * re-sent over the connection already open. Combining them would reconnect
     * the socket every time the user typed a character into a button label.
     */
    private fun observeDiscord() {
        scope.launch {
            combine(
                AppSettings.discordToken,
                AppSettings.discordRpcEnabled,
            ) { token, enabled -> token.takeIf { enabled && it.isNotBlank() } }
                .distinctUntilChanged()
                .collectLatest { token ->
                    // Torn down before anything is built, so switching accounts
                    // can't leave the old one's socket up publishing under a
                    // profile the user has just disconnected.
                    discordUpdateJob?.cancel()
                    discordRpc?.let { rpc ->
                        val wasUp = discordPresenceUp
                        discordPresenceUp = false
                        // On IO, not on this collector's main thread: the
                        // teardown closes a socket, and closing one gracefully
                        // — which is what flushes the presence-clear queued on
                        // the line above — blocks until the frame is away.
                        //
                        // Bounded, and that is the point rather than a
                        // precaution. This runs on the way to *replacing*
                        // [discordRpc], so for as long as it takes the field is
                        // null and the feature is off: a teardown that hung —
                        // which one waiting on an unreachable socket did — read
                        // to the user as a switch that had stopped working
                        // altogether until the app was restarted.
                        withContext(Dispatchers.IO + NonCancellable) {
                            withTimeoutOrNull(DISCORD_TEARDOWN_TIMEOUT_MS) {
                                if (wasUp) runCatching { rpc.close() }
                            }
                            runCatching { rpc.closeRPC() }
                        }
                    }
                    discordRpc = null

                    if (token == null) return@collectLatest
                    discordRpc = DiscordRPC(this@PlaybackService, token)
                    // A presence that only appeared at the next track change
                    // would make turning the switch on look like it had done
                    // nothing for the length of a song.
                    player?.takeIf { it.isPlaying }?.let(::pushDiscordPresence)
                }
        }

        // The card's own contents, plus the playback rate — which is not
        // cosmetic here: the timestamps are wall-clock instants with the rate
        // divided out, so a change to it invalidates a presence already up.
        scope.launch {
            // Explicit <Any, _> for the same reason as [observeScrobbling]:
            // mixed element types, and the reified vararg combine() otherwise
            // infers an intersection type. Compared as a list rather than a
            // joined string so two different settings can't stringify alike.
            combine<Any, List<Any>>(
                AppSettings.discordUseDetails,
                AppSettings.discordStatus,
                AppSettings.discordActivityType,
                AppSettings.discordActivityName,
                AppSettings.discordButton1Text,
                AppSettings.discordButton1Visible,
                AppSettings.discordButton2Text,
                AppSettings.discordButton2Visible,
                AppSettings.playbackSpeed,
            ) { it.toList() }
                .distinctUntilChanged()
                // Dropped so the collector's first emission — which arrives at
                // startup, before anything is playing — isn't treated as a
                // change the user made.
                .drop(1)
                .collect {
                    player?.takeIf { p -> p.isPlaying }?.let(::pushDiscordPresence)
                }
        }

        // A network coming back, which is the other half of surviving a spell in
        // the background: the gateway heals itself, but its retry backoff climbs
        // to a minute, and a listener who walked back into Wi-Fi shouldn't watch
        // a blank profile for that long. Nudging it here collapses the wait.
        //
        // [AppSettings.meteredConnection] is null only while there is no active
        // network, so null -> non-null is exactly "we are online again". A
        // metered/unmetered flip is worth acting on too: the socket does not
        // survive a transport handover, and the old one may not have noticed yet.
        scope.launch {
            AppSettings.meteredConnection
                .drop(1)
                .collect { metered ->
                    if (metered == null) return@collect
                    val rpc = discordRpc ?: return@collect
                    withContext(Dispatchers.IO) { runCatching { rpc.wakeUp() } }
                    // Re-pushed rather than left to the gateway's own replay,
                    // because a handover can strand the socket in a state where
                    // it believes it is still connected: the push is what makes
                    // it prove otherwise.
                    if (discordPresenceUp) {
                        player?.takeIf { p -> p.isPlaying }?.let(::pushDiscordPresence)
                    }
                }
        }
    }

    /**
     * Publishes the track [exoPlayer] is on as the user's Discord presence.
     *
     * A no-op with no connection, which is the ordinary case — most people will
     * never connect an account, and this is called from the middle of every
     * track change.
     */
    private fun pushDiscordPresence(exoPlayer: ExoPlayer) {
        val rpc = discordRpc ?: return
        val song = exoPlayer.currentMediaItem?.toSong() ?: return
        // Read on the main thread, before the push is handed to IO: by the time
        // a coroutine gets to run, the queue may have moved on, and ExoPlayer's
        // state is only legal to read from the thread it was built on.
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val durationMs = exoPlayer.duration.takeIf { it > 0 } ?: 0L
        val speed = exoPlayer.playbackParameters.speed

        discordUpdateJob?.cancel()
        discordPresenceUp = true
        discordUpdateJob = scope.launch(Dispatchers.IO) {
            rpc.updateSong(
                song = song,
                currentPlaybackTimeMillis = positionMs,
                durationMillis = durationMs,
                playbackSpeed = speed,
                useDetails = AppSettings.discordUseDetails.value,
                status = AppSettings.discordStatus.value,
                button1Text = AppSettings.discordButton1Text.value,
                button1Visible = AppSettings.discordButton1Visible.value,
                button2Text = AppSettings.discordButton2Text.value,
                button2Visible = AppSettings.discordButton2Visible.value,
                activityType = AppSettings.discordActivityType.value,
                activityName = AppSettings.discordActivityName.value,
            ).onFailure {
                TrackLog.d("DhvaniMusic", "Discord presence failed: ${it.message}", about = song.videoId)
            }
        }
    }

    /**
     * Takes the presence down but leaves the socket up, so resuming doesn't pay
     * for a reconnect. Discord clears the card on an activity-less presence.
     */
    private fun clearDiscordPresence() {
        val rpc = discordRpc ?: return
        if (!discordPresenceUp) return
        discordPresenceUp = false
        discordUpdateJob?.cancel()
        discordUpdateJob = scope.launch(Dispatchers.IO) {
            runCatching { rpc.close() }
        }
    }

    /**
     * Submits a finished ListenBrainz listen, but only if the service is
     * actually scrobbling — the settings are read at call time so the helper
     * stays a no-op whenever ListenBrainz is switched off.
     */
    private fun submitListenBrainzFinished(song: Song, startMs: Long, durationMs: Long?) {
        val lbEnabled = AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
        val lbToken = AppSettings.listenBrainzToken.value
        if (!lbEnabled || lbToken.isBlank()) return
        val endMs = System.currentTimeMillis()
        scope.launch {
            ListenBrainzManager.submitFinished(lbToken, song, startMs, endMs, durationMs)
        }
    }

    /** Sends a ListenBrainz "now playing" update for the current track. */
    private fun submitListenBrainzPlayingNow(song: Song, positionMs: Long, durationMs: Long?) {
        val lbEnabled = AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
        val lbToken = AppSettings.listenBrainzToken.value
        if (!lbEnabled || lbToken.isBlank()) return
        scope.launch {
            ListenBrainzManager.submitPlayingNow(lbToken, song, positionMs, durationMs)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    /**
     * Called by Android when the user swipes this app's task away from the
     * recent apps screen.
     *
     * When [AppSettings.stopOnTaskRemoved] is on we stop the player and let the
     * service die naturally; otherwise we leave it running in the background so
     * music continues past the swipe, which is the default Android behaviour for
     * a foreground-service-backed media session.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val isCurrentlyPlaying = player?.isPlaying == true || spare?.isPlaying == true
        if (AppSettings.stopOnTaskRemoved.value || !isCurrentlyPlaying) {
            // Both, or a swipe-away mid-crossfade leaves the outgoing track
            // playing on its own out of a service that is on its way out.
            eachPlayer { it.stop() }
            com.music.dhvani.data.telemetry.TelemetryManager.reportBackgroundHeartbeat(null, isPlaying = false)
            stopSelf()
        }
    }


    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(STATUS_BAR_NOTIF_ID)
        unregisterAudioDeviceCallback()
        try {
            loudnessEnhancer?.release()
            loudnessEnhancer = null
            currentLoudnessSessionId = 0
        } catch (_: Exception) {}
        // Last chance to record the resume point, while the player still exists.
        saveQueue()
        // And to leave the widgets showing a play button. Nothing else reports a
        // swipe-away, so a widget left on the home screen would sit there with a
        // pause glyph on a service that no longer exists.
        publishWidgetState(playing = false)
        AudioCache.cancel()
        trackAnalyzer.release()
        // The YouTube Music history entry for whatever was playing, closed out
        // on the same terms as the ListenBrainz submit below: a swipe-away never
        // fires STATE_ENDED, and the tracker's own scope outlives this service,
        // so the ping still goes out after the service scope is cancelled.
        PlaybackTracker.onPlaybackFinished(
            player?.currentPosition?.div(1000) ?: lastPositionSeconds,
        )
        // Also the last chance to close out the track that was playing — a
        // swipe-away or stop never fires STATE_ENDED, so the session would
        // otherwise end with an un-scrobbled song. This must not ride on the
        // service scope: it is cancelled a few lines down, and the request
        // should still reach ListenBrainz.
        val lastSong = listenBrainzSong
        if (lastSong != null && listenBrainzStartMs > 0L) {
            val lbEnabled =
                AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
            val lbToken = AppSettings.listenBrainzToken.value
            if (lbEnabled && lbToken.isNotBlank()) {
                val lastStart = listenBrainzStartMs
                val lastDuration = player?.duration?.takeIf { it > 0 }
                CoroutineScope(Dispatchers.IO).launch {
                    ListenBrainzManager.submitFinished(
                        lbToken, lastSong, lastStart, System.currentTimeMillis(), lastDuration,
                    )
                }
            }
        }
        scrobbleManager?.destroy()
        scrobbleManager = null
        // Last chance to get the current track's minutes onto disk: the scope is
        // cancelled a few lines down and the sampler goes with it.
        ListeningRecorder.onStopped()
        // Discord, on the same terms as the ListenBrainz submit above: the
        // service scope is cancelled a few lines down, and a presence left up
        // would advertise a track that stopped when the process did — until
        // Discord noticed the socket had gone, which can take minutes.
        discordRpc?.let { rpc ->
            discordRpc = null
            val wasUp = discordPresenceUp
            discordPresenceUp = false
            CoroutineScope(Dispatchers.IO).launch {
                withTimeoutOrNull(DISCORD_TEARDOWN_TIMEOUT_MS) {
                    if (wasUp) runCatching { rpc.close() }
                }
            }
        }
        scope.cancel()
        crossfade?.release()
        crossfade = null
        mediaSession?.release()
        mediaSession = null
        activeMediaSession = null
        player?.removeListener(playbackListener)
        player?.removeAnalyticsListener(formatListener)
        player?.release()
        player = null
        overlayManager?.destroy()
        overlayManager = null
        // Released too, and not conditionally: mid-crossfade it is holding a
        // decoder and an open audio track of its own, and the service going away
        // is not a reason to leave either behind.
        spare?.release()
        spare = null
        activeAudioTrack = null
        com.music.dhvani.data.telemetry.TelemetryManager.setOffline()
        super.onDestroy()
    }

    private fun registerAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        AudioOutputStatus.updateDevice(this, audioManager)
        AudioOutputStatus.onRouteSelectedListener = { routeId ->
            applyAudioRoute(routeId)
        }
        audioDeviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                super.onAudioDevicesAdded(addedDevices)
                Log.d("MediaOutput", "Audio devices added: ${addedDevices?.map { "${it.productName} (type=${it.type})" }}")
                AudioOutputStatus.updateDevice(this@PlaybackService, audioManager)
                if (!AppSettings.resumeOnBluetooth.value) return
                val hasTargetDevice = addedDevices?.any { dev ->
                    AudioOutputStatus.isMediaBluetoothDevice(dev) ||
                    AudioOutputStatus.isWiredDevice(dev)
                } == true

                if (hasTargetDevice) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        val p = player ?: return@postDelayed
                        if (p.currentMediaItem != null && !p.isPlaying && p.playbackState != Player.STATE_ENDED) {
                            TrackLog.d("DhvaniMusic", "Resuming playback on Bluetooth / audio connection")
                            p.play()
                        }
                    }, 400L)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                super.onAudioDevicesRemoved(removedDevices)
                Log.d("MediaOutput", "Audio devices removed: ${removedDevices?.map { "${it.productName} (type=${it.type})" }}")
                val activeDev = AudioOutputStatus.confirmedActiveDevice.value
                val wasActiveRemoved = activeDev != null && removedDevices?.any { it.id == activeDev.id } == true
                if (wasActiveRemoved) {
                    Log.d("MediaOutput", "Active audio device '${activeDev.productName}' disconnected. Falling back to phone speaker.")
                    AudioRouting.forget()
                    player?.setPreferredAudioDevice(null)
                    spare?.setPreferredAudioDevice(null)
                    AudioOutputStatus.errorMessage.value = "${activeDev.productName} disconnected"
                }
                AudioOutputStatus.updateDevice(this@PlaybackService, audioManager)
            }
        }
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))
    }

    private fun applyAudioRoute(routeId: String): Boolean {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false

        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        } catch (e: Throwable) {
            emptyList()
        }

        Log.d("MediaOutput", "applyAudioRoute requested: routeId=$routeId. Connected outputs: ${outputs.map { "${it.productName}(type=${it.type}, id=${it.id})" }}")

        val targetDevice: AudioDeviceInfo? = when {
            routeId == "speaker" -> AudioOutputStatus.findBuiltInSpeaker(outputs)
            routeId.startsWith("bluetooth") -> {
                val specificId = routeId.removePrefix("bluetooth_").removePrefix("bluetooth").takeIf { it.isNotBlank() }?.toIntOrNull()
                if (specificId != null) {
                    outputs.firstOrNull { it.id == specificId && AudioOutputStatus.isMediaBluetoothDevice(it) }
                } else {
                    outputs.firstOrNull { AudioOutputStatus.isMediaBluetoothDevice(it) }
                }
            }
            routeId.startsWith("usb") -> {
                val specificId = routeId.removePrefix("usb_").removePrefix("usb").takeIf { it.isNotBlank() }?.toIntOrNull()
                if (specificId != null) {
                    outputs.firstOrNull { it.id == specificId && AudioOutputStatus.isUsbDevice(it) }
                } else {
                    outputs.firstOrNull { AudioOutputStatus.isUsbDevice(it) }
                }
            }
            routeId == "wired" -> outputs.firstOrNull { AudioOutputStatus.isWiredDevice(it) }
            else -> null
        }

        if (routeId != "speaker" && targetDevice == null) {
            Log.w("MediaOutput", "Routing aborted: target device for route '$routeId' was not found or is disconnected")
            AudioOutputStatus.errorMessage.value = "Selected audio device is not connected"
            return false
        }

        try {
            isApplyingAudioRoute = true
            preferredAudioDeviceInfo = targetDevice
            player?.setPreferredAudioDevice(targetDevice)
            spare?.setPreferredAudioDevice(targetDevice)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val trackAccepted = activeAudioTrack?.setPreferredDevice(targetDevice)
                Log.d("MediaOutput", "activeAudioTrack.setPreferredDevice(${targetDevice?.productName}, type=${targetDevice?.type}) returned: $trackAccepted")
            }
            Log.d("MediaOutput", "Successfully applied setPreferredAudioDevice: ${targetDevice?.productName ?: "Phone Speaker / System Default"} (type=${targetDevice?.type})")

            // Restore stream volume if 0/muted so audio is immediately audible on phone speaker
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (currentVol == 0) {
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (maxVol * 0.5f).toInt(), 0)
            }

            // Teardown and recreate the AudioTrack pipeline so the HAL binds directly to targetDevice!
            val p = player
            if (p != null) {
                val wasPlaying = p.isPlaying
                val curIndex = p.currentMediaItemIndex
                val curPos = p.currentPosition
                p.stop()
                p.seekTo(curIndex, curPos)
                p.prepare()
                if (wasPlaying) {
                    p.play()
                }
            }

            if (targetDevice != null) {
                AudioRouting.select(targetDevice.id)
                AudioOutputStatus.onActiveDeviceConfirmed(applicationContext, targetDevice)
            } else {
                AudioRouting.forget()
                AudioOutputStatus.updateDevice(this, audioManager)
            }
            return true
        } catch (e: Throwable) {
            Log.e("MediaOutput", "Failed to setPreferredAudioDevice for $routeId: ${e.message}", e)
            AudioOutputStatus.errorMessage.value = "Device routing error: ${e.message}"
            return false
        } finally {
            isApplyingAudioRoute = false
        }
    }

    private fun applyOutputRoute() {
        if (isApplyingAudioRoute) return
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val usb = preferredUsbDevice()
        val chosen = AudioRouting.infoFor(audioManager, AudioRouting.selectedId.value)
        val preferred = chosen ?: usb.takeIf { AppSettings.preferUsbDac.value }

        try {
            isApplyingAudioRoute = true
            preferredAudioDeviceInfo = preferred
            player?.setPreferredAudioDevice(preferred)
            spare?.setPreferredAudioDevice(preferred)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val trackAccepted = activeAudioTrack?.setPreferredDevice(preferred)
                Log.d("MediaOutput", "activeAudioTrack.setPreferredDevice(${preferred?.productName}, type=${preferred?.type}) returned: $trackAccepted")
            }
            Log.d("MediaOutput", "Successfully applied setPreferredAudioDevice in applyOutputRoute: ${preferred?.productName ?: "Phone Speaker / System Default"} (type=${preferred?.type})")

            val p = player
            if (p != null) {
                val wasPlaying = p.isPlaying
                val curIndex = p.currentMediaItemIndex
                val curPos = p.currentPosition
                p.stop()
                p.seekTo(curIndex, curPos)
                p.prepare()
                if (wasPlaying) {
                    p.play()
                }
            }

            if (preferred != null) {
                AudioOutputStatus.onActiveDeviceConfirmed(applicationContext, preferred)
            } else {
                AudioOutputStatus.updateDevice(this, audioManager)
            }
        } catch (e: Throwable) {
            Log.e("MediaOutput", "Failed to applyOutputRoute: ${e.message}", e)
        } finally {
            isApplyingAudioRoute = false
        }
    }

    private fun preferredUsbDevice(): AudioDeviceInfo? {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { device ->
                device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
        } else {
            null
        }
    }

    private fun shouldEnableFloatOutput(): Boolean {
        val usb = preferredUsbDevice()
        return AudioOutputPolicy.shouldUseFloatOutput(
            requestedMode = AppSettings.outputPcmMode.value,
            isPreferredUsbRoute = AppSettings.preferUsbDac.value && usb != null,
            advertisesPcmFloat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                usb?.encodings?.contains(android.media.AudioFormat.ENCODING_PCM_FLOAT) == true
            } else false,
        )
    }

    private fun unregisterAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback?.let { callback ->
                (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.unregisterAudioDeviceCallback(callback)
            }
        }
        audioDeviceCallback = null
    }

    private fun updateStatusBarNotification() {
        // Standard Android MediaSession notification natively manages the status bar icon and media card.
        // We cancel and prevent posting any redundant secondary notification to avoid flicker or duplication.
        (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(STATUS_BAR_NOTIF_ID)
    }

    /**
     * What the MediaSession, and so every control surface, actually talks to.
     *
     * Two behaviours are grafted onto the player here:
     *
     * **Back restarts the track.** When previous is requested and the track is past
     * its beginning, or on the first item of a queue, seeking to 0 restarts the track.
     * Commands are kept available so system media cards do not gray out Previous.
     *
     * **A skip cancels the crossfade.** Blending is for a track running out,
     * not for one being changed: told to move on, the listener wants the song
     * they were on to stop, not to keep playing over the one they asked for.
     */
    private class SessionPlayer(
        player: Player,
        private val crossfade: CrossfadeController,
        private val onSkipNextFallback: () -> Unit = {},
    ) : ForwardingPlayer(player) {

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands().buildUpon()
            // Always allow seek to previous (to restart current track or skip to previous)
            // as long as the track is seekable or there is a previous item.
            if (isCurrentMediaItemSeekable || hasPreviousMediaItem()) {
                base.add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                base.add(COMMAND_SEEK_TO_PREVIOUS)
            }
            if (hasNextMediaItem() || AppSettings.autoplay.value) {
                base.add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                base.add(COMMAND_SEEK_TO_NEXT)
            }
            return base.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            if (command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM || command == COMMAND_SEEK_TO_PREVIOUS) {
                return isCurrentMediaItemSeekable || hasPreviousMediaItem()
            }
            if (command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM || command == COMMAND_SEEK_TO_NEXT) {
                return hasNextMediaItem() || AppSettings.autoplay.value
            }
            return super.isCommandAvailable(command)
        }

        override fun seekToPreviousMediaItem() {
            crossfade.onSkipRequested()
            if (wrappedPlayer.hasPreviousMediaItem()) {
                wrappedPlayer.seekToPrevious()
            } else if (wrappedPlayer.isCurrentMediaItemSeekable) {
                wrappedPlayer.seekTo(0L)
            }
        }

        override fun seekToPrevious() {
            crossfade.onSkipRequested()
            if (wrappedPlayer.hasPreviousMediaItem() || wrappedPlayer.isCurrentMediaItemSeekable) {
                wrappedPlayer.seekToPrevious()
            }
        }

        override fun seekToNextMediaItem() {
            crossfade.onSkipRequested()
            if (wrappedPlayer.hasNextMediaItem()) {
                wrappedPlayer.seekToNextMediaItem()
            } else {
                onSkipNextFallback()
            }
        }

        override fun seekToNext() {
            crossfade.onSkipRequested()
            if (wrappedPlayer.hasNextMediaItem()) {
                wrappedPlayer.seekToNext()
            } else {
                onSkipNextFallback()
            }
        }
    }

    companion object {
        @Volatile
        var activeMediaSession: MediaSession? = null
            internal set

        /**
         * Shared by both players. Identical on purpose: they take turns being
         * the session, and a difference here would be an audible change of
         * routing at the handoff.
         */
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        const val HEADROOM_VOLUME = 0.85f
        const val CHANNEL_ID = "dhvani_playback"
        const val STATUS_BAR_CHANNEL_ID = "dhvani_status_icon"
        const val STATUS_BAR_NOTIF_ID = 2002
        const val SESSION_ID = "DhvaniPlayback"
        const val ACTION_TOGGLE_FAVORITE = "com.music.dhvani.action.TOGGLE_FAVORITE"

        /** How often played-seconds are sampled off the player. */
        const val PROGRESS_SAMPLE_MS = 5_000L

        /**
         * How long a Discord teardown may spend clearing the presence before the
         * socket is closed out from under it.
         *
         * Closing the gateway ends the session, which clears the card on
         * Discord's side anyway — the explicit clear only makes it immediate. So
         * this is a bound on politeness, not on correctness, and it is short
         * because whatever is tearing down is waiting on it.
         */
        const val DISCORD_TEARDOWN_TIMEOUT_MS = 3_000L

        /**
         * Size of each range the player fetches. The same figure read-ahead
         * uses, and for the same reason — see [ChunkedDataSource].
         */
        const val STREAM_CHUNK_BYTES = 1L * 1024 * 1024

        /** Shortest gap "skip silence" is allowed to touch. */
        const val MIN_SILENCE_US = 1_000_000L

        /** Buffer up to 90 seconds ahead - ample for smooth continuous playback without memory pressure. */
        const val FAR_BUFFER_MS = 90 * 1000

        /** 24MB buffer ceiling holds ~20 mins of Opus or >1 min of Hi-Res FLAC, preventing LMK kills on budget devices. */
        const val FAR_BUFFER_BYTES = 24 * 1024 * 1024

        /**
         * A short nudge backwards, and no more: this shares the byte ceiling
         * above with the read-ahead it would otherwise starve.
         */
        const val BACK_BUFFER_MS = 15 * 1000

        /** Fast initial audio start so playback begins almost immediately. */
        const val START_PLAYBACK_MS = 250

        /** Maximum time playback can sit in STATE_BUFFERING without progress before auto-recovery. */
        const val BUFFERING_STALL_TIMEOUT_MS = 15_000L

        /** Swift recovery after a rebuffer. 2000ms gives a safe cushion against immediate repeat rebuffering. */
        const val RESUME_PLAYBACK_MS = 2000

        /**
         * Outer cap on stream resolution. Individual client calls and probes
         * have their own timeouts, but iterating all seven plus the NewPipe
         * fallback can accumulate far beyond what a listener should wait.
         *
         * The NewPipe fallback alone — a scrape of the watch page, shaped
         * harder than anything else this app asks Google for — routinely
         * takes 45-90s on its own when every player client is bot-checked, a
         * state that has become the common case rather than the rare one. A
         * cap shorter than that doesn't bound the wait; it cancels the
         * resolve just as it was about to succeed, and the retry that
         * follows restarts the same slow walk from zero, so the listener
         * waits *longer* under a tighter cap than a looser one.
         */
        const val RESOLVE_TIMEOUT_MS = 120_000L

        /**
         * Cap on offering a YouTube track to a higher-ranked source.
         *
         * Nothing like [RESOLVE_TIMEOUT_MS], because the two are not the same
         * kind of wait: that one bounds the only way to hear the track, this
         * one bounds an optional upgrade over a stream YouTube will serve
         * anyway. Generous enough for a cold module — index fetch, JS
         * download, engine init, search, then the stream URL — and short
         * enough that a dead server costs a pause rather than a stall.
         */
        const val SUBSTITUTE_TIMEOUT_MS = 20_000L

        /**
         * How much of a track has to be left for a mid-track quality swap to
         * be worth the break in the audio it costs.
         */
        const val UPGRADE_MIN_REMAINING_MS = 20_000L

        /** How often to recheck [CrossfadeController.isTransitioning] while an upgrade waits on one. */
        const val UPGRADE_CROSSFADE_POLL_MS = 250L

        /**
         * Longest an upgrade waits on a crossfade before giving up and
         * checking once more, authoritatively, right at the swap point. Well
         * past the longest transition either mode plans — 12s for a manual
         * crossfade, or a Automix's own beat-bounded overlap, plus its arm
         * lead — so this is a guard against something stuck, not a limit
         * expected to bind in the ordinary case.
         */
        const val UPGRADE_CROSSFADE_WAIT_TIMEOUT_MS = 20_000L

        /**
         * How long a transition has to have been over before an upgrade may cut
         * into the track it handed to.
         *
         * Not a second guard on the same thing as
         * [UPGRADE_CROSSFADE_WAIT_TIMEOUT_MS]'s loop, which only keeps the swap
         * out of a blend *in flight*. This is about the moment just after one:
         * the mix resolves, and the music stops a quarter of a second later for
         * a rebuild the listener has no reason to connect to bitrate. Long
         * enough for the new track to have established itself as the thing
         * playing, short enough that an upgrade is not being meaningfully
         * delayed — and it applies only where a transition actually ran, so the
         * ordinary swap, minutes from any blend, is as immediate as it was.
         */
        const val UPGRADE_AFTER_CROSSFADE_MS = 250L
        const val UPGRADE_PROVE_MS = 6_000L
        const val UPGRADE_PROVE_STEP_MS = 50L
        const val UPGRADE_AUDITION_MS = 3_000L
        const val UPGRADE_PREBUFFER_MS = 1_000L
        const val UPGRADE_HEADER_BYTES = 64L * 1024
        const val ANALYSIS_HEAD_BYTES = 2L * 1024 * 1024
        const val AUDITION_BUFFER_MS = 1_000
        const val AUDITION_BUFFER_BYTES = 2 * 1024 * 1024
        const val AUDITION_RELEASE_MS = 40L

        /**
         * How long the second look waits for the playing track to report its
         * own length before giving up and going on the claimed one.
         *
         * Costs nothing when it isn't needed — a prepared track answers on the
         * first poll — and it runs with the music still playing, so what it
         * spends is patience rather than silence.
         */
        const val DURATION_SETTLE_MS = 8_000L

        /**
         * How far the replacement's length may sit from the length already
         * known for this track. Anything past this is a different file, or a
         * broken one, and either way not what is being listened to.
         */
        const val UPGRADE_LENGTH_SLACK_MS = 45_000L

        /** How many times one track is picked up off the floor — see [recoverFrom]. */
        const val MAX_RECOVERIES = 2

        /**
         * How far into an exception's causes a resolver verdict is looked for.
         * Media3 wraps twice on this path and the coroutine machinery may add
         * one; nothing nests deeper. See [permanentReason].
         */
        const val PERMANENT_CAUSE_DEPTH = 8

        /**
         * The pause before a retry. Media3 refuses to remove a cache entry a
         * reader still holds, and the reader is let go asynchronously as the
         * failed source is released, so the discard needs a moment to land
         * before the same track is asked for again.
         */
        const val RECOVERY_DELAY_MS = 350L
    }
}
