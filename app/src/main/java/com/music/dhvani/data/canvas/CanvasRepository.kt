package com.music.dhvani.data.canvas

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.music.dhvani.data.lyrics.LyricsCleaner
import com.music.dhvani.data.settings.AppSettings
import com.music.dhvani.download.DownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Collections

/**
 * Repository orchestrating motion canvas video artwork lookups across:
 * 1. Spotify
 * 2. Apple Music
 * 3. Tidal
 * 4. Community index
 *
 * Employs concurrent queries, mutex-serialized lookups, and aggressive in-memory
 * LRU caching to eliminate duplicate and redundant network queries.
 */
object CanvasRepository {
    private const val CACHE_LIMIT = 150

    private data class CacheEntry(
        val artworks: Map<CanvasSource, CanvasArtwork>,
        var selectedSource: CanvasSource? = null,
    )

    private val cache: MutableMap<String, CacheEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CacheEntry>(CACHE_LIMIT, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, CacheEntry>): Boolean =
                size > CACHE_LIMIT
        },
    )

    private val mutex = Mutex()
    private var lastUserSelectedSource: CanvasSource? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            if (!AppSettings.isCustomSpotifyToken.value) {
                SpotifyRemoteToken.fetchOrRefresh(force = false)
            }
        }
    }

    fun getSelectedSource(videoId: String): CanvasSource? {
        if (videoId.isBlank()) return lastUserSelectedSource
        return cache[videoId]?.selectedSource ?: lastUserSelectedSource
    }

    fun setSelectedSource(videoId: String, source: CanvasSource) {
        lastUserSelectedSource = source
        if (videoId.isNotBlank()) {
            cache[videoId]?.selectedSource = source
        }
    }

    fun getCached(videoId: String): CanvasArtwork? {
        if (videoId.isBlank()) return null
        appContext?.let { ctx ->
            DownloadStore.getOfflineCanvas(ctx, videoId)?.let { return it }
        }
        val entry = cache[videoId] ?: appContext?.let { ctx ->
            loadFromDisk(ctx, videoId)?.let { diskMap ->
                CacheEntry(diskMap, lastUserSelectedSource).also { cache[videoId] = it }
            }
        } ?: return null
        val map = entry.artworks
        val chosen = entry.selectedSource ?: lastUserSelectedSource
        return (chosen?.let { map[it] })
            ?: map[CanvasSource.SPOTIFY]
            ?: map[CanvasSource.APPLE_MUSIC]
            ?: map[CanvasSource.TIDAL]
            ?: map[CanvasSource.COMMUNITY]
    }

    fun getCachedMap(videoId: String): Map<CanvasSource, CanvasArtwork> {
        if (videoId.isBlank()) return emptyMap()
        appContext?.let { ctx ->
            DownloadStore.getOfflineCanvas(ctx, videoId)?.let {
                return mapOf(it.source to it)
            }
        }
        cache[videoId]?.artworks?.let { return it }
        return appContext?.let { ctx ->
            loadFromDisk(ctx, videoId)?.also { diskMap ->
                cache[videoId] = CacheEntry(diskMap, lastUserSelectedSource)
            }
        } ?: emptyMap()
    }

    fun hasCached(videoId: String): Boolean {
        if (videoId.isBlank()) return false
        if (cache.containsKey(videoId)) return true
        return appContext?.let { ctx ->
            DownloadStore.hasOfflineCanvas(ctx, videoId) || diskFile(ctx, videoId).exists()
        } ?: false
    }

    suspend fun getAvailableCanvases(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
        album: String? = null,
    ): Map<CanvasSource, CanvasArtwork> = withContext(Dispatchers.IO) {
        if (!AppSettings.animatedCanvas.value) return@withContext emptyMap()
        if (videoId.isBlank() && title.isBlank()) return@withContext emptyMap()

        val cleanTitle = LyricsCleaner.cleanTitle(title, artist)
        val cleanArtist = LyricsCleaner.cleanArtist(artist)

        val cacheKey = if (videoId.isNotBlank()) videoId else "${cleanTitle.trim()}|${cleanArtist.trim()}"

        // Instant offline canvas file retrieval
        val offline = DownloadStore.getOfflineCanvas(context, videoId)
        if (offline != null) {
            val offlineMap = mapOf(offline.source to offline)
            cache[cacheKey] = CacheEntry(offlineMap, offline.source)
            return@withContext offlineMap
        }

        // Instant retrieval from bounded LRU cache
        cache[cacheKey]?.let { entry ->
            return@withContext entry.artworks
        }

        // Cellular data restriction guard
        if (!AppSettings.canvasOverCellular.value && isCellular(context)) {
            return@withContext emptyMap()
        }

        mutex.withLock {
            // Re-check cache after acquiring lock
            cache[cacheKey]?.let { entry ->
                return@withContext entry.artworks
            }

            // Query all 4 sources concurrently in parallel
            val resultMap = mutableMapOf<CanvasSource, CanvasArtwork>()
            coroutineScope {
                val spotifyDeferred = async {
                    SpotifyCanvas.fetch(cleanTitle, cleanArtist, album)
                        ?: if (cleanTitle != title || cleanArtist != artist) SpotifyCanvas.fetch(title, artist, album) else null
                }
                val appleDeferred = async {
                    AppleMusicCanvas.fetch(cleanTitle, cleanArtist, album)
                        ?: if (cleanTitle != title || cleanArtist != artist) AppleMusicCanvas.fetch(title, artist, album) else null
                }
                val tidalDeferred = async {
                    TidalCanvas.fetch(cleanTitle, cleanArtist, album)
                        ?: if (cleanTitle != title || cleanArtist != artist) TidalCanvas.fetch(title, artist, album) else null
                }
                val communityDeferred = async {
                    CommunityCanvas.fetch(cleanTitle, cleanArtist, album)
                        ?: if (cleanTitle != title || cleanArtist != artist) CommunityCanvas.fetch(title, artist, album) else null
                }

                spotifyDeferred.await()?.let { resultMap[CanvasSource.SPOTIFY] = it }
                appleDeferred.await()?.let { resultMap[CanvasSource.APPLE_MUSIC] = it }
                tidalDeferred.await()?.let { resultMap[CanvasSource.TIDAL] = it }
                communityDeferred.await()?.let { resultMap[CanvasSource.COMMUNITY] = it }
            }

            // Store result
            val finalMap = if (resultMap.isNotEmpty()) {
                saveToDisk(context, cacheKey, resultMap)
                resultMap
            } else {
                loadFromDisk(context, cacheKey) ?: resultMap
            }
            val existingSelected = cache[cacheKey]?.selectedSource ?: lastUserSelectedSource
            cache[cacheKey] = CacheEntry(finalMap, existingSelected)
            finalMap
        }
    }

    private fun diskFile(context: Context, videoId: String): File {
        val dir = File(context.cacheDir, "canvas_cache")
        if (!dir.exists()) dir.mkdirs()
        val safe = videoId.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        return File(dir, "$safe.json")
    }

    private fun saveToDisk(context: Context, videoId: String, map: Map<CanvasSource, CanvasArtwork>) {
        if (videoId.isBlank() || map.isEmpty()) return
        runCatching {
            val root = JSONObject()
            map.forEach { (source, art) ->
                root.put(source.name, JSONObject().apply {
                    put("url", art.url)
                    art.fallbackUrl?.let { put("fallbackUrl", it) }
                    art.title?.let { put("title", it) }
                    art.artist?.let { put("artist", it) }
                    art.album?.let { put("album", it) }
                })
            }
            diskFile(context, videoId).writeText(root.toString())
        }
    }

    private fun loadFromDisk(context: Context, videoId: String): Map<CanvasSource, CanvasArtwork>? {
        if (videoId.isBlank()) return null
        val file = diskFile(context, videoId)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val out = mutableMapOf<CanvasSource, CanvasArtwork>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val source = runCatching { CanvasSource.valueOf(k) }.getOrNull() ?: continue
                val obj = root.getJSONObject(k)
                val url = obj.optString("url").takeIf { it.isNotBlank() } ?: continue
                val fallbackUrl = obj.optString("fallbackUrl").takeIf { it.isNotBlank() }
                val title = obj.optString("title").takeIf { it.isNotBlank() }
                val artist = obj.optString("artist").takeIf { it.isNotBlank() }
                val album = obj.optString("album").takeIf { it.isNotBlank() }
                out[source] = CanvasArtwork(
                    url = url,
                    fallbackUrl = fallbackUrl,
                    title = title,
                    artist = artist,
                    album = album,
                    source = source,
                )
            }
            out.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun getCanvas(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
        album: String? = null,
    ): CanvasArtwork? {
        val map = getAvailableCanvases(context, videoId, title, artist, album)
        val chosen = getSelectedSource(videoId)
        return (chosen?.let { map[it] })
            ?: map[CanvasSource.SPOTIFY]
            ?: map[CanvasSource.APPLE_MUSIC]
            ?: map[CanvasSource.TIDAL]
            ?: map[CanvasSource.COMMUNITY]
    }

    private fun isCellular(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    fun clearCache() {
        cache.clear()
    }
}
