package com.my.kizzy.gateway.entities

import com.my.kizzy.gateway.entities.presence.Presence
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// IDENTIFY payload kept minimal to match proven-working Discord user-account clients.
// Extra fields (shard, client_state, presence-in-identify) are omitted:
// "shard" is bot-only and can be rejected on a user account. Presence is sent
// separately via PRESENCE_UPDATE (op 3) after READY / RESUMED.
@Serializable
data class Identify(
    @SerialName("capabilities")
    val capabilities: Int,
    @SerialName("compress")
    val compress: Boolean,
    @SerialName("large_threshold")
    val largeThreshold: Int,
    @SerialName("properties")
    val properties: Properties,
    @SerialName("token")
    val token: String,
) {
    companion object {
        fun String.toIdentifyPayload(
            os: String = "Android",
            browser: String = "Discord Android",
            device: String = "Generic Android Device",
        ) = Identify(
            capabilities = 65,
            compress = false,
            largeThreshold = 100,
            properties = Properties(
                os = os,
                browser = browser,
                device = device,
            ),
            token = this,
        )
    }
}

@Serializable
data class Properties(
    @SerialName("browser")
    val browser: String,
    @SerialName("device")
    val device: String,
    @SerialName("os")
    val os: String,
)
