package com.music.bitchord.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SpatialAudioMode

/**
 * Enforces the AirPods-only rule for RTS 3D.
 *
 * - If RTS 3D is active but AirPods are not the connected audio output, switch
 *   immediately to a fallback 3D mode (keeps spatial audio on for the current song).
 * - When AirPods reconnect, restore RTS 3D automatically if it was auto-switched away.
 */
object RtsAirPodsGuard {

    private const val PREFS = "rts_airpods_guard"
    private const val KEY_AUTO_SWITCHED = "auto_switched_from_rts"

    private var appContext: Context? = null
    private var started = false
    private var callback: AudioDeviceCallback? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        enforceNow(ctx)
        if (started) return
        started = true
        val audioManager = ctx.getSystemService(AudioManager::class.java) ?: return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                handler.post { enforceNow(ctx) }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                handler.post { enforceNow(ctx) }
            }
        }
        callback = cb
        runCatching { audioManager.registerAudioDeviceCallback(cb, handler) }
    }

    fun enforceNow(context: Context? = appContext) {
        val ctx = (context ?: return).applicationContext
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val airPodsConnected = AirPodsGate.isAirPodsConnected(ctx)
        val mode = AppSettings.spatialAudioMode.value
        val spatialOn = AppSettings.spatialAudio.value
        val autoSwitched = prefs.getBoolean(KEY_AUTO_SWITCHED, false)

        if (!airPodsConnected) {
            if (mode == SpatialAudioMode.BARRX_PRO) {
                // Remember that user had RTS 3D so we can restore it.
                prefs.edit().putBoolean(KEY_AUTO_SWITCHED, true).apply()
                if (spatialOn) {
                    // Keep 3D on for the current song, but move off RTS immediately.
                    val fallback = fallbackMode()
                    AppSettings.setSpatialAudioMode(fallback)
                    AppSettings.setSpatialAudio(true)
                } else {
                    // Not playing spatial; just move mode away from RTS.
                    AppSettings.setSpatialAudioMode(fallbackMode())
                }
            }
            return
        }

        // AirPods connected: restore RTS if we previously auto-switched.
        if (airPodsConnected && autoSwitched) {
            prefs.edit().putBoolean(KEY_AUTO_SWITCHED, false).apply()
            if (mode != SpatialAudioMode.BARRX_PRO) {
                AppSettings.setSpatialAudioMode(SpatialAudioMode.BARRX_PRO)
            }
            if (!spatialOn) {
                AppSettings.setSpatialAudio(true)
            }
        }
    }

    fun markManualRtsSelection() {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_AUTO_SWITCHED, false)
            ?.apply()
    }

    fun wasAutoSwitched(): Boolean {
        val ctx = appContext ?: return false
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SWITCHED, false)
    }

    private fun fallbackMode(): SpatialAudioMode = SpatialAudioMode.SURROUND
}
