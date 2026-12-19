package com.music.bitchord.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.local.LocalUpload
import com.music.bitchord.data.local.LocalUploadStore
import com.music.bitchord.data.model.ArtistRef
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun LocalUploadDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var lyrics by remember { mutableStateOf("") }
    var explicit by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf("HIGH") }
    var linkArtist by remember { mutableStateOf(true) }
    var linkAlbum by remember { mutableStateOf(true) }
    var coverIsVideo by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            audioUri = uri
            if (title.isBlank()) title = guessName(context, uri)
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coverUri = uri
            val type = context.contentResolver.getType(uri).orEmpty()
            coverIsVideo = type.startsWith("video/") || type == "image/gif"
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Upload a song") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) { Text(if (audioUri == null) "Choose audio" else "Audio selected") }
                    TextButton(onClick = { coverPicker.launch(arrayOf("image/*", "video/*")) }) { Text(if (coverUri == null) "Choose cover" else "Cover selected") }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Song name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, label = { Text("Artist(s), comma separated") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(album, { album = it }, label = { Text("Album name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Quality", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("HI_RES_LOSSLESS" to "Hi-Res", "ATMOS" to "Dolby Atmos", "LOSSLESS" to "Lossless", "HIGH" to "High").forEach { (v, label) ->
                        FilterChip(selected = quality == v, onClick = { quality = v }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = explicit, onClick = { explicit = !explicit }, label = { Text("Explicit") })
                    FilterChip(selected = linkArtist, onClick = { linkArtist = !linkArtist }, label = { Text("Link artist") })
                    FilterChip(selected = linkAlbum, onClick = { linkAlbum = !linkAlbum }, label = { Text("Link album") })
                }
                OutlinedTextField(lyrics, { lyrics = it }, label = { Text("Paste lyrics (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                if (coverIsVideo) Text("Animated cover selected. A still frame is used in lists.", style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val a = audioUri ?: run { error = "Choose an audio file first."; return@TextButton }
                if (title.isBlank()) { error = "Song name is required."; return@TextButton }
                busy = true; error = null
                scope.launch {
                    runCatching {
                        val audioName = LocalUploadStore.importAudio(context, a, title)
                        val cover = coverUri?.let { LocalUploadStore.importCover(context, it) }
                        val names = LocalUploadStore.buildArtistRefs(artist)
                        val upload = LocalUpload(
                            id = UUID.randomUUID().toString(),
                            title = title.trim(),
                            artist = names.joinToString(", ") { it.name }.ifBlank { artist.trim() },
                            artists = names,
                            albumName = album.trim().ifBlank { null },
                            albumId = if (linkAlbum && album.isNotBlank()) null else album.trim().takeIf { it.isNotBlank() }?.let { LocalGroups.albumPageId("local:uploads", it) },
                            audioFileName = audioName,
                            coverFileName = cover?.first,
                            posterFileName = cover?.first,
                            coverIsVideo = cover?.second == true,
                            explicit = explicit,
                            quality = quality,
                            lyricsText = lyrics.trim().ifBlank { null },
                        )
                        LocalUploadStore.add(upload)
                    }.onSuccess { onDismiss() }
                        .onFailure { error = it.message ?: "Could not import song."; busy = false }
                }
            }) { Text(if (busy) "Saving..." else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun guessName(context: Context, uri: Uri): String {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i) else null
        }
    }.getOrNull().orEmpty()
    return name.substringBeforeLast('.').replace('_', ' ').trim()
}
