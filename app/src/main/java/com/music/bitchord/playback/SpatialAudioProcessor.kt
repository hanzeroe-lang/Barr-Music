package com.music.bitchord.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.PcmBoundary
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The mode Auto-Spatial most recently settled on, published from the audio
 * thread as a plain volatile int so PlaybackService can mirror it into
 * AppSettings without the processor touching Android state.
 */
object AutoSpatialStatus {
    @Volatile var resolvedMode: Int = 0
        private set
    @Volatile var reasonCode: Int = 0
        private set
    @Volatile var width: Float = 0f
        private set
    @Volatile var low: Float = 0f
        private set
    @Volatile var high: Float = 0f
        private set
    @Volatile var rms: Float = 0f
        private set

    fun publish(mode: Int) {
        if (resolvedMode != mode) resolvedMode = mode
    }

    fun publishReason(reason: Int) {
        if (reasonCode != reason) reasonCode = reason
    }

    fun publishAnalysis(sideRatio: Float, lowRatio: Float, highRatio: Float, level: Float) {
        width = sideRatio
        low = lowRatio
        high = highRatio
        rms = level
    }

    fun clear() {
        resolvedMode = 0
        reasonCode = 0
        width = 0f
        low = 0f
        high = 0f
        rms = 0f
    }
}

/**
 * Real-time spatial audio (beta).
 * 1 = Dolby Atmos (dedicated enveloping renderer)
 * 2 = BarrMusic Surround-Sound (Apple-like depth: clean, layered, no direction gimmicks)
 * 3 = Cinema 4DX
 * 5 = DTS:X
 * 6 = RTS: 3D (flagship 3D dome engine)
 * 7 = PDS: HD (RTS: 3D engine, always auto-rotating, louder + bass/richness)
 * 8 = Auto-Spatial (analyses the song and output, crossfades between 1/2/3/5/6/7)
 */
