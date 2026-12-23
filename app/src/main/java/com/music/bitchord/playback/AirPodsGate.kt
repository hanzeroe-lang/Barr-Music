package com.music.bitchord.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * Small gate for RTS 3D: only allow when connected output looks like AirPods.
 *
 * This is a best-effort device-name check (Android does not expose a stable
 * "is AirPods" API). It intentionally matches Apple AirPods product names.
 */
object AirPodsGate {

    fun connectedAirPodsName(context: Context): String? {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return null
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())
        val match = outputs.firstOrNull { isConnectedAirPods(it) } ?: return null
        val name = match.productName?.toString()?.trim().orEmpty()
        return name.takeIf { it.isNotBlank() } ?: "AirPods"
    }

    fun isAirPodsConnected(context: Context): Boolean = connectedAirPodsName(context) != null

    private fun isConnectedAirPods(device: AudioDeviceInfo): Boolean {
        val type = device.type
        val btType = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
            type == AudioDeviceInfo.TYPE_BLE_BROADCAST
        if (!btType) return false
        val name = device.productName?.toString()?.trim().orEmpty()
        if (name.isBlank()) return false
        return isAirPodsName(name)
    }

    private fun isAirPodsName(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("airpod")
    }
}
