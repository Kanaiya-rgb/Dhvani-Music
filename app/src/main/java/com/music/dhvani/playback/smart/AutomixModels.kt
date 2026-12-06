package com.music.dhvani.playback.smart

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Manages on-demand dynamic downloading, storage footprint and lifecycle of
 * AutoMix ONNX models (Beat This! and Open-Unmix Vocals) so APK size remains lean (~44MB).
 */
object AutomixModels {
    private const val TAG = "AutomixModels"

    const val BEAT_MODEL_FILE = "beat_this_int8.onnx"
    const val VOCAL_MODEL_FILE = "vocals_umxhq_int8.onnx"

    private const val BEAT_URL_PRIMARY =
        "https://github.com/Kanaiya-rgb/Dhvani-Releases/releases/download/automix-models-v1/beat_this_int8.onnx"

    private const val VOCAL_URL_PRIMARY =
        "https://github.com/Kanaiya-rgb/Dhvani-Releases/releases/download/automix-models-v1/vocals_umxhq_int8.onnx"

    private const val MODELS_MANIFEST_URL =
        "https://raw.githubusercontent.com/Kanaiya-rgb/Dhvani-Releases/main/automix_models.json"
    private const val PREF_MODEL_VERSION = "automix_model_version"
    private const val DEFAULT_MODEL_VERSION = 1

    sealed class Status {
        object NotDownloaded : Status()
        data class Downloading(val progress: Float) : Status()
        object Ready : Status()
        data class Error(val message: String) : Status()
    }

    private val _status = MutableStateFlow<Status>(Status.NotDownloaded)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _updateAvailableVersion = MutableStateFlow<Int?>(null)
    val updateAvailableVersion: StateFlow<Int?> = _updateAvailableVersion.asStateFlow()

    @Volatile private var remoteBeatUrl: String? = null
    @Volatile private var remoteVocalUrl: String? = null
    @Volatile private var remoteVersion: Int? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun init(context: Context) {
        val ready = areModelsAvailable(context)
        _status.value = if (ready) Status.Ready else Status.NotDownloaded
        checkForModelUpdate(context.applicationContext)
    }

    fun checkForModelUpdate(context: Context) {
        scope.launch {
            try {
                val request = Request.Builder().url(MODELS_MANIFEST_URL).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@launch
                    val body = response.body?.string() ?: return@launch
                    val json = org.json.JSONObject(body)
                    val ver = json.optInt("version", DEFAULT_MODEL_VERSION)
                    val beatUrl = json.optString("beat_url").takeIf { it.isNotBlank() }
                    val vocalUrl = json.optString("vocal_url").takeIf { it.isNotBlank() }
                    remoteVersion = ver
                    if (beatUrl != null) remoteBeatUrl = beatUrl
                    if (vocalUrl != null) remoteVocalUrl = vocalUrl

                    val localVer = context.getSharedPreferences("automix_prefs", Context.MODE_PRIVATE)
                        .getInt(PREF_MODEL_VERSION, DEFAULT_MODEL_VERSION)
                    if (areModelsAvailable(context) && ver > localVer) {
                        _updateAvailableVersion.value = ver
                    } else {
                        _updateAvailableVersion.value = null
                    }
                }
            } catch (_: Exception) {
                // Silent fail when offline or manifest not yet published
            }
        }
    }

    fun getBeatModelFile(context: Context): File = File(context.filesDir, BEAT_MODEL_FILE)
    fun getVocalModelFile(context: Context): File = File(context.filesDir, VOCAL_MODEL_FILE)

    fun areModelsAvailable(context: Context): Boolean {
        val beat = getBeatModelFile(context)
        val vocal = getVocalModelFile(context)
        return beat.exists() && beat.length() > 100_000L &&
                vocal.exists() && vocal.length() > 100_000L
    }

    fun getStorageUsageBytes(context: Context): Long {
        val beat = getBeatModelFile(context)
        val vocal = getVocalModelFile(context)
        var total = 0L
        if (beat.exists()) total += beat.length()
        if (vocal.exists()) total += vocal.length()
        return total
    }

    fun deleteModels(context: Context): Boolean {
        var deleted = true
        val beat = getBeatModelFile(context)
        val vocal = getVocalModelFile(context)
        if (beat.exists() && !beat.delete()) deleted = false
        if (vocal.exists() && !vocal.delete()) deleted = false
        _status.value = Status.NotDownloaded
        return deleted
    }

    fun startDownload(context: Context, onComplete: ((Boolean) -> Unit)? = null) {
        if (_status.value is Status.Downloading) return
        _status.value = Status.Downloading(0f)

        scope.launch {
            val success = downloadModelsInternal(context)
            withContext(Dispatchers.Main) {
                if (success) {
                    _status.value = Status.Ready
                } else {
                    _status.value = Status.Error("Model download failed. Check network connection.")
                }
                onComplete?.invoke(success)
            }
        }
    }

    private suspend fun downloadModelsInternal(context: Context): Boolean = withContext(Dispatchers.IO) {
        val beatTarget = getBeatModelFile(context)
        val vocalTarget = getVocalModelFile(context)

        // 1. Download Beat Model (~22 MB) - weight 70%
        val beatUrls = listOfNotNull(remoteBeatUrl, BEAT_URL_PRIMARY).distinct()
        val beatOk = downloadUrlWithFallback(
            urls = beatUrls,
            targetFile = beatTarget,
            progressWeight = 0.70f,
            baseProgress = 0f
        )
        if (!beatOk) return@withContext false

        // 2. Download Vocal Model (~9 MB) - weight 30%
        val vocalUrls = listOfNotNull(remoteVocalUrl, VOCAL_URL_PRIMARY).distinct()
        val vocalOk = downloadUrlWithFallback(
            urls = vocalUrls,
            targetFile = vocalTarget,
            progressWeight = 0.30f,
            baseProgress = 0.70f
        )
        if (!vocalOk) return@withContext false

        val ready = areModelsAvailable(context)
        if (ready) {
            val savedVer = remoteVersion ?: DEFAULT_MODEL_VERSION
            context.getSharedPreferences("automix_prefs", Context.MODE_PRIVATE)
                .edit().putInt(PREF_MODEL_VERSION, savedVer).apply()
            _updateAvailableVersion.value = null
        }
        return@withContext ready
    }

    private fun downloadUrlWithFallback(
        urls: List<String>,
        targetFile: File,
        progressWeight: Float,
        baseProgress: Float
    ): Boolean {
        for (url in urls) {
            try {
                Log.d(TAG, "Downloading model from $url")
                val request = Request.Builder().url(url).build()
                val response = client.newCall(request).execute()

                if (!response.isSuccessful) {
                    response.close()
                    continue
                }

                val body = response.body ?: continue
                val totalBytes = body.contentLength()
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesRead: Int
                        var downloaded = 0L

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            downloaded += bytesRead
                            if (totalBytes > 0) {
                                val fileProgress = downloaded.toFloat() / totalBytes
                                val currentOverall = baseProgress + (fileProgress * progressWeight)
                                _status.value = Status.Downloading(currentOverall.coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }

                if (tempFile.length() > 100_000L) {
                    if (targetFile.exists()) targetFile.delete()
                    if (tempFile.renameTo(targetFile)) {
                        Log.d(TAG, "Downloaded model successfully (${targetFile.length()} bytes)")
                        return true
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Download attempt failed for $url: ${e.message}")
            }
        }
        return false
    }
}
