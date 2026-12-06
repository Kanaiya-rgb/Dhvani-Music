package com.music.dhvani.data

import com.music.dhvani.data.DebugLog as Log
import com.music.dhvani.data.innertube.Innertube
import com.music.dhvani.data.innertube.InnertubeParser
import com.music.dhvani.data.model.Account
import com.music.dhvani.data.model.ArtistPage
import com.music.dhvani.data.model.BrowseType
import com.music.dhvani.data.model.HomeFeed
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
import com.music.dhvani.data.model.SongMenu
import com.music.dhvani.data.model.UserPlaylist
import com.music.dhvani.data.model.SearchSuggestionItem
import com.music.dhvani.data.history.PlaybackHistory
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.data.settings.SearchHistory
import com.music.dhvani.data.LikeState
import com.music.dhvani.data.sources.TrackMatcher
import com.music.dhvani.data.model.SongLanguage
import com.music.dhvani.data.model.detectSongLanguage
import com.music.dhvani.data.sources.SourceRegistry
import com.music.dhvani.data.sources.SourceKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import com.music.dhvani.data.model.MoodGenreSection
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale
import android.util.LruCache

/** Suspend API over Innertube. Every call returns a Result so the UI can show a real error. */
object YtMusicRepository {

    private const val TAG = "DhvaniMusic"
    private val songVersionsCache = LruCache<String, List<Song>>(100)
    private val titleVersionsCache = LruCache<String, List<Song>>(100)

    fun getCachedSongVersions(song: Song): List<Song>? {
        songVersionsCache.get(song.videoId)?.let { return it }
        val cleanTitle = TrackMatcher.searchableTitle(song.title, "").lowercase(Locale.ROOT)
        if (cleanTitle.isNotBlank()) {
            titleVersionsCache.get(cleanTitle)?.let { return it }
        }
        val family = SongLanguage.getCrossLanguageFamily(song.title)
        family?.firstOrNull()?.let { titleVersionsCache.get(it) }?.let { return it }
        return null
    }

    /**
     * The personalised feed, led by what was actually just played and padded
     * out with new releases.
     *
     * FEmusic_home alone is thin when signed out (three shelves), so extra
     * rows are pulled from FEmusic_new_releases, which carries genuinely
     * different content. Charts (Daily/Weekly, Trending) live under Explore
     * in the real app — see [explore] — not here. Titles are de-duped in
     * case the home feed already surfaced the same shelf.
     *
     * FEmusic_home's own continuation token comes back, for [moreHome] —
     * signed in, it keeps paging into mood mixes and more personalised
     * shelves the same way the official app does as you scroll; signed out
     * it's empty and there's nothing more to fetch.
     */
    private val currentYear: Int
        get() = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

    fun isExcludedHomeShelf(shelf: HomeShelf): Boolean {
        val title = shelf.title.lowercase(Locale.ROOT).trim()
        val subtitle = shelf.subtitle.lowercase(Locale.ROOT).trim()

        // Explicitly preserve desired dynamic shelves
        if (title.contains("chartbuster") ||
            title.contains("bollywood") ||
            title.contains("hindi hit") ||
            title.contains("quick pick") ||
            title.contains("daily discover") ||
            title.contains("similar to") ||
            title.contains("listen again")
        ) {
            return false
        }

        // 1. YouTube Charts / Video charts (bottom sections)
        if (title == "charts" || title == "top charts" || title == "music charts" ||
            title == "video charts" || title == "top music video charts" ||
            title.contains("video chart") || title == "चार्ट" ||
            (title.startsWith("chart") && !title.contains("chartbuster"))
        ) return true

        // 2. YouTube Trending (bottom section)
        if (title == "trending" || title.startsWith("trending ") || title.contains("trending now") ||
            title.contains("trending videos") || title.contains("trending songs") ||
            title == "ट्रेंडिंग"
        ) return true

        // 3. YouTube Community Playlists (bottom section)
        if (title.contains("community playlist") || subtitle.contains("community playlist") || title.contains("कम्युनिटी")) return true

        // 4. YouTube Albums & singles (bottom section)
        if (title.contains("album and single") ||
            title.contains("albums and singles") ||
            title.contains("album & single") ||
            title.contains("albums & singles") ||
            title.contains("singles & albums") ||
            title.contains("singles and albums") ||
            title.contains("new albums") ||
            title == "albums" ||
            (title.contains("album") && title.contains("single"))
        ) return true

        return false
    }

    suspend fun home(): Result<HomeFeed> = call("home") {
        coroutineScope {
            val dynamicShelvesAsync = async { runCatching { buildMeldStyleDynamicShelves() }.getOrDefault(emptyList()) }
            val homeRaw = async { Innertube.browse("FEmusic_home") }

            val home = homeRaw.await()
            val homeShelves = InnertubeParser.parseHome(home)

            // Dynamic shelves: wait at most 2500ms after homeRaw finishes so home feed is never delayed
            val dynamicShelves = runCatching {
                withTimeoutOrNull(2500L) { dynamicShelvesAsync.await() } ?: run {
                    val history = PlaybackHistory.recent.value
                    if (history.isNotEmpty()) {
                        listOf(
                            HomeShelf(
                                title = "Listen Again",
                                subtitle = "Jump back in",
                                items = history.take(15).map { it.toSong().toShelfItem() },
                            )
                        )
                    } else emptyList()
                }
            }.getOrDefault(emptyList())

            val shelves = (dynamicShelves + homeShelves)
                .filterNot { isExcludedHomeShelf(it) }

            val token = InnertubeParser.continuationToken(home)
            HomeFeed(shelves, token)
        }
    }

    private var cachedDynamicShelves: List<HomeShelf>? = null
    private var lastDynamicFetchTime: Long = 0L

