package com.music.bitchord.ui.screens

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AutoSpatialPick
import com.music.bitchord.data.settings.SpatialAudioMode
import com.music.bitchord.data.settings.SpatialRoom
import com.music.bitchord.data.settings.autoSpatialReasonText
import com.music.bitchord.playback.AirPodsGate
import com.music.bitchord.playback.AutoSpatialStatus
import com.music.bitchord.playback.RtsAirPodsGuard
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val panelAccent = Color(0xFF34C759)

/**
 * The dedicated 3D Audio folder: every 3D model, Auto-Spatial, RTS controls,
 * soundstage visualiser, A/B compare, mode mix, room presets, Comfort mode,
 * Custom 3D builder, preset sharing and Earprint calibration live here, so the
 * Playback page keeps a single tidy folder row.
 */
@Composable
internal fun ThreeDAudioFolderScreen(
    contentPadding: PaddingValues,
    bypassedByBitPerfect: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val autoSpatial by AppSettings.autoSpatial.collectAsStateWithLifecycle()
    val autoResolved by AppSettings.autoSpatialResolvedMode.collectAsStateWithLifecycle()
    val spatialAudioMode by AppSettings.spatialAudioMode.collectAsStateWithLifecycle()
    val spatialMix by AppSettings.spatialMix.collectAsStateWithLifecycle()
    val spatialRoom by AppSettings.spatialRoom.collectAsStateWithLifecycle()
    val spatialComfort by AppSettings.spatialComfort.collectAsStateWithLifecycle()
    val spatialBypass by AppSettings.spatialBypass.collectAsStateWithLifecycle()
    val barrxAutoMotion by AppSettings.barrxAutoMotion.collectAsStateWithLifecycle()
    val spatialX by AppSettings.spatialX.collectAsStateWithLifecycle()
    val spatialY by AppSettings.spatialY.collectAsStateWithLifecycle()
    val barrxDistance by AppSettings.barrxDistance.collectAsStateWithLifecycle()
    val barrxOrbitRadius by AppSettings.barrxOrbitRadius.collectAsStateWithLifecycle()
    val dtsxWidth by AppSettings.dtsxWidth.collectAsStateWithLifecycle()
    val cWidth by AppSettings.customSpatialWidth.collectAsStateWithLifecycle()
    val cDepth by AppSettings.customSpatialDepth.collectAsStateWithLifecycle()
    val cBass by AppSettings.customSpatialBass.collectAsStateWithLifecycle()
    val cAir by AppSettings.customSpatialAir.collectAsStateWithLifecycle()
    val cVocal by AppSettings.customSpatialVocal.collectAsStateWithLifecycle()
    val cMotion by AppSettings.customSpatialMotion.collectAsStateWithLifecycle()
    val earOn by AppSettings.earprintEnabled.collectAsStateWithLifecycle()
    val earCalibrated by AppSettings.earprintCalibrated.collectAsStateWithLifecycle()
    val earBass by AppSettings.earprintBassDb.collectAsStateWithLifecycle()
    val earMid by AppSettings.earprintMidDb.collectAsStateWithLifecycle()
    val earTreble by AppSettings.earprintTrebleDb.collectAsStateWithLifecycle()
    val autoHistory by AppSettings.autoSpatialHistory.collectAsStateWithLifecycle()

    val roomReveal = remember { BringIntoViewRequester() }
    val modeReveal = remember { BringIntoViewRequester() }
    val autoReveal = remember { BringIntoViewRequester() }
    val earReveal = remember { BringIntoViewRequester() }

    val modeScroll = rememberScrollState()
    LaunchedEffect(spatialAudioMode, autoSpatial) {
        if (!autoSpatial) {
            val index = SpatialAudioMode.entries.indexOf(spatialAudioMode)
            if (index >= 0) {
                val target = with(density) { (index * 150).dp.roundToPx() }
                modeScroll.animateScrollTo(target)
            }
        }
    }
    LaunchedEffect(spatialAudio) {
        if (spatialAudio) {
            delay(360)
            runCatching { roomReveal.bringIntoView() }
        }
    }
    LaunchedEffect(autoSpatial) {
        if (autoSpatial) {
            delay(300)
            runCatching { autoReveal.bringIntoView() }
        }
    }
    LaunchedEffect(spatialAudioMode, spatialAudio) {
        if (spatialAudio && spatialAudioMode == SpatialAudioMode.CUSTOM) {
            delay(260)
            runCatching { modeReveal.bringIntoView() }
        }
    }

    // Earprint calibration state.
    var calibrating by remember { mutableStateOf(false) }
    var calStep by remember { mutableStateOf(0) }
    var calProgress by remember { mutableStateOf(0f) }
    var calChoice by remember { mutableStateOf<Float?>(null) }
    var trimBass by remember { mutableStateOf(0f) }
    var trimMid by remember { mutableStateOf(0f) }
    var trimTreble by remember { mutableStateOf(0f) }

    fun finishCalibration(b: Float, m: Float, t: Float) {
        AppSettings.applyEarprintProfile(b, m, t)
        calibrating = false
        calProgress = 0f
        calStep = 0
        Toast.makeText(context, "Earprint profile applied. Headphones tuned.", Toast.LENGTH_SHORT).show()
    }

    fun chooseCalibration(value: Float) {
        calChoice = value
        when (calStep) {
            0 -> trimBass = value
            1 -> trimMid = value
            else -> trimTreble = value
        }
        val b = if (calStep == 0) value else trimBass
        val m = if (calStep == 1) value else trimMid
        val t = if (calStep == 2) value else trimTreble
        if (calStep < 2) calStep++ else finishCalibration(b, m, t)
    }

    LaunchedEffect(calibrating, calStep) {
        if (!calibrating) return@LaunchedEffect
        calChoice = null
        calProgress = 0f
        val frequency = when (calStep) {
            0 -> 120f
            1 -> 1000f
            else -> 6000f
        }
        val sampleRate = 44100
        val durationSeconds = 10
        var track: AudioTrack? = null
        try {
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            val built = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuffer)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = built
            built.play()
            val totalSamples = sampleRate * durationSeconds
            val chunk = 1024
            val buffer = ShortArray(chunk)
            var written = 0
            while (written < totalSamples && isActive) {
                val frames = minOf(chunk, totalSamples - written)
                for (i in 0 until frames) {
                    val idx = written + i
                    val t = idx.toDouble() / sampleRate
                    val fadeIn = (idx / (sampleRate * 0.25)).coerceIn(0.0, 1.0)
                    val fadeOut = ((totalSamples - idx) / (sampleRate * 0.35)).coerceIn(0.0, 1.0)
                    val fade = minOf(fadeIn, fadeOut)
                    val sample = kotlin.math.sin(2.0 * Math.PI * frequency * t) * 0.15 * fade
                    buffer[i] = (sample * 32767.0).toInt().toShort()
                }
                val wrote = built.write(buffer, 0, frames)
                if (wrote <= 0) break
                written += wrote
                calProgress = written.toFloat() / totalSamples
            }
        } catch (_: Throwable) {
            // A device that refuses the test tone still lets the wizard finish.
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
        }
        if (isActive) {
            // Tone reached ten seconds without a pick: treat it as balanced
            // and move to the next band (or finish the 30-second test).
            if (calStep < 2) {
                calStep++
            } else {
                finishCalibration(trimBass, trimMid, trimTreble)
            }
        }
    }

    // Custom preset share/import state.
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    fun sharePreset() {
        val code = encodeCustomPreset(cWidth, cDepth, cBass, cAir, cVocal, cMotion)
        val summary = "BarrMusic Custom 3D preset: $code\n" +
            "Width ${(cWidth * 100).roundToInt()}% · Depth ${(cDepth * 100).roundToInt()}% · " +
            "Bass ${(cBass * 100).roundToInt()}% · Air ${(cAir * 100).roundToInt()}% · " +
            "Vocal focus ${(cVocal * 100).roundToInt()}% · Motion ${if (cMotion) "On" else "Off"}"
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("BarrMusic 3D preset", code))
        }
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, summary)
            }
            context.startActivity(
                Intent.createChooser(send, "Share 3D Audio preset").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        Toast.makeText(context, "Preset code copied: $code", Toast.LENGTH_SHORT).show()
    }

    val airPodsAvailable = AirPodsGate.isAirPodsConnected(context)
    val rtsAvailable = AirPodsGate.isRtsOutputAvailable(context)
    val activeLabel = when {
        !spatialAudio -> "Off"
        autoSpatial -> autoResolved?.label ?: "Analysing…"
        else -> spatialAudioMode.label
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = SfIcons.ArrowBack,
                contentDescription = "Back to Settings",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(20.dp).height(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        SettingsPageTitle("3D Audio")
        Text(
            text = "Your 3D Audio folder: models, Auto-Spatial, room and mix, Custom 3D and Earprint — all in one place.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
        )

        // ── Soundstage + master ───────────────────────────────────────────
        SettingsGroup(header = "Soundstage", topSpacing = 12.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                SoundstageOrb(
                    active = spatialAudio && !spatialBypass,
                    auto = autoSpatial,
                    modeLabel = if (spatialBypass) "Original (A/B)" else activeLabel,
                    motion = if (autoSpatial) true else if (spatialAudioMode == SpatialAudioMode.BARRX_PRO || spatialAudioMode == SpatialAudioMode.CUSTOM) {
                        if (spatialAudioMode == SpatialAudioMode.CUSTOM) cMotion else barrxAutoMotion
                    } else {
                        true
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "3D Audio",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = when {
                                spatialBypass -> "A/B compare: hearing the original right now"
                                !spatialAudio -> "Off · turn on to enter the soundstage"
                                autoSpatial -> autoResolved?.let { "Auto-Spatial: ${it.label}: ${it.detail}" }
                                    ?: "Auto-Spatial is on · analysing this song and your headphones…"
                                else -> "${spatialAudioMode.label}: ${spatialAudioMode.detail}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    IosSwitch(
                        checked = spatialAudio,
                        onCheckedChange = { enabled ->
                            if (enabled && !autoSpatial) {
                                val blocked = modeLockedMessage(context, spatialAudioMode)
                                if (blocked != null) {
                                    Toast.makeText(context, blocked, Toast.LENGTH_SHORT).show()
                                } else {
                                    AppSettings.setSpatialAudio(true)
                                }
                            } else if (!enabled) {
                                AppSettings.setSpatialAudio(false)
                            } else {
                                AppSettings.setSpatialAudio(true)
                            }
                        },
                        enabled = !bypassedByBitPerfect,
                    )
                }
                if (bypassedByBitPerfect) {
                    Text(
                        text = "Bit-perfect output is on, so 3D Audio is bypassed until it is turned off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HoldCompareButton(
                        active = spatialAudio && !bypassedByBitPerfect,
                        onBypass = { pressed -> AppSettings.setSpatialBypass(pressed) },
                        modifier = Modifier.weight(1f),
                    )
                    val autoBg by animateColorAsState(
                        if (autoSpatial) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surface,
                        label = "autoChip",
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(autoBg)
                            .clickable {
                                val next = !autoSpatial
                                AppSettings.setAutoSpatial(next)
                                if (next) AppSettings.setSpatialAudio(true)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (autoSpatial) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(6.dp))
                        IosSwitch(
                            checked = autoSpatial,
                            onCheckedChange = { enabled ->
                                AppSettings.setAutoSpatial(enabled)
                                if (enabled) AppSettings.setSpatialAudio(true)
                            },
                        )
                    }
                }
            }
        }

        // ── Auto-Spatial ─────────────────────────────────────────────────
        Column(Modifier.bringIntoViewRequester(autoReveal)) {
            SettingsGroup(header = "Auto-Spatial") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Off by default. While on, the engine listens to each song and the connected headphones, picks the best mode, and crossfades smoothly when the track or output changes. Your manual mode is kept for when it is off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    AutoSpatialLiveCard(
                        active = spatialAudio && autoSpatial && !spatialBypass,
                        resolved = autoResolved,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Recent picks",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (autoHistory.isEmpty()) {
                        Text(
                            text = if (autoSpatial) "Waiting for the first analysis…" else "Turn on Auto-Spatial to build a history of picks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        autoHistory.forEachIndexed { index, pick ->
                            AutoHistoryRow(pick = pick, latest = index == 0)
                        }
                    }
                }
            }
        }

        // ── Modes carousel ───────────────────────────────────────────────
        SettingsGroup(
            header = "3D models",
            footer = if (autoSpatial) "Auto-Spatial is choosing the mode automatically. Pick any model to take manual control." else "Pick a model. RTS: 3D needs AirPods or wired headphones; Spatial Audio is AirPods-only.",
        ) {
            Column(Modifier.padding(vertical = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(modeScroll)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SpatialAudioMode.entries.forEach { mode ->
                        val locked = when (mode) {
                            SpatialAudioMode.BARRX_PRO -> !rtsAvailable
                            SpatialAudioMode.SURROUND -> !airPodsAvailable
                            else -> false
                        }
                        val lockedDetail = when {
                            mode == SpatialAudioMode.BARRX_PRO && locked -> "Connect AirPods or wired headphones to use RTS: 3D"
                            mode == SpatialAudioMode.SURROUND && locked -> "Connect AirPods to use Spatial Audio"
                            else -> null
                        }
                        ModeCard(
                            mode = mode,
                            selected = !autoSpatial && spatialAudioMode == mode,
                            active = spatialAudio && !autoSpatial,
                            autoSelected = autoSpatial && spatialAudio && autoResolved == mode,
                            locked = locked,
                            lockedDetail = lockedDetail,
                            onClick = {
                                val blocked = modeLockedMessage(context, mode)
                                if (blocked != null) {
                                    Toast.makeText(context, blocked, Toast.LENGTH_SHORT).show()
                                } else {
                                    RtsAirPodsGuard.markManualRtsSelection()
                                    AppSettings.setSpatialAudioMode(mode)
                                    if (autoSpatial) AppSettings.setAutoSpatial(false)
                                    if (!spatialAudio) AppSettings.setSpatialAudio(true)
                                }
                            },
                        )
                    }
                }
            }
        }

        // ── Mode-specific tuning ─────────────────────────────────────────
        Column(Modifier.bringIntoViewRequester(modeReveal)) {
            SettingsGroup(
                header = "Tuning",
                footer = if (spatialAudioMode == SpatialAudioMode.PDS_HD && !autoSpatial) {
                    "PDS: HD always rotates automatically and needs no direction controls."
                } else {
                    null
                },
            ) {
                if (autoSpatial) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "Auto-Spatial is in charge",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Turn Auto-Spatial off in Soundstage or pick a model above to tune the controls manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                } else when (spatialAudioMode) {
                    SpatialAudioMode.BARRX_PRO -> RtsTuningSection(
                        spatialAudio = spatialAudio,
                        autoMotion = barrxAutoMotion,
                        x = spatialX,
                        y = spatialY,
                        distance = barrxDistance,
                        orbitRadius = barrxOrbitRadius,
                    )
                    SpatialAudioMode.PDS_HD -> Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "PDS: HD is a softer optimised version of RTS: 3D, optimised to work on any device. It always rotates automatically, runs louder with a fuller low end, and needs no controls.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SpatialAudioMode.SURROUND -> Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "Spatial Audio is Apple's own AirPods-only model. Connect AirPods to use it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SpatialAudioMode.CUSTOM -> CustomTuningSection(
                        width = cWidth,
                        depth = cDepth,
                        bass = cBass,
                        air = cAir,
                        vocal = cVocal,
                        motion = cMotion,
                        onShare = { sharePreset() },
                        onImport = {
                            importText = ""
                            showImportDialog = true
                        },
                    )
                    SpatialAudioMode.DTSX -> Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        LabeledSlider(
                            label = "Width / Intensity",
                            valueText = "$dtsxWidth%",
                            value = dtsxWidth.toFloat(),
                            valueRange = 0f..100f,
                            onChange = { AppSettings.setDtsxWidth(it.roundToInt()) },
                        )
                    }
                    SpatialAudioMode.ATMOS -> Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "Dolby Atmos renders a wide, enveloping field with a clear centred vocal and airy height layer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SpatialAudioMode.CINEMA -> Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "Cinema 4DX places front, rear and side objects around the head with a lush cinematic tail.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // ── Space, mix and comfort ───────────────────────────────────────
        Column(Modifier.bringIntoViewRequester(roomReveal)) {
            SettingsGroup(
                header = "Room, mix & comfort",
                footer = "Room presets shape early reflections and the diffuse tail. 3D Mode Mix blends the processed sound with the untouched original.",
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Room",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpatialRoom.entries.forEach { room ->
                            RoomChip(
                                room = room,
                                selected = spatialRoom == room,
                                onClick = { AppSettings.setSpatialRoom(room) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${spatialRoom.label}: ${spatialRoom.detail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    LabeledSlider(
                        label = "3D Mode Mix",
                        valueText = "${(spatialMix * 100).roundToInt()}% 3D · ${((1f - spatialMix) * 100).roundToInt()}% original",
                        value = spatialMix,
                        valueRange = 0f..1f,
                        onChange = { AppSettings.setSpatialMix(it) },
                    )
                }
                RowDivider()
                SettingsSubRow(
                    title = "Comfort Mode",
                    subtitle = "Gentle crossfeed and softer highs for long sessions, hard-panned stereo and older recordings.",
                    checked = spatialComfort,
                    onCheckedChange = { AppSettings.setSpatialComfort(it) },
                )
            }
        }

        // ── Earprint calibration ─────────────────────────────────────────
        Column(Modifier.bringIntoViewRequester(earReveal)) {
            SettingsGroup(
                header = "Earprint",
                footer = "Earprint trims bass, mids and air to your headphones. It runs with the output stage while 3D Audio is on.",
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Headphone calibration: a 30-second listening test plays three short, quiet tones (low, mid, air). Tell BarrMusic how each one feels and it saves a personal correction profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    AnimatedVisibility(
                        visible = calibrating,
                        enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(14.dp),
                        ) {
                            val bandLabel = when (calStep) {
                                0 -> "Step 1 of 3 · Low tone (120 Hz)"
                                1 -> "Step 2 of 3 · Mid tone (1 kHz)"
                                else -> "Step 3 of 3 · Air tone (6 kHz)"
                            }
                            Text(
                                text = bandLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "How does this tone feel? Pause music for the clearest test.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(calProgress.coerceIn(0f, 1f))
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(panelAccent),
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ChoicePill(
                                    label = "Too soft",
                                    hint = "+3 dB",
                                    selected = calChoice == 3f,
                                    activeColor = panelAccent,
                                    modifier = Modifier.weight(1f),
                                    onClick = { chooseCalibration(3f) },
                                )
                                ChoicePill(
                                    label = "Comfortable",
                                    hint = "0 dB",
                                    selected = calChoice == 0f,
                                    activeColor = panelAccent,
                                    modifier = Modifier.weight(1f),
                                    onClick = { chooseCalibration(0f) },
                                )
                                ChoicePill(
                                    label = "Too loud",
                                    hint = "−3 dB",
                                    selected = calChoice == -3f,
                                    activeColor = panelAccent,
                                    modifier = Modifier.weight(1f),
                                    onClick = { chooseCalibration(-3f) },
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Skip",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        calibrating = false
                                        calProgress = 0f
                                        calStep = 0
                                        calChoice = null
                                        runCatching { /* tone stops via LaunchedEffect cancellation */ }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (!calibrating) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(panelAccent.copy(alpha = 0.18f))
                                    .clickable {
                                        trimBass = if (earCalibrated) earBass else 0f
                                        trimMid = if (earCalibrated) earMid else 0f
                                        trimTreble = if (earCalibrated) earTreble else 0f
                                        calStep = 0
                                        calChoice = null
                                        calProgress = 0f
                                        calibrating = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (earCalibrated) "Re-run 30-second Earprint" else "Start 30-second Earprint",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = panelAccent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (earCalibrated) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable {
                                            AppSettings.setEarprintCalibrated(false)
                                            AppSettings.setEarprintEnabled(false)
                                            AppSettings.setEarprintBassDb(0f)
                                            AppSettings.setEarprintMidDb(0f)
                                            AppSettings.setEarprintTrebleDb(0f)
                                            Toast.makeText(context, "Earprint profile reset.", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (earCalibrated) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Earprint profile",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Bass ${formatDb(earBass)} · Mid ${formatDb(earMid)} · Air ${formatDb(earTreble)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IosSwitch(
                                checked = earOn,
                                onCheckedChange = { AppSettings.setEarprintEnabled(it) },
                            )
                        }
                        AnimatedVisibility(
                            visible = earOn,
                            enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
                        ) {
                            Column(Modifier.padding(top = 8.dp)) {
                                LabeledSlider(
                                    label = "Bass trim",
                                    valueText = formatDb(earBass),
                                    value = earBass,
                                    valueRange = -6f..6f,
                                    onChange = { AppSettings.setEarprintBassDb(it) },
                                )
                                LabeledSlider(
                                    label = "Mid trim",
                                    valueText = formatDb(earMid),
                                    value = earMid,
                                    valueRange = -6f..6f,
                                    onChange = { AppSettings.setEarprintMidDb(it) },
                                )
                                LabeledSlider(
                                    label = "Air trim",
                                    valueText = formatDb(earTreble),
                                    value = earTreble,
                                    valueRange = -6f..6f,
                                    onChange = { AppSettings.setEarprintTrebleDb(it) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import 3D preset") },
            text = {
                Column {
                    Text(
                        text = "Paste a BarrMusic Custom 3D preset code such as BARR3D-65.50.50.50.35.1.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        singleLine = true,
                        label = { Text("Preset code") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = parseCustomPreset(importText)
                        if (parsed == null) {
                            Toast.makeText(context, "That preset code could not be read.", Toast.LENGTH_SHORT).show()
                        } else {
                            AppSettings.setCustomSpatialWidth(parsed[0])
                            AppSettings.setCustomSpatialDepth(parsed[1])
                            AppSettings.setCustomSpatialBass(parsed[2])
                            AppSettings.setCustomSpatialAir(parsed[3])
                            AppSettings.setCustomSpatialVocal(parsed[4])
                            AppSettings.setCustomSpatialMotion(parsed[5] > 0.5f)
                            RtsAirPodsGuard.markManualRtsSelection()
                            AppSettings.setSpatialAudioMode(SpatialAudioMode.CUSTOM)
                            AppSettings.setAutoSpatial(false)
                            AppSettings.setSpatialAudio(true)
                            showImportDialog = false
                            Toast.makeText(context, "Custom 3D preset imported.", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
        )
    }
}

private fun formatDb(db: Float): String {
    val rounded = db.roundToInt()
    return when {
        rounded > 0 -> "+$rounded dB"
        else -> "$rounded dB"
    }
}

private fun modeLockedMessage(context: Context, mode: SpatialAudioMode): String? = when (mode) {
    SpatialAudioMode.BARRX_PRO -> if (!AirPodsGate.isRtsOutputAvailable(context)) {
        "RTS: 3D requires AirPods or wired headphones. Connect one and try again."
    } else null
    SpatialAudioMode.SURROUND -> if (!AirPodsGate.isAirPodsConnected(context)) {
        "Spatial Audio requires AirPods. Connect AirPods to enable."
    } else null
    else -> null
}

private fun encodeCustomPreset(
    width: Float,
    depth: Float,
    bass: Float,
    air: Float,
    vocal: Float,
    motion: Boolean,
): String {
    val nums = listOf(width, depth, bass, air, vocal).joinToString(".") {
        (it.coerceIn(0f, 1f) * 100f).roundToInt().toString()
    }
    return "BARR3D-$nums.${if (motion) 1 else 0}"
}

private fun parseCustomPreset(raw: String): FloatArray? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("BARR3D-")) return null
    val parts = trimmed.removePrefix("BARR3D-").split(".")
    if (parts.size != 6) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    if (nums.take(5).any { it !in 0..100 }) return null
    return floatArrayOf(
        nums[0] / 100f,
        nums[1] / 100f,
        nums[2] / 100f,
        nums[3] / 100f,
        nums[4] / 100f,
        if (nums[5] != 0) 1f else 0f,
    )
}

@Composable
private fun SoundstageOrb(
    active: Boolean,
    auto: Boolean,
    modeLabel: String,
    motion: Boolean,
) {
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(active, motion) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val speed = when {
                        !active -> 0.18f
                        motion -> 1.15f
                        else -> 0.45f
                    }
                    phase += ((now - last) / 1_000_000_000f) * speed
                }
                last = now
            }
        }
    }
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier.fillMaxWidth().height(190.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension * 0.30f
            val energy = if (active) {
                (0.35f + 1.4f * AutoSpatialStatus.rms.coerceIn(0f, 0.8f)).coerceIn(0.35f, 1.6f)
            } else {
                0.30f
            }
            val width = AutoSpatialStatus.width.coerceIn(0f, 1.5f)
            val low = AutoSpatialStatus.low.coerceIn(0f, 1f)
            val high = AutoSpatialStatus.high.coerceIn(0f, 1f)
            val pulse = 1f + 0.05f * kotlin.math.sin(phase.toDouble() * 2.1).toFloat()
            drawCircle(
                color = primary.copy(alpha = if (active) 0.07f else 0.035f),
                radius = base * 1.55f * pulse * energy,
                center = c,
            )
            drawCircle(
                color = primary.copy(alpha = if (active) 0.11f else 0.05f),
                radius = base * 1.24f * pulse,
                center = c,
            )
            drawCircle(
                color = primary.copy(alpha = if (active) 0.42f else 0.22f),
                radius = base * (0.78f + 0.36f * (width / 1.5f)),
                center = c,
                style = Stroke(width = 1.6.dp.toPx()),
            )
            drawCircle(
                color = primary.copy(alpha = if (active) 0.58f else 0.28f),
                radius = base * 0.80f * (0.94f + 0.06f * pulse),
                center = c,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            val dots = 7
            for (i in 0 until dots) {
                val angle = phase * (if (motion) 1f else 0.35f) + i * (2f * Math.PI.toFloat() / dots)
                val rx = base * (0.80f + 0.30f * width)
                val ry = base * (0.46f + 0.18f * low + 0.10f * kotlin.math.sin((angle * 2f).toDouble()).toFloat())
                val px = c.x + kotlin.math.cos(angle.toDouble()).toFloat() * rx
                val py = c.y + kotlin.math.sin(angle.toDouble()).toFloat() * ry
                val dotRadius = 2.6.dp.toPx() + 3.2.dp.toPx() * high + 1.4.dp.toPx() * energy
                drawCircle(
                    color = primary.copy(alpha = if (active) (0.30f + 0.55f * high).coerceIn(0.25f, 0.9f) else 0.20f),
                    radius = dotRadius,
                    center = Offset(px, py),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = SfIcons.SurroundSound,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.width(26.dp).height(26.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = modeLabel,
                style = MaterialTheme.typography.titleMedium,
                color = onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    auto && active -> "Auto-Spatial live"
                    active -> "Soundstage live"
                    else -> "Soundstage off"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (active) primary else variant,
            )
        }
    }
}

@Composable
private fun HoldCompareButton(
    active: Boolean,
    onBypass: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var held by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        if (held) primary else primary.copy(alpha = 0.14f),
        label = "compareBg",
    )
    val fg by animateColorAsState(
        if (held) MaterialTheme.colorScheme.onPrimary else primary,
        label = "compareFg",
    )
    val onBypassNow by rememberUpdatedState(onBypass)
    val activeNow by rememberUpdatedState(active)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .alpha(if (active) 1f else 0.45f)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!activeNow) return@awaitEachGesture
                    held = true
                    onBypassNow(true)
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        held = false
                        onBypassNow(false)
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (held) "Playing original…" else "Hold to A/B original",
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AutoSpatialLiveCard(
    active: Boolean,
    resolved: SpatialAudioMode?,
) {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(300)
            tick++
        }
    }
    val reasonCode = remember(tick) { AutoSpatialStatus.reasonCode }
    val width = remember(tick) { AutoSpatialStatus.width }
    val low = remember(tick) { AutoSpatialStatus.low }
    val high = remember(tick) { AutoSpatialStatus.high }
    val level = remember(tick) { AutoSpatialStatus.rms }
    val primary = MaterialTheme.colorScheme.primary
    val onVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (resolved == SpatialAudioMode.BARRX_PRO) {
                Image(
                    painter = painterResource(R.drawable.ic_rts3d),
                    contentDescription = null,
                    modifier = Modifier.width(21.dp).height(11.dp).padding(end = 5.dp),
                )
            }
            if (resolved == SpatialAudioMode.PDS_HD) {
                Image(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.width(20.dp).height(13.dp).padding(end = 5.dp),
                )
            }
            Text(
                text = when {
                    !active -> if (resolved != null) "Last pick: ${resolved.label}" else "Auto-Spatial is off"
                    resolved != null -> "Auto-Spatial → ${resolved.label}"
                    else -> "Auto-Spatial → Analysing this song…"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) primary else onVariant,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (active) {
                autoSpatialReasonText(reasonCode) + " · " + (resolved?.detail ?: "Listening to the playing track and headphones.")
            } else {
                "Turn on Auto-Spatial to let the engine analyse each song and connected headphones."
            },
            style = MaterialTheme.typography.bodySmall,
            color = onVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            AnalysisBar(label = "Width", value = (width / 1.5f).coerceIn(0f, 1f), modifier = Modifier.weight(1f))
            AnalysisBar(label = "Bass", value = low.coerceIn(0f, 1f), modifier = Modifier.weight(1f))
            AnalysisBar(label = "Air", value = high.coerceIn(0f, 1f), modifier = Modifier.weight(1f))
        }
        if (active && level > 0.0005f) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Live input level ${(level * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = onVariant,
            )
        }
    }
}

@Composable
private fun AnalysisBar(label: String, value: Float, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        ) {
            val animated by animateFloatAsState(value.coerceIn(0f, 1f), label = "analysisBar")
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated.coerceAtLeast(0.04f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(panelAccent),
            )
        }
    }
}

@Composable
private fun AutoHistoryRow(pick: AutoSpatialPick, latest: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(7.dp)
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (latest) panelAccent else MaterialTheme.colorScheme.outline),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "${pick.reason} → ${pick.mode.label}",
                style = MaterialTheme.typography.bodySmall,
                color = if (latest) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (latest) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (latest) {
                Text(
                    text = "Current pick · ${pick.mode.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    mode: SpatialAudioMode,
    selected: Boolean,
    active: Boolean,
    autoSelected: Boolean,
    locked: Boolean,
    lockedDetail: String?,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val highlighted = selected || autoSelected
    val bg by animateColorAsState(
        if (highlighted) primary.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surface,
        label = "modeCardBg",
    )
    val border by animateColorAsState(
        if (highlighted) primary.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
        label = "modeCardBorder",
    )
    val textColor = when {
        locked -> onSurface.copy(alpha = 0.45f)
        highlighted -> primary
        else -> onSurface
    }
    Column(
        modifier = Modifier
            .width(182.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode == SpatialAudioMode.BARRX_PRO) {
                Image(
                    painter = painterResource(R.drawable.ic_rts3d),
                    contentDescription = null,
                    modifier = Modifier.width(21.dp).height(11.dp).padding(end = 5.dp),
                )
            }
            if (mode == SpatialAudioMode.PDS_HD) {
                Image(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.width(20.dp).height(13.dp).padding(end = 5.dp),
                )
            }
            if (mode == SpatialAudioMode.CUSTOM) {
                Icon(
                    imageVector = SfIcons.Tune,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.width(16.dp).height(16.dp).padding(end = 4.dp),
                )
            }
            Text(
                text = mode.label,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (locked) {
                Icon(
                    imageVector = SfIcons.Lock,
                    contentDescription = "Requires headphones",
                    tint = onVariant.copy(alpha = 0.6f),
                    modifier = Modifier.width(14.dp).height(14.dp),
                )
            } else if (highlighted) {
                Icon(
                    imageVector = SfIcons.Check,
                    contentDescription = "Selected",
                    tint = primary,
                    modifier = Modifier.width(16.dp).height(16.dp),
                )
            }
        }
        Text(
            text = when {
                locked && lockedDetail != null -> lockedDetail
                autoSelected -> "Auto-Spatial is using this model now"
                selected -> mode.detail
                active -> mode.detail
                else -> mode.detail
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (locked) onVariant.copy(alpha = 0.55f) else onVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RoomChip(room: SpatialRoom, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        if (selected) primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        label = "roomChipBg",
    )
    val fg by animateColorAsState(
        if (selected) primary else MaterialTheme.colorScheme.onSurface,
        label = "roomChipFg",
    )
    Text(
        text = room.label,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
private fun ChoicePill(
    label: String,
    hint: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        if (selected) activeColor else activeColor.copy(alpha = 0.12f),
        label = "choiceBg",
    )
    val fg = if (selected) Color(0xFF101710) else activeColor
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = fg.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    steps: Int = 0,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodySmall,
                color = panelAccent,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = panelAccent,
                activeTrackColor = panelAccent,
                inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RtsTuningSection(
    spatialAudio: Boolean,
    autoMotion: Boolean,
    x: Float,
    y: Float,
    distance: Float,
    orbitRadius: Float,
) {
    val context = LocalContext.current
    var rtsOutputName by remember { mutableStateOf(AirPodsGate.connectedRtsOutputName(context)) }
    LaunchedEffect(Unit) {
        val found = AirPodsGate.connectedRtsOutputName(context)
        rtsOutputName = found
        if (found == null && spatialAudio) {
            RtsAirPodsGuard.enforceNow(context)
        }
    }
    val bxAccent = panelAccent
    val bxBg = Color(0xFF1B1B1D)
    val bxLabel = Color(0xFF8E8E93)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bxBg)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (rtsOutputName != null) "RTS: 3D ready: $rtsOutputName" else "AirPods or wired headphones required for RTS: 3D",
            style = MaterialTheme.typography.labelMedium,
            color = if (rtsOutputName != null) Color(0xFF8FE3A1) else Color(0xFFFFB4AB),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (rtsOutputName != null) "Scan again" else "Scan headphones",
            style = MaterialTheme.typography.labelLarge,
            color = bxAccent,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                    val found = AirPodsGate.connectedRtsOutputName(context)
                    rtsOutputName = found
                    if (found != null) AppSettings.setSpatialAudio(true)
                    Toast.makeText(
                        context,
                        if (found != null) "RTS: 3D ready: $found." else "No AirPods or wired headphones detected. Connect one and try again.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Auto Rotate",
                style = MaterialTheme.typography.labelLarge,
                color = bxLabel,
                modifier = Modifier.weight(1f),
            )
            IosSwitch(
                checked = autoMotion,
                onCheckedChange = { AppSettings.setBarrxAutoMotion(it) },
            )
        }
        Spacer(Modifier.height(12.dp))
        RtsDirectionPad(
            x = x,
            y = y,
            autoMotion = autoMotion,
            orbitRadius = orbitRadius,
            accent = bxAccent,
            onChange = { nx, ny ->
                AppSettings.setSpatialX(nx)
                AppSettings.setSpatialY(ny)
            },
            onOrbitRadiusChange = AppSettings::setBarrxOrbitRadius,
            modifier = Modifier.width(224.dp).height(224.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Direction",
            style = MaterialTheme.typography.labelLarge,
            color = bxLabel,
        )
        Spacer(Modifier.height(4.dp))
        Slider(
            value = distance.coerceIn(0f, 1f),
            onValueChange = { AppSettings.setBarrxDistance(it) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = bxAccent,
                activeTrackColor = Color(0xFFD1D1D6),
                inactiveTrackColor = Color(0xFF7C7C80),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Closeness",
            style = MaterialTheme.typography.labelLarge,
            color = bxLabel,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (autoMotion) {
                "Drag the ball toward the middle for more bleed in both ears, or outward for a tighter orbit."
            } else {
                "Drag the ball to place the sound around you."
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF6E6E73),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CustomTuningSection(
    width: Float,
    depth: Float,
    bass: Float,
    air: Float,
    vocal: Float,
    motion: Boolean,
    onShare: () -> Unit,
    onImport: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        LabeledSlider(
            label = "Width",
            valueText = "${(width * 100).roundToInt()}%",
            value = width,
            valueRange = 0f..1f,
            onChange = { AppSettings.setCustomSpatialWidth(it) },
        )
        LabeledSlider(
            label = "Depth",
            valueText = "${(depth * 100).roundToInt()}%",
            value = depth,
            valueRange = 0f..1f,
            onChange = { AppSettings.setCustomSpatialDepth(it) },
        )
        LabeledSlider(
            label = "Bass weight",
            valueText = "${(bass * 100).roundToInt()}%",
            value = bass,
            valueRange = 0f..1f,
            onChange = { AppSettings.setCustomSpatialBass(it) },
        )
        LabeledSlider(
            label = "Air / sparkle",
            valueText = "${(air * 100).roundToInt()}%",
            value = air,
            valueRange = 0f..1f,
            onChange = { AppSettings.setCustomSpatialAir(it) },
        )
        LabeledSlider(
            label = "Vocal focus",
            valueText = "${(vocal * 100).roundToInt()}%",
            value = vocal,
            valueRange = 0f..1f,
            onChange = { AppSettings.setCustomSpatialVocal(it) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Motion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Slowly orbits the custom soundstage around your head.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IosSwitch(
                checked = motion,
                onCheckedChange = { AppSettings.setCustomSpatialMotion(it) },
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Preset code: ${encodeCustomPreset(width, depth, bass, air, vocal, motion)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(panelAccent.copy(alpha = 0.18f))
                    .clickable(onClick = onShare)
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = SfIcons.Share,
                    contentDescription = null,
                    tint = panelAccent,
                    modifier = Modifier.width(16.dp).height(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Share preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = panelAccent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onImport)
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Import code",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun RtsDirectionPad(
    x: Float,
    y: Float,
    autoMotion: Boolean,
    orbitRadius: Float,
    accent: Color,
    onChange: (Float, Float) -> Unit,
    onOrbitRadiusChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var autoT by remember { mutableStateOf(0f) }
    LaunchedEffect(autoMotion) {
        if (!autoMotion) {
            autoT = 0f
        } else {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    if (last != 0L) {
                        autoT += (now - last) / 1_000_000_000f
                    }
                    last = now
                }
            }
        }
    }
    val autoMotionNow by rememberUpdatedState(autoMotion)
    val onChangeNow by rememberUpdatedState(onChange)
    val onOrbitNow by rememberUpdatedState(onOrbitRadiusChange)
    val dispX: Float
    val dispY: Float
    if (autoMotion) {
        val t = autoT
        val angle = t * 0.3927f + 0.10f * kotlin.math.sin(t * 0.37f + 0.8f) +
            x.coerceIn(-1f, 1f) * 0.70f + y.coerceIn(-1f, 1f) * 0.35f
        val base = orbitRadius.coerceIn(0.20f, 1f)
        val radius = (base * (1f + 0.04f * kotlin.math.sin(t * 0.61f + 0.3f) +
            0.015f * kotlin.math.sin(t * 1.43f))).coerceIn(0.15f, 1f)
        dispX = (radius * kotlin.math.cos(angle.toDouble()).toFloat()).coerceIn(-1f, 1f)
        dispY = (radius * kotlin.math.sin(angle.toDouble()).toFloat()).coerceIn(-1f, 1f)
    } else {
        dispX = x.coerceIn(-1f, 1f)
        dispY = y.coerceIn(-1f, 1f)
    }
    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: continue
                    if (event.changes.any { it.pressed }) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val reach = kotlin.math.min(size.width, size.height) * 0.43f
                        var vx = (change.position.x - cx) / reach
                        var vy = -(change.position.y - cy) / reach
                        val len = kotlin.math.sqrt(vx * vx + vy * vy)
                        if (autoMotionNow) {
                            onOrbitNow(len.coerceIn(0.20f, 1f))
                        } else {
                            if (len > 1f) {
                                vx /= len
                                vy /= len
                            }
                            onChangeNow(vx.coerceIn(-1f, 1f), vy.coerceIn(-1f, 1f))
                        }
                        change.consume()
                    }
                }
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 4.dp.toPx()
            drawCircle(color = Color(0xFF232326), radius = r, center = c)
            val step = 18.dp.toPx()
            val grid = Color.White.copy(alpha = 0.16f)
            var gy = c.y - r + step
            while (gy < c.y + r) {
                val dy = gy - c.y
                val half = kotlin.math.sqrt((r * r - dy * dy).coerceAtLeast(0f)) - 4f
                if (half > 0f) drawLine(grid, Offset(c.x - half, gy), Offset(c.x + half, gy), strokeWidth = 1.2f)
                gy += step
            }
            var gx = c.x - r + step
            while (gx < c.x + r) {
                val dx = gx - c.x
                val half = kotlin.math.sqrt((r * r - dx * dx).coerceAtLeast(0f)) - 4f
                if (half > 0f) drawLine(grid, Offset(gx, c.y - half), Offset(gx, c.y + half), strokeWidth = 1.2f)
                gx += step
            }
            drawCircle(color = Color.White, radius = r, center = c, style = Stroke(width = 3.dp.toPx()))
            var bxv = dispX
            var byv = dispY
            val bl = kotlin.math.sqrt(bxv * bxv + byv * byv)
            if (bl > 1f) {
                bxv /= bl
                byv /= bl
            }
            val ball = Offset(c.x + bxv * r * 0.89f, c.y - byv * r * 0.89f)
            drawCircle(color = accent, radius = 10.dp.toPx(), center = ball)
            drawCircle(color = Color(0xFF1B1B1D), radius = 11.5.dp.toPx(), center = ball, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
