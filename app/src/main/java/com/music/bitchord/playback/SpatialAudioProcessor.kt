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

    // Crossfeed / spatial delays
    private var delayL = FloatArray(0)
    private var delayR = FloatArray(0)
    private var d1 = 0
    private var d2 = 0
    private var d3 = 0
    private var d4 = 0
    // Room/early reflection taps
    private var roomL = FloatArray(0)
    private var roomR = FloatArray(0)
    private var r1 = 0
    private var r2 = 0

    // Simple filter states
    private var lpBassL = 0f
    private var lpBassR = 0f
    private var lpAirL = 0f
    private var lpAirR = 0f
    private var apL = 0f
    private var apR = 0f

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
        val maxDelay = ms(28f)
        if (delayL.size != maxDelay) {
            delayL = FloatArray(maxDelay)
            delayR = FloatArray(maxDelay)
        }
        val roomSize = ms(60f)
        if (roomL.size != roomSize) {
            roomL = FloatArray(roomSize)
            roomR = FloatArray(roomSize)
        }
        d1 = 0
        d2 = ms(7f) % delayL.size
        d3 = ms(13f) % delayL.size
        d4 = ms(21f) % delayL.size
        r1 = ms(23f) % roomL.size
        r2 = ms(41f) % roomL.size
        onFlush()
    }

    private fun resetState() {
        d1 = 0; d2 = 0; d3 = 0; d4 = 0; r1 = 0; r2 = 0
        lpBassL = 0f; lpBassR = 0f; lpAirL = 0f; lpAirR = 0f; apL = 0f; apR = 0f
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

    // Returns processed pair
    private fun processSample(left: Float, right: Float): Pair<Float, Float> {
        // Bass anchor: lowpass extract, keep centered.
        lpBassL += 0.060f * (left - lpBassL)
        lpBassR += 0.060f * (right - lpBassR)
        val bass = (lpBassL + lpBassR) * 0.5f
        val midL = left - lpBassL
        val midR = right - lpBassR

        // Vocal/front presence: center mid energy slightly boosted.
        val center = (midL + midR) * 0.5f
        val side = (midL - midR) * 0.5f

        // Widen side/instruments into a hemispherical stage.
        val wideL = center * 0.95f + side * 1.75f
        val wideR = center * 0.95f - side * 1.75f

        // Decorrelate highs a bit for wrap-around feel.
        val apCoef = 0.28f
        val decL = apCoef * wideL + apL - apCoef * (apCoef * wideL + apL)
        apL = wideL
        val decR = apCoef * wideR + apR - apCoef * (apCoef * wideR + apR)
        apR = wideR
        val airLsrc = wideL * 0.72f + decL * 0.28f
        val airRsrc = wideR * 0.72f + decR * 0.28f
        lpAirL += 0.45f * (airLsrc - lpAirL)
        lpAirR += 0.45f * (airRsrc - lpAirR)

        // Write to delay lines.
        delayL[d1] = airLsrc
        delayR[d1] = airRsrc

        fun tap(buf: FloatArray, idx: Int): Float = buf[idx]
        val l7 = tap(delayL, d2)
        val r7 = tap(delayR, d2)
        val l13 = tap(delayL, d3)
        val r13 = tap(delayR, d3)
        val l21 = tap(delayL, d4)
        val r21 = tap(delayR, d4)

        // Crossfeed delayed opposite channels (far-ear simulation).
        val crossL = (r7 * 0.16f + r13 * 0.10f + r21 * 0.06f)
        val crossR = (l7 * 0.16f + l13 * 0.10f + l21 * 0.06f)

        // Early reflections / room depth.
        val reflLIn = airLsrc * 0.18f + roomL[r2] * 0.12f
        val reflRIn = airRsrc * 0.18f + roomR[r2] * 0.12f
        roomL[r1] = reflLIn
        roomR[r1] = reflRIn
        val roomOutL = roomL[r2] * 0.20f + roomR[r2] * 0.06f
        val roomOutR = roomR[r2] * 0.20f + roomL[r2] * 0.06f

        d1 = (d1 + 1) % delayL.size
        d2 = (d2 + 1) % delayL.size
        d3 = (d3 + 1) % delayL.size
        d4 = (d4 + 1) % delayL.size
        r1 = (r1 + 1) % roomL.size
        r2 = (r2 + 1) % roomL.size

        // Mix: centered bass + widened mids + crossfeed + room, then tame peaks.
        var outL = bass * 0.92f + wideL * 0.62f + crossL + roomOutL
        var outR = bass * 0.92f + wideR * 0.62f + crossR + roomOutR

        // gentle presence lift for center (vocals) without making it harsh
        outL += center * 0.10f
        outR += center * 0.10f

        val peak = max(abs(outL), abs(outR))
        val g = if (peak > 0.98f) 0.98f / peak else 1.0f
        outL *= g
        outR *= g
        return outL to outR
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
        limiter.reset()
    }

    override fun onReset() {
        delayL = FloatArray(0); delayR = FloatArray(0)
        roomL = FloatArray(0); roomR = FloatArray(0)
        resetState()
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