    /**
     * Builds rich dynamic home shelves concurrently without blocking:
     * - Listen Again (from local history - 0ms)
     * - Quick Picks (taste mix from history/likes or top Bollywood hits)
     * - Daily Discover (seed-based discovery or new Hindi tracks)
     * - Similar to "..." (based on recent history artist or soulful Hindi)
     * - Bollywood Chartbusters
     * - Hindi Hits
     * Caches generated recommendations for 10 minutes for instant zero-latency loads.
     */
    private suspend fun buildMeldStyleDynamicShelves(): List<HomeShelf> = coroutineScope {
        val shelves = mutableListOf<HomeShelf>()
        val history = PlaybackHistory.recent.value
        val likedIds = LikeState.getLikedVideoIds()
        val now = System.currentTimeMillis()

        // 1. Listen Again shelf (from local history - instant 0ms)
        if (history.isNotEmpty()) {
            shelves.add(
                HomeShelf(
                    title = "Listen Again",
                    subtitle = "Jump back in",
                    items = history.take(15).map { it.toSong().toShelfItem() },
                )
            )
        }

        // Return cached discovery shelves if fetched in the last 10 minutes (0ms instant)
        val cached = cachedDynamicShelves
        if (cached != null && now - lastDynamicFetchTime < 10 * 60 * 1000L) {
            shelves.addAll(cached)
            return@coroutineScope shelves
        }

        // 2. Quick Picks (Taste-based from history/likes or top Bollywood hits)
        val quickPicksAsync = async(Dispatchers.IO) {
            withTimeoutOrNull(2000L) {
                val historySongs = history.shuffled().take(8).map { it.toSong() }
                val candidateSeed = (history.map { it.videoId } + likedIds).shuffled().firstOrNull()
                val relatedSongs = if (candidateSeed != null) {
                    radio(candidateSeed).getOrNull().orEmpty().shuffled().take(8)
                } else emptyList()

                val combined = (historySongs + relatedSongs).distinctBy { it.videoId }.shuffled().take(16)
                val finalSongs = if (combined.isNotEmpty()) combined else {
                    search("Top Bollywood Songs $currentYear", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()?.map { it.song }?.shuffled()?.take(16).orEmpty()
                }
                if (finalSongs.isNotEmpty()) {
                    HomeShelf(
                        title = "Quick Picks",
                        subtitle = "Fresh mix based on your taste",
                        items = finalSongs.map { it.toShelfItem() },
                    )
                } else null
            }
        }

        // 3. Daily Discover (seed-based discovery or new Hindi tracks)
        val dailyDiscoverAsync = async(Dispatchers.IO) {
            withTimeoutOrNull(2000L) {
                val seedId = (likedIds + history.map { it.videoId }).shuffled().firstOrNull()
                val related = if (seedId != null) {
                    radio(seedId).getOrNull().orEmpty().filterNot { it.videoId == seedId }.shuffled().take(12)
                } else emptyList()

                val discoverSongs = if (related.isNotEmpty()) related else {
                    search("New Hindi Songs $currentYear", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()?.map { it.song }?.shuffled()?.take(12).orEmpty()
                }
                if (discoverSongs.isNotEmpty()) {
                    HomeShelf(
                        title = "Daily Discover",
                        subtitle = "New sounds you haven't heard yet",
                        items = discoverSongs.map { it.toShelfItem() },
                    )
                } else null
            }
        }

        // 4. Dynamic "Similar to <Recent Artist>" or Soulful Hindi
        val similarAsync = async(Dispatchers.IO) {
            withTimeoutOrNull(2000L) {
                val seedItem = history.shuffled().firstOrNull()
                if (seedItem != null) {
                    val related = radio(seedItem.videoId).getOrNull().orEmpty()
                        .filterNot { it.videoId == seedItem.videoId }
                        .shuffled()
                        .take(12)
                    if (related.isNotEmpty()) {
                        HomeShelf(
                            title = "Similar to ${seedItem.title}",
                            subtitle = "Because you listened to ${seedItem.artist}",
                            items = related.map { it.toShelfItem() },
                        )
                    } else null
                } else {
                    val tracks = search("Arijit Singh Best Songs", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()?.map { it.song }?.shuffled()?.take(12).orEmpty()
                    if (tracks.isNotEmpty()) {
                        HomeShelf(
                            title = "Similar to Arijit Singh",
                            subtitle = "Because you love soulful melodies",
                            items = tracks.map { it.toShelfItem() },
                        )
                    } else null
                }
            }
        }

        // 5. Bollywood Chartbusters
        val chartbustersAsync = async(Dispatchers.IO) {
            withTimeoutOrNull(2000L) {
                val tracks = search("Bollywood Chartbusters $currentYear", SearchFilter.SONGS).getOrNull()
                    ?.filterIsInstance<SearchResult.Track>()?.map { it.song }?.shuffled()?.take(12).orEmpty()
                if (tracks.isNotEmpty()) {
                    HomeShelf(
                        title = "Bollywood Chartbusters",
                        subtitle = "Top Bollywood hits today",
                        items = tracks.map { it.toShelfItem() },
                    )
                } else null
            }
        }

        // 6. Hindi Hits
        val hindiHitsAsync = async(Dispatchers.IO) {
            withTimeoutOrNull(2000L) {
                val tracks = search("Latest Hindi Hits $currentYear", SearchFilter.SONGS).getOrNull()
                    ?.filterIsInstance<SearchResult.Track>()?.map { it.song }?.shuffled()?.take(12).orEmpty()
                if (tracks.isNotEmpty()) {
                    HomeShelf(
                        title = "Hindi Hits",
                        subtitle = "Trending melodies & fresh drops",
                        items = tracks.map { it.toShelfItem() },
                    )
                } else null
            }
        }

        val qp = quickPicksAsync.await()
        val dd = dailyDiscoverAsync.await()
        val sim = similarAsync.await()
        val cb = chartbustersAsync.await()
        val hh = hindiHitsAsync.await()

        val generated = listOfNotNull(qp, dd, sim, cb, hh)
        cachedDynamicShelves = generated
        lastDynamicFetchTime = System.currentTimeMillis()

        shelves.addAll(generated)
        shelves
    }

    /**
     * More Home shelves past [home]'s first page, following FEmusic_home's
     * own continuation — the lever the official app pulls as you scroll
     * rather than a fixed one-shot page.
     */
    suspend fun moreHome(token: String): Result<HomeFeed> = call("home:more") {
        val response = Innertube.browseContinuation(token)
        HomeFeed(
            shelves = InnertubeParser.parseHomeContinuation(response).filterNot { isExcludedHomeShelf(it) },
            continuation = InnertubeParser.continuationToken(response),
        )
    }

    /**
     * Extra shelves loaded dynamically when continuation runs out or for guest mode,
     * ensuring the home feed continues loading rich content as the user scrolls.
     */
    suspend fun fallbackHomeShelves(page: Int): List<HomeShelf> = withContext(Dispatchers.IO) {
        runCatching {
            when (page) {
                1 -> shelvesOf("FEmusic_explore").filterNot { isExcludedHomeShelf(it) }
                2 -> shelvesOf("FEmusic_moods_and_genres").filterNot { isExcludedHomeShelf(it) }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches dedicated shelves for a selected Indian mood or genre filter:
     * - Top Tracks (songs)
     * - Popular Playlists / Albums
     * - Trending Artists
     */
    suspend fun categoryShelves(category: String): Result<List<HomeShelf>> = call("category:$category") {
        coroutineScope {
            if (category.contains("New", ignoreCase = true) || category.contains("नया", ignoreCase = true)) {
                val year = currentYear
                val pastYears = (1990 until year).map { it.toString() }
                val isOldTrack: (String) -> Boolean = { text ->
                    val t = text.lowercase(Locale.ROOT)
                    pastYears.any { y -> t.contains(y) } ||
                        t.contains("jukebox") || t.contains("mashup") ||
                        t.contains("90s") || t.contains("80s") || t.contains("70s") || t.contains("2000s") ||
                        t.contains("evergreen") || t.contains("purane") || t.contains("old") ||
                        t.contains("classic") || t.contains("golden") || t.contains("collection") ||
                        t.contains("non stop") || t.contains("nonstop") || t.contains("sadri")
                }

                val officialReleasesAsync = async { runCatching { shelvesOf("FEmusic_new_releases") }.getOrDefault(emptyList()) }
                val officialAlbumsAsync = async { runCatching { shelvesOf("FEmusic_new_releases_albums") }.getOrDefault(emptyList()) }
                val chartsAsync = async { runCatching { shelvesOf("FEmusic_charts") }.getOrDefault(emptyList()) }

                val freshSinglesAsync = async {
                    search("Latest Hindi Songs $year Official Single", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        ?.filter { !isOldTrack(it.title + " " + it.artist) }
                        ?.take(16)
                        ?.let { if (it.isNotEmpty()) HomeShelf(title = "Fresh Singles ($year)", subtitle = "Brand New Releases", items = it.map { s -> s.toShelfItem() }) else null }
                }

                val freshBollywoodAsync = async {
                    search("New Bollywood Songs $year", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        ?.filter { !isOldTrack(it.title + " " + it.artist) }
                        ?.take(16)
                        ?.let { if (it.isNotEmpty()) HomeShelf(title = "New in Bollywood", subtitle = "Latest Soundtrack Drops", items = it.map { s -> s.toShelfItem() }) else null }
                }

                val freshPunjabiAsync = async {
                    search("New Punjabi Songs $year Official", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        ?.filter { !isOldTrack(it.title + " " + it.artist) }
                        ?.take(16)
                        ?.let { if (it.isNotEmpty()) HomeShelf(title = "Fresh Punjabi Hits", subtitle = "Latest Punjabi Drops", items = it.map { s -> s.toShelfItem() }) else null }
                }

                val freshIndieAsync = async {
                    search("New Indian Indie Songs $year", SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        ?.filter { !isOldTrack(it.title + " " + it.artist) }
                        ?.take(16)
                        ?.let { if (it.isNotEmpty()) HomeShelf(title = "New Indie & Pop", subtitle = "Independent Releases", items = it.map { s -> s.toShelfItem() }) else null }
                }

                val allOfficial = officialReleasesAsync.await() + officialAlbumsAsync.await() + chartsAsync.await()
                val fresh = freshSinglesAsync.await()
                val freshBolly = freshBollywoodAsync.await()
                val freshPunjabi = freshPunjabiAsync.await()
                val freshIndie = freshIndieAsync.await()

                val seenTitles = mutableSetOf<String>()
                val results = mutableListOf<HomeShelf>()
                fresh?.let { results.add(it) }
                freshBolly?.let { results.add(it) }
                freshPunjabi?.let { results.add(it) }
                freshIndie?.let { results.add(it) }

                for (shelf in allOfficial) {
                    if (seenTitles.add(shelf.title.lowercase(Locale.ROOT))) {
                        results.add(shelf)
                    }
                }
                if (results.isNotEmpty()) {
                    return@coroutineScope results
                }
            }

            val queries = when {
                category.contains("Sad", ignoreCase = true) || category.contains("दर्द", ignoreCase = true) -> listOf(
                    "Heartbroken Sad Hindi Songs" to "Heartbreak & Tears",
                    "Arijit Singh Sad Melodies" to "Melancholy Notes",
                    "Soulful Sad Bollywood Songs" to "Deep Emotions",
                    "Acoustic Sad Songs Hindi" to "Healing Melodies",
                )
                category.contains("Happy", ignoreCase = true) || category.contains("खुश", ignoreCase = true) || category.contains("Smile", ignoreCase = true) -> listOf(
                    "Happy Bollywood Songs" to "Pure Joy & Sunshine",
                    "Feel Good Upbeat Hindi Songs" to "Positive Energy",
                    "Cheer Up Mood Hindi" to "Smiles & Good Vibes",
                    "Upbeat Acoustic Pop" to "Light & Breezy",
                )
                category.contains("Gym", ignoreCase = true) || category.contains("Workout", ignoreCase = true) -> listOf(
                    "Gym Workout Motivation Hindi Songs" to "Beast Mode Gym",
                    "High Energy Workout Hits" to "Cardio & Heavy Reps",
                    "Punjabi Gym Workout Songs" to "Desi Power Lifting",
                    "Hard Hitting Workout Rap" to "Pump & Grind",
                )
                category.contains("Power", ignoreCase = true) || category.contains("जोश", ignoreCase = true) || category.contains("Energy", ignoreCase = true) -> listOf(
                    "Power Motivation Hindi Songs" to "Unstoppable Drive",
                    "Adrenaline Rush High Energy Hits" to "Pure Adrenaline",
                    "Bass Boosted Motivation Beats" to "Maximum Power",
                    "Victory & Fighter Anthems" to "Warrior Spirit",
                )
                category.contains("Rock", ignoreCase = true) || category.contains("रॉक", ignoreCase = true) -> listOf(
                    "Indian Rock Bands Best Songs" to "Desi Rock Anthems",
                    "Classic Rock All Time Hits" to "Guitar Riffs & Thunder",
                    "Hard Rock Energy Hits" to "High Voltage Rock",
                    "Alternative Rock India" to "Indie Rock Wave",
                )
                category.contains("Pop", ignoreCase = true) || category.contains("पॉप", ignoreCase = true) -> listOf(
                    "Top Global Pop Hits $currentYear" to "Global Pop Bops",
                    "Indian Pop Hits $currentYear" to "Desi Pop Waves",
                    "Catchy Pop Hits Melodies" to "Pop Sensations",
                    "Electropop Dance Hits" to "Sparkling Beats",
                )
                category.contains("Party", ignoreCase = true) || category.contains("Dance", ignoreCase = true) || category.contains("पार्टी", ignoreCase = true) -> listOf(
                    "Bollywood Party Dance Songs" to "Party All Night",
                    "Non Stop DJ Club Mix Hindi" to "Dancefloor Anthems",
                    "Punjabi Wedding Party Songs" to "Dhol & Bhangra",
                    "Desi EDM Club Hits" to "High Bass Drops",
                )
                category.contains("Romantic", ignoreCase = true) || category.contains("Romance", ignoreCase = true) || category.contains("Love", ignoreCase = true) || category.contains("रोमांटिक", ignoreCase = true) || category.contains("रोमांस", ignoreCase = true) -> listOf(
                    "Best Bollywood Romantic Songs" to "Endless Romance",
                    "Arijit Singh Romantic Love Songs" to "Love in the Air",
                    "Soulful Duets Hindi" to "Heartfelt Duets",
                    "Late Night Romantic Acoustic" to "Midnight Love",
                )
                category.contains("Chill", ignoreCase = true) || category.contains("Relax", ignoreCase = true) || category.contains("सुकून", ignoreCase = true) -> listOf(
                    "Chill Acoustic Hindi Songs" to "Cozy Acoustic Calm",
                    "Peaceful Ambient Indian Melodies" to "Sunset Serenade",
                    "Gentle Desi Lo-Fi" to "Unwind & Breathe",
                    "Quiet Evening Melodies" to "Soft Whispers",
                )
                category.contains("Focus", ignoreCase = true) || category.contains("Study", ignoreCase = true) -> listOf(
                    "Lofi Study Beats Instrumental" to "Deep Focus Beats",
                    "Calm Instrumental Study Music" to "Study Sanctuary",
                    "Peaceful Piano & Meditation" to "Brainwave Focus",
                    "Ambient Coffee Shop Lofi" to "Concentration Flow",
                )
                category.contains("Lofi", ignoreCase = true) || category.contains("Lo-Fi", ignoreCase = true) -> listOf(
                    "Desi Lo-Fi Hindi Hits" to "Desi Lo-Fi Nostalgia",
                    "Late Night Slowed & Reverb Hindi" to "Slowed & Reverb Moods",
                    "Rainy Day Indian Lofi" to "Raindrop Echoes",
                    "Midnight City Desi Lofi" to "2 AM Lo-Fi Chill",
                )
                category.contains("Hip Hop", ignoreCase = true) || category.contains("Rap", ignoreCase = true) || category.contains("Gully", ignoreCase = true) -> listOf(
                    "Desi Hip Hop Hits DIVINE Seedhe Maut KR\$NA" to "Gully & Desi Hip-Hop",
                    "Indian Underground Rap $currentYear" to "Spitfire Lyricism",
                    "Hard Hitting Desi Rap Beats" to "Heavy Bars & Flow",
                    "Desi Trap & Drill" to "Street Rhythms",
                )
                category.contains("Travel", ignoreCase = true) || category.contains("Road", ignoreCase = true) || category.contains("सफ़र", ignoreCase = true) -> listOf(
                    "Highway Road Trip Hindi Songs" to "Highway Wanderlust",
                    "Scenic Drive Hindi Melodies" to "Open Road Vibes",
                    "Mountain Drive Travel Songs" to "Pahadon Ke Geet",
                    "Upbeat Travel Playlist" to "Journey Rhythms",
                )
                category.contains("Bhakti", ignoreCase = true) || category.contains("Devotional", ignoreCase = true) || category.contains("भक्ति", ignoreCase = true) -> listOf(
                    "Top Bhakti Hindi Bhajans" to "Bhakti Sagar",
                    "Krishna Bhajans & Aarti" to "Divine Krishna Peace",
                    "Shiva Tandav Stotram & Chants" to "Har Har Mahadev",
                    "Morning Peace Mantras & Gayatri" to "Morning Awakening",
                )
                category.contains("Hindi", ignoreCase = true) -> listOf(
                    "Trending Hindi Songs" to "Trending in Hindi",
                    "Top Bollywood Hits" to "Bollywood Chartbusters",
                    "Best of Arijit Singh" to "Romantic Melodies",
                    "Hindi Indie Songs" to "Indie Hindi Vibe",
                )
                category.contains("Punjabi", ignoreCase = true) -> listOf(
                    "Top Punjabi Songs $currentYear" to "Punjabi Chartbusters",
                    "Punjabi Hip Hop Hits" to "Punjabi Beats & Bass",
                    "Romantic Punjabi Songs" to "Sufi & Romance Punjabi",
                    "Diljit Dosanjh Hits" to "Artist Spotlight: Diljit",
                )
                category.contains("Bhojpuri", ignoreCase = true) || category.contains("भोजपुरी", ignoreCase = true) -> listOf(
                    "Top Bhojpuri Hits Pawan Khesari" to "Bhojpuri Chartbusters",
                    "New Bhojpuri Song $currentYear" to "Fresh Bhojpuri Drops",
                    "Bhojpuri Dance Dhamaka" to "Bhojpuri Party Hits",
                )
                category.contains("Haryanvi", ignoreCase = true) || category.contains("हरियाणवी", ignoreCase = true) -> listOf(
                    "Top Haryanvi Songs Masoom Sharma" to "Haryanvi Power Beats",
                    "New Haryanvi Song $currentYear" to "Latest Haryanvi",
                    "Desi Haryanvi Ragni & Pop" to "Haryanvi Swag",
                )
                category.contains("Bengali", ignoreCase = true) || category.contains("বাংলা", ignoreCase = true) -> listOf(
                    "Top Bengali Songs Arijit Singh" to "Heart of Bengal",
                    "Modern Bengali Pop Hits" to "Kolkata Melodies",
                    "Rabindra Sangeet & Folk" to "Acoustic Bengal",
                )
                category.contains("Gujarati", ignoreCase = true) || category.contains("गुजराती", ignoreCase = true) -> listOf(
                    "Top Gujarati Songs Kinjal Dave" to "Gujarati Garba & Hits",
                    "Gujarati Folk & Modern Pop" to "Rangeelo Gujarat",
                    "Gujarati Romantic Melodies" to "Desi Gujarati Beats",
                )
                category.contains("Marathi", ignoreCase = true) || category.contains("मराठी", ignoreCase = true) -> listOf(
                    "Top Marathi Songs Ajay Atul" to "Maharashtra Beats",
                    "Marathi Natya Sangeet & Bhavgeete" to "Soul of Maharashtra",
                    "High Energy Marathi DJ Mix" to "Marathi Dhol Tasha",
                )
                category.contains("Monsoon", ignoreCase = true) || category.contains("Rain", ignoreCase = true) || category.contains("बारिश", ignoreCase = true) -> listOf(
                    "Rain Therapy Bollywood Romance" to "Rain Therapy & Cozy Vibes",
                    "Baarish Aur Chai Hindi Hits" to "Chai & Rain Drops",
                    "Romantic Monsoon Hindi Songs" to "Monsoon Love Ballads",
                )
                category.contains("Sleep", ignoreCase = true) || category.contains("नींद", ignoreCase = true) -> listOf(
                    "Deep Sleep Melodies Delta Waves" to "Deep Sleep Sanctuary",
                    "Calm Night Instrumental Sleep" to "Peaceful Slumber",
                    "Soothing Ambient Rain Sleep" to "Night Calm",
                )
                category.contains("Commute", ignoreCase = true) || category.contains("ड्राइव", ignoreCase = true) -> listOf(
                    "Daily Commute Hindi Hits" to "City Commute Beats",
                    "Traffic Jam Stress Buster Melodies" to "Smooth Transit",
                    "Upbeat Morning Commute" to "Rush Hour Energy",
                )
                category.contains("Gaming", ignoreCase = true) -> listOf(
                    "High Energy Gaming Trap Beats" to "Pro Gaming Fuel",
                    "EDM Adrenaline Rush Gaming" to "Victory Soundtracks",
                    "Drift & Bass Gaming Music" to "Cyberpunk & Bass",
                )
                category.contains("Carnatic", ignoreCase = true) -> listOf(
                    "Top Carnatic Classical Hits" to "Carnatic Mastery",
                    "MS Subbulakshmi Carnatic" to "Divine Carnatic Devotion",
                    "Violin & Veena Carnatic" to "Strings of Carnatic",
                )
                category.contains("Hindustani", ignoreCase = true) -> listOf(
                    "Hindustani Classical Vocal Maestros" to "Hindustani Parampara",
                    "Pandit Bhimsen Joshi Best" to "Khayal & Thumri",
                    "Bismillah Khan Shehnai" to "Maestros of Hindustani",
                )
                category.contains("K-Pop", ignoreCase = true) || category.contains("Kpop", ignoreCase = true) -> listOf(
                    "Top K-Pop Hits BTS BLACKPINK" to "K-Pop Phenomenon",
                    "Viral Korean Pop Bops" to "K-Pop Wave",
                )
                category.contains("J-Pop", ignoreCase = true) || category.contains("Jpop", ignoreCase = true) -> listOf(
                    "Top J-Pop Hits Anime OST" to "Tokyo Beats",
                    "J-Rock & Japanese City Pop" to "Neo Tokyo Vibe",
                )
                category.contains("Arabic", ignoreCase = true) -> listOf(
                    "Top Arabic Hits Amr Diab" to "Arabic Pop & Oud",
                    "Middle Eastern Desert Melodies" to "Arabic Vibes",
                )
                category.contains("Decades", ignoreCase = true) || category.contains("90s", ignoreCase = true) || category.contains("80s", ignoreCase = true) -> listOf(
                    "90s Bollywood Romance Golden Era" to "Golden 90s Romance",
                    "80s Retro Desi Disco Hits" to "Retro 80s Fever",
                    "2000s Nostalgic Hindi Hits" to "2000s Golden Nostalgia",
                )
                category.contains("Kannada", ignoreCase = true) -> listOf(
                    "Top Kannada Songs $currentYear" to "Sandalwood Chartbusters",
                    "Kannada Romantic Melodies" to "Soul of Kannada",
                )
                category.contains("Malayalam", ignoreCase = true) -> listOf(
                    "Top Malayalam Songs $currentYear" to "Mollywood Hits",
                    "Malayalam Acoustic Melodies" to "God's Own Melodies",
                )
                category.contains("Metal", ignoreCase = true) -> listOf(
                    "Heavy Metal & Indian Rock" to "Thunder & Distortion",
                    "Power Metal Energy Anthems" to "Adrenaline Metal",
                )
                category.contains("Latin", ignoreCase = true) -> listOf(
                    "Top Latin Pop Reggaeton" to "Fiesta Latina",
                    "Despacito & Tropical Latin" to "Latin Heat",
                )
                category.contains("Jazz", ignoreCase = true) -> listOf(
                    "Smooth Late Night Jazz" to "Midnight Jazz Cafe",
                    "Saxophone & Velvet Piano" to "Classic Jazz Harmony",
                )
                category.contains("Feel good", ignoreCase = true) || category.contains("Energize", ignoreCase = true) -> listOf(
                    "Feel Good Upbeat Hindi Hits" to "Sunshine & Positivity",
                    "Energize Motivation Pop" to "High Voltage Energy",
                )
                category.contains("Tamil", ignoreCase = true) -> listOf(
                    "Top Tamil Songs $currentYear" to "Kollywood Hits",
                    "Anirudh Ravichander Best Songs" to "Anirudh Wave",
                    "Tamil Melody Songs" to "Soul of Tamil",
                )
                category.contains("Telugu", ignoreCase = true) -> listOf(
                    "Top Telugu Songs $currentYear" to "Tollywood Blockbusters",
                    "Telugu Melody Hits" to "Heart of Telugu",
                    "SS Thaman Best Songs" to "Mass & Beats",
                )
                category.contains("Indie", ignoreCase = true) -> listOf(
                    "Indian Indie Hits" to "Indie Spotlight",
                    "Prateek Kuhad, Anuv Jain Best" to "Acoustic Poetry",
                    "Desi Lo-Fi Songs" to "Late Night Indie",
                )
                category.contains("Bollywood", ignoreCase = true) -> listOf(
                    "Bollywood Classics 90s 2000s" to "Golden Bollywood Era",
                    "Latest Bollywood Blockbusters" to "Current Hindi Hits",
                    "Bollywood Party Dance Songs" to "Party Rhythms",
                )
                category.contains("Ghazal", ignoreCase = true) || category.contains("Sufi", ignoreCase = true) -> listOf(
                    "Jagjit Singh Best Ghazals" to "Timeless Ghazals",
                    "Nusrat Fateh Ali Khan Sufi" to "Sufiana Baithak",
                    "Rahat Fateh Ali Khan Hits" to "Soul of Sufism",
                )
                category.contains("Classical", ignoreCase = true) || category.contains("Raga", ignoreCase = true) -> listOf(
                    "Indian Classical Raag Yaman Bhairavi" to "Raag & Meditation",
                    "Pandit Ravi Shankar Sitar" to "Sitar & Sarod Maestros",
                    "Zakir Hussain Classical Tabla" to "Rhythm of Raag",
                )
                else -> listOf(
                    "$category Hits $currentYear" to "Top Picks for $category",
                    "Best $category Songs" to "Curated $category",
                    "$category Radio Mix" to "Mood Mix",
                )
            }

            val playlistQuery = when (category.lowercase(Locale.ROOT)) {
                "relax" -> "relaxing hindi music playlists"
                "sleep" -> "sleep music playlists hindi"
                "energize" -> "high energy motivation music playlists"
                "sad" -> "sad hindi music playlists"
                "romance" -> "romantic hindi music playlists"
                "feel good" -> "feel good hindi music playlists"
                "workout" -> "hindi workout music playlists"
                "party" -> "hindi party music playlists"
                "commute" -> "hindi road trip music playlists"
                "focus" -> "focus study music playlists"
                else -> "$category music playlists"
            }
            val collectionQueries = queries + (playlistQuery to "$category Playlists")
            val playlistShelfDeferreds = collectionQueries.map { (query, shelfTitle) ->
                async {
                    val playlists = search(query, SearchFilter.PLAYLISTS).getOrNull()
                        ?.filterIsInstance<SearchResult.Browse>()
                        ?.map { it.item }
                        ?.filter { it.type == BrowseType.PLAYLIST || it.type == BrowseType.ALBUM }
                        ?.distinctBy { it.browseId }
                        ?.take(8)
                        .orEmpty()
                    playlists.takeIf { it.isNotEmpty() }?.let { items ->
                        HomeShelf(
                            title = shelfTitle,
                            subtitle = "Curated $category",
                            items = items.map { item ->
                                ShelfItem(
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    videoId = null,
                                    browseId = item.browseId,
                                )
                            },
                        )
                    }
                }
            }

            val shelfDeferreds = queries.map { (query, shelfTitle) ->
                async {
                    val tracks = search(query, SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        ?.shuffled()
                        ?.take(16)
                    if (!tracks.isNullOrEmpty()) {
                        HomeShelf(
                            title = shelfTitle,
                            subtitle = "Curated $category",
                            items = tracks.map { it.toShelfItem() },
                        )
                    } else null
                }
            }

            val playlistShelves = playlistShelfDeferreds.awaitAll().filterNotNull()
            val songShelves = shelfDeferreds.awaitAll().filterNotNull()
            buildList {
                addAll(playlistShelves)
                addAll(songShelves)
            }
        }
    }

    /**
     * The lead shelf: the account's listening history, newest first.
     * Falls back to local PlaybackHistory when not signed in.
     */
    private suspend fun recentlyPlayed(): HomeShelf? {
        val songs = if (Innertube.cookie != null) {
            fetchHistory().take(RECENT_LIMIT)
        } else {
            PlaybackHistory.recent.value.take(RECENT_LIMIT).map { it.toSong() }
        }
        if (songs.isEmpty()) return null
        return HomeShelf(
            title = RECENT_TITLE,
            items = songs.map {
                ShelfItem(
                    title = it.title,
                    subtitle = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    videoId = it.videoId,
                    browseId = null,
                )
            },
        )
    }

    /**
     * The raw fetch behind both [recentlyPlayed] and [history]: the account's
     * listening history, newest first, one row per play collapsed to one row
     * per track.
     *
     * A track played three times today is three rows in the feed — what that
     * dedupe costs is the times, which is fine for "what you have been
     * listening to" but would matter for a log. YouTube's own page groups them
     * under Today and Yesterday headings that the shelf parser doesn't carry
     * through either.
     */
    private suspend fun fetchHistory(): List<Song> =
        InnertubeParser.collectSongsDeep(Innertube.browse(HISTORY)).distinctBy { it.videoId }

    /**
     * The account's listening history, in the order YouTube Music keeps it.
     *
     * The same feed [recentlyPlayed] reads, without the truncation: that one is
     * a shelf on the home page and stops at [RECENT_LIMIT] so it stays a shelf,
     * whereas this is the page you open when twenty is not enough.
     */
    suspend fun history(): Result<List<Song>> = call("history") { fetchHistory() }

    private const val HISTORY = "FEmusic_history"
    private const val RECENT_TITLE = "Recently played"

    /** Enough to scroll through, short of turning the shelf into the history page. */
    private const val RECENT_LIMIT = 20

    private suspend fun shelvesOf(browseId: String): List<HomeShelf> =
        InnertubeParser.parseHome(Innertube.browse(browseId))

    private val moodGenreShelfCache = ConcurrentHashMap<String, List<HomeShelf>>()

    /** The server-defined mood and genre categories used by Explore. */
    suspend fun moodAndGenres(): Result<List<MoodGenreSection>> = call("moods-and-genres") {
        InnertubeParser.parseMoodAndGenres(Innertube.browse("FEmusic_moods_and_genres"))
    }

    /**
     * The playlist shelves behind one mood/genre category. Cached to avoid redundant network hits.
     */
    suspend fun moodGenreShelves(browseId: String, params: String?): Result<List<HomeShelf>> {
        val key = "$browseId:${params.orEmpty()}"
        moodGenreShelfCache[key]?.let { return Result.success(it) }
        return call("mood-genre:$browseId") {
            InnertubeParser.parseHome(Innertube.browse(browseId, params))
        }.also { result -> result.getOrNull()?.let { moodGenreShelfCache.putIfAbsent(key, it) } }
    }

    private val moodArtworkCache = ConcurrentHashMap<String, String>()

    /** A category card borrows the first real cover from the playlists it opens, cached in memory. */
    suspend fun moodGenreArtwork(browseId: String, params: String?): String? {
        val key = "$browseId:${params.orEmpty()}"
        moodArtworkCache[key]?.let { return it }
        val artwork = moodGenreShelves(browseId, params).getOrNull()
            ?.asSequence()?.flatMap { it.items.asSequence() }
            ?.mapNotNull(ShelfItem::thumbnailUrl)
            ?.firstOrNull() ?: return null
        moodArtworkCache[key] = artwork
        return artwork
    }

    /**
     * Explore: moods & genres from FEmusic_explore, plus the Daily/Weekly/
     * Trending charts, which YouTube Music serves from a separate browse id
     * and surfaces under Explore rather than Home.
     */
    suspend fun explore(): Result<List<HomeShelf>> = call("explore") {
        coroutineScope {
            val feeds = listOf("FEmusic_explore", "FEmusic_charts")
                .map { id -> async { runCatching { shelvesOf(id) }.getOrDefault(emptyList()) } }
                .awaitAll()
            val seen = mutableSetOf<String>()
            feeds.flatten().filter { seen.add(it.title.lowercase(Locale.ROOT)) }
        }
    }

    suspend fun search(query: String, filter: SearchFilter): Result<List<SearchResult>> =
        call("search:${filter.name}") {
            InnertubeParser.parseSearch(Innertube.search(query, filter.params))
        }

    /**
     * What YouTube Music would suggest completing [input] to, for the search
     * field's typeahead. Unfiltered on purpose: a suggestion is a query, and
     * which tab it is then run against is the user's to pick afterwards.
     */
    suspend fun searchSuggestions(input: String): Result<List<SearchSuggestionItem>> =
        call("suggest") {
            InnertubeParser.parseSearchSuggestions(Innertube.searchSuggestions(input))
        }

    /**
     * The catalogue (audio-only) release of a music-video upload, found the
     * same way the "Switch to audio" toggle in the real app would land on
     * it: searching the title and artist and taking the closest song match.
     * Called before a video-tagged [Song] ever reaches the queue, so
     * playback, the mini player/notification, and YouTube's own history all
     * see the audio track — never the video upload's title, art or id.
     *
     * Matched through [TrackMatcher] rather than a bare title compare, for
     * the same reason [SourceResolver][com.music.dhvani.data.sources.SourceResolver]
     * does: a query for a niche title can come back with nothing that is
     * really the recording, and taking the first row regardless was landing
     * on a same-language, wrong-song hit — a Telugu folk video resolving to
     * an unrelated devotional track was reported from exactly this path.
     * [TrackMatcher.best] returning null is a normal answer, not a failure to
     * work around.
     *
     * Resolves canonical song audio metadata (title, artist, album) for a video.
     */
    suspend fun resolveAudio(song: Song): Song {
        if (!song.isVideo || !AppSettings.convertVideoToAudio.value) return song
        val target = TrackMatcher.targetOf(song)
        for (query in TrackMatcher.queries(target)) {
            val candidates = search(query, SearchFilter.SONGS)
                .getOrNull()
                ?.filterIsInstance<SearchResult.Track>()
                ?.map { it.song }
                .orEmpty()
            TrackMatcher.best(candidates, target)?.let { return it }
        }
        return song
    }

    /**
     * Finds other versions of [song] — including alternate language releases
     * (e.g. Hindi, Telugu, Tamil dubs for Pan-Indian soundtracks), remixes,
     * acoustic renditions, and high-quality source counterparts.
     *
     * The original [song] is always first in the returned list.
     */
    suspend fun findSongVersions(song: Song): Result<List<Song>> = call("findSongVersions") {
        getCachedSongVersions(song)?.let { return@call it }
        val cleanTitle = TrackMatcher.searchableTitle(song.title, song.artist)
        val family = SongLanguage.getCrossLanguageFamily(song.title)
        val currentLang = detectSongLanguage(song.title, song.artist, song.albumName)
        val cleanAlbum = song.albumName?.let { TrackMatcher.searchableTitle(it, "") }?.trim().orEmpty()
        val primaryArtist = song.artist?.split(",", "&", "feat.", "ft.", "/")?.firstOrNull()?.trim().orEmpty()

        val queries = mutableListOf<String>()
        if (family != null) {
            family.forEach { alias ->
                if (cleanAlbum.isNotBlank() && !cleanAlbum.equals(alias, ignoreCase = true)) {
                    queries.add("$alias $cleanAlbum")
                }
                if (primaryArtist.isNotBlank() && !primaryArtist.equals(alias, ignoreCase = true)) {
                    queries.add("$alias $primaryArtist")
                }
                queries.add(alias)
            }
        } else {
            queries.add(cleanTitle)
            if (cleanAlbum.isNotBlank() && !cleanAlbum.equals(cleanTitle, ignoreCase = true)) {
                queries.add("$cleanTitle $cleanAlbum")
            }
            // Target alternate languages: if international track, query major global dub languages; otherwise major Indian languages
            val isInternational = currentLang in listOf("English", "Spanish", "French", "Portuguese", "German", "Italian", "Japanese", "Korean")
            val targetLanguages = if (isInternational) {
                listOf("Spanish", "English", "French", "Portuguese", "Japanese")
            } else {
                listOf("Hindi", "Telugu", "Tamil", "Kannada", "Malayalam", "Odia", "Bengali", "Punjabi")
            }
            for (lang in targetLanguages) {
                if (!lang.equals(currentLang, ignoreCase = true) && queries.size < 6) {
                    queries.add("$cleanTitle $lang")
                }
            }
        }

        val results = mutableListOf<Song>()
        results.add(song)
        val seenIds = mutableSetOf(song.videoId)

        coroutineScope {
            val jobs = queries.distinct().take(6).map { q ->
                async {
                    runCatching {
                        search(q, SearchFilter.SONGS).getOrNull()
                            ?.filterIsInstance<SearchResult.Track>()
                            ?.map { it.song }
                            .orEmpty()
                    }.getOrDefault(emptyList())
                }
            }
            val ytTracks = jobs.flatMap { it.await() }

            val origClean = cleanTitle.lowercase(Locale.ROOT)
            val origSec = TrackMatcher.secondsOf(song.durationText)
            val origArtists = song.artist?.lowercase(Locale.ROOT)?.split(",", "&", "feat.", "ft.", "/")
                ?.map { it.trim() }?.filter { it.length >= 3 }.orEmpty()
            val origAlbumClean = cleanAlbum.lowercase(Locale.ROOT)

            for (candidate in ytTracks) {
                if (candidate.videoId in seenIds) continue

                // Must have a recognized language!
                val candLang = detectSongLanguage(candidate.title, candidate.artist, candidate.albumName) ?: continue

                val candClean = TrackMatcher.searchableTitle(candidate.title, candidate.artist).lowercase(Locale.ROOT)
                val isFamilyMatch = family?.any { candClean.contains(it) } == true
                val isDirectMatch = if (origClean.length >= 4) {
                    candClean.startsWith(origClean) || candClean.contains(origClean)
                } else {
                    candClean == origClean
                }

                // If candidate matched via cross-language family, verify artist or album compatibility
                if (isFamilyMatch && !isDirectMatch) {
                    val candArtists = candidate.artist?.lowercase(Locale.ROOT)?.split(",", "&", "feat.", "ft.", "/")
                        ?.map { it.trim() }?.filter { it.length >= 3 }.orEmpty()
                    val candAlbum = candidate.albumName?.let { TrackMatcher.searchableTitle(it, "") }?.lowercase(Locale.ROOT)?.trim().orEmpty()
                    val candTitle = candidate.title.lowercase(Locale.ROOT)

                    val hasArtistMatch = origArtists.any { oa -> candArtists.any { ca -> ca.contains(oa) || oa.contains(ca) } }
                    val hasAlbumMatch = origAlbumClean.isNotBlank() && (
                        candAlbum.contains(origAlbumClean) || origAlbumClean.contains(candAlbum) ||
                        candTitle.contains(origAlbumClean)
                    )

                    if (!hasArtistMatch && !hasAlbumMatch && (origArtists.isNotEmpty() || origAlbumClean.isNotBlank())) {
                        continue
                    }
                }

                val candSec = TrackMatcher.secondsOf(candidate.durationText)
                val isDurationClose = origSec == null || candSec == null || Math.abs(origSec - candSec) <= 45

                if ((isFamilyMatch || isDirectMatch) && isDurationClose) {
                    seenIds.add(candidate.videoId)
                    results.add(candidate)
                }
            }
        }

        // Also query JioSaavn source for counterpart language versions (even if not on YouTube!)
        runCatching {
            val jioSource = SourceRegistry.active().firstOrNull { it.kind == SourceKind.JIOSAAVN }
            if (jioSource != null) {
                val jioQueries = if (family != null) {
                    val list = mutableListOf<String>()
                    family.take(4).forEach { alias ->
                        if (cleanAlbum.isNotBlank() && !cleanAlbum.equals(alias, ignoreCase = true)) {
                            list.add("$alias $cleanAlbum")
                        }
                        list.add(alias)
                    }
                    list
                } else {
                    val list = mutableListOf<String>()
                    val majorLanguages = listOf("Telugu", "Tamil", "Kannada", "Malayalam", "Odia", "Bengali", "Punjabi", "Hindi")
                    for (lang in majorLanguages) {
                        if (!lang.equals(currentLang, ignoreCase = true) && list.size < 5) {
                            list.add("$cleanTitle $lang")
                        }
                    }
                    list
                }
                val origClean = cleanTitle.lowercase(Locale.ROOT)
                val origSec = TrackMatcher.secondsOf(song.durationText)
                val origArtists = song.artist?.lowercase(Locale.ROOT)?.split(",", "&", "feat.", "ft.", "/")
                    ?.map { it.trim() }?.filter { it.length >= 3 }.orEmpty()
                val origAlbumClean = cleanAlbum.lowercase(Locale.ROOT)

                for (jq in jioQueries) {
                    val jioTracks = jioSource.search(jq, limit = 4, waitForAll = false)
                    for (jt in jioTracks) {
                        if (jt.videoId in seenIds) continue
                        val candLang = detectSongLanguage(jt.title, jt.artist, jt.albumName) ?: continue
                        val candClean = TrackMatcher.searchableTitle(jt.title, jt.artist).lowercase(Locale.ROOT)
                        val isFamilyMatch = family?.any { candClean.contains(it) } == true
                        val isDirectMatch = candClean.startsWith(origClean) || candClean.contains(origClean)

                        if (isFamilyMatch && !isDirectMatch) {
                            val candArtists = jt.artist?.lowercase(Locale.ROOT)?.split(",", "&", "feat.", "ft.", "/")
                                ?.map { it.trim() }?.filter { it.length >= 3 }.orEmpty()
                            val candAlbum = jt.albumName?.let { TrackMatcher.searchableTitle(it, "") }?.lowercase(Locale.ROOT)?.trim().orEmpty()
                            val candTitle = jt.title.lowercase(Locale.ROOT)

                            val hasArtistMatch = origArtists.any { oa -> candArtists.any { ca -> ca.contains(oa) || oa.contains(ca) } }
                            val hasAlbumMatch = origAlbumClean.isNotBlank() && (
                                candAlbum.contains(origAlbumClean) || origAlbumClean.contains(candAlbum) ||
                                candTitle.contains(origAlbumClean)
                            )

                            if (!hasArtistMatch && !hasAlbumMatch && (origArtists.isNotEmpty() || origAlbumClean.isNotBlank())) {
                                continue
                            }
                        }

                        val candSec = TrackMatcher.secondsOf(jt.durationText)
                        val isDurationClose = origSec == null || candSec == null || Math.abs(origSec - candSec) <= 45
                        if ((isFamilyMatch || isDirectMatch) && isDurationClose) {
                            seenIds.add(jt.videoId)
                            results.add(jt)
                        }
                    }
                }
            }
        }

        val cleanKey = cleanTitle.lowercase(Locale.ROOT)
        if (cleanKey.isNotBlank()) titleVersionsCache.put(cleanKey, results)
        family?.forEach { titleVersionsCache.put(it, results) }
        for (r in results) {
            songVersionsCache.put(r.videoId, results)
            val rClean = TrackMatcher.searchableTitle(r.title, "").lowercase(Locale.ROOT)
            if (rClean.isNotBlank()) titleVersionsCache.put(rClean, results)
        }
        results
    }

    /** Signed-in profile for the settings header. Null when signed out. */
    suspend fun account(): Result<Account> = call("account") {
        InnertubeParser.parseAccount(Innertube.accountMenu())
            ?: error("No account details")
    }

    /**
     * The whole library in one shot — requires a signed-in session.
     *
     * YouTube Music has no single "my library" feed: Liked Music is the `LM`
     * auto-playlist, the songs added to the library are a separate feed, and
     * every saved collection has its own browse id. They're fetched in
     * parallel and a feed that fails or is simply empty (a fresh account has
     * no saved albums) is dropped rather than failing the whole page.
     */
    suspend fun library(): Result<LibraryPage> = call("library") {
        coroutineScope {
            val liked = async { runCatching { songsPaged(LIKED_MUSIC) }.getOrDefault(emptyList()) }
            val added = async { runCatching { songsPaged(LIBRARY_SONGS) }.getOrDefault(emptyList()) }
            val shelves = LIBRARY_FEEDS
                .map { (title, browseId) ->
                    async {
                        val items = runCatching {
                            InnertubeParser.parseLibraryItems(Innertube.browse(browseId))
                        }.getOrDefault(emptyList())
                        HomeShelf(title, items)
                    }
                }
                .awaitAll()
                .filter { it.items.isNotEmpty() }

            val likedSongs = liked.await()
            val likedIds = likedSongs.mapTo(HashSet()) { it.videoId }
            LikeState.seedLiked(likedIds)
            LibraryPage(
                likedSongs = likedSongs,
                // Thumbs-up'd tracks are also in the library feed; only what
                // the "Liked Music" list doesn't already cover is worth a
                // second section.
                librarySongs = added.await().filterNot { it.videoId in likedIds },
                shelves = shelves,
            )
        }
    }

    /**
     * What YouTube Music would play on after [videoId]. Feeds AutoPlay; the
     * seed track itself comes back first, so callers filter what they have.
     */
    suspend fun radio(videoId: String): Result<List<Song>> = call("radio:$videoId") {
        InnertubeParser.parseWatchQueue(Innertube.next(videoId))
    }

    /**
     * The artist and album pages a track links out to.
     *
     * Search rows carry them, but home cards and anything already sitting in a
     * queue often don't — and the credits in the player have to lead somewhere
     * either way. A track's own watch queue entry always names both.
     */
    suspend fun trackLinks(videoId: String): Result<Song> = call("links:$videoId") {
        InnertubeParser.parseWatchQueue(Innertube.next(videoId))
            .firstOrNull { it.videoId == videoId }
            ?: error("no watch entry for $videoId")
    }

    /**
     * One page of a browse feed's tracks, and the token for the page after
     * it — null once there is nothing more. [suggested] is only ever
     * non-empty for a playlist page — see [InnertubeParser.parsePlaylistShelf].
     */
    data class SongPage(
        val songs: List<Song>,
        val continuation: String?,
        val suggested: List<Song> = emptyList(),
        /**
         * Whether the release this page describes is in the library. Only the
         * first page can answer — a continuation carries rows and nothing else
         * — so it is null from [moreSongs] and must not overwrite what
         * [browseSongs] already established.
         */
        val library: LibraryState? = null,
        /**
         * Whether this page's playlist is one the account made rather than one
         * it saved — see [InnertubeParser.parsePlaylistOwned]. Null for an
         * album, a continuation, or a page that doesn't say.
         */
        val owned: Boolean? = null,
        /**
         * What the page calls itself — only needed by callers that opened it
         * with nothing but a browse id, i.e. a tapped link. Null on a
         * continuation, which carries rows and no header.
         */
        val header: InnertubeParser.BrowseHeader? = null,
        /**
         * The editorial blurb YouTube Music writes for the release, when it
         * has one — see [InnertubeParser.parseDescription]. Null from a
         * continuation, same as [header].
         */
        val description: String? = null,
    )

    /**
     * The first page of an album/playlist's tracks, and nothing more.
     *
     * Deliberately not the whole list. Following every continuation before
     * returning meant a long playlist spent up to ten round trips showing a
     * spinner, when every row needed to fill the first screenful was in the
     * first response. The rest arrives behind a page that is by then already
     * being read — see [moreSongs].
     */
    suspend fun browseSongs(browseId: String): Result<SongPage> = call("browse:$browseId") {
        val response = Innertube.browse(browseId)
        val page = pageOf(response)
        // Only a playlist has an owner in the sense that matters — see
        // parsePlaylistOwned — and only its own first response can be asked.
        if (!browseId.startsWith("VL")) page
        else page.copy(owned = InnertubeParser.parsePlaylistOwned(response))
    }

    /** The page [SongPage.continuation] points at. */
    suspend fun moreSongs(token: String): Result<SongPage> = call("browse:more") {
        pageOf(Innertube.browseContinuation(token))
    }

    /**
     * Whether [browseId] is a playlist the account made — see
     * [InnertubeParser.parsePlaylistOwned].
     *
     * The same question [browseSongs] answers on the way past, asked on its own
     * by whatever needs it without a page open: holding a playlist card offers
     * Rename and Delete, and the card itself cannot say whether either applies.
     * The rows it fetches are thrown away, which is the price of one request for
     * a menu that would otherwise have to guess.
     */
    suspend fun playlistOwned(browseId: String): Result<Boolean?> = call("owner:$browseId") {
        InnertubeParser.parsePlaylistOwned(Innertube.browse(browseId))
    }

    private fun pageOf(response: JsonObject): SongPage {
        val library = InnertubeParser.parseLibraryState(response)
        val header = InnertubeParser.parseBrowseHeader(response)
        // A playlist page is scoped to its own shelf so its "Suggested
        // tracks" never read as songs the user added — see
        // parsePlaylistShelf. Anything else (album, library, history) has no
        // such shelf, and falls back to the layout-agnostic walk.
        InnertubeParser.parsePlaylistShelf(response)?.let { shelf ->
            return SongPage(shelf.songs, shelf.continuation, shelf.suggested, library, header = header)
        }
        return SongPage(
            // One response can name the same track twice — an album page that
            // also carries a "you might also like" shelf, say. Collecting into a
            // map used to take care of that; paging by hand means saying so.
            songs = InnertubeParser.collectSongsDeep(response).distinctBy { it.videoId },
            continuation = InnertubeParser.continuationToken(response),
            library = library,
            header = header,
            description = InnertubeParser.parseDescription(response),
        )
    }

    /**
     * The complete track listing behind an album or playlist browse id.
     *
     * The whole list rather than [browseSongs]' first page, because the callers
     * are the ones that act on all of it at once — "Add to queue" on a card
     * whose page was never opened. Queueing the first hundred rows of a
     * three-hundred-track playlist and calling it the playlist would be a
     * quieter kind of wrong than failing outright.
     *
     * Takes as long as the list is long — see [songsPaged].
     */
    suspend fun allSongs(browseId: String): Result<List<Song>> = call("all:$browseId") {
        songsPaged(browseId).ifEmpty { error("No tracks here") }
    }

    /**
     * Every track behind a browse id, following continuations.
     *
     * A playlist page returns its first ~100 rows and a token for the rest, so
     * a long list otherwise arrives silently truncated. Capped at
     * [MAX_PAGES] so a runaway feed can't hold the UI open forever, and a
     * failed page keeps whatever was already collected.
     *
     * Holds its caller until the last page lands, so it belongs behind things
     * nobody is watching — the library sync, an artist's back catalogue. For
     * anything a screen is waiting on, use [browseSongs] and [moreSongs].
     */
    suspend fun syncLikedMusic(maxPages: Int = 25): List<Song> {
        val songs = songsPaged(LIKED_MUSIC, maxPages)
        val likedIds = songs.mapTo(HashSet()) { it.videoId }
        LikeState.seedLiked(likedIds)
        return songs
    }

    private suspend fun songsPaged(browseId: String, maxPages: Int = MAX_PAGES): List<Song> {
        val out = LinkedHashMap<String, Song>()
        var response = Innertube.browse(browseId)
        var page = 1
        while (true) {
            // Same shelf-scoping as pageOf: a playlist (Liked Music and the
            // Library Songs auto-playlist included) is read from its own
            // shelf so a trailing "Suggested tracks" shelf never joins in.
            val shelf = InnertubeParser.parsePlaylistShelf(response)
            (shelf?.songs ?: InnertubeParser.collectSongsDeep(response)).forEach { out[it.videoId] = it }
            val token = shelf?.continuation ?: InnertubeParser.continuationToken(response)
            if (token == null || page++ >= maxPages) break
            response = runCatching { Innertube.browseContinuation(token) }.getOrNull() ?: break
        }
        return out.values.toList()
    }

    const val MAX_PAGES = 25

    /**
     * Liked Music: the `LM` auto-playlist, addressed as a playlist browse id.
     * Public because it is also the page a track has to disappear from the
     * moment it stops being liked — see MainViewModel's `dropFromLikedLists`.
     */
    const val LIKED_MUSIC = "VLLM"

    /** Songs explicitly added to the library — distinct from Liked Music. */
    private const val LIBRARY_SONGS = "FEmusic_liked_videos"

    /** Saved and own playlists; also what the "add to playlist" picker lists. */
    private const val LIBRARY_PLAYLISTS = "FEmusic_liked_playlists"

    /**
     * What the playlists shelf is called in a [LibraryPage].
     *
     * Coined here, and named here rather than spelt out at each use, because it
     * is the only shelf in the library anything else looks for by name: it is
     * the one the create tile leads (see LibraryScreen) and the one a rename or
     * a delete has to reach into (see MainViewModel's `editPlaylistShelf`).
     * Three copies of a bare "Playlists" is three places a retitling silently
     * turns those features off.
     */
    const val PLAYLISTS_SHELF = "Playlists"

    private val LIBRARY_FEEDS = listOf(
        PLAYLISTS_SHELF to LIBRARY_PLAYLISTS,
        "Albums" to "FEmusic_liked_albums",
        "Artists" to "FEmusic_library_corpus_track_artists",
        "Subscriptions" to "FEmusic_library_corpus_artists",
        "Podcasts" to "FEmusic_library_non_music_audio_list",
    )

    // ---- Writes -------------------------------------------------------------

    /**
     * The account's own state for one track — rating and library membership.
     *
     * Deliberately a lookup rather than something cached with the [Song]: a
     * track reaching the player through the queue has been round-tripped
     * through a MediaItem, which carries an id and little else, and the
     * feedback tokens are per-row anyway. Fetched when a menu is opened, which
     * is the only moment the answer is looked at.
     */
    suspend fun songMenu(videoId: String): Result<SongMenu> = call("menu:$videoId") {
        InnertubeParser.parseSongMenu(Innertube.next(videoId), videoId)
            ?: error("no menu for $videoId")
    }

    suspend fun rate(videoId: String, status: LikeStatus): Result<Unit> =
        call("rate:$videoId") { Innertube.rate(videoId, status) }

    /** Adds or removes a track from the library; [token] says which. */
    suspend fun setLibraryStatus(token: String): Result<Unit> =
        call("library:feedback") { Innertube.sendFeedback(token) }

    /**
     * Saves an album or playlist to the library, or removes it. [playlistId] is
     * the one the page named — see [LibraryState].
     */
    suspend fun setSaved(playlistId: String, saved: Boolean): Result<Unit> =
        call("library:$playlistId") { Innertube.ratePlaylist(playlistId, saved) }

    /**
     * The playlists a track can be added to. Not paged: an account with more
     * than one page of playlists is rare, and the picker is a list to scroll
     * rather than a feed to follow.
     */
    suspend fun userPlaylists(): Result<List<UserPlaylist>> = call("playlists") {
        InnertubeParser.parseUserPlaylists(Innertube.browse(LIBRARY_PLAYLISTS))
    }

    /** Creates a playlist, optionally seeded with [videoIds]; returns its id. */
    suspend fun createPlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String> = emptyList(),
    ): Result<String> = call("playlist:create") {
        Innertube.createPlaylist(title, privacy, videoIds = videoIds)
    }

    /**
     * Adds tracks to a playlist. Succeeds with the per-entry ids YouTube minted
     * for them — see [Innertube.addToPlaylist]. A caller with nothing on screen
     * to update can ignore the map; one splicing the row into a playlist it is
     * looking at needs it for the row's "remove".
     */
    suspend fun addToPlaylist(
        playlistId: String,
        videoIds: List<String>,
    ): Result<Map<String, String>> =
        call("playlist:add") { Innertube.addToPlaylist(playlistId, videoIds) }

    /** [entries] are (setVideoId, videoId) pairs — see [Song.setVideoId]. */
    suspend fun removeFromPlaylist(
        playlistId: String,
        entries: List<Pair<String, String>>,
    ): Result<Unit> = call("playlist:remove") {
        Innertube.removeFromPlaylist(playlistId, entries)
    }

    suspend fun renamePlaylist(playlistId: String, title: String): Result<Unit> =
        call("playlist:rename") { Innertube.renamePlaylist(playlistId, title) }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        call("playlist:delete") { Innertube.deletePlaylist(playlistId) }

    /**
     * Artist page. The landing page only lists ~5 songs, so the linked
     * "Top songs" playlist is fetched to fill the list out.
     */
    suspend fun artistPage(browseId: String): Result<ArtistPage> = call("artist:$browseId") {
        val page = InnertubeParser.parseArtistPage(Innertube.browse(browseId))
        val fullSongs = page.moreSongsBrowseId?.let { playlistId ->
            runCatching { songsPaged(playlistId) }.getOrNull()
        }
        if (!fullSongs.isNullOrEmpty()) page.copy(songs = fullSongs) else page
    }

    private suspend fun <T> call(label: String, block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            runCatching { block() }
                // runCatching catches Throwable, cancellation included, which
                // would turn "the user typed another letter" into a failed
                // Result and put the abandoned request's error on screen.
                // Cancellation isn't this call's to answer for.
                .onFailure { if (it is CancellationException) throw it }
                .onSuccess { Log.d(TAG, "$label ok") }
                .onFailure { Log.w(TAG, "$label failed: ${it.message}") }
        }
}
