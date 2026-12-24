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
 * Enforces the output rules for the headphone-specific spatial modes:
 *
 * - RTS: 3D requires AirPods or wired headphones/earbuds.
 * - Spatial Audio requires AirPods (Apple's AirPods-only model).
 *
 * If a locked mode is active while its required output is missing, switch
 * immediately to [SpatialAudioMode.PDS_HD] (works on any device) and remember
 * the mode that was left. When the required output reconnects, restore that
 * mode automatically if we were the ones who moved away from it.
 */
object RtsAirPodsGuard {

    private const val PREFS = "rts_airpods_guard"
    private const val KEY_AUTO_SWITCHED = "auto_switched_from_rts"
    private const val KEY_AUTO_SWITCHED_FROM = "auto_switched_from_mode"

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
        val rtsOutputAvailable = AirPodsGate.isRtsOutputAvailable(ctx)
        val mode = AppSettings.spatialAudioMode.value
        val spatialOn = AppSettings.spatialAudio.value
        val autoSwitched = prefs.getBoolean(KEY_AUTO_SWITCHED, false)
        val savedMode = prefs.getString(KEY_AUTO_SWITCHED_FROM, null)
            ?.let { name -> runCatching { SpatialAudioMode.valueOf(name) }.getOrNull() }
            ?: if (autoSwitched) SpatialAudioMode.BARRX_PRO else null

        if (!isAvailable(mode, airPodsConnected, rtsOutputAvailable)) {
            if (!autoSwitched) {
                // Remember the locked mode so we can restore it when its
                // required output comes back.
                prefs.edit()
                    .putBoolean(KEY_AUTO_SWITCHED, true)
                    .putString(KEY_AUTO_SWITCHED_FROM, mode.name)
                    .apply()
            }
            val fallback = fallbackMode()
            AppSettings.setSpatialAudioMode(fallback)
            if (spatialOn) AppSettings.setSpatialAudio(true)
            return
        }

        // The current mode is usable. If we previously auto-switched away
        // from a mode whose output is now back, restore it.
        if (autoSwitched && savedMode != null &&
            isAvailable(savedMode, airPodsConnected, rtsOutputAvailable)
        ) {
            prefs.edit()
                .putBoolean(KEY_AUTO_SWITCHED, false)
                .remove(KEY_AUTO_SWITCHED_FROM)
                .apply()
            if (mode != savedMode) {
                AppSettings.setSpatialAudioMode(savedMode)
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
            ?.remove(KEY_AUTO_SWITCHED_FROM)
            ?.apply()
    }

    fun wasAutoSwitched(): Boolean {
        val ctx = appContext ?: return false
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SWITCHED, false)
    }

    private fun isAvailable(
        mode: SpatialAudioMode,
        airPodsConnected: Boolean,
        rtsOutputAvailable: Boolean,
    ): Boolean = when (mode) {
        SpatialAudioMode.BARRX_PRO -> rtsOutputAvailable
        SpatialAudioMode.SURROUND -> airPodsConnected
        else -> true
    }

    private fun fallbackMode(): SpatialAudioMode = SpatialAudioMode.PDS_HD
}
