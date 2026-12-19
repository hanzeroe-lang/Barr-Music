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
        val maxDelay = ms(36f)
        if (delayL.size != maxDelay) {
            delayL = FloatArray(maxDelay)
            delayR = FloatArray(maxDelay)
        }
        val roomSize = ms(90f)
        if (roomL.size != roomSize) {
            roomL = FloatArray(roomSize)
            roomR = FloatArray(roomSize)
        }
        resetIndices()
        onFlush()
    }

    private fun resetState() {
        lpBassL = 0f; lpBassR = 0f; ap1L = 0f; ap1R = 0f; ap2L = 0f; ap2R = 0f
    }

    private fun resetIndices() {
        d1 = 0
        if (delayL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, delayL.size - 1)
            d2 = ms(9f); d3 = ms(18f); d4 = ms(31f)
        } else { d2 = 0; d3 = 0; d4 = 0 }
        if (roomL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, roomL.size - 1)
            r1 = ms(23f); r2 = ms(47f); r3 = ms(71f)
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
        // Bass anchor: lowpass extract, keep centered/solid.
        lpBassL += 0.055f * (left - lpBassL)
        lpBassR += 0.055f * (right - lpBassR)
        val bass = (lpBassL + lpBassR) * 0.5f
        val midL = left - lpBassL
        val midR = right - lpBassR

        // Front/center presence (vocals) + wide sides (instruments/ambience).
        val center = (midL + midR) * 0.5f
        val side = (midL - midR) * 0.5f
        val wideL = center * 0.88f + side * 2.20f
        val wideR = center * 0.88f - side * 2.20f

        // Two-stage all-pass decorrelation for a larger, less "mono" stage.
        val c1 = 0.22f
        val c2 = -0.18f
        val y1L = c1 * wideL + ap1L; ap1L = wideL - c1 * y1L
        val y1R = c1 * wideR + ap1R; ap1R = wideR - c1 * y1R
        val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
        val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
        val decorL = wideL * 0.60f + y2L * 0.40f
        val decorR = wideR * 0.60f + y2R * 0.40f

        delayL[d1] = decorL
        delayR[d1] = decorR

        fun tap(buf: FloatArray, idx: Int): Float = buf[idx]
        val lA = tap(delayL, d2); val rA = tap(delayR, d2)
        val lB = tap(delayL, d3); val rB = tap(delayR, d3)
        val lC = tap(delayL, d4); val rC = tap(delayR, d4)

        // Crossfeed delayed opposite channels (ear-to-ear / wrap-around).
        val crossL = rA * 0.20f + rB * 0.14f + rC * 0.08f
        val crossR = lA * 0.20f + lB * 0.14f + lC * 0.08f

        // Early reflections for depth (hemispheric room feel).
        val reflInL = decorL * 0.16f + roomL[r3] * 0.10f + roomR[r2] * 0.04f
        val reflInR = decorR * 0.16f + roomR[r3] * 0.10f + roomL[r2] * 0.04f
        roomL[r1] = reflInL
        roomR[r1] = reflInR
        val roomOutL = roomL[r2] * 0.18f + roomR[r3] * 0.08f
        val roomOutR = roomR[r2] * 0.18f + roomL[r3] * 0.08f

        d1 = (d1 + 1) % delayL.size
        d2 = (d2 + 1) % delayL.size
        d3 = (d3 + 1) % delayL.size
        d4 = (d4 + 1) % delayL.size
        r1 = (r1 + 1) % roomL.size
        r2 = (r2 + 1) % roomL.size
        r3 = (r3 + 1) % roomL.size

        // Final mix: anchored bass + front vocals + wide instruments + crossfeed + room.
        var outL = bass * 0.90f + decorL * 0.58f + center * 0.12f + crossL + roomOutL
        var outR = bass * 0.90f + decorR * 0.58f + center * 0.12f + crossR + roomOutR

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
