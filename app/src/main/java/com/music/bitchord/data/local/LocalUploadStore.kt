package com.music.bitchord.data.local

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.LocalGroups
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LocalUpload(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val artists: List<ArtistRef> = emptyList(),
    val albumName: String? = null,
    val albumId: String? = null,
    val audioFileName: String,
    val coverFileName: String? = null,
    val posterFileName: String? = null,
    val coverIsVideo: Boolean = false,
    val explicit: Boolean = false,
    val quality: String = "HIGH",
    val lyricsText: String? = null,
    val durationText: String? = null,
    val dateAddedSeconds: Long = System.currentTimeMillis() / 1000,
    val autoTranscribe: Boolean = false,
    val transcribeTried: Boolean = false,
    val linkArtist: Boolean = true,
    val linkAlbum: Boolean = true,
) {
    val videoId: String get() = "localupload:$id"

    fun song(dir: File): Song {
        val cover = (posterFileName ?: coverFileName)?.let { File(dir, it).toURI().toString() }
        val audio = File(dir, audioFileName).toURI().toString()
        return Song(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = cover,
            durationText = durationText,
            artistId = artistId,
            artists = artists,
            albumId = albumId ?: albumName?.takeIf { it.isNotBlank() }?.let {
                LocalGroups.albumPageId("local:uploads", it)
            },
            albumName = albumName?.takeIf { it.isNotBlank() },
            localUri = audio,
            localPath = File(dir, audioFileName).absolutePath,
            localDateAddedSeconds = dateAddedSeconds,
            sourceQuality = quality,
            isExplicit = explicit,
        )
    }
}

object LocalUploadStore {
    private lateinit var app: Context
    private val _uploads = MutableStateFlow<List<LocalUpload>>(emptyList())
    val uploads = _uploads.asStateFlow()

    private fun dir(): File = File(app.filesDir, "local_uploads").also { it.mkdirs() }
    private fun index(): File = File(dir(), "uploads.json")

    fun init(context: Context) {
        app = context.applicationContext
        _uploads.value = read()
    }

    fun songs(): List<Song> = _uploads.value.map { it.song(dir()) }

    fun byVideoId(videoId: String): LocalUpload? =
        _uploads.value.firstOrNull { it.videoId == videoId || it.id == videoId.removePrefix("localupload:") }

    fun lyricsFor(videoId: String): String? = byVideoId(videoId)?.lyricsText?.takeIf { it.isNotBlank() }

    suspend fun importAudio(context: Context, uri: Uri, nameHint: String): String = withContext(Dispatchers.IO) {
        val ext = (context.contentResolver.getType(uri)?.substringAfterLast('/') ?: "m4a")
            .replace("mpeg", "mp3").takeIf { it.length in 2..5 } ?: "m4a"
        val name = "audio_${UUID.randomUUID()}.$ext"
        context.contentResolver.openInputStream(uri)!!.use { input ->
            File(dir(), name).outputStream().use { out -> input.copyTo(out) }
        }
        name
    }