@UnstableApi
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var mode: Int = 0
        set(value) {
            val previous = field
            field = value
            // Entering Auto-Spatial starts a fresh analysis session so an
            // earlier manual listen, or a previous Auto session, cannot leave
            // stale renderer state behind.
            if (value == 8 && previous != 8) autoRestart = true
        }
    @Volatile private var autoRestart: Boolean = false
    @Volatile var direction: Int = 0
    @Volatile var motion: Boolean = true
    @Volatile var dtsxWidth: Int = 65
    @Volatile var dtsxBassPunch: Boolean = true
    @Volatile var spatialX: Float = 0f
    @Volatile var spatialY: Float = 0f
    /** BARRX: PRO distance: 0 = close/in-head, 1 = far/room. */
    @Volatile var spatialDistance: Float = 0.45f
    /** RTS: 3D slow auto-orbit + organic wander around the head. */
    @Volatile var autoMotion: Boolean = false
    /** RTS: 3D auto-orbit radius: 0.20 = near centre (more bleed), 1 = outer rim. */
    @Volatile var orbitRadius: Float = 0.95f
    /** Auto-Spatial: whether AirPods (for Spatial Audio) and any RTS output are connected. */
    @Volatile var autoAirPodsConnected: Boolean = false
    @Volatile var autoRtsOutputAvailable: Boolean = false
    /** 3D Mode Mix: 0 = dry/original, 1 = full 3D processing. */
    @Volatile var mix: Float = 1f
    /** Room preset blended into the dome/early reflections. */
    @Volatile var roomDistanceShift: Float = 0f
    @Volatile var roomReflectScale: Float = 1f
    @Volatile var roomTailScale: Float = 1f
    @Volatile var roomDamping: Float = 1f
    /** Crossfeed/comfort mode: softens hard pans and harsh highs. */
    @Volatile var comfortMode: Boolean = false
    /** Safe guard: tame bass boom and harsh highs. */
    @Volatile var safeGuard: Boolean = false
    /** Loudness-match bypass/compare by trimming processed level slightly. */
    @Volatile var loudnessMatch: Boolean = true
    /** A/B bypass (output dry signal) while keeping processor state ready. */
    @Volatile var bypass: Boolean = false
    /** Earprint per-band trims in dB (applied at the output stage). */
    @Volatile var earprintBassDb: Float = 0f
    @Volatile var earprintMidDb: Float = 0f
    @Volatile var earprintTrebleDb: Float = 0f
    /** Custom 3D mode parameters, 0..1 each. */
    @Volatile var customWidth: Float = 0.65f
    @Volatile var customDepth: Float = 0.50f
    @Volatile var customBass: Float = 0.50f
    @Volatile var customAir: Float = 0.50f
    @Volatile var customVocal: Float = 0.35f
    @Volatile var customMotion: Boolean = true

    // Auto-Spatial runs a current and an incoming child renderer and
    // crossfades between them on a mode change, so switching never clicks.
    private var autoActive: SpatialAudioProcessor? = null
    private var autoIncoming: SpatialAudioProcessor? = null
    private var autoStandby: SpatialAudioProcessor? = null
    private var autoCurrentMode: Int = 0
    private var autoPendingMode: Int = 0
    private var autoFadePos: Int = 0
    private var autoFadeLen: Int = 1
    // Lightweight real-time feature window: stereo width, bass weight, air.
    private var autoLowA: Float = 0.02f
    private var autoHighA: Float = 0.4f
    private var autoLowL: Float = 0f
    private var autoLowR: Float = 0f
    private var autoHighLpL: Float = 0f
    private var autoHighLpR: Float = 0f
    private var autoMidE: Double = 0.0
    private var autoSideE: Double = 0.0
    private var autoLowE: Double = 0.0
    private var autoHighE: Double = 0.0
    private var autoTotalE: Double = 0.0
    private var autoWindowFrames: Int = 0
    private var autoWindowTarget: Int = 1
    private var autoFrames: Long = 0L
    private var autoStableTarget: Int = 0
    private var autoStableCount: Int = 0
    private var autoHasEvaluated: Boolean = false
    private var autoLastSwitchFrame: Long = Long.MIN_VALUE / 4
    private var autoCurrentReason: Int = 0
    private var autoPendingReason: Int = 0

    // Output-stage post FX state: mix, comfort crossfeed and Earprint filters.
    private var mixSm: Float = 1f
    private var comfortCfL: Float = 0f; private var comfortCfR: Float = 0f
    private var comfortLpL: Float = 0f; private var comfortLpR: Float = 0f
    private var earLowL: Float = 0f; private var earLowR: Float = 0f
    private var earHighLpL: Float = 0f; private var earHighLpR: Float = 0f
    private var earHighL: Float = 0f; private var earHighR: Float = 0f
    private var mixDryL: Float = 0f; private var mixDryR: Float = 0f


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

    // Dolby Atmos: wide side field, height cloud, diffuse tail, clarity.
    private var atSide1 = 0f; private var atSide2 = 0f
    private var atAp1L = 0f; private var atAp1R = 0f
    private var atAp2L = 0f; private var atAp2R = 0f
    private var atAp3L = 0f; private var atAp3R = 0f
    private var atReflLpL = 0f; private var atReflLpR = 0f
    private var atReflHpL = 0f; private var atReflHpR = 0f
    private var atTailLpL = 0f; private var atTailLpR = 0f
    private var atAirLpL = 0f; private var atAirLpR = 0f
    private var atMudL = 0f; private var atMudR = 0f

    // BARRX: PRO state: dome reflections, diffuse tail, head model, motion.
    private var bxSide1 = 0f; private var bxSide2 = 0f
    private var bxReflLpL = 0f; private var bxReflLpR = 0f
    private var bxReflHpL = 0f; private var bxReflHpR = 0f
    private var bxTailLpL = 0f; private var bxTailLpR = 0f
    private var bxShadowL = 0f; private var bxShadowR = 0f
    private var bxMudL = 0f; private var bxMudR = 0f
    private var bxAirLpL = 0f; private var bxAirLpR = 0f
    private var bxRearLpL = 0f; private var bxRearLpR = 0f
    private var bxLimGain = 1f
    private var itdL = FloatArray(0); private var itdR = FloatArray(0)
    private var itdW = 0
    private var motionSec = 0f

    private val limiter = PeakLimiter()

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        limiter.configure(sampleRate)
        autoLowA = if (sampleRate > 0) {
            1f - exp((-2.0 * PI * 180.0 / sampleRate).toFloat())
        } else 0.02f
        autoHighA = if (sampleRate > 0) {
            1f - exp((-2.0 * PI * 3500.0 / sampleRate).toFloat())
        } else 0.4f
        resetAuto()
        resetPostFx()
        if (channelCount != 2 || sampleRate <= 0) {
            dL = FloatArray(0); dR = FloatArray(0); eL = FloatArray(0); eR = FloatArray(0)
            itdL = FloatArray(0); itdR = FloatArray(0)
            resetState(); return
        }
        fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceAtLeast(1)
        val maxD = ms(48f)
        if (dL.size != maxD) { dL = FloatArray(maxD); dR = FloatArray(maxD) }
        val maxE = ms(120f)
        if (eL.size != maxE) { eL = FloatArray(maxE); eR = FloatArray(maxE) }
        val itdLen = (sampleRate * 0.0012f).roundToInt().coerceAtLeast(64)
        if (itdL.size != itdLen) { itdL = FloatArray(itdLen); itdR = FloatArray(itdLen) }
        resetIndices(); onFlush()
    }

    private fun resetState() {
        lpBL = 0f; lpBR = 0f
        ap1L = 0f; ap1R = 0f; ap2L = 0f; ap2R = 0f; ap3L = 0f; ap3R = 0f
        airLpL = 0f; airLpR = 0f
        sideHpL = 0f; sideHpR = 0f
        dtsxLowL = 0f; dtsxLowR = 0f; dtsxMudL = 0f; dtsxMudR = 0f
        dtsxAirL = 0f; dtsxAirR = 0f; dtsxCrossL = 0f; dtsxCrossR = 0f
        atSide1 = 0f; atSide2 = 0f
        atAp1L = 0f; atAp1R = 0f; atAp2L = 0f; atAp2R = 0f; atAp3L = 0f; atAp3R = 0f
        atReflLpL = 0f; atReflLpR = 0f; atReflHpL = 0f; atReflHpR = 0f
        atTailLpL = 0f; atTailLpR = 0f; atAirLpL = 0f; atAirLpR = 0f
        atMudL = 0f; atMudR = 0f
        bxSide1 = 0f; bxSide2 = 0f
        bxReflLpL = 0f; bxReflLpR = 0f; bxReflHpL = 0f; bxReflHpR = 0f
        bxTailLpL = 0f; bxTailLpR = 0f
        bxShadowL = 0f; bxShadowR = 0f
        bxMudL = 0f; bxMudR = 0f; bxAirLpL = 0f; bxAirLpR = 0f
        bxRearLpL = 0f; bxRearLpR = 0f
        bxLimGain = 1f
        motionSec = 0f
    }

    private fun resetIndices() {
        i0 = 0
        itdW = 0
        if (dL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, dL.size - 1)
            i1 = ms(7f); i2 = ms(13f); i3 = ms(21f); i4 = ms(34f)
        } else { i1 = 0; i2 = 0; i3 = 0; i4 = 0 }
        if (eL.isNotEmpty() && sampleRate > 0) {
            fun ms(m: Float) = (sampleRate * m / 1000f).roundToInt().coerceIn(1, eL.size - 1)
            e1 = ms(29f); e2 = ms(53f); e3 = ms(97f)
        } else { e1 = 0; e2 = 0; e3 = 0 }
    }

    private fun resetAutoAnalysis() {
        autoLowL = 0f; autoLowR = 0f
        autoHighLpL = 0f; autoHighLpR = 0f
        autoMidE = 0.0; autoSideE = 0.0; autoLowE = 0.0; autoHighE = 0.0; autoTotalE = 0.0
        autoWindowFrames = 0
        autoWindowTarget = (sampleRate * 0.75f).toInt().coerceAtLeast(1)
        autoFrames = 0L
        autoStableTarget = 0
        autoStableCount = 0
        autoHasEvaluated = false
        autoLastSwitchFrame = Long.MIN_VALUE / 4
    }

    private fun resetAuto() {
        autoActive = null
        autoIncoming = null
        autoStandby = null
        autoCurrentMode = 0
        autoPendingMode = 0
        autoCurrentReason = 0
        autoPendingReason = 0
        autoFadePos = 0
        resetAutoAnalysis()
    }

    private fun resetPostFx() {
        mixSm = mix.coerceIn(0f, 1f)
        comfortCfL = 0f; comfortCfR = 0f
        comfortLpL = 0f; comfortLpR = 0f
        earLowL = 0f; earLowR = 0f
        earHighLpL = 0f; earHighLpR = 0f
        earHighL = 0f; earHighR = 0f
        mixDryL = 0f; mixDryR = 0f
    }

    private fun resetAutoChild(child: SpatialAudioProcessor) {
        child.dL.fill(0f); child.dR.fill(0f); child.eL.fill(0f); child.eR.fill(0f)
        child.itdL.fill(0f); child.itdR.fill(0f)
        child.resetState(); child.resetIndices(); child.limiter.reset()
    }

    private fun copyAutoParams(child: SpatialAudioProcessor) {
        child.enabled = true
        child.direction = direction
        child.motion = motion
        child.dtsxWidth = dtsxWidth
        child.dtsxBassPunch = dtsxBassPunch
        child.spatialX = spatialX
        child.spatialY = spatialY
        child.spatialDistance = spatialDistance
        child.autoMotion = autoMotion
        child.orbitRadius = orbitRadius
        child.mix = 1f
        child.roomDistanceShift = roomDistanceShift
        child.roomReflectScale = roomReflectScale
        child.roomTailScale = roomTailScale
        child.roomDamping = roomDamping
        child.customWidth = customWidth
        child.customDepth = customDepth
        child.customBass = customBass
        child.customAir = customAir
        child.customVocal = customVocal
        child.customMotion = customMotion
    }

    private fun newAutoChild(autoMode: Int): SpatialAudioProcessor {
        val child = SpatialAudioProcessor()
        child.configure(sampleRate, channelCount)
        child.mode = autoMode
        copyAutoParams(child)
        return child
    }

    private fun defaultAutoMode(): Int = when {
        autoAirPodsConnected -> 2 // Spatial Audio: AirPods' own model
        autoRtsOutputAvailable -> 6 // RTS: 3D: any headphones or earbuds
        else -> 7 // PDS: HD works on any device
    }

    private fun prepareAutoBlock() {
        if (mode != 8) return
        if (autoRestart) {
            autoRestart = false
            resetAuto()
        }
        // Re-publish the active pick if the status was cleared while the
        // audio thread kept the same mode (for example after a UI toggle).
        if (autoCurrentMode != 0 && AutoSpatialStatus.resolvedMode == 0) {
            AutoSpatialStatus.publish(autoCurrentMode)
        }
        autoActive?.let(::copyAutoParams)
        autoIncoming?.let(::copyAutoParams)
    }

    private fun analyzeAutoInput(left: Float, right: Float) {
        val mid = (left + right) * 0.5f
        val side = (left - right) * 0.5f
        autoLowL += autoLowA * (left - autoLowL)
        autoLowR += autoLowA * (right - autoLowR)
        val low = (autoLowL + autoLowR) * 0.5f
        autoHighLpL += autoHighA * (left - autoHighLpL)
        autoHighLpR += autoHighA * (right - autoHighLpR)
        val hiL = left - autoHighLpL
        val hiR = right - autoHighLpR
        autoMidE += (mid * mid).toDouble()
        autoSideE += (side * side).toDouble()
        autoLowE += (low * low).toDouble()
        autoHighE += ((hiL * hiL + hiR * hiR) * 0.5f).toDouble()
        autoTotalE += ((left * left + right * right) * 0.5f).toDouble()
        autoWindowFrames++
    }

    private data class AutoMetrics(
        val rms: Float,
        val sideRatio: Float,
        val lowRatio: Float,
        val highRatio: Float,
    )

    private fun consumeAutoMetrics(): AutoMetrics? {
        val frames = autoWindowFrames
        val total = autoTotalE / frames
        val mid = autoMidE / frames
        val side = autoSideE / frames
        val low = autoLowE / frames
        val high = autoHighE / frames
        autoMidE = 0.0; autoSideE = 0.0; autoLowE = 0.0; autoHighE = 0.0; autoTotalE = 0.0
        autoWindowFrames = 0
        // Silence or near-silence says nothing about the song; leave the
        // current choice alone and wait for the next musical window.
        if (total < 1e-7) return null
        return AutoMetrics(
            rms = sqrt(total).toFloat(),
            sideRatio = sqrt(side / max(mid, 1e-9)).toFloat(),
            lowRatio = sqrt(low / max(total, 1e-9)).toFloat(),
            highRatio = sqrt(high / max(total, 1e-9)).toFloat(),
        )
    }

    /** Lightweight feature publish for the soundstage orb when not in Auto-Spatial. */
    private fun updateVisualAnalysis() {
        if (mode == 8) return
        if (autoWindowFrames < autoWindowTarget) return
        val m = consumeAutoMetrics() ?: return
        AutoSpatialStatus.publishAnalysis(m.sideRatio, m.lowRatio, m.highRatio, m.rms)
    }

    private fun maybeEvaluateAuto() {
        if (autoWindowFrames < autoWindowTarget) return
        val m = consumeAutoMetrics() ?: return
        val rms = m.rms
        val sideRatio = m.sideRatio
        val lowRatio = m.lowRatio
        val highRatio = m.highRatio
        AutoSpatialStatus.publishAnalysis(sideRatio, lowRatio, highRatio, rms)
        val decision = pickAutoDecision(sideRatio, lowRatio, highRatio, rms)
        val target = decision.first
        val reason = decision.second

        if (!autoHasEvaluated) {
            autoHasEvaluated = true
            autoStableTarget = target
            autoStableCount = 1
            if (target != autoCurrentMode && autoIncoming == null) {
                beginAutoSwitch(target, reason)
                autoLastSwitchFrame = autoFrames
            }
            return
        }
        if (target == autoStableTarget) {
            autoStableCount++
        } else {
            autoStableTarget = target
            autoStableCount = 1
        }
        val minFramesBetweenSwitches = sampleRate.toLong() * 3L
        if (autoStableCount >= 2 && target != autoCurrentMode &&
            autoIncoming == null && autoFrames - autoLastSwitchFrame >= minFramesBetweenSwitches
        ) {
            beginAutoSwitch(target, reason)
            autoLastSwitchFrame = autoFrames
        }
    }

    /**
     * Chooses a mode from the measured musical character and the connected
     * output: dense bassy tracks go to PDS: HD's soft low end, wide/cinematic
     * tracks to RTS: 3D or Cinema 4DX, bright very wide tracks to DTS:X, and
     * centred/vocal recordings to Spatial Audio on AirPods or Atmos elsewhere.
     * Returns the mode plus a human-readable reason code for the history card.
     */
    private fun pickAutoDecision(
        sideRatio: Float,
        lowRatio: Float,
        highRatio: Float,
        rms: Float,
    ): Pair<Int, Int> {
        val wide = sideRatio >= 0.48f
        val veryWide = sideRatio >= 0.78f
        val bassHeavy = lowRatio >= 0.46f || (rms >= 0.30f && lowRatio >= 0.36f)
        val vocalCentered = sideRatio <= 0.30f
        return when {
            vocalCentered -> when {
                autoAirPodsConnected -> 2 to 1
                bassHeavy -> 7 to 3
                else -> 1 to 2
            }
            veryWide -> when {
                autoAirPodsConnected || autoRtsOutputAvailable -> 6 to 4
                highRatio >= 0.28f -> 5 to 9
                else -> 3 to 4
            }
            bassHeavy -> 7 to 5
            wide -> when {
                autoAirPodsConnected || autoRtsOutputAvailable -> 6 to 6
                highRatio >= 0.30f -> 5 to 9
                else -> 3 to 6
            }
            autoAirPodsConnected -> 2 to 7
            autoRtsOutputAvailable -> 6 to 8
            else -> 7 to 0
        }
    }

    private fun beginAutoSwitch(targetMode: Int, reason: Int = 0) {
        if (autoIncoming != null || targetMode == autoCurrentMode) return
        val recycled = autoStandby
        autoStandby = null
        val child = recycled ?: newAutoChild(targetMode)
        child.mode = targetMode
        resetAutoChild(child)
        copyAutoParams(child)
        autoIncoming = child
        autoPendingMode = targetMode
        autoPendingReason = reason
        autoFadePos = 0
        autoFadeLen = (sampleRate * 0.60f).toInt().coerceAtLeast(1)
    }

    private fun defaultAutoReason(mode: Int): Int = when (mode) {
        2 -> 7
        6 -> 8
        else -> 0
    }

    private fun processAutoSample(left: Float, right: Float): Pair<Float, Float> {
        analyzeAutoInput(left, right)
        autoFrames++
        if (autoActive == null) {
            val initial = defaultAutoMode()
            autoActive = newAutoChild(initial)
            autoCurrentMode = initial
            autoCurrentReason = defaultAutoReason(initial)
            autoPendingMode = initial
            autoPendingReason = autoCurrentReason
            AutoSpatialStatus.publish(initial)
            AutoSpatialStatus.publishReason(autoCurrentReason)
        }
        maybeEvaluateAuto()
        val active = autoActive ?: return left to right
        val incoming = autoIncoming
        if (incoming != null) {
            val a = active.processSample(left, right)
            val b = incoming.processSample(left, right)
            autoFadePos++
            val t = (autoFadePos.toFloat() / autoFadeLen).coerceIn(0f, 1f)
            val s = t * t * (3f - 2f * t)
            val outL = a.first + (b.first - a.first) * s
            val outR = a.second + (b.second - a.second) * s
            if (autoFadePos >= autoFadeLen) {
                autoActive = incoming
                autoIncoming = null
                autoStandby = active
                autoCurrentMode = autoPendingMode
                autoCurrentReason = autoPendingReason
                AutoSpatialStatus.publish(autoCurrentMode)
                AutoSpatialStatus.publishReason(autoCurrentReason)
            }
            return outL to outR
        }
        return active.processSample(left, right)
    }

    private fun dbToLin(db: Float): Float =
        Math.pow(10.0, db / 20.0).toFloat()

    /**
     * Output stage shared by every mode: 3D Mode Mix (dry/wet), Comfort
     * crossfeed, and Earprint per-band trims. Runs once at the parent
     * processor, never inside Auto-Spatial children, so effects cannot stack.
     */
    private fun postProcess(dryL: Float, dryR: Float, wetL: Float, wetR: Float): Pair<Float, Float> {
        val targetMix = if (bypass) 0f else mix.coerceIn(0f, 1f)
        mixSm += 0.004f * (targetMix - mixSm)
        if (mixSm < 0.0005f) mixSm = 0f
        var l = dryL + (wetL - dryL) * mixSm
        var r = dryR + (wetR - dryR) * mixSm
        if (bypass) {
            if (loudnessMatch) {
                val g = 0.92f
                l = dryL * g; r = dryR * g
            } else {
                l = dryL; r = dryR
            }
            if (!l.isFinite() || !r.isFinite()) return dryL to dryR
            val peak = max(abs(l), abs(r))
            if (peak > 0.98f) { val g = 0.98f / peak; return (l * g) to (r * g) }
            return l to r
        }
        if (safeGuard) {
            val lowL = l * 0.25f + earLowL * 0.75f
            val lowR = r * 0.25f + earLowR * 0.75f
            l -= lowL * 0.06f; r -= lowR * 0.06f
        }
        if (comfortMode) {
            // Gentle crossfeed + softened top + narrower hard pans so older or
            // harshly panned recordings stay comfortable over long sessions.
            comfortCfL += 0.16f * (r - comfortCfL)
            comfortCfR += 0.16f * (l - comfortCfR)
            var cl = l * 0.80f + comfortCfL * 0.20f
            var cr = r * 0.80f + comfortCfR * 0.20f
            comfortLpL += 0.30f * (cl - comfortLpL)
            comfortLpR += 0.30f * (cr - comfortLpR)
            cl = comfortLpL + (cl - comfortLpL) * 0.74f
            cr = comfortLpR + (cr - comfortLpR) * 0.74f
            val m = (cl + cr) * 0.5f
            val s = (cl - cr) * 0.5f * 0.84f
            l = m + s
            r = m - s
        }
        val bassDb = earprintBassDb
        val midDb = earprintMidDb
        val trebleDb = earprintTrebleDb
        if (bassDb != 0f || midDb != 0f || trebleDb != 0f) {
            earLowL += 0.025f * (l - earLowL); earLowR += 0.025f * (r - earLowR)
            earHighLpL += 0.25f * (l - earHighLpL); earHighLpR += 0.25f * (r - earHighLpR)
            earHighL = l - earHighLpL; earHighR = r - earHighLpR
            val lowL = earLowL; val lowR = earLowR
            val midL = l - lowL - earHighL; val midR = r - lowR - earHighR
            val gB = dbToLin(bassDb) - 1f
            val gM = dbToLin(midDb) - 1f
            val gT = dbToLin(trebleDb) - 1f
            l += lowL * gB + midL * gM + earHighL * gT
            r += lowR * gB + midR * gM + earHighR * gT
        }
        if (!l.isFinite() || !r.isFinite()) return dryL to dryR
        val peak = max(abs(l), abs(r))
        if (peak > 0.98f) {
            val g = 0.98f / peak
            return (l * g) to (r * g)
        }
        return l to r
    }

    fun process(block: AudioBlock) {
        if (!enabled || block.frameCount == 0 || block.channelCount != 2) return
        if (dL.isEmpty() || eL.isEmpty()) return
        if (mode == 8) prepareAutoBlock()
        val n = block.frameCount * 2
        var i = 0
        while (i < n) {
            val l = block.samples[i]
            val r = block.samples[i + 1]
            val out = processSample(l, r)
            if (mode != 8) {
                analyzeAutoInput(l, r)
                updateVisualAnalysis()
            }
            val post = postProcess(l, r, out.first, out.second)
            block.samples[i] = post.first
            block.samples[i + 1] = post.second
            i += 2
        }
    }

    private fun processSample(left: Float, right: Float): Pair<Float, Float> {
        if (!left.isFinite() || !right.isFinite()) return 0f to 0f
        if (mode == 8) return processAutoSample(left, right)
        val atmos = mode == 1
        val surround = mode == 2
        val cinema = mode == 3
        val sony360 = mode == 4
        val dtsx = mode == 5
        val barrx = mode == 6
        val pds = mode == 7
        val custom = mode == 9

        // Keep bass tight/centered.
        val bassA = 0.06f
        lpBL += bassA * (left - lpBL); lpBR += bassA * (right - lpBR)
        val bass = (lpBL + lpBR) * 0.5f
        val mL = left - lpBL
        val mR = right - lpBR

        val mid = (mL + mR) * 0.5f
        val side = (mL - mR) * 0.5f

        if (atmos) {
            // Dedicated Dolby Atmos headphone renderer: clear centred vocal
            // anchor, wide enveloping side field, overhead/height cloud,
            // cross-fed diffuse dome tail, mono bass and airy clarity.
            val inL = mL * 0.90f
            val inR = mR * 0.90f
            val monoSig = (inL + inR) * 0.5f
            val sideSig = (inL - inR) * 0.5f

            // 1) Wide side field, high-passed so bass stays anchored/centred.
            atSide1 += 0.045f * (sideSig - atSide1)
            val shp1 = sideSig - atSide1
            atSide2 += 0.038f * (shp1 - atSide2)
            val sideClean = shp1 - atSide2
            val wL = monoSig * 1.04f + sideClean * 2.10f
            val wR = monoSig * 1.04f - sideClean * 2.10f

            // 2) All-pass diffusion spreads point sources around the head
            //    without adding echo.
            val c1 = 0.30f; val c2 = -0.24f; val c3 = 0.16f
            val y1L = c1 * wL + atAp1L; atAp1L = wL - c1 * y1L
            val y1R = c1 * wR + atAp1R; atAp1R = wR - c1 * y1R
            val y2L = c2 * y1L + atAp2L; atAp2L = y1L - c2 * y2L
            val y2R = c2 * y1R + atAp2R; atAp2R = y1R - c2 * y2R
            val y3L = c3 * y2L + atAp3L; atAp3L = y2L - c3 * y3L
            val y3R = c3 * y2R + atAp3R; atAp3R = y2R - c3 * y3R
            val dffL = wL * 0.70f + y3L * 0.30f
            val dffR = wR * 0.70f + y3R * 0.30f

            // 3) Early reflection cloud: overhead, side and rear objects.
            dL[i0] = dffL; dR[i0] = dffR
            val dl1 = dL[i1]; val dr1 = dR[i1]
            val dl2 = dL[i2]; val dr2 = dR[i2]
            val dl3 = dL[i3]; val dr3 = dR[i3]
            val dl4 = dL[i4]; val dr4 = dR[i4]
            var earlyL = dffL * 0.20f + dl1 * 0.05f + dr2 * 0.15f + dl3 * 0.10f +
                dr4 * 0.13f + (dl2 - dr3) * 0.09f
            var earlyR = dffR * 0.20f + dr1 * 0.05f + dl2 * 0.15f + dr3 * 0.10f +
                dl4 * 0.13f + (dr2 - dl3) * 0.09f
            atReflLpL += 0.30f * (earlyL - atReflLpL); atReflLpR += 0.30f * (earlyR - atReflLpR)
            atReflHpL += 0.045f * (atReflLpL - atReflHpL); atReflHpR += 0.045f * (atReflLpR - atReflHpR)
            earlyL = atReflLpL - atReflHpL
            earlyR = atReflLpR - atReflHpR

            // 4) Lush cross-fed diffuse tail (3-stage FDN).
            eL[e1] = dffL * 0.32f + eR[e2] * 0.42f + eL[e3] * 0.20f
            eR[e1] = dffR * 0.32f + eL[e2] * 0.42f + eR[e3] * 0.20f
            var tailL = eL[e2] * 0.55f + eR[e3] * 0.35f + eL[e3] * 0.22f
            var tailR = eR[e2] * 0.55f + eL[e3] * 0.35f + eR[e3] * 0.22f
            atTailLpL += 0.22f * (tailL - atTailLpL); atTailLpR += 0.22f * (tailR - atTailLpR)
            tailL = atTailLpL; tailR = atTailLpR

            // 5) Mix: crisp dry anchor, enveloping early + tail, mono bass.
            var outL = dffL * 0.86f + earlyL * 0.78f + tailL * 0.48f + bass * 0.98f
            var outR = dffR * 0.86f + earlyR * 0.78f + tailR * 0.48f + bass * 0.98f

            // 6) Headphone clarity: trim low-mid mud, lift air/presence.
            atMudL += 0.045f * (outL - atMudL); atMudR += 0.045f * (outR - atMudR)
            atAirLpL += 0.30f * (outL - atAirLpL); atAirLpR += 0.30f * (outR - atAirLpR)
            val airL = outL - atAirLpL
            val airR = outR - atAirLpR
            outL = (outL - atMudL * 0.06f + airL * 0.08f) * 0.80f
            outR = (outR - atMudR * 0.06f + airR * 0.08f) * 0.80f

            // 7) Soft peak limiter for a clean, consistent level.
            val ceiling = 0.88f
            fun softLimit(v: Float): Float {
                val av = abs(v)
                return if (av <= ceiling) v else (ceiling + (1f - ceiling) * kotlin.math.tanh((av - ceiling) / (1f - ceiling))) * kotlin.math.sign(v)
            }
            outL = softLimit(outL)
            outR = softLimit(outR)

            i0 = (i0 + 1) % dL.size; i1 = (i1 + 1) % dL.size; i2 = (i2 + 1) % dL.size; i3 = (i3 + 1) % dL.size; i4 = (i4 + 1) % dL.size
            e1 = (e1 + 1) % eL.size; e2 = (e2 + 1) % eL.size; e3 = (e3 + 1) % eL.size
            return outL to outR
        }

        if (barrx || pds || custom) {
            // PDS: HD runs the same dome engine with a fixed always-on orbit
            // and its own loudness/bass/warmth tuning, so it needs no controls.
            // Custom 3D reuses the dome engine with listener-tuned width, depth,
            // bass, air, vocal focus and motion.
            val cw = customWidth.coerceIn(0f, 1f)
            val cd = customDepth.coerceIn(0f, 1f)
            val cb = customBass.coerceIn(0f, 1f)
            val ca = customAir.coerceIn(0f, 1f)
            val cv = customVocal.coerceIn(0f, 1f)
            val baseDist = when {
                custom -> 0.55f + 0.30f * cd
                pds -> 0.50f
                else -> spatialDistance.coerceIn(0f, 1f)
            }
            val dist = (baseDist + roomDistanceShift).coerceIn(0f, 1f)
            val userX = if (pds || custom) 0f else spatialX.coerceIn(-1f, 1f)
            val userY = if (pds || custom) 0f else spatialY.coerceIn(-1f, 1f)
            var x = userX
            var y = userY
            if (pds || autoMotion || (custom && customMotion)) {
                // Slow circular orbit around the dome (~16 s per lap). The
                // radius follows the listener's drag: near the rim for a tight
                // peripheral spin, or toward the centre for more bleed in both
                // ears. Never zero, so it keeps circling. PDS: HD always uses
                // this fixed orbit and ignores the manual direction controls.
                motionSec += 1f / sampleRate.coerceAtLeast(1)
                val t = motionSec
                val angle = t * 0.3927f + 0.10f * kotlin.math.sin(t * 0.37f + 0.8f) +
                    userX * 0.70f + userY * 0.35f
                val base = when {
                    pds -> 0.92f
                    custom -> 0.55f + 0.35f * cd
                    else -> orbitRadius.coerceIn(0.20f, 1f)
                }
                val radius = (base * (1f + 0.04f * kotlin.math.sin(t * 0.61f + 0.3f) +
                    0.015f * kotlin.math.sin(t * 1.43f))).coerceIn(0.15f, 1f)
                x = (radius * kotlin.math.cos(angle)).coerceIn(-1f, 1f)
                y = (radius * kotlin.math.sin(angle)).coerceIn(-1f, 1f)
            } else {
                motionSec = 0f
            }
            val front = ((y + 1f) * 0.5f).coerceIn(0f, 1f) // -1 back .. 1 front
            val rear = 1f - front
            val absX = abs(x)

            // 1) High-passed mid/side with a clean high-passed side field.
            //    Using mL/mR (bass already removed) keeps the bass from being
            //    counted twice and keeps the low end clean and centred.
            val inL = mL * 0.74f
            val inR = mR * 0.74f
            val monoSig = (inL + inR) * 0.5f
            val sideSig = (inL - inR) * 0.5f
            bxSide1 += 0.040f * (sideSig - bxSide1)
            val sideHp = sideSig - bxSide1
            bxSide2 += 0.040f * (sideHp - bxSide2)
            val sideClean = sideHp - bxSide2
            val width = if (custom) {
                (0.85f + 1.75f * cw + 0.25f * rear) * (1f - 0.35f * cv)
            } else {
                1.30f + 0.30f * dist + 0.20f * rear + 0.15f * absX
            }
            val midGain = if (custom) 0.94f + 0.06f * cv else 0.92f - 0.05f * dist
            val wL = monoSig * midGain + sideClean * width
            val wR = monoSig * midGain - sideClean * width

            // 2) All-pass diffusion layering the image into depth, no echo.
            val c1 = 0.30f; val c2 = -0.22f; val c3 = 0.14f
            val y1L = c1 * wL + ap1L; ap1L = wL - c1 * y1L
            val y1R = c1 * wR + ap1R; ap1R = wR - c1 * y1R
            val y2L = c2 * y1L + ap2L; ap2L = y1L - c2 * y2L
            val y2R = c2 * y1R + ap2R; ap2R = y1R - c2 * y2R
            val y3L = c3 * y2L + ap3L; ap3L = y2L - c3 * y3L
            val y3R = c3 * y2R + ap3R; ap3R = y2R - c3 * y3R
            val diffMix = 0.34f
            val dffL = wL * (1f - diffMix) + y3L * diffMix
            val dffR = wR * (1f - diffMix) + y3R * diffMix

            // 3) Dome early reflections: angle-spread, crossfed, gently damped.
            dL[i0] = dffL; dR[i0] = dffR
            val dl1 = dL[i1]; val dr1 = dR[i1]
            val dl2 = dL[i2]; val dr2 = dR[i2]
            val dl3 = dL[i3]; val dr3 = dR[i3]
            val dl4 = dL[i4]; val dr4 = dR[i4]
            val nearAmt = 1f - dist
            var reflL = dl1 * (0.09f + 0.03f * nearAmt) +
                dr2 * (0.07f + 0.03f * front) +
                dl3 * (0.06f + 0.05f * rear) +
                dr4 * (0.08f + 0.06f * rear)
            var reflR = dr1 * (0.09f + 0.03f * nearAmt) +
                dl2 * (0.07f + 0.03f * front) +
                dr3 * (0.06f + 0.05f * rear) +
                dl4 * (0.08f + 0.06f * rear)
            val spread = 0.94f + 0.16f * rear + 0.10f * absX
            reflL *= spread; reflR *= spread
            val reflLpA = ((0.30f - 0.10f * dist - 0.06f * rear) * roomDamping)
                .coerceIn(0.05f, 0.50f)
            bxReflLpL += reflLpA * (reflL - bxReflLpL); bxReflLpR += reflLpA * (reflR - bxReflLpR)
            reflL = bxReflLpL; reflR = bxReflLpR
            bxReflHpL += 0.050f * (reflL - bxReflHpL); bxReflHpR += 0.050f * (reflR - bxReflHpR)
            reflL -= bxReflHpL; reflR -= bxReflHpR

            // 4) Lush diffuse dome tail (crossfed FDN), darker with distance.
            eL[e1] = dffL * 0.24f + eL[e2] * 0.36f + eR[e3] * 0.12f
            eR[e1] = dffR * 0.24f + eR[e2] * 0.36f + eL[e3] * 0.12f
            val tailL = (eL[e2] * 0.52f + eR[e3] * 0.28f + eL[e3] * 0.20f) * roomTailScale
            val tailR = (eR[e2] * 0.52f + eL[e3] * 0.28f + eR[e3] * 0.20f) * roomTailScale
            val tailLpA = ((0.18f - 0.06f * dist) * roomDamping).coerceAtLeast(0.05f)
            bxTailLpL += tailLpA * (tailL - bxTailLpL); bxTailLpR += tailLpA * (tailR - bxTailLpR)

            // 5) Mix dry + reflections + tail. Close = tactile and in-head;
            //    far = recessed, wetter, roomier.
            val dryG = (if (pds) 0.80f else 0.86f) - 0.16f * dist
            val wetG = ((if (pds) 0.20f else 0.14f) + 0.40f * dist) * roomReflectScale
            val tailG = ((if (pds) 0.22f else 0.16f) + 0.44f * dist) * roomTailScale
            var outL = dffL * dryG + reflL * wetG + bxTailLpL * tailG
            var outR = dffR * dryG + reflR * wetG + bxTailLpR * tailG

            // Tight centered bass, added once at a controlled level. PDS: HD
            // carries a noticeably fuller, softer low end without driving the
            // mix into saturation.
            val bassG = when {
                custom -> 0.45f + 0.85f * cb
                pds -> 0.95f
                else -> 0.78f
            }
            outL += bass * bassG
            outR += bass * bassG

            // 6) Head model: interaural time + level difference, and a
            //    frequency-dependent head shadow on the far ear.
            if (itdL.isNotEmpty() && itdL.size == itdR.size) {
                itdL[itdW] = outL; itdR[itdW] = outR
                val maxItd = (sampleRate * 0.00062f).coerceIn(1f, (itdL.size - 3).toFloat())
                val itdSamples = maxItd * absX
                val size = itdL.size
                val delayL = if (x > 0f) itdSamples else 0f
                val delayR = if (x < 0f) itdSamples else 0f
                fun readFrac(buf: FloatArray, delay: Float): Float {
                    val di = delay.toInt()
                    val frac = delay - di
                    val a = ((itdW - di) % size + size) % size
                    val b = ((itdW - di - 1) % size + size) % size
                    return buf[a] * (1f - frac) + buf[b] * frac
                }
                var earL = readFrac(itdL, delayL)
                var earR = readFrac(itdR, delayR)
                val shadowLAmt = if (x > 0f) absX else 0f
                val shadowRAmt = if (x < 0f) absX else 0f
                val sCoefL = 1f - 0.82f * shadowLAmt
                val sCoefR = 1f - 0.80f * shadowRAmt
                bxShadowL += sCoefL * (earL - bxShadowL)
                bxShadowR += sCoefR * (earR - bxShadowR)
                earL = bxShadowL; earR = bxShadowR
                val pan = x * 0.36f
                val gainL = (1f - pan).coerceIn(0.45f, 1.45f)
                val gainR = (1f + pan).coerceIn(0.45f, 1.45f)
                outL = earL * gainL
                outR = earR * gainR
                itdW = (itdW + 1) % size
            }

            // 7) Front/back tone cue: the back of the dome is darker/warmer.
            val rearLpA = (0.22f - 0.05f * dist).coerceAtLeast(0.08f)
            bxRearLpL += rearLpA * (outL - bxRearLpL); bxRearLpR += rearLpA * (outR - bxRearLpR)
            val rearMix = 0.30f * rear
            outL = outL * (1f - rearMix) + bxRearLpL * rearMix
            outR = outR * (1f - rearMix) + bxRearLpR * rearMix

            // 8) Clarity: gentle crisp air, clean low-mids, softer top when far.
            bxMudL += 0.045f * (outL - bxMudL); bxMudR += 0.045f * (outR - bxMudR)
            bxAirLpL += 0.30f * (outL - bxAirLpL); bxAirLpR += 0.30f * (outR - bxAirLpR)
            val airL = outL - bxAirLpL
            val airR = outR - bxAirLpR
            val airAmt = if (custom) {
                0.03f + 0.16f * ca
            } else {
                (0.10f - 0.04f * dist) * (0.80f + 0.25f * front)
            }
            val mudCut = 0.05f + 0.03f * dist
            outL = outL - bxMudL * mudCut + airL * airAmt
            outR = outR - bxMudR * mudCut + airR * airAmt

            // 9) RTS: 3D runs 3 dB under the other modes for a softer, cleaner
            //    balance, then a smooth stereo-linked limiter catches any rare
            //    peaks with gain reduction instead of waveshaper crunch.
            //    PDS: HD is a touch louder than RTS: 3D, but the signal stays
            //    linear until a high knee; only rare peaks get gently rounded
            //    toward its ceiling. No waveshaping of the whole mix, so it
            //    stays smooth and soft instead of crackling at the ceiling.
            val master = when {
                pds -> 0.80f
                custom -> 0.74f
                else -> 0.708f
            }
            outL *= master
            outR *= master
            if (pds) {
                val knee = 0.76f
                val ceiling = 0.90f
                fun roundPeak(v: Float): Float {
                    val av = abs(v)
                    return if (av <= knee) v else {
                        val span = ceiling - knee
                        kotlin.math.sign(v) * (knee + span * kotlin.math.tanh((av - knee) / span))
                    }
                }
                outL = roundPeak(outL)
                outR = roundPeak(outR)
            } else {
                val ceiling = 0.90f
                val peak = max(abs(outL), abs(outR))
                val targetGain = if (peak > ceiling) ceiling / peak else 1f
                if (targetGain < bxLimGain) {
                    bxLimGain = targetGain
                } else {
                    bxLimGain += 0.0008f * (targetGain - bxLimGain)
                }
                outL *= bxLimGain
                outR *= bxLimGain
            }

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
        earlyL *= roomReflectScale
        earlyR *= roomReflectScale

        // Soft ambience tail (diffuse, low) for  - in the song -  depth.
        eL[e1] = dffL * (if (cinema) 0.14f else 0.08f) + eR[e3] * 0.04f
        eR[e1] = dffR * (if (cinema) 0.14f else 0.08f) + eL[e3] * 0.04f
        val tail = when { sony360 -> 0.12f; cinema -> 0.34f; surround -> 0.12f; atmos -> 0.06f; else -> 0.05f }
        val tailL = (eL[e2] * tail + eR[e3] * (tail * 0.45f)) * roomTailScale
        val tailR = (eR[e2] * tail + eL[e3] * (tail * 0.45f)) * roomTailScale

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
        itdL.fill(0f); itdR.fill(0f)
        resetState(); resetIndices(); limiter.reset()
        autoActive?.let(::resetAutoChild)
        autoIncoming?.let(::resetAutoChild)
        autoStandby?.let(::resetAutoChild)
        autoIncoming = null
        autoPendingMode = autoCurrentMode
        resetAutoAnalysis()
        resetPostFx()
        AutoSpatialStatus.publishAnalysis(0f, 0f, 0f, 0f)
    }

    override fun onReset() {
        dL = FloatArray(0); dR = FloatArray(0); eL = FloatArray(0); eR = FloatArray(0)
        itdL = FloatArray(0); itdR = FloatArray(0)
        resetState(); i0=0;i1=0;i2=0;i3=0;i4=0;e1=0;e2=0;e3=0; itdW = 0
        channelCount = 0; sampleRate = 0; limiter.reset()
        resetAuto()
        resetPostFx()
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val frameCount = inputBuffer.remaining() / BYTES_PER_FRAME
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * BYTES_PER_FRAME)
        if (!enabled) { outputBuffer.put(inputBuffer); outputBuffer.flip(); return }
        inputBuffer.order(ByteOrder.nativeOrder()); outputBuffer.order(ByteOrder.nativeOrder())
        if (dL.isEmpty() || eL.isEmpty()) { outputBuffer.put(inputBuffer); outputBuffer.flip(); return }
        if (mode == 8) prepareAutoBlock()
        val invScale = 1.0f / 32768.0f
        repeat(frameCount) {
            var left = inputBuffer.short.toFloat() * invScale
            var right = inputBuffer.short.toFloat() * invScale
            var (outL, outR) = processSample(left, right)
            if (mode != 8) {
                analyzeAutoInput(left, right)
                updateVisualAnalysis()
            }
            val post = postProcess(left, right, outL, outR)
            outL = post.first
            outR = post.second
            if (!outL.isFinite() || !outR.isFinite()) {
                // A poisoned state must never stall playback; reset and pass this
                // frame through cleanly.
                resetState()
                limiter.reset()
                outL = left
                outR = right
            }
            val peak = max(abs(outL), abs(outR))
            val limiterGain = limiter.gainFor(peak)
            val g = if (limiterGain.isFinite()) limiterGain else 1f
            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(outL * g))
            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(outR * g))
        }
        outputBuffer.flip()
    }

    private companion object { const val BYTES_PER_FRAME = 4 }
}




