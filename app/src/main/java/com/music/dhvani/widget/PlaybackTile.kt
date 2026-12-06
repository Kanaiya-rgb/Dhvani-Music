package com.music.dhvani.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.music.dhvani.R

/**
 * Quick Settings Playback Tile for the Android notification panel shade.
 *
 * Provides one-tap Play/Pause control over the active or last saved queue,
 * updating tile state (active/inactive) and displaying track title/artist on Android 10+.
 */
@RequiresApi(Build.VERSION_CODES.N)
class PlaybackTile : TileService() {

    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()

        val sp = getSharedPreferences("flux_media_widget", Context.MODE_PRIVATE)
        prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            updateTileState()
        }
        sp.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onStopListening() {
        prefsListener?.let { listener ->
            val sp = getSharedPreferences("flux_media_widget", Context.MODE_PRIVATE)
            sp.unregisterOnSharedPreferenceChangeListener(listener)
            prefsListener = null
        }
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val snapshot = MediaWidgetSnapshot.load(this)

        // Optimistically flip state for instant tactile response
        val tile = qsTile
        if (tile != null) {
            val nextPlaying = !snapshot.isPlaying
            tile.state = if (nextPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && snapshot.hasTrack) {
                tile.subtitle = snapshot.title
            }
            tile.updateTile()
        }

        // Send transport toggle command to MediaWidgetActions (which safely binds PlaybackService)
        val intent = Intent(this, MediaWidgetActions::class.java).apply {
            action = MediaWidgetActions.ACTION_TOGGLE
        }
        sendBroadcast(intent)
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val snapshot = MediaWidgetSnapshot.load(this)

        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification_logo)
        tile.label = getString(R.string.playback_tile_label)

        if (snapshot.hasTrack) {
            tile.state = if (snapshot.isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = snapshot.title
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = getString(R.string.playback_tile_ready)
            }
        }

        tile.updateTile()
    }

    companion object {
        /**
         * Notifies the system to re-poll the QS tile state whenever playback state changes.
         */
        fun refresh(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    requestListeningState(context, ComponentName(context, PlaybackTile::class.java))
                }
            }
        }
    }
}
