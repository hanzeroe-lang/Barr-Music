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
import kotlin.math.roundToInt

/**
 * Real-time spatial audio (beta).
 * 0 = Enhanced
 * 1 = Dolby Atmos
 * 2 = BarrMusic Surround-Sound (Apple-like depth: clean, layered, no direction gimmicks)
 */
@UnstableApi
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var mode: Int = 0
    @Volatile var direction: Int = 0
    @Volatile var motion: Boolean = true
    @Volatile var dtsxWidth: Int = 65
    @Volatile var dtsxBassPunch: Boolean = true
    @Volatile var spatialX: Float = 0f
    @Volatile var spatialY: Float = 0f

    private var sampleRate: Int = 0
    private var channelCount: Int = 0

    private var dL = FloatArray(0)
    private var dR = FloatArray(0)
    private var i0 = 0; private var i1 = 0; private var i2 = 0; private var i3 = 0; private var i4 = 0
    private var eL = FloatArray(0)
    private var eR = FloatArray(0)
    private var e1 = 0; private var e2 = 0; private var e3 = 0

    private var lpBL = 0f; private var lpBR = 0f
    private var ap1L = 0f; private var ap1R = 0f
    private var ap2L = 0f; private var ap2R = 0f
    private var ap3L = 0f; private var ap3R = 0f
    private var airLpL = 0f; private var airLpR = 0f
    // DTS:X states
    private var sideHpL = 0f; private var sideHpR = 0f
    private var dtsxLowL = 0f; private var dtsxLowR = 0f
    private var dtsxMudL = 0f; private var dtsxMudR = 0f
    private var dtsxAirL = 0f; private var dtsxAirR = 0f
    private var dtsxCrossL = 0f; private var dtsxCrossR = 0f

    private val limiter = PeakLimiter()

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        limiter.configure(sampleRate)
        if (channelCount != 2 || sampleRate <= 0) {
            dL = FloatArray(0); dR = FloatArray(0); eL = FloatArray(0); eR = FloatArray(0)
            resetState(); return
        }
        fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceAtLeast(1)
        val maxD = ms(48f)
        if (dL.size != maxD) { dL = FloatArray(maxD); dR = FloatArray(maxD) }
        val maxE = ms(120f)
        if (eL.size != maxE) { eL = FloatArray(maxE); eR = FloatArray(maxE) }
        resetIndices(); onFlush()
    }

    private fun resetState() {
        lpBL = 0f; lpBR = 0f
        ap1L = 0f; ap1R = 0f; ap2L = 0f; ap2R = 0f; ap3L = 0f; ap3R = 0f
        airLpL = 0f; airLpR = 0f
        sideHpL = 0f; sideHpR = 0f
        dtsxLowL = 0f; dtsxLowR = 0f; dtsxMudL = 0f; dtsxMudR = 0f
        dtsxAirL = 0f; dtsxAirR = 0f; dtsxCrossL = 0f; dtsxCrossR = 0f
    }

    private fun resetIndices() {
        i0 = 0
        if (dL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, dL.size - 1)
            i1 = ms(7f); i2 = ms(13f); i3 = ms(21f); i4 = ms(34f)
        } else { i1 = 0; i2 = 0; i3 = 0; i4 = 0 }
        if (eL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, eL.size - 1)
            e1 = ms(29f); e2 = ms(53f); e3 = ms(97f)
        } else { e1 = 0; e2 = 0; e3 = 0 }
    }

    fun process(block: AudioBlock) {
        if (!enabled || block.frameCount == 0 || block.channelCount != 2) return
        if (dL.isEmpty() || eL.isEmpty()) return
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
        val cinema = mode == 3
        val sony360 = mode == 4
        val dtsx = mode == 5
        val barrx = mode == 6

        // Keep bass tight/centered.
        val bassA = 0.06f
        lpBL += bassA * (left - lpBL); lpBR += bassA * (right - lpBR)
        val bass = (lpBL + lpBR) * 0.5f
        val mL = left - lpBL
        val mR = right - lpBR

        val mid = (mL + mR) * 0.5f
        val side = (mL - mR) * 0.5f

        if (barrx) {
            val x = spatialX.coerceIn(-1f, 1f)
            val y = spatialY.coerceIn(-1f, 1f)
            // Far/quiet "dome" bed: keep it gentle on ears.
            val inL = left * 0.62f
            val inR = right * 0.62f
            val m = (inL + inR) * 0.5f
            val s = (inL - inR) * 0.5f

            // Directional ILD: one ear quieter than the other.
            val pan = x * 0.55f
            val leftGain = (1f - pan).coerceIn(0.35f, 1.35f)
            val rightGain = (1f + pan).coerceIn(0.35f, 1.35f)
            val front = ((y + 1f) * 0.5f).coerceIn(0f, 1f) // -1 back .. 1 front
            val sideBoost = 1f + (0.22f + (1f - front) * 0.18f)
            val midTrim = 0.92f - front * 0.04f
            var outL = (m * midTrim + s * sideBoost) * leftGain
            var outR = (m * midTrim - s * sideBoost) * rightGain

            // Dome diffusion / tiny reverb tail.
            val c1 = 0.18f; val c2 = -0.14f
            val y1L = c1 * outL + ap1L; ap1L = outL - c1 * y1L
            val y1R = c1 * outR + ap1R; ap1R = outR - c1 * y1R
            val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
            val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
            val diffMix = 0.28f
            outL = outL * (1f - diffMix) + y2L * diffMix
            outR = outR * (1f - diffMix) + y2R * diffMix

            dL[i0] = outL; dR[i0] = outR
            fun tap(buf: FloatArray, idx: Int) = buf[idx]
            val dl1 = tap(dL, i1); val dr1 = tap(dR, i1)
            val dl2 = tap(dL, i2); val dr2 = tap(dR, i2)
            val dl3 = tap(dL, i3); val dr3 = tap(dR, i3)
            val dl4 = tap(dL, i4); val dr4 = tap(dR, i4)
            val depth = (0.18f + (1f - front) * 0.10f)
            var wetL = dr1 * depth + dr3 * (depth * 0.55f) + dl2 * (depth * 0.20f)
            var wetR = dl1 * depth + dl3 * (depth * 0.55f) + dr2 * (depth * 0.20f)
            // subtle front/back distance cue
            val dist = (kotlin.math.abs(y) * 0.06f)
            wetL += dl4 * dist
            wetR += dr4 * dist
            val lpA = 0.22f
            dtsxAirL += lpA * (wetL - dtsxAirL); dtsxAirR += lpA * (wetR - dtsxAirR)
            wetL = dtsxAirL; wetR = dtsxAirR
            val hpRefA = 0.06f
            dtsxCrossL += hpRefA * (wetL - dtsxCrossL); dtsxCrossR += hpRefA * (wetR - dtsxCrossR)
            wetL -= dtsxCrossL; wetR -= dtsxCrossR
            val reverb = 0.10f
            outL = outL + wetL * reverb
            outR = outR + wetR * reverb

            // Crisp but soft: gentle air, tame mud.
            val lowA = 0.03f
            dtsxLowL += lowA * (outL - dtsxLowL); dtsxLowR += lowA * (outR - dtsxLowR)
            val mudA = 0.12f
            dtsxMudL += mudA * (outL - dtsxMudL); dtsxMudR += mudA * (outR - dtsxMudR)
            val airL = outL - dtsxMudL
            val airR = outR - dtsxMudR
            outL = outL + dtsxLowL * 0.08f - dtsxMudL * 0.05f + airL * 0.04f
            outR = outR + dtsxLowR * 0.08f - dtsxMudR * 0.05f + airR * 0.04f

            val ceiling = 0.86f
            fun softLimit(x: Float): Float {
                val ax = kotlin.math.abs(x)
                return if (ax <= ceiling) x else (ceiling + (1f - ceiling) * kotlin.math.tanh((ax - ceiling) / (1f - ceiling))) * kotlin.math.sign(x)
            }
            outL = softLimit(outL)
            outR = softLimit(outR)

            i0 = (i0 + 1) % dL.size; i1 = (i1 + 1) % dL.size; i2 = (i2 + 1) % dL.size; i3 = (i3 + 1) % dL.size; i4 = (i4 + 1) % dL.size
            e1 = (e1 + 1) % eL.size; e2 = (e2 + 1) % eL.size; e3 = (e3 + 1) % eL.size
            return outL to outR
        }

        if (dtsx) {
            val w = (dtsxWidth.coerceIn(0, 100) / 100f)
            // 1) Input preamp headroom (-3 dB) for a quieter, lighter feel.
            val inL = left * 0.708f
            val inR = right * 0.708f

            // 2) Mid/side widening (keeps vocals anchored, spreads instruments).
            val m = (inL + inR) * 0.5f
            val s = (inL - inR) * 0.5f
            // Side HPF at ~200Hz (2nd-order via cascaded one-pole HP) to keep bass mono/tight.
            val hpA = 0.055f
            sideHpL += hpA * (s - sideHpL)
            val sHp1 = s - sideHpL
            sideHpR += hpA * (sHp1 - sideHpR)
            val sHp = sHp1 - sideHpR
            val sideBoost = 1f + (0.55f * w) // clearly spatial, still smooth
            val midTrim = 1f - (0.04f * w)
            val wL = m * midTrim + sHp * sideBoost
            val wR = m * midTrim - sHp * sideBoost

            // 3) Depth: gentle all-pass diffusion + crossfed early reflections.
            val c1 = 0.16f; val c2 = -0.12f
            val y1L = c1 * wL + ap1L; ap1L = wL - c1 * y1L
            val y1R = c1 * wR + ap1R; ap1R = wR - c1 * y1R
            val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
            val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
            val diffMix = 0.18f * w
            val dffL = wL * (1f - diffMix) + y2L * diffMix
            val dffR = wR * (1f - diffMix) + y2R * diffMix

            dL[i0] = dffL; dR[i0] = dffR
            fun tap(buf: FloatArray, idx: Int) = buf[idx]
            val dl1 = tap(dL, i1); val dr1 = tap(dR, i1)
            val dl2 = tap(dL, i2); val dr2 = tap(dR, i2)
            val dl3 = tap(dL, i3); val dr3 = tap(dR, i3)
            val dl4 = tap(dL, i4); val dr4 = tap(dR, i4)
            val early = 0.10f * w
            val cross = 0.14f * w
            var wetL = dl1 * early + dl3 * (early * 0.65f) + dr2 * cross + dr4 * (cross * 0.75f)
            var wetR = dr1 * early + dr3 * (early * 0.65f) + dl2 * cross + dl4 * (cross * 0.75f)
            // LPF ~2.8k to keep reflections smooth.
            val lpA = 0.28f
            dtsxAirL += lpA * (wetL - dtsxAirL); dtsxAirR += lpA * (wetR - dtsxAirR)
            wetL = dtsxAirL; wetR = dtsxAirR
            // HPF ~250Hz (one-pole) to avoid muddy space.
            val hpRefA = 0.08f
            dtsxCrossL += hpRefA * (wetL - dtsxCrossL); dtsxCrossR += hpRefA * (wetR - dtsxCrossR)
            wetL -= dtsxCrossL; wetR -= dtsxCrossR
            var outL = dffL + wetL
            var outR = dffR + wetR

            // 4) Smooth clarity EQ: light low lift, gentle mud cut, soft air for crispness.
            val lowA = 0.026f
            dtsxLowL += lowA * (outL - dtsxLowL); dtsxLowR += lowA * (outR - dtsxLowR)
            val mudA = 0.11f
            dtsxMudL += mudA * (outL - dtsxMudL); dtsxMudR += mudA * (outR - dtsxMudR)
            val airL = outL - dtsxMudL
            val airR = outR - dtsxMudR
            outL = outL + dtsxLowL * 0.12f - dtsxMudL * 0.05f + airL * 0.05f
            outR = outR + dtsxLowR * 0.12f - dtsxMudR * 0.05f + airR * 0.05f

            // 5) Soft peak limiter (-1 dB ceiling) for a calmer level.
            val ceiling = 0.891f
            fun softLimit(x: Float): Float {
                val ax = kotlin.math.abs(x)
                return if (ax <= ceiling) x else (ceiling + (1f - ceiling) * kotlin.math.tanh((ax - ceiling) / (1f - ceiling))) * kotlin.math.sign(x)
            }
            outL = softLimit(outL)
            outR = softLimit(outR)

            i0 = (i0 + 1) % dL.size; i1 = (i1 + 1) % dL.size; i2 = (i2 + 1) % dL.size; i3 = (i3 + 1) % dL.size; i4 = (i4 + 1) % dL.size
            e1 = (e1 + 1) % eL.size; e2 = (e2 + 1) % eL.size; e3 = (e3 + 1) % eL.size
            return outL to outR
        }
        // Width/depth. Atmos: wider instruments but vocals (mid) remain clear/front.
        val sideGain = when { sony360 -> 1.80f; cinema -> 3.60f; surround -> 1.85f; atmos -> 2.05f; else -> 1.25f }
        val midGain = when { sony360 -> 0.96f; cinema -> 0.88f; surround -> 0.98f; atmos -> 1.02f; else -> 0.98f }
        val wL = mid * midGain + side * sideGain
        val wR = mid * midGain - side * sideGain

        // All-pass diffusion for depth/layering without obvious echo.
        val c1 = 0.18f; val c2 = -0.14f; val c3 = 0.10f
        val y1L = c1 * wL + ap1L; ap1L = wL - c1 * y1L
        val y1R = c1 * wR + ap1R; ap1R = wR - c1 * y1R
        val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
        val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
        val y3L = c3 * y2L + ap3L; ap3L = y2L - c3 * y3L
        val y3R = c3 * y2R + ap3R; ap3R = y2R - c3 * y3R
        val diffMix = when { sony360 -> 0.30f; cinema -> 0.72f; surround -> 0.34f; atmos -> 0.26f; else -> 0.18f }
        val dffL = wL * (1f - diffMix) + y3L * diffMix
        val dffR = wR * (1f - diffMix) + y3R * diffMix

        // Gentle micro-delays for 3D depth (very low level to keep HQ).
        dL[i0] = dffL; dR[i0] = dffR
        fun tap(buf: FloatArray, idx: Int) = buf[idx]
        val dl1 = tap(dL, i1); val dr1 = tap(dR, i1)
        val dl2 = tap(dL, i2); val dr2 = tap(dR, i2)
        val dl3 = tap(dL, i3); val dr3 = tap(dR, i3)
        val dl4 = tap(dL, i4); val dr4 = tap(dR, i4)

        val early = when { sony360 -> 0.12f; cinema -> 0.34f; surround -> 0.10f; atmos -> 0.08f; else -> 0.05f }
        val cross = when { sony360 -> 0.10f; cinema -> 0.28f; surround -> 0.07f; atmos -> 0.05f; else -> 0.03f }
        var earlyL = dl1 * early + dl3 * (early * 0.7f) + dr2 * cross + dr4 * (cross * 0.8f)
        var earlyR = dr1 * early + dr3 * (early * 0.7f) + dl2 * cross + dl4 * (cross * 0.8f)
        if (cinema) {
            // 4DX: place different delay taps at distinct  - angles -  around the head.
            // Left/front, right/front, left/rear, right/rear, far-left, far-right.
            val frontL = dl1 * 0.18f + dr2 * 0.05f
            val frontR = dr1 * 0.18f + dl2 * 0.05f
            val rearL  = dr3 * 0.22f + dl4 * 0.10f
            val rearR  = dl3 * 0.22f + dr4 * 0.10f
            val sideL  = dl2 * 0.16f + dr4 * 0.12f
            val sideR  = dr2 * 0.16f + dl4 * 0.12f
            earlyL = frontL + rearL + sideL
            earlyR = frontR + rearR + sideR
        } else if (sony360) {
            // 360 Reality Audio: spherical bubble ÃƒÆ’Â¢ÃƒÂ¢Ã¢â‚¬Å¡Â¬ÃƒÂ¢Ã¢â€šÂ¬Â objects around, above, and below.
            // Front objects stay clear; side/rear get wider delays;  - height -  is a
            // diffuse airy layer from decorrelated taps.
            val frontL = dffL * 0.18f + dl1 * 0.10f + dr2 * 0.04f
            val frontR = dffR * 0.18f + dr1 * 0.10f + dl2 * 0.04f
            val sideL  = dl2 * 0.18f + dr3 * 0.12f
            val sideR  = dr2 * 0.18f + dl3 * 0.12f
            val rearL  = dr4 * 0.20f + dl3 * 0.08f
            val rearR  = dl4 * 0.20f + dr3 * 0.08f
            val heightL = (dl3 - dr4) * 0.10f + (dr2 * 0.06f)
            val heightR = (dr3 - dl4) * 0.10f + (dl2 * 0.06f)
            earlyL = frontL + sideL + rearL + heightL
            earlyR = frontR + sideR + rearR + heightR
        } else if (atmos) {
            // Premium Dolby Atmos dome: vocals/front anchored, instruments around/behind.
            val frontL = dffL * 0.22f + dl1 * 0.04f
            val frontR = dffR * 0.22f + dr1 * 0.04f
            val sideL  = dl2 * 0.14f + side * 0.10f
            val sideR  = dr2 * 0.14f - side * 0.10f
            val rearL  = dr3 * 0.11f + dl4 * 0.05f
            val rearR  = dl3 * 0.11f + dr4 * 0.05f
            val heightL = (dl2 - dr3) * 0.06f
            val heightR = (dr2 - dl3) * 0.06f
            earlyL = frontL + sideL + rearL + heightL
            earlyR = frontR + sideR + rearR + heightR
        }

        // Soft ambience tail (diffuse, low) for  - in the song -  depth.
        eL[e1] = dffL * (if (cinema) 0.14f else 0.08f) + eR[e3] * 0.04f
        eR[e1] = dffR * (if (cinema) 0.14f else 0.08f) + eL[e3] * 0.04f
        val tail = when { sony360 -> 0.12f; cinema -> 0.34f; surround -> 0.12f; atmos -> 0.06f; else -> 0.05f }
        val tailL = eL[e2] * tail + eR[e3] * (tail * 0.45f)
        val tailR = eR[e2] * tail + eL[e3] * (tail * 0.45f)

        i0 = (i0 + 1) % dL.size; i1 = (i1 + 1) % dL.size; i2 = (i2 + 1) % dL.size; i3 = (i3 + 1) % dL.size; i4 = (i4 + 1) % dL.size
        e1 = (e1 + 1) % eL.size; e2 = (e2 + 1) % eL.size; e3 = (e3 + 1) % eL.size

        // Preserve clarity: keep dry signal dominant, add subtle air.
        val airL = dffL - airLpL; airLpL += 0.16f * (dffL - airLpL)
        val airR = dffR - airLpR; airLpR += 0.16f * (dffR - airLpR)
        val airGain = when { sony360 -> 0.025f; cinema -> 0.08f; surround -> 0.035f; atmos -> 0.025f; else -> 0.015f }

        val dry = when { sony360 -> 0.88f; cinema -> 0.62f; surround -> 0.92f; atmos -> 0.94f; else -> 0.97f }
        val bassGain = when { sony360 -> 0.99f; cinema -> 0.92f; else -> 0.96f }
        val masterGain = 0.78f
        var outL = (bass * bassGain + dffL * dry + earlyL + tailL + airL * airGain) * masterGain
        var outR = (bass * bassGain + dffR * dry + earlyR + tailR + airR * airGain) * masterGain

        if (atmos) {
            // Soft warmth/saturation for premium richness (no harsh clipping).
            outL = kotlin.math.tanh(outL * 1.05f)
            outR = kotlin.math.tanh(outR * 1.05f)
        }

        val peak = max(abs(outL), abs(outR))
        val g = if (peak > 0.985f) 0.985f / peak else 1.0f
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
        dL.fill(0f); dR.fill(0f); eL.fill(0f); eR.fill(0f)
        resetState(); resetIndices(); limiter.reset()
    }

    override fun onReset() {
        dL = FloatArray(0); dR = FloatArray(0); eL = FloatArray(0); eR = FloatArray(0)
        resetState(); i0=0;i1=0;i2=0;i3=0;i4=0;e1=0;e2=0;e3=0
        channelCount = 0; sampleRate = 0; limiter.reset()
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val frameCount = inputBuffer.remaining() / BYTES_PER_FRAME
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * BYTES_PER_FRAME)
        if (!enabled) { outputBuffer.put(inputBuffer); outputBuffer.flip(); return }
        inputBuffer.order(ByteOrder.nativeOrder()); outputBuffer.order(ByteOrder.nativeOrder())
        if (dL.isEmpty() || eL.isEmpty()) { outputBuffer.put(inputBuffer); outputBuffer.flip(); return }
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

    private companion object { const val BYTES_PER_FRAME = 4 }
}




