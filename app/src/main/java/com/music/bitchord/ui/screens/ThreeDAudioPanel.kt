package com.music.bitchord.ui.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.roundToInt

private val panelAccent = Color(0xFF34C759)

@Composable
internal fun ThreeDAudioFolderScreen(
    contentPadding: PaddingValues,
    bypassedByBitPerfect: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val autoSpatial by AppSettings.autoSpatial.collectAsStateWithLifecycle()
    val autoResolved by AppSettings.autoSpatialResolvedMode.collectAsStateWithLifecycle()
    val spatialAudioMode by AppSettings.spatialAudioMode.collectAsStateWithLifecycle()
    val spatialMix by AppSettings.spatialMix.collectAsStateWithLifecycle()
    val spatialRoom by AppSettings.spatialRoom.collectAsStateWithLifecycle()
    val spatialComfort by AppSettings.spatialComfort.collectAsStateWithLifecycle()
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
    val autoHistory by AppSettings.autoSpatialHistory.collectAsStateWithLifecycle()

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsPageTitle("3D Audio")

        SettingsGroup(topSpacing = 12.dp) {
            SettingsSubRow(
                title = "3D Audio",
                checked = spatialAudio,
                onCheckedChange = { enabled ->
                    if (enabled && !autoSpatial) {
                        val blocked = modeLockedMessage(context, spatialAudioMode)
                        if (blocked != null) {
                            Toast.makeText(context, blocked, Toast.LENGTH_SHORT).show()
                        } else {
                            AppSettings.setSpatialAudio(true)
                        }
                    } else {
                        AppSettings.setSpatialAudio(enabled)
                        if (!enabled) AppSettings.setSpatialBypass(false)
                    }
                },
                enabled = !bypassedByBitPerfect,
            )
            RowDivider()
            val resolved = autoResolved
            SettingsSubRow(
                title = "Auto-Spatial",
                checked = autoSpatial,
                onCheckedChange = { enabled ->
                    AppSettings.setAutoSpatial(enabled)
                    if (enabled) AppSettings.setSpatialAudio(true)
                },
                subtitle = when {
                    autoSpatial && resolved != null -> "Using ${resolved.label}"
                    autoSpatial -> "Analysing…"
                    else -> null
                },
            )
            if (bypassedByBitPerfect) {
                RowDivider()
                Text(
                    text = "Bit-perfect output is on, so 3D Audio is bypassed until it is turned off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        SettingsGroup(header = "Scene") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("default" to "Default", "vocal" to "Vocal", "bass" to "Bass", "live" to "Live", "movie" to "Movie").forEach { (key, label) ->
                        val selected = false
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(MaterialTheme.colorScheme.surface).clickable { AppSettings.applySpatialScene(key) }.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        }

        SettingsGroup(header = "Model") {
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

        SettingsGroup(header = "Tuning") {
            if (autoSpatial) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = "Auto-Spatial is choosing the model automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        text = "PDS: HD is a softer optimised version of RTS: 3D, optimised to work on any device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SpatialAudioMode.SURROUND -> Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = "Spatial Audio is Apple's own AirPods-only model.",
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
                    onImport = { importText = ""; showImportDialog = true },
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

        SettingsGroup(header = "Options") {
            SettingsSubRow(
                title = "Remember this song",
                subtitle = "Auto-apply saved 3D setup for songs/albums.",
                checked = AppSettings.rememberSpatialPerTrack.collectAsStateWithLifecycle().value,
                onCheckedChange = { enabled ->
                    AppSettings.setRememberSpatialPerTrack(enabled)
                    if (enabled) {
                        val id = AppSettings.currentPlayingMediaId
                        if (!id.isNullOrBlank()) AppSettings.saveSpatialForTrack(id)
                    }
                },
            )
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).clickable {
                    val id = AppSettings.currentPlayingMediaId
                    if (!id.isNullOrBlank()) { AppSettings.saveSpatialForTrack(id); Toast.makeText(context, "Saved for this song", Toast.LENGTH_SHORT).show() }
                    else Toast.makeText(context, "No song playing", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("Save song", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).clickable {
                    val album = AppSettings.currentPlayingAlbumId
                    if (!album.isNullOrBlank()) { AppSettings.saveSpatialForTrack("album:$album"); Toast.makeText(context, "Saved for this album", Toast.LENGTH_SHORT).show() }
                    else Toast.makeText(context, "No album playing", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("Save album", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            RowDivider()
            SettingsSubRow(
                title = "Safe bass & clarity",
                checked = AppSettings.spatialSafeGuard.collectAsStateWithLifecycle().value,
                onCheckedChange = { AppSettings.setSpatialSafeGuard(it) },
            )
            RowDivider()
            SettingsSubRow(
                title = "Loudness-matched compare",
                checked = AppSettings.spatialLoudnessMatch.collectAsStateWithLifecycle().value,
                onCheckedChange = { AppSettings.setSpatialLoudnessMatch(it) },
            )
            RowDivider()
            val deviceName = AirPodsGate.connectedRtsOutputName(context) ?: "This device"
            val deviceKey = deviceName
            val savedLabel = AppSettings.savedDeviceProfileLabel(deviceKey)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Device profile", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (savedLabel != null) "$deviceName · saved" else "$deviceName · no saved profile",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(panelAccent.copy(alpha = 0.16f)).clickable {
                            AppSettings.saveCurrentDeviceAudioProfile(deviceKey, deviceName)
                            Toast.makeText(context, "Saved for $deviceName", Toast.LENGTH_SHORT).show()
                        }.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text("Save", color = panelAccent, style = MaterialTheme.typography.labelLarge) }
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).clickable {
                            val ok = AppSettings.applyDeviceAudioProfile(deviceKey)
                            Toast.makeText(context, if (ok) "Applied profile" else "No saved profile", Toast.LENGTH_SHORT).show()
                        }.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text("Apply", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface) }
                    if (savedLabel != null) {
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).clickable {
                                AppSettings.removeDeviceAudioProfile(deviceKey)
                                Toast.makeText(context, "Removed profile", Toast.LENGTH_SHORT).show()
                            }.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) { Text("Remove", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }

        SettingsGroup(header = "Room & Mix") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(text = "Room", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpatialRoom.entries.forEach { room ->
                        RoomChip(room = room, selected = spatialRoom == room, onClick = { AppSettings.setSpatialRoom(room) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                LabeledSlider(
                    label = "3D Mix",
                    valueText = "${(spatialMix * 100).roundToInt()}%",
                    value = spatialMix,
                    valueRange = 0f..1f,
                    onChange = { AppSettings.setSpatialMix(it) },
                )
            }
            RowDivider()
            SettingsSubRow(
                title = "Comfort Mode",
                checked = spatialComfort,
                onCheckedChange = { AppSettings.setSpatialComfort(it) },
            )
        }

        AnimatedVisibility(
            visible = autoSpatial && autoHistory.isNotEmpty(),
            enter = expandVertically(tween(180)) + fadeIn(tween(140)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
        ) {
            SettingsGroup(header = "Auto-Spatial history") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    autoHistory.forEachIndexed { index, pick ->
                        AutoHistoryRow(pick = pick, latest = index == 0)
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
                TextButton(onClick = {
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
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } },
        )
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

private fun encodeCustomPreset(width: Float, depth: Float, bass: Float, air: Float, vocal: Float, motion: Boolean): String {
    val nums = listOf(width, depth, bass, air, vocal).joinToString(".") { (it.coerceIn(0f, 1f) * 100f).roundToInt().toString() }
    return "BARR3D-$nums.${if (motion) 1 else 0}"
}

private fun parseCustomPreset(raw: String): FloatArray? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("BARR3D-")) return null
    val parts = trimmed.removePrefix("BARR3D-").split(".")
    if (parts.size != 6) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    if (nums.take(5).any { it !in 0..100 }) return null
    return floatArrayOf(nums[0] / 100f, nums[1] / 100f, nums[2] / 100f, nums[3] / 100f, nums[4] / 100f, if (nums[5] != 0) 1f else 0f)
}

@Composable
private fun AutoHistoryRow(pick: AutoSpatialPick, latest: Boolean) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "${pick.reason} → ${pick.mode.label}",
                style = MaterialTheme.typography.bodySmall,
                color = if (latest) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (latest) FontWeight.Medium else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
    val bg by animateColorAsState(if (highlighted) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface, label = "modeCardBg")
    val border by animateColorAsState(if (highlighted) primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f), label = "modeCardBorder")
    val textColor = when {
        locked -> onSurface.copy(alpha = 0.45f)
        highlighted -> primary
        else -> onSurface
    }
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode == SpatialAudioMode.BARRX_PRO) {
                Image(painter = painterResource(R.drawable.ic_rts3d), contentDescription = null, modifier = Modifier.width(21.dp).height(11.dp).padding(end = 5.dp))
            }
            if (mode == SpatialAudioMode.PDS_HD) {
                Image(painter = painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.width(20.dp).height(13.dp).padding(end = 5.dp))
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
        }
        Text(
            text = if (locked && lockedDetail != null) lockedDetail else mode.detail,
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
    val bg by animateColorAsState(if (selected) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface, label = "roomChipBg")
    val fg by animateColorAsState(if (selected) primary else MaterialTheme.colorScheme.onSurface, label = "roomChipFg")
    Text(
        text = room.label,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(text = valueText, style = MaterialTheme.typography.bodySmall, color = panelAccent)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(thumbColor = panelAccent, activeTrackColor = panelAccent, inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = "Auto Rotate", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            IosSwitch(checked = autoMotion, onCheckedChange = { AppSettings.setBarrxAutoMotion(it) })
        }
        Spacer(Modifier.height(10.dp))
        RtsDirectionPad(
            x = x, y = y, autoMotion = autoMotion, orbitRadius = orbitRadius,
            accent = panelAccent,
            onChange = { nx, ny -> AppSettings.setSpatialX(nx); AppSettings.setSpatialY(ny) },
            onOrbitRadiusChange = AppSettings::setBarrxOrbitRadius,
            modifier = Modifier.width(224.dp).height(224.dp),
        )
        Spacer(Modifier.height(8.dp))
        Slider(
            value = distance.coerceIn(0f, 1f),
            onValueChange = { AppSettings.setBarrxDistance(it) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = panelAccent, activeTrackColor = panelAccent, inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(text = "Closeness", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        LabeledSlider("Width", "${(width * 100).roundToInt()}%", width, 0f..1f) { AppSettings.setCustomSpatialWidth(it) }
        LabeledSlider("Depth", "${(depth * 100).roundToInt()}%", depth, 0f..1f) { AppSettings.setCustomSpatialDepth(it) }
        LabeledSlider("Bass weight", "${(bass * 100).roundToInt()}%", bass, 0f..1f) { AppSettings.setCustomSpatialBass(it) }
        LabeledSlider("Air / sparkle", "${(air * 100).roundToInt()}%", air, 0f..1f) { AppSettings.setCustomSpatialAir(it) }
        LabeledSlider("Vocal focus", "${(vocal * 100).roundToInt()}%", vocal, 0f..1f) { AppSettings.setCustomSpatialVocal(it) }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Motion", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            IosSwitch(checked = motion, onCheckedChange = { AppSettings.setCustomSpatialMotion(it) })
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(panelAccent.copy(alpha = 0.16f)).clickable(onClick = onShare).padding(horizontal = 10.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Share preset", style = MaterialTheme.typography.labelLarge, color = panelAccent, fontWeight = FontWeight.SemiBold) }
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick = onImport).padding(horizontal = 10.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Import code", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold) }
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

