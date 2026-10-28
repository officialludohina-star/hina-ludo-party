package com.voiceludo.app.audio

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ============================================================================
// Phone ke gaane: permission, folders scan, "Local Music" list aur "My Playlist".
//  - Permission: Android 13+ READ_MEDIA_AUDIO, usse purane phones par READ_EXTERNAL_STORAGE
//  - scanFolders(): sirf wo folders jin mein audio files hain (song count ke sath)
//  - library  = user ne "Local Upload" se jo gaane add kiye (Local Music tab)
//  - playlist = library mein se user ke chune hue gaane (My Playlist tab)
// ============================================================================
data class MusicSong(
    val uri: String,
    val title: String,
    val artist: String,
    val folderPath: String,
    val durationMs: Long
)

data class MusicFolder(val path: String, val name: String, val songs: List<MusicSong>)

object MusicLibrary {
    private const val PREFS = "music_prefs"
    private const val KEY_LIBRARY = "library"
    private const val KEY_PLAYLIST = "playlist"
    private const val MIN_DURATION_MS = 5_000L // ringtone / notification jaisi chhoti awazein na aayein

    val library = mutableStateListOf<MusicSong>()
    val playlist = mutableStateListOf<String>() // song uri
    private var loaded = false

    fun permissionName(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, permissionName()) == PackageManager.PERMISSION_GRANTED

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            val arr = JSONArray(sp.getString(KEY_LIBRARY, "[]"))
            library.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                library.add(
                    MusicSong(
                        o.getString("uri"), o.optString("title"), o.optString("artist"),
                        o.optString("folder"), o.optLong("dur")
                    )
                )
            }
            val pl = JSONArray(sp.getString(KEY_PLAYLIST, "[]"))
            playlist.clear()
            for (i in 0 until pl.length()) playlist.add(pl.getString(i))
        } catch (_: Exception) {
            library.clear(); playlist.clear()
        }
    }

    private fun save(ctx: Context) {
        val arr = JSONArray()
        library.forEach { s ->
            arr.put(
                JSONObject().put("uri", s.uri).put("title", s.title).put("artist", s.artist)
                    .put("folder", s.folderPath).put("dur", s.durationMs)
            )
        }
        val pl = JSONArray()
        playlist.forEach { pl.put(it) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIBRARY, arr.toString()).putString(KEY_PLAYLIST, pl.toString()).apply()
    }

    /** Phone ke saare audio, folder ke hisaab se. Sirf wo folders jin mein kam se kam ek gaana ho. */
    @Suppress("DEPRECATION")
    fun scanFolders(ctx: Context): List<MusicFolder> {
        if (!hasPermission(ctx)) return emptyList()
        val all = ArrayList<MusicSong>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_RINGTONE}=0 AND ${MediaStore.Audio.Media.IS_NOTIFICATION}=0 " +
            "AND ${MediaStore.Audio.Media.IS_ALARM}=0 AND ${MediaStore.Audio.Media.DURATION}>=$MIN_DURATION_MS"
        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext()) {
                    val path = c.getString(iData) ?: ""
                    val artist = c.getString(iArtist)?.takeUnless { it == "<unknown>" } ?: ""
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(iId)).toString()
                    val title = c.getString(iTitle)?.takeIf { it.isNotBlank() } ?: File(path).nameWithoutExtension
                    all.add(MusicSong(uri, title, artist, File(path).parent ?: "", c.getLong(iDur)))
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return all.groupBy { it.folderPath }
            .filter { it.value.isNotEmpty() }
            .map { (p, songs) -> MusicFolder(p, File(p).name.ifBlank { p }, songs) }
            .sortedByDescending { it.songs.size }
    }

    /** Chune hue gaane Local Music mein jodta hai (pehle se maujood dobara nahi judte). Naye gaano ki ginti lautata hai. */
    fun addSongs(ctx: Context, songs: List<MusicSong>): Int {
        val have = library.map { it.uri }.toHashSet()
        val fresh = songs.filter { have.add(it.uri) }
        library.addAll(fresh)
        save(ctx)
        return fresh.size
    }

    fun deleteSongs(ctx: Context, uris: Set<String>) {
        library.removeAll { it.uri in uris }
        playlist.removeAll { it in uris }
        save(ctx)
    }

    fun addToPlaylist(ctx: Context, uris: Set<String>): Int {
        var n = 0
        library.filter { it.uri in uris }.forEach { if (it.uri !in playlist) { playlist.add(it.uri); n++ } }
        save(ctx)
        return n
    }

    fun removeFromPlaylist(ctx: Context, uris: Set<String>) {
        playlist.removeAll { it in uris }
        save(ctx)
    }
}
