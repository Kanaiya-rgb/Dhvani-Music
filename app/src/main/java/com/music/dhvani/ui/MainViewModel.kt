package com.music.dhvani.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.music.dhvani.auth.AuthStore
import com.music.dhvani.data.AppUpdateChecker
import com.music.dhvani.data.HomeFeedCache
import com.music.dhvani.data.LocalMediaRepository
import com.music.dhvani.data.LikeState
import com.music.dhvani.data.YtMusicRepository
import com.music.dhvani.data.lyrics.EmbeddedLyrics
import com.music.dhvani.data.lyrics.LyricLine
import com.music.dhvani.data.lyrics.LyricsRepository
import com.music.dhvani.data.lyrics.LyricsSource
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.innertube.Innertube
import com.music.dhvani.data.innertube.PlaybackTracker
import com.music.dhvani.data.innertube.StreamResolver
import com.music.dhvani.data.model.Account
import com.music.dhvani.data.model.BrowseType
import com.music.dhvani.data.model.DetailPage
import com.music.dhvani.data.model.HomeShelf
import com.music.dhvani.data.model.LibraryPage
import com.music.dhvani.data.model.LibraryState
import com.music.dhvani.data.model.LikeStatus
import com.music.dhvani.data.model.PlaylistPrivacy
import com.music.dhvani.data.model.SearchFilter
import com.music.dhvani.data.model.SearchResult
import com.music.dhvani.data.model.ShelfItem
import com.music.dhvani.data.model.toShelfItem
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.model.SearchSuggestionItem
import com.music.dhvani.data.model.MoodGenre
import com.music.dhvani.data.model.MoodGenreSection
import com.music.dhvani.data.model.SongMenu
import com.music.dhvani.data.model.UiState
import com.music.dhvani.data.model.UserPlaylist
import com.music.dhvani.data.model.durationMillis
import com.music.dhvani.data.history.PlaybackHistory
import com.music.dhvani.data.settings.SearchHistory
import com.music.dhvani.download.Downloads
import android.util.LruCache
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.music.dhvani.data.sources.SourceKind
import com.music.dhvani.data.sources.SourceRegistry
import com.music.dhvani.data.sources.SourceResolver
import com.music.dhvani.data.sources.TrackMatcher
import com.music.dhvani.playback.StreamChoice
import java.util.concurrent.atomic.AtomicLong
import java.util.Locale

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val authStore = AuthStore(app)

    private val _signedIn = MutableStateFlow(authStore.isSignedIn)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private val _home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val home: StateFlow<UiState<List<HomeShelf>>> = _home.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    /** Cached full Home feed so switching back to "All" is instant */
    private var cachedAllHome: List<HomeShelf>? = null

    /**
     * Token for the next page of Home shelves; null once there's nothing
     * more. Declared here rather than by [loadMoreHome] because [init] calls
     * [loadHome] synchronously up to its first suspension point — a property
     * declared after [init] would still be null when that runs.
     */
    private var homeContinuation: String? = null
    private var homeFallbackPage: Int = 0

    /** Titles already on screen, so a later page can't repeat a shelf. */
    private val homeSeenTitles = mutableSetOf<String>()

    private val _homeLoadingMore = MutableStateFlow(false)
    val homeLoadingMore: StateFlow<Boolean> = _homeLoadingMore.asStateFlow()

    private val _explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val explore: StateFlow<UiState<List<MoodGenreSection>>> = _explore.asStateFlow()

    private val _selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
    val selectedMoodGenre: StateFlow<MoodGenre?> = _selectedMoodGenre.asStateFlow()

    private val _moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val moodGenreShelves: StateFlow<UiState<List<HomeShelf>>> = _moodGenreShelves.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results: StateFlow<UiState<List<SearchResult>>?> = _results.asStateFlow()

    /** Songs is the default tab; there is no "All" tab any more. */
    private val _filter = MutableStateFlow(SearchFilter.SONGS)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    /**
     * What the search page offers while a query is being typed, led by the
     * query itself.
     *
     * Non-empty *is* the signal that the field is mid-edit, so the screen
     * needs no second flag: these rows are shown in place of the results
     * whenever there are any, and cleared the moment a search is actually run
     * — see [submitSearch], [searchFor].
     *
     * Element 0 is always the raw text as typed. It's put there by the
     * keystroke itself rather than taken from the response, so the row the
     * thumb is already heading for is correct before the network answers, and
     * stays correct if it never does — YouTube's list never contains the
     * half-typed text, only completions of it.
     */
    private val _suggestions = MutableStateFlow<List<SearchSuggestionItem>>(emptyList())
    val suggestions: StateFlow<List<SearchSuggestionItem>> = _suggestions.asStateFlow()

    // The search pipeline's own state. Declared here, above [init], because
    // that is where the collector is started from and a property declared
    // below it would still be null when it runs. See [startSearchPipeline].

    /**
     * Buffered so an emission is never lost to a collector that happens to be
     * mid-search, and [BufferOverflow.DROP_OLDEST] because when two arrive
     * together the later one is the one meant.
     */
    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * The same arrangement as [searchRequests], for the typeahead — where the
     * drop policy earns its keep rather than just being safe: this one really
     * does take a keystroke each, and a fast typist's backlog should collapse
     * to the prefix they ended on instead of being worked through a letter at
     * a time.
     */
    private val suggestRequests = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val newestRequestId = AtomicLong(0L)

    /**
     * Results of recent searches, so a query searched before is answered
     * without asking again. That covers the two ways a query is repeated most:
     * a filter tab, which re-runs the same text against a different tab and
     * then usually goes back, and a term tapped out of the recent searches.
     *
     * Its other half is [prefixMatch], which is what the typeahead makes worth
     * keeping: picking "coldplay yellow" off a list is normally preceded by
     * having searched "coldplay", and those results are close enough to leave
     * up for the moment the narrower one takes rather than blanking the page
     * to a spinner.
     */
    private val searchCache = LruCache<String, List<SearchResult>>(SEARCH_CACHE_ENTRIES)

    /** Synced lyrics for whatever is playing; null while unknown or absent. */
    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    private val _isLyricsTranslated = MutableStateFlow(false)
    val isLyricsTranslated: StateFlow<Boolean> = _isLyricsTranslated.asStateFlow()

    private val _translatedLyrics = MutableStateFlow<List<LyricLine>?>(null)
    val translatedLyrics: StateFlow<List<LyricLine>?> = _translatedLyrics.asStateFlow()

    private val _lyricsTranslating = MutableStateFlow(false)
    val lyricsTranslating: StateFlow<Boolean> = _lyricsTranslating.asStateFlow()

    val activeLyrics: StateFlow<List<LyricLine>?> = combine(_lyrics, _translatedLyrics, _isLyricsTranslated) { orig, trans, isTrans ->
        if (isTrans && trans != null) trans else orig
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun toggleLyricsTranslation() {
        val next = !_isLyricsTranslated.value
        _isLyricsTranslated.value = next
        if (next && _translatedLyrics.value == null) {
            translateCurrentLyrics()
        }
    }

    private fun translateCurrentLyrics() {
        val current = _lyrics.value ?: return
        val trackId = lyricsFor?.first ?: return
        val targetLang = AppSettings.lyricsTranslationLanguage.value
        viewModelScope.launch {
            _lyricsTranslating.value = true
            val result = com.music.dhvani.data.lyrics.LyricsTranslation.translate(
                context = getApplication(),
                trackId = trackId,
                lines = current,
                targetLanguageTag = targetLang,
            )
            _translatedLyrics.value = (result as? com.music.dhvani.data.lyrics.LyricsTranslation.Result.Translated)?.lines
            _lyricsTranslating.value = false
        }
    }

    /** Which of the four databases [lyrics] came from, for the panel's credit. */
    private val _lyricsSource = MutableStateFlow<LyricsSource?>(null)
    val lyricsSource: StateFlow<LyricsSource?> = _lyricsSource.asStateFlow()

    private val _lyricsSongwriters = MutableStateFlow<List<String>>(emptyList())
    val lyricsSongwriters: StateFlow<List<String>> = _lyricsSongwriters.asStateFlow()

    /**
     * Whether the lookup for the current track has finished. [lyrics] alone
     * can't tell "still looking" apart from "looked, found nothing" — both
     * are null — and the player needs that distinction to show "Lyrics not
     * available" only once it actually means that.
     */
    private val _lyricsChecked = MutableStateFlow(false)
    val lyricsChecked: StateFlow<Boolean> = _lyricsChecked.asStateFlow()

    private val _probedLyricsSources = MutableStateFlow<Map<LyricsSource, Boolean>>(emptyMap())
    val probedLyricsSources: StateFlow<Map<LyricsSource, Boolean>> = _probedLyricsSources.asStateFlow()

    private val _songVersions = MutableStateFlow<List<Song>>(emptyList())
    val songVersions: StateFlow<List<Song>> = _songVersions.asStateFlow()

    private val _songVersionsLoading = MutableStateFlow(false)
    val songVersionsLoading: StateFlow<Boolean> = _songVersionsLoading.asStateFlow()

    private var songVersionsJob: Job? = null

    fun loadSongVersions(song: Song) {
        songVersionsJob?.cancel()
        val cached = YtMusicRepository.getCachedSongVersions(song)
        if (cached != null && cached.isNotEmpty()) {
            _songVersions.value = cached
            _songVersionsLoading.value = false
            return
        }
        _songVersions.value = listOf(song)
        _songVersionsLoading.value = true
        songVersionsJob = viewModelScope.launch {
            val res = YtMusicRepository.findSongVersions(song)
            val list = res.getOrDefault(listOf(song))
            _songVersions.value = if (list.isEmpty()) listOf(song) else list
            _songVersionsLoading.value = false
        }
    }

    fun clearSongVersions() {
        songVersionsJob?.cancel()
        _songVersions.value = emptyList()
        _songVersionsLoading.value = false
    }

    fun probeLyricsSources(
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        videoId: String = "",
    ) {
        viewModelScope.launch {
            val results = com.music.dhvani.data.lyrics.LyricsRepository.probeAvailableSources(
                title = title,
                artist = artist,
                durationMs = durationMs,
                album = album,
                videoId = videoId,
            )
            _probedLyricsSources.value = results
        }
    }

    fun switchLyricsSource(
        source: LyricsSource,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
    ) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _lyricsChecked.value = false
            val result = com.music.dhvani.data.lyrics.LyricsRepository.fetchLyricsFromExplicitSource(
                source = source,
                videoId = videoId,
                title = title,
                artist = artist,
                durationMs = durationMs,
                album = album,
            )
            if (result != null && result.lines.isNotEmpty()) {
                _lyrics.value = result.lines
                _lyricsSource.value = result.source
                if (result.songwriters.isNotEmpty()) {
                    _lyricsSongwriters.value = result.songwriters
                }
                lyricsFor = videoId to setOf(source)
            }
            _lyricsChecked.value = true
        }
    }

    private var lyricsJob: Job? = null

    /**
     * What the loaded lyrics are for. Both the track *and* the settings that
     * chose them, so switching a source on or off re-runs the lookup rather
     * than leaving the last answer sitting on a player that would now find a
     * different one.
     */
    private var lyricsFor: Pair<String, Set<LyricsSource>>? = null

    /**
     * Called as the playing track changes; cheap no-op when already loaded.
     *
     * [localUri] is the file this track plays from when it is on the device,
     * and it is tried before the network: a downloaded track had its lyrics
     * fetched once already and written into its own file (see `LyricsTag`), so
     * asking the same servers again is a round trip to arrive at a string that
     * is on disk — and one that fails outright with the connection off, which
     * is what made a downloaded song show nothing offline.
     */
    fun loadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
    ) {
        val sources = if (AppSettings.syncedLyrics.value) {
            AppSettings.lyricsSources.value
        } else {
            emptySet()
        }
        val key = videoId to sources
        if (lyricsFor == key) return
        lyricsFor = key
        _lyrics.value = null
        _translatedLyrics.value = null
        _lyricsSource.value = null
        _lyricsSongwriters.value = emptyList()
        lyricsJob?.cancel()
        if (sources.isEmpty()) {
            // Switched off, or every source unticked. Nothing to look up, and
            // nothing to say about it — the player drops the lyric strip
            // rather than reporting a track with no lyrics.
            _lyricsChecked.value = true
            return
        }
        _lyricsChecked.value = false
        lyricsJob = viewModelScope.launch {
            // The file first, and without the duration gate below: a length is
            // only needed to *match* a track against a stranger's database, and
            // nothing is being matched here — these lyrics were written into
            // this exact file, for this exact recording.
            val effectiveLocalUri = localUri
                ?: Downloads.verifiedSavedUri(videoId)
                ?: Downloads.savedUri(getApplication(), videoId)?.toString()

            if (effectiveLocalUri != null || videoId.isNotBlank()) {
                EmbeddedLyrics.forUri(getApplication(), effectiveLocalUri.orEmpty(), videoId)?.let { embedded ->
                    _lyrics.value = embedded
                    // No source to name: what the file records is the lyrics,
                    // not which of the eight services they came from months ago.
                    _lyricsSource.value = null
                    _lyricsChecked.value = true
                    if (_isLyricsTranslated.value) translateCurrentLyrics()
                    return@launch
                }
            }
            if (durationMs <= 0L) {
                // Duration arrives a beat after the track does; wait for it.
                lyricsFor = null
                return@launch
            }
            val found = LyricsRepository.lyrics(
                videoId, title, artist, durationMs, album, sources,
                AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
            )
            _lyrics.value = found?.lines
            _lyricsSource.value = found?.source
            val explicitWriters = found?.songwriters?.takeIf { it.isNotEmpty() }
            if (explicitWriters != null) {
                _lyricsSongwriters.value = explicitWriters
            } else {
                if (artist.isNotBlank() && artist != "Unknown") {
                    _lyricsSongwriters.value = artist.split(",", "&", "feat.", "ft.", "Feat.", "Ft.", " / ").map { it.trim() }.filter { it.isNotBlank() }
                } else {
                    _lyricsSongwriters.value = emptyList()
                }
                viewModelScope.launch {
                    val realWriters = com.music.dhvani.data.lyrics.SongwritersRepository.fetchSongwriters(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                    )
                    if (realWriters.isNotEmpty() && lyricsFor?.first == videoId) {
                        _lyricsSongwriters.value = realWriters
                    }
                }
            }
            _lyricsChecked.value = true
            if (_isLyricsTranslated.value) translateCurrentLyrics()
        }
    }

    fun reloadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
    ) {
        com.music.dhvani.data.lyrics.LyricsRepository.clearCache(videoId)
        lyricsFor = null
        loadLyrics(videoId, title, artist, durationMs, album, localUri)
    }

    private var prefetchJob: Job? = null

    /**
     * Preloads lyrics, artwork, and audio in the background for the next 2 upcoming queue tracks.
     * Ensures instant transition with pre-cached lyrics and images.
     */
    fun prefetchNextTracks(upcoming: List<Song>) {
        if (upcoming.isEmpty()) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val context = getApplication<Application>()
            val imageLoader = coil3.SingletonImageLoader.get(context)
            val sources = AppSettings.lyricsSources.value
            val order = AppSettings.lyricsSourceOrder.value
            val prioritizeSyllable = AppSettings.prioritizeSyllableSync.value

            upcoming.take(2).forEach { song ->
                // 1. Prefetch image into Coil memory and disk cache
                if (!song.thumbnailUrl.isNullOrBlank()) {
                    runCatching {
                        val req = coil3.request.ImageRequest.Builder(context)
                            .data(song.thumbnailUrl)
                            .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                            .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                            .build()
                        imageLoader.enqueue(req)
                    }
                }

                // 2. Prefetch lyrics into LyricsRepository LRU cache
                if (song.videoId.isNotBlank() && !LyricsRepository.hasCached(song.videoId)) {
                    runCatching {
                        LyricsRepository.lyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationMs = song.durationMillis().takeIf { it > 0L } ?: 180_000L,
                            album = song.albumName,
                            sources = sources,
                            order = order,
                            prioritizeSyllableSync = prioritizeSyllable,
                        )
                    }
                }

                // 3. Prefetch Canvas video artwork in background
                if (song.videoId.isNotBlank() && !com.music.dhvani.data.canvas.CanvasRepository.hasCached(song.videoId)) {
                    runCatching {
                        com.music.dhvani.data.canvas.CanvasRepository.getAvailableCanvases(
                            context = context,
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            album = song.albumName,
                        )
                    }
                }

                // 4. Warm and pre-resolve audio stream URL in background for zero-latency start
                if (song.videoId.isNotBlank()) {
                    runCatching {
                        com.music.dhvani.data.innertube.StreamResolver.resolve(song.videoId)
                    }
                }
            }
        }
    }

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    val history: StateFlow<UiState<List<Song>>> = _history.asStateFlow()

    private val _library = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val library: StateFlow<UiState<LibraryPage>> = _library.asStateFlow()

    /**
     * Album / artist / playlist pages, as a stack — opening an artist from an
     * album page and pressing back returns to the album, not to search.
     */
    private val _detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
    val detailStack: StateFlow<List<DetailPage>> = _detailStack.asStateFlow()


    /** Set once per launch if GitHub has a release newer than this build. */
    val updateAvailable: StateFlow<AppUpdateChecker.UpdateInfo?> = AppUpdateChecker.available

    // ---- Ratings, library and playlists -------------------------------------

    /**
     * Ratings this session has set, which win over whatever the library feed
     * last said.
     *
     * Kept apart from the library rather than folded into it because the two
     * answer different questions: Liked Music is what YouTube knew when the
     * page was fetched, and this is what the user has done since. Layering
     * them ([likeStatuses]) means a tap shows immediately without the library
     * having to be re-fetched, and a later refresh can't undo it.
     */
    /** Every rating known for this account: the library's, then this session's. */
    val likeStatuses: StateFlow<Map<String, LikeStatus>> =
        combine(_library, LikeState.overrides) { library, overrides ->
            val liked = (library as? UiState.Success)?.data?.likedSongs
                ?.associate { it.videoId to LikeStatus.LIKE }
                .orEmpty()
            liked + overrides
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun likeStatusOf(videoId: String): LikeStatus =
        likeStatuses.value[videoId] ?: LikeStatus.INDIFFERENT

    /**
     * Sets (or clears) the thumbs rating on [videoId].
     *
     * Written to the screen first and rolled back if YouTube refuses. A rating
     * is a one-tap, low-stakes action taken while a song is playing; waiting
     * on a round trip before the heart fills reads as the tap not having
     * registered, and people tap again.
     */
    fun setLike(videoId: String, status: LikeStatus, song: Song? = null) {
        val previous = likeStatusOf(videoId)
        if (previous == status) return

        val resolvedSong: Song? = song
            ?: PlaybackHistory.recent.value.firstOrNull { it.videoId == videoId }?.toSong()
            ?: LikeState.getSong(videoId)

        if (status == LikeStatus.LIKE && resolvedSong != null) {
            LikeState.addLiked(resolvedSong)
        } else if (status != LikeStatus.LIKE) {
            LikeState.removeLiked(videoId)
        } else {
            LikeState.set(videoId, status)
        }

        if (!_signedIn.value) {
            libraryStale = true
            if (status != LikeStatus.LIKE) dropFromLikedLists(videoId)
            return
        }
        viewModelScope.launch {
            YtMusicRepository.rate(videoId, status).fold(
                onSuccess = {
                    // Liked Music is now out of date either way.
                    libraryStale = true
                    if (status != LikeStatus.LIKE) dropFromLikedLists(videoId)
                    // Clearing the heart means forgetting the song, not
                    // demoting it — see [forgetFromLibrary].
                    val unliked = previous == LikeStatus.LIKE &&
                        status == LikeStatus.INDIFFERENT
                    if (unliked) forgetFromLibrary(videoId)
                },
                onFailure = {
                    LikeState.set(videoId, previous)
                    if (previous == LikeStatus.LIKE && resolvedSong != null) {
                        LikeState.addLiked(resolvedSong)
                    } else if (previous != LikeStatus.LIKE) {
                        LikeState.removeLiked(videoId)
                    }
                },
            )
        }
    }

    /**
     * Takes an un-liked track out of the library as well, and reports whether
     * it did.
     *
     * Liking and saving are two independent flags on YouTube's side, and
     * clearing only the first leaves the song saved — still feeding the
     * Library tab's Artists shelf, still in the library feeds, with nowhere
     * left in this app to reach it and finish the job. Clearing the heart
     * reads as "forget this song", so it clears both.
     *
     * The token is fetched here rather than taken from [songMenu] because the
     * heart in the player never opens a menu, so there is often nothing
     * cached to take. One extra request, on an action nobody performs in bulk.
     * A song that was never saved has no removal token and this is a no-op.
     */
    private suspend fun forgetFromLibrary(videoId: String): Boolean {
        val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return false
        val token = menu.removeFromLibraryToken?.takeIf { menu.inLibrary } ?: return false
        if (YtMusicRepository.setLibraryStatus(token).isFailure) return false
        // The menu may be the one on screen; don't leave it offering a
        // removal that has already happened.
        _songMenu.value = _songMenu.value?.copy(inLibrary = false)
        return true
    }

    /**
     * Takes an un-liked track out of the lists that exist *because* it was
     * liked — the Library tab's Liked Music section, and the Liked Music page
     * itself if it happens to be open.
     *
     * Marking the library stale isn't enough on its own: that only acts when
     * the tab is next opened, and un-liking is nearly always done from inside
     * one of these two lists, looking straight at the row. Leaving it there
     * reads as the tap not having worked — the menu says "Like" again while
     * the song sits in Liked Music.
     *
     * Only ever removes. A track liked from somewhere else doesn't get spliced
     * into a list that YouTube orders for itself; the next fetch places it.
     */
    private fun dropFromLikedLists(videoId: String) {
        LikeState.removeLiked(videoId)
        val library = (_library.value as? UiState.Success)?.data
        if (library != null && library.likedSongs.any { it.videoId == videoId }) {
            _library.value = UiState.Success(
                library.copy(likedSongs = library.likedSongs.filterNot { it.videoId == videoId }),
            )
        }
        _detailStack.value = _detailStack.value.map { page ->
            val songs = (page.songs as? UiState.Success)?.data
            if ((page.browseId != YtMusicRepository.LIKED_MUSIC && page.browseId != "local:liked") || songs == null) {
                page
            } else {
                page.copy(songs = UiState.Success(songs.filterNot { it.videoId == videoId }))
            }
        }
    }

    /** The heart: liked becomes neutral, anything else becomes liked. */
    fun toggleLike(videoId: String, song: Song? = null) = setLike(
        videoId = videoId,
        status = if (likeStatusOf(videoId) == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE,
        song = song,
    )

    /** As [toggleLike], for the thumb-down. */
    fun toggleDislike(videoId: String) = setLike(
        videoId,
        if (likeStatusOf(videoId) == LikeStatus.DISLIKE) {
            LikeStatus.INDIFFERENT
        } else {
            LikeStatus.DISLIKE
        },
    )

    /**
     * Instantly marks the track as disliked locally in the database & remote API,
     * and triggers a smooth 150ms fade-out and skip to the next track.
     */
    fun dislikeAndSkipCurrentTrack(
        videoId: String,
        controller: androidx.media3.session.MediaController? = null,
        onDone: (() -> Unit)? = null,
    ) {
        setLike(videoId, LikeStatus.DISLIKE)
        if (controller != null) {
            viewModelScope.launch {
                val initialVol = controller.volume
                val steps = 5
                for (i in 1..steps) {
                    delay(30)
                    controller.volume = (initialVol * (1f - (i.toFloat() / steps))).coerceAtLeast(0f)
                }
                controller.seekToNextMediaItem()
                controller.volume = initialVol
                onDone?.invoke()
            }
        } else {
            onDone?.invoke()
        }
    }

    /**
     * Saves the album or playlist [browseId] to the library, or takes it out.
     *
     * Written to the screen first and rolled back if YouTube refuses, for the
     * same reason [setLike] is: it is one tap on a page the user is looking at,
     * and a control that waits on a round trip before it changes reads as a tap
     * that missed.
     *
     * A page with no [DetailPage.library] is one YouTube never offered to save
     * — a local page, an auto-playlist, a generated mix — and the UI has no
     * control on it to have been tapped, so this is a no-op rather than a guess.
     */
    fun toggleLibrary(browseId: String) {
        if (!requireSignIn()) return
        val current = _detailStack.value.firstOrNull { it.browseId == browseId }?.library ?: return
        val target = !current.saved
        setSavedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                // The Library tab's Albums/Playlists shelf is now out of date.
                libraryStale = true
            } else {
                setSavedOnPage(browseId, current.saved)
            }
        }
    }

    /**
     * Restates whether a page is saved. By id rather than by index: the user may
     * have pushed or popped pages while the write was in flight.
     */
    private fun setSavedOnPage(browseId: String, saved: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val library = page.library
            if (page.browseId != browseId || library == null) {
                page
            } else {
                page.copy(library = library.copy(saved = saved))
            }
        }
    }

    /**
     * The open track menu's account state, or null while it is still being
     * fetched. Only one menu can be open at a time, so one slot is enough.
     */
    private val _songMenu = MutableStateFlow<SongMenu?>(null)
    val songMenu: StateFlow<SongMenu?> = _songMenu.asStateFlow()

    private var songMenuJob: Job? = null

    /**
     * Loads the account state behind an opening track menu — the library
     * tokens, and any rating the response happens to state.
     *
     * The rating is only ever taken when it *adds* something: a LIKE or a
     * DISLIKE the library couldn't have told us, such as a disliked track or
     * one liked past the tenth page of Liked Music. An INDIFFERENT is
     * discarded.
     *
     * That asymmetry is not fussiness. This lookup reads a watch queue, and a
     * watch queue routinely renders a liked track with no rating on it at all;
     * believing that silence downgraded songs sitting in Liked Music to
     * "not liked" a beat after their menu opened — the label changing under
     * the user, with no request sent and nothing removed.
     */
    fun loadSongMenu(videoId: String?) {
        songMenuJob?.cancel()
        _songMenu.value = null
        if (videoId == null || !_signedIn.value) return
        songMenuJob = viewModelScope.launch {
            val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return@launch
            _songMenu.value = menu
            val stated = menu.likeStatus
            if (stated != null && stated != LikeStatus.INDIFFERENT &&
                videoId !in LikeState.overrides.value
            ) {
                LikeState.set(videoId, stated)
            }
        }
    }

    /** The account's own playlists, for the picker and the library tab. */
    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _playlistsLoading = MutableStateFlow(false)
    val playlistsLoading: StateFlow<Boolean> = _playlistsLoading.asStateFlow()

    /** Re-fetched rather than cached for the session: playlists are edited here. */
    fun loadPlaylists() {
        val local = AppSettings.localCustomPlaylists.value.map { pl ->
            UserPlaylist(
                playlistId = pl.id,
                title = pl.title,
                subtitle = "${pl.songs.size} songs",
                thumbnailUrl = pl.coverUrl ?: pl.songs.firstOrNull()?.thumbnailUrl,
            )
        }
        if (!_signedIn.value) {
            _playlists.value = local
            return
        }
        if (_playlistsLoading.value) return
        _playlistsLoading.value = true
        viewModelScope.launch {
            YtMusicRepository.userPlaylists().onSuccess { ytList ->
                _playlists.value = (ytList + local).distinctBy { it.playlistId }
            }
            _playlistsLoading.value = false
        }
    }

    /**
     * The library feed's Playlists shelf, rewritten by [edit].
     *
     * Every playlist edit has to do this by hand, because the library tab reads
     * `_library` and nothing else — [playlists] is the picker's list, not the
     * tab's — so a rename that only updated that list left the card on screen
     * still bearing the old name.
     *
     * Re-fetching instead is what this replaces, and it did not work: YouTube's
     * `FEmusic_liked_playlists` is eventually consistent, and a fetch fired the
     * moment an edit returns reliably answers with the state from *before* it.
     * So the edit was applied, the feed denied it, and the denial is what
     * reached the screen — the bug this exists to fix. The re-fetch still
     * happens, via [libraryStale], once the tab is next opened and the feed has
     * caught up.
     *
     * A shelf that isn't there yet is created by [edit] returning rows for it
     * (a first playlist has no shelf to add to), and one left empty is dropped —
     * see [LibraryScreen], which draws the create tile with or without a shelf.
     */
    private fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (_library.value as? UiState.Success)?.data ?: return
        val existing = page.shelves.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        val items = edit(existing?.items.orEmpty())
        if (items == existing?.items) return
        val shelves = when {
            existing == null && items.isEmpty() -> return
            // No shelf yet: this is the account's first playlist, so the feed
            // has never had one to send. Leads the page, as the feed orders it.
            existing == null ->
                listOf(HomeShelf(YtMusicRepository.PLAYLISTS_SHELF, items)) + page.shelves
            // Emptied by deleting the last playlist. Dropped rather than left as
            // a heading over nothing; the create tile is drawn either way.
            items.isEmpty() -> page.shelves.filterNot { it === existing }
            else -> page.shelves.map { if (it === existing) existing.copy(items = items) else it }
        }
        _library.value = UiState.Success(page.copy(shelves = shelves))
    }

    /**
     * Restates a playlist's name everywhere it is currently drawn: its card in
     * the library, the picker's list, and its own open page — header and top
     * bar both, which read [DetailPage.title].
     */
    private fun setPlaylistTitle(playlist: UserPlaylist, title: String) {
        _playlists.value = _playlists.value.map {
            if (it.playlistId == playlist.playlistId) it.copy(title = title) else it
        }
        editPlaylistShelf { items ->
            items.map { if (it.browseId == playlist.browseId) it.copy(title = title) else it }
        }
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == playlist.browseId) it.copy(title = title) else it
        }
    }

    /**
     * Adds [song] to a playlist, from the picker.
     *
     * Not optimistic, unlike a rating: the picker closes on the tap and there is
     * nothing left of it to update, and a playlist that shows a track it turned
     * out not to have taken is worse than one that shows it a moment late.
     *
     * The playlist's own page is the exception, because it can be the thing
     * behind the picker — a row's menu on a playlist offers "Add to playlist" —
     * and a page that doesn't show what was just added to it is the bug this is
     * part of fixing. Still after the answer, not ahead of it.
     */
    fun addToPlaylist(playlist: UserPlaylist, song: Song) {
        val isLocal = playlist.playlistId.startsWith("local_") ||
            AppSettings.localCustomPlaylists.value.any { it.id == playlist.playlistId || it.title.equals(playlist.title, ignoreCase = true) }
        if (isLocal || !_signedIn.value) {
            AppSettings.addSongToLocalPlaylist(playlist.playlistId, song)
            libraryStale = true
            loadLibrary()
            loadPlaylists()
            return
        }
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.addToPlaylist(playlist.playlistId, listOf(song.videoId)).fold(
                onSuccess = { added ->
                    libraryStale = true
                    // The playlist's page may be open behind the picker — it is
                    // reachable from a row's own menu on it — so the track goes
                    // into it for the same reason [addSuggestedSong] does.
                    appendToOpenPlaylist(playlist.browseId, song, added[song.videoId])
                },
                onFailure = {},
            )
        }
    }

    /**
     * Creates a playlist, seeded with [song] when the flow started from a
     * track's menu — one request, so it can't half-succeed into an empty
     * playlist the user has to add to again.
     */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy, song: Song? = null) {
        val name = title.trim().ifBlank { "New playlist" }
        if (!_signedIn.value) {
            val songs = listOfNotNull(song)
            val newId = AppSettings.saveLocalPlaylist(
                title = name,
                songs = songs,
                source = "LOCAL",
                author = AppSettings.userName.value,
                coverUrl = song?.thumbnailUrl,
            )
            libraryStale = true
            loadLibrary()
            loadPlaylists()
            val created = UserPlaylist(
                playlistId = newId,
                title = name,
                subtitle = if (song != null) "1 song" else "0 songs",
                thumbnailUrl = song?.thumbnailUrl,
            )
            _playlists.value = listOf(created) + _playlists.value.filterNot { it.playlistId == created.playlistId }
            return
        }
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.createPlaylist(
                title = name,
                privacy = privacy,
                videoIds = listOfNotNull(song?.videoId),
            ).fold(
                onSuccess = { playlistId ->
                    // Nothing to look up for a playlist this account has just
                    // made: it is the owner by construction, so its card is
                    // editable the moment it appears rather than one request
                    // after someone holds it.
                    setPlaylistOwned("VL$playlistId", true)
                    libraryStale = true
                    val created = UserPlaylist(
                        playlistId = playlistId,
                        title = name,
                        // Only what this request itself establishes. Both
                        // surfaces that draw it leave a blank one out, so an
                        // unseeded playlist gets a card of just its name rather
                        // than a guess at what the feed will call it.
                        subtitle = if (song != null) "1 song" else "",
                        thumbnailUrl = song?.thumbnailUrl,
                    )
                    // Drawn from what was just sent rather than waited for: the
                    // library feed does not have this playlist yet, and the
                    // fetch that used to run here answered without it — see
                    // [editPlaylistShelf]. Leads the shelf because it is the
                    // newest, which is the order the feed itself comes in.
                    _playlists.value = listOf(created) +
                        _playlists.value.filterNot { it.playlistId == created.playlistId }
                    editPlaylistShelf { items ->
                        listOf(
                            ShelfItem(
                                title = created.title,
                                subtitle = created.subtitle,
                                thumbnailUrl = created.thumbnailUrl,
                                videoId = null,
                                browseId = created.browseId,
                            ),
                        ) + items.filterNot { it.browseId == created.browseId }
                    }
                },
                onFailure = {},
            )
        }
    }

    /**
     * Creates a playlist populated with an imported list of [songs].
     * If signed in, syncs to YouTube Music; otherwise saves to local device library.
     */
    fun createPlaylistWithSongs(
        title: String,
        privacy: PlaylistPrivacy = PlaylistPrivacy.PRIVATE,
        songs: List<Song>,
        source: String = "YOUTUBE",
        author: String? = null,
        authorAvatarUrl: String? = null,
        coverUrl: String? = null,
        isAlbum: Boolean = false,
        onSuccess: ((String) -> Unit)? = null,
        onFailure: ((String) -> Unit)? = null,
    ) {
        val name = title.trim().ifBlank { if (isAlbum) "Imported Album" else "Imported Playlist" }
        val videoIds = songs.mapNotNull { it.videoId.takeIf { id -> id.isNotBlank() } }

        viewModelScope.launch {
            if (_signedIn.value && source != "SPOTIFY" && source != "SPOTIFY_PROFILE" && !isAlbum) {
                YtMusicRepository.createPlaylist(
                    title = name,
                    privacy = privacy,
                    videoIds = videoIds.take(50),
                ).fold(
                    onSuccess = { playlistId ->
                        if (videoIds.size > 50) {
                            val remainder = videoIds.drop(50)
                            remainder.chunked(50).forEach { chunk ->
                                YtMusicRepository.addToPlaylist(playlistId, chunk)
                            }
                        }
                        setPlaylistOwned("VL$playlistId", true)
                        libraryStale = true
                        val created = UserPlaylist(
                            playlistId = playlistId,
                            title = name,
                            subtitle = "${songs.size} songs",
                            thumbnailUrl = coverUrl ?: songs.firstOrNull()?.thumbnailUrl,
                        )
                        _playlists.value = listOf(created) +
                            _playlists.value.filterNot { it.playlistId == created.playlistId }
                        editPlaylistShelf { items ->
                            listOf(
                                ShelfItem(
                                    title = created.title,
                                    subtitle = created.subtitle,
                                    thumbnailUrl = created.thumbnailUrl,
                                    videoId = null,
                                    browseId = created.browseId,
                                ),
                            ) + items.filterNot { it.browseId == created.browseId }
                        }
                        AppSettings.saveLocalPlaylist(name, songs, source, author, authorAvatarUrl, coverUrl = coverUrl, isAlbum = isAlbum)
                        onSuccess?.invoke(name)
                    },
                    onFailure = {
                        // If YouTube sync fails, save to local device library
                        AppSettings.saveLocalPlaylist(name, songs, source, author, authorAvatarUrl, coverUrl = coverUrl, isAlbum = isAlbum)
                        libraryStale = true
                        loadLibrary()
                        onSuccess?.invoke(name)
                    },
                )
            } else {
                AppSettings.saveLocalPlaylist(name, songs, source, author, authorAvatarUrl, coverUrl = coverUrl, isAlbum = isAlbum)
                libraryStale = true
                loadLibrary()
                onSuccess?.invoke(name)
            }
        }
    }

    /**
     * Drops [song] from the playlist page it is being read on, and takes the
     * row out from under the reader rather than waiting for a re-fetch.
     */
    fun removeFromPlaylist(browseId: String, song: Song) {
        val setVideoId = song.setVideoId ?: return
        if (!requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            YtMusicRepository.removeFromPlaylist(
                playlistId,
                listOf(setVideoId to song.videoId),
            ).fold(
                onSuccess = {
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        val songs = (page.songs as? UiState.Success)?.data
                        if (page.browseId != browseId || songs == null) {
                            page
                        } else {
                            page.copy(
                                songs = UiState.Success(
                                    songs.filterNot { it.setVideoId == setVideoId },
                                ),
                            )
                        }
                    }
                },
                onFailure = {},
            )
        }
    }

    /**
     * Adds one of [DetailPage.suggestedSongs] to the playlist it was suggested
     * for: out of that section, and into the track list above it.
     *
     * Both halves, because either alone is a worse answer than doing nothing.
     * Only removing it — which is what this used to do — reads as the track
     * having been discarded rather than added: it leaves the Suggested list and
     * turns up nowhere, and the playlist it was added to looks unchanged until
     * the page is closed and reopened. Only adding it would leave YouTube still
     * suggesting a track that is now in the playlist.
     *
     * The row goes in complete, per-entry id included, because
     * [YtMusicRepository.addToPlaylist] reports the one it was just filed
     * under — so "Remove from this playlist" works on it immediately rather
     * than after a re-fetch. A response that named no id still adds the row;
     * it just can't offer to take it back out yet.
     */
    fun addSuggestedSong(browseId: String, song: Song) {
        if (!requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            YtMusicRepository.addToPlaylist(playlistId, listOf(song.videoId)).fold(
                onSuccess = { added ->
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != browseId) {
                            page
                        } else {
                            page.copy(
                                suggestedSongs = page.suggestedSongs
                                    .filterNot { it.videoId == song.videoId },
                            )
                        }
                    }
                    appendToOpenPlaylist(browseId, song, added[song.videoId])
                },
                onFailure = {},
            )
        }
    }

    /**
     * Puts [song] at the end of the playlist page at [browseId], if that page
     * is open — where YouTube itself puts it, so the order survives the next
     * fetch.
     *
     * An empty playlist counts as open: it renders as [NO_TRACKS], and the
     * first track added to one has to replace that message rather than be
     * dropped for want of a list to join. Only that message, though — any other
     * error is a page that failed to load, whose real contents are unknown, and
     * answering it with a one-track listing would be a playlist invented out of
     * a network failure. A page still loading is left alone too: the fetch in
     * flight is newer than this and will land with the addition already in it.
     */
    private fun appendToOpenPlaylist(browseId: String, song: Song, setVideoId: String?) {
        val added = song.copy(setVideoId = setVideoId)
        _detailStack.value = _detailStack.value.map { page ->
            if (page.browseId != browseId) return@map page
            val songs = when (val state = page.songs) {
                is UiState.Success -> state.data
                is UiState.Error -> if (state.message == NO_TRACKS) emptyList() else return@map page
                UiState.Loading -> return@map page
            }
            // Already there — a track added twice is two real entries on
            // YouTube's side, but a duplicate row from a double tap is not
            // something the user asked for.
            if (songs.any { it.videoId == song.videoId }) return@map page
            page.copy(
                songs = UiState.Success(
                    songs + added.copy(
                        thumbnailUrl = added.thumbnailUrl ?: page.thumbnailUrl,
                    ),
                ),
            )
        }
    }

    /**
     * Renames a playlist, and says so everywhere it is named — see
     * [setPlaylistTitle]. Renaming is nearly always done from the playlist's
     * own page or its card, so there is always something on screen still
     * showing the old name.
     */
    fun renamePlaylist(playlist: UserPlaylist, title: String) {
        if (!requireSignIn()) return
        val name = title.trim()
        if (name.isBlank() || name == playlist.title) return
        viewModelScope.launch {
            YtMusicRepository.renamePlaylist(playlist.playlistId, name).fold(
                onSuccess = {
                    setPlaylistTitle(playlist, name)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    fun deletePlaylist(playlist: UserPlaylist) {
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.deletePlaylist(playlist.playlistId).fold(
                onSuccess = {
                    _playlists.value = _playlists.value
                        .filterNot { it.playlistId == playlist.playlistId }
                    // The card in the library tab, which is the surface the
                    // deletion was almost certainly ordered from — and which the
                    // re-fetch that used to stand in for this left in place; see
                    // [editPlaylistShelf].
                    editPlaylistShelf { items ->
                        items.filterNot { it.browseId == playlist.browseId }
                    }
                    // Its page may be the one open; a deleted playlist has
                    // nothing left to show.
                    _detailStack.value = _detailStack.value
                        .filterNot { it.browseId == playlist.browseId }
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * Whether [browseId] is a playlist this account can be asked to edit.
     *
     * Only ever yes for a playlist [playlistOwned] has confirmed the account
     * made. "In this account's library" is not the same thing and cannot stand
     * in for it: `FEmusic_liked_playlists` lists a playlist saved from someone
     * else in exactly the shape it lists one this account created, so a lookup
     * in [playlists] alone called a stranger's playlist editable and the menus
     * offered Rename and Delete on it — neither of which YouTube would have
     * honoured.
     *
     * Strict rather than permissive-until-proven, so that every surface gives
     * the same answer for the same playlist. The permissive version was right on
     * a playlist's own page — where the page load supplies the answer — and
     * wrong on a card until that page had been opened once, which is a menu that
     * changes its mind about what a playlist is depending on where it is held.
     */
    fun editablePlaylist(browseId: String?): UserPlaylist? {
        if (browseId == null || _playlistOwned.value[browseId] != true) return null
        return _playlists.value.firstOrNull { it.browseId == browseId }
    }

    /**
     * Which playlists in this account's library the account actually made, by
     * browse id — see
     * [com.music.dhvani.data.innertube.InnertubeParser.parsePlaylistOwned].
     * An id absent from the map is one nothing has asked about yet, which is not
     * the same as a no.
     *
     * Observable, because the answer routinely arrives after whatever wanted it
     * is already on screen: a card's menu opens with nothing fetched, and the
     * rows that depend on this appear as [resolvePlaylistOwnership] answers.
     */
    private val _playlistOwned = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val playlistOwned: StateFlow<Map<String, Boolean>> = _playlistOwned.asStateFlow()

    /**
     * Finds out who made the playlist at [browseId], if it isn't already known.
     *
     * Only the playlist's own page states this, so a surface that has no page —
     * a card in the library, a search result — has to ask for one. Which is why
     * this is on demand rather than swept up front: the alternative is a request
     * per playlist every time the library loads, for a question most of them
     * will never be asked.
     *
     * Silent about anything that isn't a playlist in this account's library.
     * Nothing else can be renamed or deleted whatever the answer, so asking
     * would be a request spent to rule out what was never on offer.
     */
    fun resolvePlaylistOwnership(browseId: String?) {
        if (!_signedIn.value || browseId == null) return
        if (browseId in _playlistOwned.value || browseId in ownershipInFlight) return
        if (_playlists.value.none { it.browseId == browseId }) return
        ownershipInFlight += browseId
        viewModelScope.launch {
            YtMusicRepository.playlistOwned(browseId).onSuccess { owned ->
                if (owned != null) setPlaylistOwned(browseId, owned)
            }
            // Released either way. A failed lookup that stayed marked would
            // never be retried, leaving Rename off the user's own playlist for
            // the rest of the session over one dropped request.
            ownershipInFlight -= browseId
        }
    }

    /** Guards against a second lookup while the first is still out. */
    private val ownershipInFlight = mutableSetOf<String>()

    private fun setPlaylistOwned(browseId: String, owned: Boolean) {
        _playlistOwned.value = _playlistOwned.value + (browseId to owned)
    }


    /**
     * Guards every account write. All of them are signed-in-only, and the UI
     * hides them for guests — this is the backstop for a session that expired
     * between the menu opening and the tap.
     */
    private fun requireSignIn(): Boolean = _signedIn.value

    /**
     * Whether the library needs re-fetching. Set by every write above and
     * acted on when the tab is next opened, for the same reason [homeStale]
     * exists: rearranging a page under whoever is reading it is worse than
     * showing it a moment out of date.
     */
    private var libraryStale = false

    /** Call when the library tab becomes visible. */
    fun onLibraryShown() {
        loadPlaylists()
        if (!libraryStale) return
        libraryStale = false
        if (_library.value is UiState.Success) refresh(Feed.LIBRARY, silent = true)
    }

    init {
        startSearchPipeline()
        startSuggestPipeline()
        loadHome()
        if (_signedIn.value) {
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
        viewModelScope.launch {
            // drop(1): the current value is just the count so far, not a play.
            PlaybackTracker.registeredPlays.drop(1).collect { homeStale = true }
        }
        viewModelScope.launch {
            // Wait 8s after launch so cold start network & CPU are completely unhindered
            delay(8000)
            AppUpdateChecker.clearCache(getApplication())
            AppUpdateChecker.check(getApplication())
        }
    }

    /** Call when the explore tab becomes visible. */
    fun onExploreShown() {
        if (_explore.value is UiState.Loading) {
            loadExplore()
        }
    }

    /**
     * Whether a play has been registered since the home feed was last fetched.
     *
     * The feed leads with listening history, so it's out of date the moment a
     * track starts — but re-fetching there would rearrange the page under
     * whoever is reading it, and the tab is usually in the background anyway.
     * It's re-fetched when the tab is next opened instead.
     */
    private var homeStale = false

    /** Call when the home tab becomes visible. */
    fun onHomeShown() {
        if (!homeStale) return
        homeStale = false
        // A first load already in flight will pick the new play up by itself.
        if (_home.value is UiState.Success) refresh(Feed.HOME, silent = true)
    }

    private fun loadAccount() {
        viewModelScope.launch {
            _account.value = YtMusicRepository.account().getOrNull()
        }
    }

    /**
     * A feed that can be pulled down to refresh. Tracked per feed rather than
     * as one flag: a pull on Library while Home is still refreshing in the
     * background shouldn't leave the wrong tab showing a loader.
     */
    enum class Feed { HOME, EXPLORE, LIBRARY }

    private val _refreshing = MutableStateFlow(emptySet<Feed>())
    val refreshing: StateFlow<Set<Feed>> = _refreshing.asStateFlow()

    /**
     * Re-fetches [feed] in place. Unlike the `load*` entry points this leaves
     * the current content on screen rather than dropping back to the loading
     * state — a refresh that swapped the page for a spinner would be a worse
     * experience than the stale content it replaces.
     */
    fun refresh(feed: Feed, silent: Boolean = false) {
        if (feed in _refreshing.value) return
        if (feed == Feed.LIBRARY && !_signedIn.value) return
        if (!silent) {
            _refreshing.value = _refreshing.value + feed
        }
        viewModelScope.launch {
            try {
                val timeoutMs = if (feed == Feed.LIBRARY) 3_000L else 10_000L
                withTimeout(timeoutMs) {
                    when (feed) {
                        Feed.HOME -> fetchHome()
                        Feed.EXPLORE -> fetchExplore()
                        Feed.LIBRARY -> fetchLibrary()
                    }
                }
            } catch (t: Throwable) {
                // Ensure failures or timeout don't permanently freeze pull-to-refresh
            } finally {
                if (!silent) {
                    _refreshing.value = _refreshing.value - feed
                }
            }
        }
    }

    fun openMoodGenre(item: MoodGenre) {
        _selectedMoodGenre.value = item
        _moodGenreShelves.value = UiState.Loading
        viewModelScope.launch {
            _moodGenreShelves.value = YtMusicRepository.moodGenreShelves(item.browseId, item.params).fold(
                onSuccess = { shelves ->
                    if (shelves.isEmpty()) UiState.Error("Nothing to explore right now")
                    else UiState.Success(shelves)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
        }
    }

    fun closeMoodGenre(): Boolean {
        if (_selectedMoodGenre.value == null) return false
        _selectedMoodGenre.value = null
        return true
    }

    fun loadExplore() {
        _explore.value = UiState.Loading
        viewModelScope.launch { fetchExplore() }
    }

    private suspend fun fetchExplore() {
        _explore.value = YtMusicRepository.moodAndGenres().fold(
            onSuccess = { sections ->
                if (sections.isEmpty()) {
                    UiState.Error("Nothing to explore right now")
                } else {
                    viewModelScope.launch { enrichExploreThumbnails(sections) }
                    UiState.Success(sections)
                }
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
    }

    private suspend fun enrichExploreThumbnails(initialSections: List<com.music.dhvani.data.model.MoodGenreSection>) {
        val semaphore = kotlinx.coroutines.sync.Semaphore(4)
        var currentSections = initialSections
        val jobs = initialSections.flatMapIndexed { secIdx, section ->
            section.items.mapIndexedNotNull { itemIdx, item ->
                if (item.thumbnailUrl != null || item.browseId.isBlank()) return@mapIndexedNotNull null
                viewModelScope.launch {
                    semaphore.acquire()
                    val thumb = try {
                        YtMusicRepository.moodGenreShelves(item.browseId, item.params)
                            .getOrNull()
                            ?.firstNotNullOfOrNull { shelf ->
                                shelf.items.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
                            }
                    } finally {
                        semaphore.release()
                    }
                    if (!thumb.isNullOrBlank()) {
                        currentSections = currentSections.mapIndexed { sI, sec ->
                            if (sI != secIdx) sec
                            else sec.copy(
                                items = sec.items.mapIndexed { iI, moodItem ->
                                    if (iI == itemIdx) moodItem.copy(thumbnailUrl = thumb) else moodItem
                                },
                            )
                        }
                        if (_explore.value is UiState.Success) {
                            _explore.value = UiState.Success(currentSections)
                        }
                    }
                }
            }
        }
        jobs.forEach { it.join() }
    }

    /** Tapping a tab should leave any pushed page behind. */
    fun clearDetail() {
        if (_detailStack.value.isNotEmpty()) _detailStack.value = emptyList()
    }

    fun loadHome() {
        if (_selectedCategory.value != "All" && !_selectedCategory.value.startsWith("All")) {
            setHomeCategory(_selectedCategory.value)
            return
        }

        // 1. In-Memory check: if already loaded in this active session
        cachedAllHome?.let {
            val filtered = it.filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
            if (filtered.isNotEmpty()) {
                _home.value = UiState.Success(filtered)
                return
            }
        }

        // 2. Disk Cache check (Stale-While-Revalidate: Instant 0ms perceived latency on cold start)
        val app = getApplication<Application>()
        val diskCached = HomeFeedCache.load(app)

        if (!diskCached.isNullOrEmpty()) {
            val filtered = diskCached.filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
            if (filtered.isNotEmpty()) {
                cachedAllHome = filtered
                _home.value = UiState.Success(filtered)
            }
        } else {
            // 3. Instant Local Shelves First (if no disk cache exists, e.g. clean install/cleared cache)
            val history = PlaybackHistory.recent.value
            if (history.isNotEmpty()) {
                val instantShelf = HomeShelf(
                    title = "Listen Again",
                    subtitle = "Jump back in",
                    items = history.take(15).map { it.toSong().toShelfItem() },
                )
                _home.value = UiState.Success(listOf(instantShelf))
            } else {
                _home.value = UiState.Loading
            }
        }

        // 4. Background Revalidate (Silently fetch fresh feed without freezing UI)
        viewModelScope.launch { fetchHome() }
    }

    fun setHomeCategory(category: String) {
        _selectedCategory.value = category
        if (category == "All" || category.startsWith("All")) {
            cachedAllHome?.let {
                val filtered = it.filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                _home.value = UiState.Success(filtered)
                return
            }
            loadHome()
            return
        }

        _home.value = UiState.Loading
        viewModelScope.launch {
            YtMusicRepository.categoryShelves(category).fold(
                onSuccess = { shelves ->
                    val filtered = shelves.filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                    if (filtered.isEmpty()) {
                        _home.value = UiState.Error("No results found for $category")
                    } else {
                        _home.value = UiState.Success(filtered)
                    }
                },
                onFailure = {
                    _home.value = UiState.Error(it.friendly())
                },
            )
        }
    }

    fun openArtistByName(name: String) {
        viewModelScope.launch {
            val hit = YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull()
                ?.filterIsInstance<SearchResult.Browse>()
                ?.firstOrNull()
                ?.item
            if (hit != null) {
                openDetail(hit.browseId, hit.title.ifBlank { name }, "Artist", hit.thumbnailUrl, BrowseType.ARTIST)
            } else {
                openDetail(name, name, "Artist", null, BrowseType.ARTIST)
            }
        }
    }

    private suspend fun fetchHome() {
        homeContinuation = null
        homeFallbackPage = 0
        homeSeenTitles.clear()
        val currentHasContent = (_home.value as? UiState.Success)?.data?.isNotEmpty() == true
        YtMusicRepository.home().fold(
            onSuccess = { feed ->
                var currentShelves = feed.shelves
                    .filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                    .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                var token = feed.continuation

                // Publish initial shelves immediately, then eagerly fetch the first continuation
                // page so big-cover playlist/album shelves appear automatically without requiring
                // the user to scroll to the bottom or manually reload.
                val initialToken = token
                if (currentShelves.isNotEmpty()) {
                    cachedAllHome = currentShelves
                    _home.value = UiState.Success(currentShelves)
                }
                if (initialToken != null) {
                    runCatching {
                        val more = YtMusicRepository.moreHome(initialToken).getOrNull()
                        if (more != null) {
                            val added = more.shelves
                                .filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                                .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                            if (added.isNotEmpty()) {
                                currentShelves = currentShelves + added
                            }
                            token = more.continuation
                        }
                    }
                }
                if (currentShelves.size < 3) {
                    runCatching {
                        homeFallbackPage++
                        val fallback = YtMusicRepository.fallbackHomeShelves(homeFallbackPage)
                            .filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                            .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                        if (fallback.isNotEmpty()) {
                            currentShelves = currentShelves + fallback
                        }
                    }
                }

                homeContinuation = token
                if (currentShelves.isEmpty()) {
                    if (!currentHasContent) {
                        _home.value = UiState.Error("No results from YouTube Music")
                    }
                } else {
                    cachedAllHome = currentShelves
                    _home.value = UiState.Success(currentShelves)
                    HomeFeedCache.save(getApplication(), currentShelves)
                }
            },
            onFailure = { err ->
                // Stale-While-Revalidate: keep cached content visible if network hiccups
                if (!currentHasContent) {
                    _home.value = UiState.Error(err.friendly())
                }
            },
        )
    }

    /**
     * Called as the Home list nears its end. Continuously loads more shelves
     * as you scroll down, first via YouTube Music's continuation token, and
     * continuing into explore/mood shelves if continuation runs dry.
     */
    fun loadMoreHome() {
        if (_homeLoadingMore.value) return
        val token = homeContinuation
        if (token == null && homeFallbackPage >= 3) return
        _homeLoadingMore.value = true
        viewModelScope.launch {
            if (token != null) {
                YtMusicRepository.moreHome(token).onSuccess { feed ->
                    val added = feed.shelves
                        .filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                        .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                    homeContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                    if (added.isNotEmpty()) {
                        val existing = (_home.value as? UiState.Success)?.data ?: emptyList()
                        _home.value = UiState.Success(existing + added)
                    }
                }
            } else if (homeFallbackPage < 3) {
                homeFallbackPage++
                val extraShelves = YtMusicRepository.fallbackHomeShelves(homeFallbackPage)
                val added = extraShelves
                    .filterNot { YtMusicRepository.isExcludedHomeShelf(it) }
                    .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                if (added.isNotEmpty()) {
                    val existing = (_home.value as? UiState.Success)?.data ?: emptyList()
                    _home.value = UiState.Success(existing + added)
                }
            }
            _homeLoadingMore.value = false
        }
    }

    fun loadLibrary() {
        if (!_signedIn.value) return
        _library.value = UiState.Loading
        viewModelScope.launch { fetchLibrary() }
    }

    private suspend fun fetchLibrary() {
        _library.value = YtMusicRepository.library().fold(
            onSuccess = { page ->
                if (page.likedSongs.isNotEmpty()) {
                    LikeState.seedLikedSongs(page.likedSongs)
                }
                if (page.isEmpty) UiState.Error("Nothing in your library yet")
                else UiState.Success(page)
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
    }

    /**
     * The account's listening history.
     *
     * Loaded on each visit rather than cached: it is a page whose whole subject
     * is what happened most recently, and one that opened showing the state it
     * was in last time would be answering a different question. Guests get the
     * signed-out message straight away, since there is no account to have a
     * history on.
     */
    fun loadHistory() {
        val local = PlaybackHistory.recent.value.map { it.toSong() }
        if (local.isNotEmpty()) {
            _history.value = UiState.Success(local)
            return
        }
        if (!_signedIn.value) {
            _history.value = UiState.Error("No listening history yet")
            return
        }
        _history.value = UiState.Loading
        viewModelScope.launch {
            _history.value = YtMusicRepository.history().fold(
                onSuccess = { songs ->
                    if (songs.isEmpty()) UiState.Error("No listening history yet")
                    else UiState.Success(songs)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
        }
    }

    /** Recent searches, kept on device. */
    val searchHistory: StateFlow<List<String>> = SearchHistory.recent

    fun onQueryChange(value: String) {
        val previous = _query.value
        _query.value = value
        if (value.isBlank()) {
            // Emptying the field is how the recent searches are got back to,
            // so it takes down the suggestions and the results together.
            // Nothing in flight can still be waiting to overwrite the latter:
            // the id it would be checked against has already moved past it.
            newestRequestId.incrementAndGet()
            _results.value = null
            _suggestions.value = emptyList()
            return
        }
        // The previous keystroke's completions are left up beneath the new
        // lead row while the fresh ones are fetched — the same reasoning as
        // [prefixMatch]: they were right a letter ago, and a list that
        // collapses to one row on every letter is what makes a typeahead feel
        // broken. Text that isn't a continuation of what they were for (the
        // whole field replaced at once, say) drops them instead of showing
        // completions of a query that's gone.
        val stale = if (value.startsWith(previous, true) || previous.startsWith(value, true)) {
            _suggestions.value.drop(1)
        } else {
            emptyList()
        }
        _suggestions.value = listOf(SearchSuggestionItem.Text(value)) + stale.filterNot { it.query.equals(value, true) }
        suggestRequests.tryEmit(value)
    }

    /**
     * Commits the current query to the history. Called when the user acts on
     * what they found — submitting from the keyboard, or opening a result —
     * rather than on every keystroke, which would fill the list with the
     * prefixes typed on the way to the real query.
     */
    fun recordSearch() = SearchHistory.record(_query.value)

    /**
     * The search button — the keyboard's search action, or the magnifier in
     * the field. The only thing that runs a search for text the user typed:
     * keystrokes themselves ask for suggestions and nothing more, so a query
     * is fetched once, when they say it's finished, instead of once per
     * prefix on the way to it.
     */
    fun submitSearch() {
        recordSearch()
        _suggestions.value = emptyList()
        runSearch()
    }

    /**
     * Runs a term the user picked out of a list rather than typed — a recent
     * search, or one of [suggestions] — and floats it to the top of the
     * history. Picking is as deliberate as submitting, so it searches on the
     * spot.
     */
    fun searchFor(term: String) {
        _query.value = term
        _suggestions.value = emptyList()
        SearchHistory.record(term)
        runSearch()
    }

    fun removeSearch(term: String) = SearchHistory.remove(term)

    fun clearSearchHistory() = SearchHistory.clear()

    fun onFilterChange(value: SearchFilter) {
        if (_filter.value == value) return
        _filter.value = value
        runSearch()
    }

    /**
     * A search asked for, as a request the pipeline below decides what to do
     * with.
     *
     * [requestId] is what makes a late answer harmless: a response is only
     * written to the screen if its id is still the newest one asked for.
     */
    private data class SearchRequest(
        val query: String,
        val filter: SearchFilter,
        val requestId: Long,
    )

    private fun cacheKey(query: String, filter: SearchFilter) = "${filter.name}:$query"

    /**
     * The results of the longest earlier query this one starts with — near
     * enough to leave up while the narrower search runs.
     */
    private fun prefixMatch(query: String, filter: SearchFilter): List<SearchResult>? {
        val prefix = "${filter.name}:"
        return searchCache.snapshot()
            .filterKeys { it.startsWith(prefix) && query.startsWith(it.removePrefix(prefix), true) }
            .maxByOrNull { it.key.length }
            ?.value
    }

    private fun runSearch() {
        val query = _query.value
        if (query.isBlank()) {
            // Nothing in flight can still be waiting to overwrite this: the
            // id it would be checked against has already moved past it.
            newestRequestId.incrementAndGet()
            _results.value = null
            return
        }
        val id = newestRequestId.incrementAndGet()
        searchRequests.tryEmit(SearchRequest(query, _filter.value, id))
    }

    /**
     * The search pipeline, started once and left running for the lifetime of
     * the view model.
     *
     * The point of it being one long-lived collector is that a new search no
     * longer cancels the request before it out of a fresh coroutine.
     * Cancelling a call mid-flight tears down its socket, and on a pooled HTTP
     * client that is felt by whatever picks that connection up next — which is
     * how one search could end in "Software caused connection abort" for a
     * request that was never itself in any trouble.
     *
     * There is no debounce here any more, and nothing to absorb: a search is
     * only ever asked for by a deliberate act — the search button, a
     * suggestion or history row, a filter tab — so the request that arrives is
     * already the one the user meant, and making them wait out a timer for it
     * would be a delay with nothing behind it. Typing asks
     * [startSuggestPipeline] for completions instead and leaves the results
     * alone.
     */
    private fun startSearchPipeline() = viewModelScope.launch {
        searchRequests
            .collectLatest { request ->
                val key = cacheKey(request.query, request.filter)
                // Something to look at immediately: the exact answer if this
                // query has been run before, otherwise the closest earlier
                // one. Only fall back to a spinner with neither.
                val exact = searchCache.get(key)
                val cached = exact ?: prefixMatch(request.query, request.filter)
                _results.value = cached?.let { UiState.Success(it) } ?: UiState.Loading
                if (exact != null) return@collectLatest

                // Search is YouTube's alone. A module is a *substitution*
                // layer, not a catalogue to browse: it never has cover art,
                // radio, related tracks or an album page, so its rows arrived
                // in the results list looking like YouTube's and then behaved
                // nothing like them. Every track found here takes the ordinary
                // YouTube path and is handed to the module at playback time —
                // see [SourceResolver.substituteForYouTube] — which upgrades
                // the ones it holds without any of them having to be a
                // separate row to pick between.
                val result = YtMusicRepository.search(request.query, request.filter)
                // A search that has been superseded shouldn't land on screen,
                // whether it succeeded or failed.
                if (request.requestId != newestRequestId.get()) return@collectLatest
                _results.value = result.fold(
                    onSuccess = { rows -> published(rows, key) },
                    onFailure = { failure -> UiState.Error(failure.friendly()) },
                )
            }
    }

    /**
     * The typeahead pipeline, alongside [startSearchPipeline] and for the same
     * structural reason — one long-lived collector rather than a coroutine per
     * keystroke, so a lookup the user has typed past doesn't take a pooled
     * socket down with it.
     *
     * This one *does* debounce, and that isn't the timer that was taken off the
     * search. It's two orders of magnitude shorter, and it's paid for by the
     * request behind it being a few hundred bytes rather than a full page of
     * results — a burst of keystrokes shouldn't each cost a round trip, but the
     * gap has to be short enough that the list is up before the next letter is
     * typed. Nothing is waiting on it either way: the row the user typed is
     * already on screen from the keystroke itself.
     *
     * A failure is left on the floor. There is no worthwhile way to report
     * "couldn't suggest anything" in a list of suggestions, and the typed text
     * is standing there as a working first row regardless.
     */
    @OptIn(FlowPreview::class)
    private fun startSuggestPipeline() = viewModelScope.launch {
        // Whether a list for [input] is still wanted. False once the field has
        // moved on: typed further, or searched — which empties [_suggestions],
        // and a late answer writing to it would reopen the suggestions over
        // the results the user is by then reading.
        fun stillWanted(input: String) =
            _query.value == input && _suggestions.value.isNotEmpty()

        suggestRequests
            .debounce(SUGGEST_DEBOUNCE_MS)
            .collectLatest { input ->
                if (!stillWanted(input)) return@collectLatest
                val fetched = YtMusicRepository.searchSuggestions(input).getOrNull()
                    ?: return@collectLatest
                // Asked again on the way back; the field is live throughout.
                if (!stillWanted(input)) return@collectLatest
                _suggestions.value = listOf(SearchSuggestionItem.Text(input)) +
                    fetched.filterNot { it.query.equals(input, ignoreCase = true) }
            }
    }

    /** Caches and publishes one result list. */
    private fun published(rows: List<SearchResult>, key: String): UiState<List<SearchResult>> {
        if (rows.isEmpty()) return UiState.Error("No results")
        searchCache.put(key, rows)
        prefetchTopResult(rows)
        return UiState.Success(rows)
    }

    /**
     * The enabled non-YouTube sources, asked at the same time and returned
     * split at YouTube's own place in the order.
     *
     * The split is what makes the Sources screen's ordering visible where it
     * matters most. A library server ranked above YouTube puts its own copies
     * at the top of the results — which is the whole point of ranking it there —
     * and one ranked below appears under them instead.
     *
     * Only the Songs filter fans out: albums, artists and playlists are
     * browse-shaped, and [MusicSource] deliberately answers for tracks only.
     */
    private suspend fun sourceResults(
        query: String,
        filter: SearchFilter,
    ): Pair<List<SearchResult>, List<SearchResult>> = coroutineScope {
        if (filter != SearchFilter.SONGS) return@coroutineScope emptyList<SearchResult>() to emptyList()
        val active = SourceRegistry.active()
        val youtubeRank = active.indexOfFirst { it.kind == SourceKind.YOUTUBE }
            .let { if (it < 0) active.size else it }

        val answers = active
            .filter { it.kind != SourceKind.YOUTUBE }
            .map { source ->
                source to async {
                    // Per-source, so one slow or unreachable server delays the
                    // results by at most this much rather than for as long as
                    // its socket takes to give up.
                    runCatching {
                        withTimeout(SOURCE_SEARCH_TIMEOUT_MS) { source.search(query, SOURCE_SEARCH_LIMIT) }
                    }.getOrDefault(emptyList())
                }
            }

        val above = mutableListOf<SearchResult>()
        val below = mutableListOf<SearchResult>()
        answers.forEach { (source, job) ->
            val rows = job.await().map { SearchResult.Track(it) }
            val rank = active.indexOfFirst { it.configId == source.configId }
            if (rank in 0 until youtubeRank) above += rows else below += rows
        }
        above to below
    }

    /**
     * Warms the stream URL for the top song result the instant results land,
     * not when it's tapped. [AudioCache] gives a head start to whatever's
     * already queued; a fresh search has nothing queued yet, and the top
     * result is overwhelmingly what gets tapped — see [play][MainActivity.play].
     * [resolveAudio][YtMusicRepository.resolveAudio] first, same as the tap
     * path itself, so a video-tagged result warms the catalogue audio's id
     * rather than one nothing will ever ask for.
     */
    private fun prefetchTopResult(rows: List<SearchResult>) {
        val song = rows.filterIsInstance<SearchResult.Track>().firstOrNull()?.song ?: return
        viewModelScope.launch {
            runCatching {
                val audio = YtMusicRepository.resolveAudio(song)
                // A source-backed row resolves through its own source already
                // and never takes the YouTube path — warming either half of
                // this for one would be work nothing asks for.
                if (SourceRegistry.parseTrackKey(audio.videoId) != null) return@runCatching
                // JioSaavn first, on the same reasoning as the queue's
                // read-ahead: it is the copy that will actually be played if it
                // has the track, so warming YouTube's URL instead warms the one
                // that loses. Pinned through [StreamChoice] so playback opens
                // this very stream rather than racing for it again — see
                // [SourceResolver.prefetchSubstitute], which requires it.
                val warmed = SourceResolver.prefetchSubstitute(
                    TrackMatcher.Target(
                        title = audio.title,
                        artist = audio.artist,
                        durationSec = TrackMatcher.secondsOf(audio.durationText),
                    ),
                )
                if (warmed != null) {
                    StreamChoice.remember(audio.videoId, warmed, substituted = true)
                    return@runCatching
                }
                // Disabled, or hasn't got it: the tap path falls back to
                // YouTube, so that is what is worth having ready.
                StreamResolver.resolve(audio.videoId)
            }
        }
    }

    private companion object {
        /**
         * How long a keystroke waits before the typeahead is asked about it.
         *
         * Not the search's timer — searches aren't on a timer any more. This
         * one only stops a fast typist spending a round trip per letter, so it
         * wants to be as short as it can be while still collapsing a burst:
         * long enough that "cold" isn't four lookups, short enough that the
         * list is up by the time the thumb has left the key.
         */
        const val SUGGEST_DEBOUNCE_MS = 180L

        const val SEARCH_CACHE_ENTRIES = 100

        /**
         * How long any one source gets to answer a search.
         *
         * Short on purpose: these run alongside the YouTube search, and their
         * only job is to be *there* when it lands. A home server reached over
         * a VPN that takes eight seconds has effectively not answered, and
         * holding the whole result list for it would make search feel worse
         * for the sake of results the user can still get by searching again.
         */
        const val SOURCE_SEARCH_TIMEOUT_MS = 4000L

        /** Enough to be worth scrolling, short enough not to bury YouTube's own rows. */
        const val SOURCE_SEARCH_LIMIT = 12

        /**
         * What a page with an empty listing says.
         *
         * Named because it is a state one can be got *out* of, not just a
         * message: an own playlist with nothing in it lands here, and adding the
         * first track to it has to be able to tell "this page is empty" apart
         * from "this page failed to load" — see [appendToOpenPlaylist].
         */
        private const val NO_TRACKS = "No tracks here"

        /**
         * What a downloaded playlist's page says once the files under it are
         * gone.
         *
         * A record here outlives the folder it names — the user is expected to
         * manage Downloads with a file manager — so this is a state its page has
         * to be able to reach, not an error. Named because three places say it:
         * the page, its refresh, and the long-press menu that queues it without
         * opening it.
         */
        private const val DOWNLOADS_GONE = "Nothing from this playlist is on this device any more"
    }

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        type: BrowseType = BrowseType.OTHER,
    ) {
        val resolved = browseTypeOf(browseId, type)
        val initialArtwork = if (resolved == BrowseType.ARTIST) {
            com.music.dhvani.data.artist.ArtistPortraitRepository.getCachedPortrait(title) ?: thumbnailUrl
        } else {
            thumbnailUrl
        }
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = initialArtwork,
            songs = UiState.Loading,
            type = resolved,
        )
        viewModelScope.launch {
            var sections = emptyList<HomeShelf>()
            // Callers that open an artist from a track — the player, the
            // long-press menu — only have that track's cover art and its full
            // credit ("A, B & C") to hand, so the page swaps in the artist's
            // own picture and name once they arrive.
            var artwork: String? = null
            var name: String? = null
            /**
             * The credit line, when the page had to supply its own.
             *
             * Only a link tapped outside the app arrives with neither — see
             * [com.music.dhvani.playback.MusicLink]. Every other caller was
             * looking at a card that already said this.
             */
            var credit: String? = null
            /** Set when the track list carries on past its first response. */
            var more: String? = null
            /** Tracks YouTube offers to round the playlist out — see [DetailPage.suggestedSongs]. */
            var suggested: List<Song> = emptyList()
            /** Whether this release is already saved — see [DetailPage.library]. */
            var library: LibraryState? = null
            /** YouTube's own "About" blurb — see [DetailPage.description]. */
            var description: String? = null
            /** Artist header stats — see [DetailPage.subscriberCountText]. */
            var subscriberCountText: String? = null
            var monthlyListenerCount: String? = null
            val state = when {
                Downloads.recordIdOf(browseId) != null -> {
                    val songs = downloadedPlaylist(browseId)
                    if (songs.isEmpty()) UiState.Error(DOWNLOADS_GONE) else UiState.Success(songs)
                }
                browseId == "local:cached" -> {
                    val songs = com.music.dhvani.playback.AudioCache.getCachedSongs()
                    name = "Cached songs"
                    credit = "Songs from YouTube and JioSaavn in the song cache"
                    if (songs.isEmpty()) UiState.Error("No cached songs found in cache")
                    else UiState.Success(songs)
                }
                browseId == "local:downloads" -> {
                    val context = getApplication<Application>()
                    val songs = LocalMediaRepository.getDownloadedSongs(context)
                    if (songs.isEmpty()) UiState.Error("No downloaded tracks in Music/DhvaniMusic")
                    else UiState.Success(songs)
                }
                browseId == "local:all" -> {
                    val context = getApplication<Application>()
                    if (!LocalMediaRepository.hasStoragePermission(context)) {
                        UiState.Error("Storage permission required to view local audio files")
                    } else {
                        val songs = LocalMediaRepository.getLocalMusic(context)
                        if (songs.isEmpty()) UiState.Error("No audio files found on device")
                        else UiState.Success(songs)
                    }
                }
                browseId.startsWith("local:custom:") -> {
                    val id = browseId.removePrefix("local:custom:")
                    val pl = AppSettings.getLocalPlaylist(id)
                    if (pl != null) {
                        val (displayTitle, author) = if (pl.title.contains(" • ")) {
                            val parts = pl.title.split(" • ", limit = 2)
                            parts[1].trim() to parts[0].trim()
                        } else {
                            pl.title to null
                        }
                        name = displayTitle
                        credit = if (author != null) "$author • ${pl.songs.size} songs" else "${pl.songs.size} songs"
                        artwork = pl.songs.firstOrNull()?.thumbnailUrl
                        UiState.Success(pl.songs)
                    } else {
                        UiState.Error("Playlist not found")
                    }
                }
                browseId == YtMusicRepository.LIKED_MUSIC || browseId == "local:liked" -> {
                    val localSongs = LikeState.likedSongs.value
                    if (_signedIn.value) {
                        val ytResult = YtMusicRepository.browseSongs(YtMusicRepository.LIKED_MUSIC)
                        if (ytResult.isSuccess) {
                            val page = ytResult.getOrThrow()
                            page.header?.let { header ->
                                if (title.isBlank()) name = header.title
                                if (subtitle.isBlank()) credit = header.subtitle
                                if (thumbnailUrl == null) artwork = header.thumbnailUrl
                            }
                            if (page.songs.isNotEmpty()) {
                                LikeState.seedLikedSongs(page.songs)
                                UiState.Success(page.songs)
                            } else if (localSongs.isNotEmpty()) {
                                artwork = artwork ?: localSongs.firstOrNull()?.thumbnailUrl
                                UiState.Success(localSongs)
                            } else {
                                UiState.Error("No liked songs yet")
                            }
                        } else {
                            if (localSongs.isNotEmpty()) {
                                artwork = artwork ?: localSongs.firstOrNull()?.thumbnailUrl
                                UiState.Success(localSongs)
                            } else {
                                UiState.Error("No liked songs yet")
                            }
                        }
                    } else {
                        if (localSongs.isNotEmpty()) {
                            artwork = artwork ?: localSongs.firstOrNull()?.thumbnailUrl
                            UiState.Success(localSongs)
                        } else {
                            UiState.Error("No liked songs yet")
                        }
                    }
                }
                resolved == BrowseType.ARTIST -> {
                    YtMusicRepository.artistPage(browseId).fold(
                        onSuccess = { page ->
                            sections = page.sections
                            name = page.name
                            val artistQuery = page.name?.takeIf { it.isNotBlank() } ?: title
                            val verifiedPortrait = com.music.dhvani.data.artist.ArtistPortraitRepository.getPortrait(artistQuery, currentThumbnail = page.thumbnailUrl)
                            artwork = verifiedPortrait ?: page.thumbnailUrl
                            description = page.description
                            subscriberCountText = page.subscriberCountText
                            monthlyListenerCount = page.monthlyListenerCount
                            if (page.songs.isEmpty()) {
                                UiState.Error(NO_TRACKS)
                            } else {
                                UiState.Success(page.songs.withArtwork(artwork ?: thumbnailUrl))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
                else -> {
                    YtMusicRepository.browseSongs(browseId).fold(
                        onSuccess = { page ->
                            // Free here — the page that returned these rows is
                            // the one thing that states who made the playlist,
                            // so its own menu never has to go and ask. Recorded
                            // even when the listing came back empty.
                            page.owned?.let { setPlaylistOwned(browseId, it) }
                            // Only for the caller that had nothing: a card's own
                            // title is what the user just tapped, and must not
                            // be swapped for the header's wording underneath them.
                            page.header?.let { header ->
                                if (title.isBlank()) name = header.title
                                if (subtitle.isBlank()) credit = header.subtitle
                                if (thumbnailUrl == null) artwork = header.thumbnailUrl
                            }
                            description = page.description
                            if (page.songs.isEmpty()) {
                                UiState.Error(NO_TRACKS)
                            } else {
                                more = page.continuation
                                suggested = page.suggested.withArtwork(thumbnailUrl)
                                library = page.library
                                UiState.Success(page.songs.withArtwork(thumbnailUrl))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
            }
            if (browseId == YtMusicRepository.LIKED_MUSIC || browseId == "local:liked") {
                if (name == null || name?.isBlank() == true) name = "Liked Music"
                val count = (state as? UiState.Success)?.data?.size ?: 0
                if (credit == null || credit?.isBlank() == true) {
                    credit = if (count == 1) "1 song" else "$count songs"
                }
                if (artwork == null) {
                    artwork = (state as? UiState.Success)?.data?.firstOrNull()?.thumbnailUrl
                }
            }
            // Update by id — the user may have pushed another page meanwhile.
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId && it.songs is UiState.Loading) {
                    it.copy(
                        songs = state,
                        sections = sections,
                        thumbnailUrl = artwork ?: it.thumbnailUrl,
                        title = name ?: it.title,
                        subtitle = credit ?: it.subtitle,
                        suggestedSongs = suggested,
                        library = library,
                        description = description,
                        subscriberCountText = subscriberCountText,
                        monthlyListenerCount = monthlyListenerCount,
                    )
                } else {
                    it
                }
            }
            // Only once the first page is on screen: [fillIn] appends to it,
            // and has nothing to append to before this.
            more?.let { fillIn(browseId, it, thumbnailUrl) }
        }
    }

    fun reloadLocalDetail(browseId: String) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val state: UiState<List<Song>> = when {
                Downloads.recordIdOf(browseId) != null -> {
                    val songs = downloadedPlaylist(browseId)
                    if (songs.isEmpty()) UiState.Error(DOWNLOADS_GONE) else UiState.Success(songs)
                }
                browseId == "local:cached" -> {
                    val songs = com.music.dhvani.playback.AudioCache.getCachedSongs()
                    if (songs.isEmpty()) UiState.Error("No cached songs found in cache")
                    else UiState.Success(songs)
                }
                browseId == "local:downloads" -> {
                    val songs = LocalMediaRepository.getDownloadedSongs(context)
                    if (songs.isEmpty()) UiState.Error("No downloaded tracks in Music/DhvaniMusic")
                    else UiState.Success(songs)
                }
                browseId == "local:all" -> {
                    if (!LocalMediaRepository.hasStoragePermission(context)) {
                        UiState.Error("Storage permission required to view local audio files")
                    } else {
                        val songs = LocalMediaRepository.getLocalMusic(context)
                        if (songs.isEmpty()) UiState.Error("No audio files found on device")
                        else UiState.Success(songs)
                    }
                }
                else -> return@launch
            }
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId) {
                    it.copy(songs = state)
                } else it
            }
        }
    }

    /**
     * The tracks of the downloaded playlist [browseId] names that are still on
     * disk, in the order the playlist had.
     *
     * Reads the whole Downloads folder rather than the record's own uris,
     * because that read is what fills in an album tag the record never carried
     * and what collapses a music video's two ids down to the one file it saved —
     * see [Downloads.collectionsAmong], of which this is a single-playlist view.
     *
     * Empty is the honest answer for a record whose files have all been deleted
     * from under it, and callers turn that into [DOWNLOADS_GONE] rather than
     * into a blank page.
     */
    private suspend fun downloadedPlaylist(browseId: String): List<Song> {
        val id = Downloads.recordIdOf(browseId) ?: return emptyList()
        val folder = LocalMediaRepository.getDownloadedSongs(getApplication())
        return Downloads.collectionsAmong(folder).firstOrNull { it.id == id }?.songs.orEmpty()
    }

    /**
     * Follows a detail page's continuations in the background, appending each
     * page to what is already being read.
     *
     * A playlist of a few hundred tracks is several round trips, and taking
     * them before showing anything meant a spinner for all of them. Growing
     * the list underneath the reader is also what makes it safe to keep
     * following continuations [YtMusicRepository.MAX_PAGES] deep — nobody is
     * waiting on the last one.
     *
     * Stops the moment the page leaves the stack: there is no one to append
     * for.
     */
    private fun fillIn(browseId: String, token: String, artworkFallback: String?) {
        viewModelScope.launch {
            var next: String? = token
            var page = 1
            while (next != null && page++ < YtMusicRepository.MAX_PAGES) {
                val fetched = YtMusicRepository.moreSongs(next).getOrNull() ?: return@launch
                val stack = _detailStack.value
                val index = stack.indexOfFirst { it.browseId == browseId }
                if (index < 0) return@launch
                val current = stack[index]
                val existing = (current.songs as? UiState.Success)?.data ?: return@launch
                val known = existing.mapTo(HashSet()) { it.videoId }
                val added = fetched.songs
                    .filter { known.add(it.videoId) }
                    .withArtwork(artworkFallback)
                // Suggestions can arrive on a later page than the real
                // tracks, once the playlist's own continuation runs dry —
                // see parsePlaylistShelf — so they're tracked separately
                // rather than folded into [known].
                val knownSuggested = current.suggestedSongs.mapTo(HashSet()) { it.videoId }
                val addedSuggested = fetched.suggested
                    .filter { it.videoId !in known && knownSuggested.add(it.videoId) }
                    .withArtwork(artworkFallback)
                // A page with nothing new on it means the feed has looped back
                // rather than run dry with a token still attached.
                if (added.isEmpty() && addedSuggested.isEmpty()) return@launch
                _detailStack.value = stack.toMutableList().also {
                    it[index] = current.copy(
                        songs = UiState.Success(existing + added),
                        suggestedSongs = current.suggestedSongs + addedSuggested,
                    )
                }
                next = fetched.continuation
            }
        }
    }

    /**
     * An album's track listing doesn't repeat the cover on every row — the
     * page carries it once — so rows arrive with no artwork and stay blank
     * through to the queue and the notification. Fall back to the page's.
     */
    private fun List<Song>.withArtwork(fallback: String?): List<Song> {
        if (fallback == null) return this
        return map { if (it.thumbnailUrl == null) it.copy(thumbnailUrl = fallback) else it }
    }

    /**
     * Home and Explore cards don't say what they point at, and an artist
     * fetched as an album only yields the five songs on its landing page.
     * YouTube's browse ids are prefixed by kind, so use that.
     *
     * Public because the long-press menus ask the same question of a card
     * before offering to queue what is behind it — an artist is not a running
     * order, so it gets no queue actions.
     */
    fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType = when {
        // Not one of YouTube's, and the only one of these that says outright what
        // it is rather than being read off a prefix convention.
        browseId.startsWith(Downloads.PLAYLIST_PREFIX) ||
            browseId == "local:liked" ||
            browseId == "local:cached" ||
            browseId.startsWith("local:custom:") -> BrowseType.PLAYLIST
        browseId.startsWith("UC") -> BrowseType.ARTIST
        browseId.startsWith("MPREb") -> BrowseType.ALBUM
        browseId.startsWith("VL") || browseId.startsWith("PL") -> BrowseType.PLAYLIST
        else -> fallback
    }

    /**
     * Every track behind an album or playlist, handed to [onResult] once it is
     * all in.
     *
     * What a long-press on a card is acting on. A card has nothing but a browse
     * id — its page was never opened, so there is no track list anywhere to
     * read — and "add this album to the queue" means the whole album, so this
     * follows continuations to the end rather than taking the first page.
     *
     * Runs in [viewModelScope], not the caller's: the sheet the tap came from
     * closes immediately, and a three-hundred-track playlist must not be
     * abandoned halfway because of it.
     */
    fun collectSongs(
        browseId: String,
        artworkFallback: String? = null,
        onResult: (Result<List<Song>>) -> Unit,
    ) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val result = when {
                browseId.startsWith("local:custom:") -> runCatching {
                    val plId = browseId.removePrefix("local:custom:")
                    AppSettings.getLocalPlaylist(plId)?.songs.orEmpty()
                        .ifEmpty { error("No songs in playlist") }
                }
                Downloads.recordIdOf(browseId) != null -> runCatching {
                    downloadedPlaylist(browseId).ifEmpty { error(DOWNLOADS_GONE) }
                }
                browseId == "local:cached" -> runCatching {
                    com.music.dhvani.playback.AudioCache.getCachedSongs()
                        .ifEmpty { error("No cached songs in cache") }
                }
                browseId == "local:downloads" -> runCatching {
                    LocalMediaRepository.getDownloadedSongs(context)
                        .ifEmpty { error("No downloaded tracks in Music/DhvaniMusic") }
                }
                browseId == "local:all" -> runCatching {
                    if (!LocalMediaRepository.hasStoragePermission(context)) {
                        error("Storage permission required to read local audio files")
                    }
                    LocalMediaRepository.getLocalMusic(context)
                        .ifEmpty { error("No audio files found on device") }
                }
                else -> YtMusicRepository.allSongs(browseId)
            }
            onResult(result.map { it.withArtwork(artworkFallback) })
        }
    }

    /** Pops one page; returns false when there was nothing to pop. */
    fun closeDetail(): Boolean {
        val stack = _detailStack.value
        if (stack.isEmpty()) return false
        _detailStack.value = stack.dropLast(1)
        return true
    }

    fun onSignedIn(cookie: String) {
        authStore.cookie = cookie
        Innertube.cookie = cookie
        // Every "this track can't be played" the resolver recorded while there
        // was no session was recorded under different rules. An age-gated track
        // is the whole point of signing in, and it is the one verdict a session
        // overturns — so a listener who signs in to play a track must not spend
        // the next ten minutes being told it still cannot be played.
        StreamResolver.onSessionChanged()
        _signedIn.value = true
        // Before the reloads below, and the reason they are inside a coroutine
        // now: which of the cookie's accounts was just signed into decides what
        // "the library" and "the history" even refer to. Loading them first and
        // scoping second shows the listener the wrong account's music and then
        // silently disagrees with itself.
        viewModelScope.launch {
            Innertube.ensureSessionScope()
            loadHome()
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
    }

    fun signOut() {
        authStore.signOut()
        Innertube.cookie = null
        // The mirror image: verdicts reached with a session in hand say nothing
        // about what an anonymous walk will be told, and the clients stood down
        // for refusing the session deserve a fresh hearing without it.
        StreamResolver.onSessionChanged()
        _signedIn.value = false
        _account.value = null
        _library.value = UiState.Loading
        // Ratings and playlists belong to the account that just left; keeping
        // them would show the next signed-in user someone else's hearts.
        LikeState.clear()
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        loadHome()
    }

    private fun Throwable.friendly(): String = when {
        message?.contains("resolve host", true) == true ||
            message?.contains("Unable to resolve", true) == true -> "No internet connection"
        message?.contains("401") == true || message?.contains("403") == true ->
            "YouTube Music rejected the request — try signing in again"
        else -> message ?: "Something went wrong"
    }
}