    suspend fun importCover(context: Context, uri: Uri): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri).orEmpty()
        val isVideo = type.startsWith("video/") || type == "image/gif"
        val ext = when {
            type == "image/gif" -> "gif"
            type.startsWith("video/") -> "mp4"
            type.endsWith("png") -> "png"
            type.endsWith("webp") -> "webp"
            else -> "jpg"
        }
        val name = "cover_${UUID.randomUUID()}.$ext"
        context.contentResolver.openInputStream(uri)!!.use { input ->
            File(dir(), name).outputStream().use { out -> input.copyTo(out) }
        }
        name to isVideo
    }

    fun add(upload: LocalUpload) {
        val next = listOf(upload) + _uploads.value.filterNot { it.id == upload.id }
        _uploads.value = next
        write(next)
    }

    fun update(upload: LocalUpload) {
        val next = _uploads.value.map { if (it.id == upload.id) upload else it }
        _uploads.value = next
        write(next)
    }

    fun remove(id: String) {
        val victim = _uploads.value.firstOrNull { it.id == id } ?: return
        val next = _uploads.value.filterNot { it.id == id }
        _uploads.value = next
        write(next)
        listOfNotNull(victim.audioFileName, victim.coverFileName, victim.posterFileName)
            .forEach { runCatching { File(dir(), it).delete() } }
    }

    fun markTranscribeTried(id: String, tried: Boolean) {
        val u = byVideoId("localupload:$id") ?: return
        update(u.copy(transcribeTried = tried))
    }

    fun clearStaleTranscribeFlags() {
        val next = _uploads.value.map { if (it.transcribeTried && it.lyricsText.isNullOrBlank()) it.copy(transcribeTried = false) else it }
        if (next != _uploads.value) { _uploads.value = next; write(next) }
    }

    fun buildArtistRefs(artistField: String): List<ArtistRef> =
        artistField.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { ArtistRef(name = it) }

    private fun read(): List<LocalUpload> = runCatching {
        val f = index()
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).mapNotNull { i -> fromJson(arr.optJSONObject(i) ?: return@mapNotNull null) }
    }.getOrDefault(emptyList())

    private fun write(list: List<LocalUpload>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(toJson(it)) }
            index().writeText(arr.toString())
        }
    }

    private fun toJson(u: LocalUpload): JSONObject = JSONObject().apply {
        put("id", u.id); put("title", u.title); put("artist", u.artist)
        put("artistId", u.artistId); put("albumName", u.albumName); put("albumId", u.albumId)
        put("audioFileName", u.audioFileName); put("coverFileName", u.coverFileName)
        put("posterFileName", u.posterFileName); put("coverIsVideo", u.coverIsVideo)
        put("explicit", u.explicit); put("quality", u.quality); put("lyricsText", u.lyricsText)
        put("durationText", u.durationText); put("dateAddedSeconds", u.dateAddedSeconds)
        put("autoTranscribe", u.autoTranscribe); put("transcribeTried", u.transcribeTried)
        put("linkArtist", u.linkArtist); put("linkAlbum", u.linkAlbum)
        val arts = JSONArray(); u.artists.forEach { arts.put(JSONObject().apply { put("name", it.name); put("browseId", it.browseId) }) }
        put("artists", arts)
    }

    private fun fromJson(o: JSONObject): LocalUpload = LocalUpload(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        artistId = o.optString("artistId").takeIf { it.isNotBlank() && it != "null" },
        artists = (0 until (o.optJSONArray("artists")?.length() ?: 0)).mapNotNull { i ->
            val a = o.optJSONArray("artists")?.optJSONObject(i) ?: return@mapNotNull null
            ArtistRef(name = a.optString("name"), browseId = a.optString("browseId").takeIf { it.isNotBlank() && it != "null" })
        },
        albumName = o.optString("albumName").takeIf { it.isNotBlank() && it != "null" },
        albumId = o.optString("albumId").takeIf { it.isNotBlank() && it != "null" },
        audioFileName = o.optString("audioFileName"),
        coverFileName = o.optString("coverFileName").takeIf { it.isNotBlank() && it != "null" },
        posterFileName = o.optString("posterFileName").takeIf { it.isNotBlank() && it != "null" },
        coverIsVideo = o.optBoolean("coverIsVideo", false),
        explicit = o.optBoolean("explicit", false),
        quality = o.optString("quality", "HIGH"),
        lyricsText = o.optString("lyricsText").takeIf { it.isNotBlank() && it != "null" },
        durationText = o.optString("durationText").takeIf { it.isNotBlank() && it != "null" },
        dateAddedSeconds = o.optLong("dateAddedSeconds", System.currentTimeMillis() / 1000),
        autoTranscribe = o.optBoolean("autoTranscribe", false),
        transcribeTried = o.optBoolean("transcribeTried", false),
        linkArtist = o.optBoolean("linkArtist", true),
        linkAlbum = o.optBoolean("linkAlbum", true),
    )
}
