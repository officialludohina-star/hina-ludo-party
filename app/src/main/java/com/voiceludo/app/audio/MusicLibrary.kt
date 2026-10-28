package com.voiceludo.app.audio

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// One song on the phone (MediaStore audio row).
data class MusicSong(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val path: String
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

// A folder on the phone that contains at least one song.
data class MusicFolder(val path: String, val name: String, val songs: List<MusicSong>)

// Songs the user added for the room ("Local Music") + the scanner behind "Local Upload".
object MusicLibrary {
    private const val PREFS = "room_music"
    private const val KEY = "songs"
    private const val MIN_DURATION_MS = 20_000L

    var songs by mutableStateOf<List<MusicSong>>(emptyList())
        private set

    private var loaded = false

    fun permissionName(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, permissionName()) == PackageManager.PERMISSION_GRANTED

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        try {
            val arr = JSONArray(raw)
            val out = ArrayList<MusicSong>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    MusicSong(
                        o.getLong("id"), o.optString("title"), o.optString("artist"),
                        o.optLong("dur"), o.optString("path")
                    )
                )
            }
            songs = out
        } catch (_: Exception) {
        }
    }

    private fun save(ctx: Context) {
        val arr = JSONArray()
        for (s in songs) {
            arr.put(
                JSONObject().put("id", s.id).put("title", s.title).put("artist", s.artist)
                    .put("dur", s.durationMs).put("path", s.path)
            )
        }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    // Returns how many new songs were added (already-added songs are skipped).
    fun addSongs(ctx: Context, list: List<MusicSong>): Int {
        val have = songs.map { it.id }.toHashSet()
        val fresh = list.filter { it.id !in have }
        if (fresh.isEmpty()) return 0
        songs = songs + fresh
        save(ctx)
        return fresh.size
    }

    fun remove(ctx: Context, song: MusicSong) {
        songs = songs.filter { it.id != song.id }
        save(ctx)
    }

    // Finds every folder that has music in it. Blocking: call from a background thread.
    fun scanFolders(ctx: Context): List<MusicFolder> {
        val result = LinkedHashMap<String, MutableList<MusicSong>>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA
        )
        val selection = "${MediaStore.Audio.Media.DURATION} >= ? AND " +
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0"
        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection,
                arrayOf(MIN_DURATION_MS.toString()), "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (c.moveToNext()) {
                    val path = c.getString(iData) ?: continue
                    val dir = File(path).parent ?: continue
                    var artist = c.getString(iArtist) ?: ""
                    if (artist == "<unknown>") artist = ""
                    val title = (c.getString(iTitle) ?: "").ifBlank { File(path).nameWithoutExtension }
                    result.getOrPut(dir) { ArrayList() }
                        .add(MusicSong(c.getLong(iId), title, artist, c.getLong(iDur), path))
                }
            }
        } catch (_: Exception) {
        }
        return result.entries
            .map { (dir, list) -> MusicFolder(dir, File(dir).name, list.sortedBy { it.title.lowercase() }) }
            .sortedByDescending { it.songs.size }
    }
}
