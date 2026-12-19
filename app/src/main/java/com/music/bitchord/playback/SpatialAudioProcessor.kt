package com.music.bitchord.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.PcmBoundary
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Real-time spatial audio (beta): renders stereo into a wider hemispherical
 * soundstage with zero added seek latency. It keeps bass anchored to the center,
 * places vocals/mids forward, and spreads instruments/highs around the listener
 * using short crossfeed delays, decorrelated side reflections, and gentle room
 * ambience. No stem separation is required; it runs sample-by-sample in the
 * playback processor chain.
 */
@UnstableApi
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    /** 0 = Enhanced, 1 = Dolby Atmos (more immersive). */
    @Volatile
    var mode: Int = 0

    private var sampleRate: Int = 0
    private var channelCount: Int = 0

    private var delayL = FloatArray(0)
    private var delayR = FloatArray(0)
    private var d1 = 0
    private var d2 = 0
    private var d3 = 0
    private var d4 = 0
    private var roomL = FloatArray(0)
    private var roomR = FloatArray(0)
    private var r1 = 0
    private var r2 = 0
    private var r3 = 0

    private var lpBassL = 0f
    private var lpBassR = 0f
    private var ap1L = 0f
    private var ap1R = 0f
    private var ap2L = 0f
    private var ap2R = 0f
    private var ap3L = 0f
    private var ap3R = 0f
    private var lpAirL = 0f
    private var lpAirR = 0f

    private val limiter = PeakLimiter()

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        limiter.configure(sampleRate)
        if (channelCount != 2 || sampleRate <= 0) {
            delayL = FloatArray(0); delayR = FloatArray(0)
            roomL = FloatArray(0); roomR = FloatArray(0)
            resetState()
            return
        }
        fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceAtLeast(1)
        val maxDelay = ms(42f)
        if (delayL.size != maxDelay) {
            delayL = FloatArray(maxDelay)
            delayR = FloatArray(maxDelay)
        }
        val roomSize = ms(120f)
        if (roomL.size != roomSize) {
            roomL = FloatArray(roomSize)
            roomR = FloatArray(roomSize)
        }
        resetIndices()
        onFlush()
    }

    private fun resetState() {
        lpBassL = 0f; lpBassR = 0f; ap1L = 0f; ap1R = 0f; ap2L = 0f; ap2R = 0f; ap3L = 0f; ap3R = 0f; lpAirL = 0f; lpAirR = 0f
    }

    private fun resetIndices() {
        d1 = 0
        if (delayL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, delayL.size - 1)
            d2 = ms(10f); d3 = ms(20f); d4 = ms(34f)
        } else { d2 = 0; d3 = 0; d4 = 0 }
        if (roomL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, roomL.size - 1)
            r1 = ms(29f); r2 = ms(57f); r3 = ms(89f)
        } else { r1 = 0; r2 = 0; r3 = 0 }
    }

    fun process(block: AudioBlock) {
        if (!enabled || block.frameCount == 0 || block.channelCount != 2) return
        if (delayL.isEmpty() || roomL.isEmpty()) return
        val n = block.frameCount * 2
        var i = 0
        while (i < n) {
            val l = block.samples[i]
            val r = block.samples[i + 1]
            val out = processSample(l, r)
            block.samples[i] = out.first
            block.samples[i + 1] = out.second
            i += 2
        }
    }

    private fun processSample(left: Float, right: Float): Pair<Float, Float> {
        val atmos = mode == 1
        val surround = mode == 2
        // Bass anchor: lowpass extract, keep centered/solid.
        val bassA = if (surround) 0.048f else if (atmos) 0.05f else 0.055f
        lpBassL += bassA * (left - lpBassL)
        lpBassR += bassA * (right - lpBassR)
        val bass = (lpBassL + lpBassR) * 0.5f
        val midL = left - lpBassL
        val midR = right - lpBassR

        // Front/center presence (vocals) + wide sides (instruments/ambience).
        val center = (midL + midR) * 0.5f
        val side = (midL - midR) * 0.5f
        val sideGain = if (surround) 3.25f else if (atmos) 2.85f else 2.20f
        val centerKeep = if (surround) 0.82f else if (atmos) 0.84f else 0.88f
        val wideL = center * centerKeep + side * sideGain
        val wideR = center * centerKeep - side * sideGain

        // All-pass decorrelation for a larger, less "mono" stage.
        val c1 = 0.22f
        val c2 = -0.18f
        val c3 = if (surround) 0.20f else 0.14f
        val y1L = c1 * wideL + ap1L; ap1L = wideL - c1 * y1L
        val y1R = c1 * wideR + ap1R; ap1R = wideR - c1 * y1R
        val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
        val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
        val y3L = c3 * y2L + ap3L; ap3L = y2L - c3 * y3L
        val y3R = c3 * y2R + ap3R; ap3R = y2R - c3 * y3R
        val decorMix = if (surround) 0.58f else if (atmos) 0.50f else 0.40f
        val decorL = wideL * (1f - decorMix) + y3L * decorMix
        val decorR = wideR * (1f - decorMix) + y3R * decorMix

        // "Height/air" cue: subtle high-difference lift for dome/cinema feel.
        val airL = decorL - lpAirL; lpAirL += 0.12f * (decorL - lpAirL)
        val airR = decorR - lpAirR; lpAirR += 0.12f * (decorR - lpAirR)
        val airGain = if (surround) 0.18f else if (atmos) 0.10f else 0.04f

        delayL[d1] = decorL
        delayR[d1] = decorR

        fun tap(buf: FloatArray, idx: Int): Float = buf[idx]
        val lA = tap(delayL, d2); val rA = tap(delayR, d2)
        val lB = tap(delayL, d3); val rB = tap(delayR, d3)
        val lC = tap(delayL, d4); val rC = tap(delayR, d4)

        // Crossfeed delayed opposite channels (ear-to-ear / wrap-around).
        val cross1 = if (surround) 0.28f else if (atmos) 0.24f else 0.20f
        val cross2 = if (surround) 0.20f else if (atmos) 0.17f else 0.14f
        val cross3 = if (surround) 0.13f else if (atmos) 0.10f else 0.08f
        val crossL = rA * cross1 + rB * cross2 + rC * cross3
        val crossR = lA * cross1 + lB * cross2 + lC * cross3

        // Early reflections for depth (hemispheric room feel).
        val reflFeed = if (surround) 0.24f else if (atmos) 0.20f else 0.16f
        val reflInL = decorL * reflFeed + roomL[r3] * 0.14f + roomR[r2] * 0.06f
        val reflInR = decorR * reflFeed + roomR[r3] * 0.14f + roomL[r2] * 0.06f
        roomL[r1] = reflInL
        roomR[r1] = reflInR
        val roomGain = if (surround) 0.30f else if (atmos) 0.24f else 0.18f
        val roomOutL = roomL[r2] * roomGain + roomR[r3] * 0.12f
        val roomOutR = roomR[r2] * roomGain + roomL[r3] * 0.12f

        d1 = (d1 + 1) % delayL.size
        d2 = (d2 + 1) % delayL.size
        d3 = (d3 + 1) % delayL.size
        d4 = (d4 + 1) % delayL.size
        r1 = (r1 + 1) % roomL.size
        r2 = (r2 + 1) % roomL.size
        r3 = (r3 + 1) % roomL.size

        // Final mix: anchored bass + front vocals + wide instruments + crossfeed + room + air.
        val centerGain = if (surround) 0.09f else if (atmos) 0.10f else 0.12f
        val decorGain = if (surround) 0.66f else if (atmos) 0.62f else 0.58f
        val bassGain = if (surround) 0.88f else 0.90f
        var outL = bass * bassGain + decorL * decorGain + center * centerGain + crossL + roomOutL + airL * airGain
        var outR = bass * bassGain + decorR * decorGain + center * centerGain + crossR + roomOutR + airR * airGain

        val peak = max(abs(outL), abs(outR))
        val g = if (peak > 0.98f) 0.98f / peak else 1.0f
        return (outL * g) to (outR * g)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        delayL.fill(0f); delayR.fill(0f)
        roomL.fill(0f); roomR.fill(0f)
        resetState()
        resetIndices()
        limiter.reset()
    }

    override fun onReset() {
        delayL = FloatArray(0); delayR = FloatArray(0)
        roomL = FloatArray(0); roomR = FloatArray(0)
        resetState()
        d1 = 0; d2 = 0; d3 = 0; d4 = 0; r1 = 0; r2 = 0; r3 = 0
        channelCount = 0
        sampleRate = 0
        limiter.reset()
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val frameCount = inputBuffer.remaining() / BYTES_PER_FRAME
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * BYTES_PER_FRAME)

        if (!enabled) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())

        if (delayL.isEmpty() || roomL.isEmpty()) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val invScale = 1.0f / 32768.0f
        repeat(frameCount) {
            val left = inputBuffer.short.toFloat() * invScale
            val right = inputBuffer.short.toFloat() * invScale
            val (outL, outR) = processSample(left, right)
            val peak = max(abs(outL), abs(outR))
            val limiterGain = limiter.gainFor(peak)
            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(outL * limiterGain))
            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(outR * limiterGain))
        }
        outputBuffer.flip()
    }

    private companion object {
        const val BYTES_PER_FRAME = 4 // stereo, 16-bit
    }
}
