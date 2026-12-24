package com.music.bitchord.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * Small gate for the headphone-only spatial modes.
 *
 * - RTS: 3D requires AirPods or wired headphones/earbuds (including USB-C).
 * - Spatial Audio (Apple's AirPods-only model) requires AirPods.
 *
 * This is a best-effort output-name/type check (Android does not expose a
 * stable "is AirPods" API). AirPods are matched by their product name; wired
 * output is matched by the audio device type, so any wired earbuds or
 * headphones work for RTS: 3D.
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

    /**
     * The connected output that can run RTS: 3D: AirPods first, otherwise a
     * wired headset/headphone (including USB-C earphones and USB DACs).
     */
    fun connectedRtsOutputName(context: Context): String? {
        connectedAirPodsName(context)?.let { return it }
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return null
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())
        val wired = outputs.firstOrNull { isWiredHeadphones(it) } ?: return null
        val name = wired.productName?.toString()?.trim().orEmpty()
        return name.takeIf { it.isNotBlank() } ?: "Wired headphones"
    }

    fun isRtsOutputAvailable(context: Context): Boolean = connectedRtsOutputName(context) != null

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

    private fun isWiredHeadphones(device: AudioDeviceInfo): Boolean {
        val type = device.type
        return type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_DEVICE
    }

    private fun isAirPodsName(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("airpod")
    }
}
