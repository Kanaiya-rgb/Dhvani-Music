package com.music.dhvani.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.music.dhvani.data.settings.AppSettings

/**
 * Monitors active audio output devices (Wired, USB DAC, Bluetooth, Dolby/Spatializer)
 * and updates [AppSettings.isOutputHiResCapable] in real time.
 */
object OutputDeviceCapability {

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        fun refresh() {
            AppSettings.isOutputHiResCapable.value = evaluateCapable(context, am)
        }

        refresh()

        am.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refresh()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refresh()
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    private fun evaluateCapable(context: Context, am: AudioManager): Boolean {
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        for (dev in outputs) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                AudioDeviceInfo.TYPE_AUX_LINE,
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC,
                AudioDeviceInfo.TYPE_HDMI_EARC,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_BROADCAST
                ) {
                    return true
                }
            }
        }

        // Check if built-in speaker/device has Dolby Atmos or Spatializer enabled
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            val spatializer = am.spatializer
            if (spatializer.isAvailable && spatializer.isEnabled) {
                return true
            }
        }

        val hasDolbyEffect = runCatching {
            AudioEffect.queryEffects()?.any { desc ->
                val name = desc.name.orEmpty()
                name.contains("dolby", ignoreCase = true) ||
                    name.contains("atmos", ignoreCase = true) ||
                    name.contains("spatial", ignoreCase = true)
            } == true
        }.getOrDefault(false)

        return hasDolbyEffect
    }
}
