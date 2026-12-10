package com.voiceludo.app.ui.voiceparty

import androidx.compose.ui.graphics.drawscope.rotate
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.audio.LoopMode
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.cfgOverride
import com.voiceludo.app.audio.MusicFolder
import com.voiceludo.app.audio.MusicLibrary
import com.voiceludo.app.audio.MusicSong
import com.voiceludo.app.audio.RoomMusicPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MusicBgTop: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_bgTop", Color(0xFF1F8F6E))
private val MusicBgBottom: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_bgBottom", Color(0xFF136B57))
private val MusicCard: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_card", Color(0xFFE9F5EE))
private val MusicText: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_text", Color(0xFF3F8470))
private val MusicSub: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_sub", Color(0xFF6FA593))
private val MusicAccent: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_accent", Color(0xFF8CF0B8))
private val MusicYellow: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_yellow", Color(0xFFFFD84A))
private val MusicYellowDark: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_btnBottom", Color(0xFFF0A800))
private val PlayerBg: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_playerBg", Color(0xF2102A33))
private val PlayerCyan: Color get() = com.voiceludo.app.ui.common.cfgColor("mu_playerAccent", Color(0xFF2FB8E6))

private fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

// Full-screen "Local Music" page: song list + player, "Local Upload" -> folders with music -> pick songs.
@Composable
fun RoomMusicOverlay(navController: androidx.navigation.NavController, modifier: Modifier = Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0 = Local Music list, 1 = folders that contain music, 2 = songs of one folder
    var page by remember { mutableStateOf(0) }
    var folders by remember { mutableStateOf<List<MusicFolder>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<MusicFolder?>(null) }
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var editMode by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { MusicLibrary.load(context) }

    fun scan() {
        scanning = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { MusicLibrary.scanFolders(context) }
            folders = r
            scanning = false
        }
    }

    BackHandler {
        when (page) {
            2 -> { page = 1; picked = emptySet() }
            1 -> page = 0
            else -> onClose()
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(MusicBgTop, MusicBgBottom)))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
    ) {
        // Admin panel: Screens > "Room: Music" — wallpaper / rang (default gradient uske peeche rehta hai)
        com.voiceludo.app.ui.common.ConfigScreenBackground("roomMusic")
        // Admin: Screens > "Room: Music upload / folders" — Local Upload / folder / song-select pages ka alag wallpaper
        if (page != 0) com.voiceludo.app.ui.common.ConfigScreenBackground("roomMusicUpload")
        Column(modifier.fillMaxSize()) {
            // ---- top bar ----
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp, start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.voiceludo.app.ui.common.CfgIcon(
                    "rmMusicBack", 46.dp, 46.dp,
                    onTap = {
                        when (page) {
                            2 -> { page = 1; picked = emptySet() }
                            1 -> page = 0
                            else -> onClose()
                        }
                    }
                ) {
                    Text("\u2190", color = MusicAccent, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Text(
                    when (page) {
                        0 -> com.voiceludo.app.ui.common.cfgLabel("rmMusicTitle", "Local Music")
                        1 -> com.voiceludo.app.ui.common.cfgLabel("rmMusicUploadTitle", "Local Upload")
                        else -> openFolder?.name ?: ""
                    },
                    color = MusicAccent,
                    fontSize = com.voiceludo.app.ui.common.cfgFont(if (page == 1) "rmMusicUploadTitle" else "rmMusicTitle", 22).sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(46.dp))
            }

            when (page) {
                0 -> LocalMusicPage(
                    editMode = editMode,
                    onToggleEdit = { editMode = !editMode },
                    onUpload = { page = 1; scan() },
                    modifier = Modifier.weight(1f)
                )
                1 -> FolderListPage(
                    folders = folders, scanning = scanning,
                    onScan = { scan() },
                    onOpen = { openFolder = it; picked = emptySet(); page = 2 },
                    modifier = Modifier.weight(1f)
                )
                else -> FolderSongsPage(
                    folder = openFolder,
                    picked = picked,
                    onPickedChange = { picked = it },
                    onAdd = { list ->
                        val n = MusicLibrary.addSongs(context, list)
                        Toast.makeText(
                            context,
                            if (n > 0) "$n song${if (n == 1) "" else "s"} added to Local Music." else "These songs are already in Local Music.",
                            Toast.LENGTH_SHORT
                        ).show()
                        picked = emptySet()
                        page = 0
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        // Admin ke extra icon / image / text / button (Screens > Room: Music)
        com.voiceludo.app.ui.common.ConfigScreenElements("roomMusic", navController)
        if (page != 0) com.voiceludo.app.ui.common.ConfigScreenElements("roomMusicUpload", navController)
    }
}

@Composable
private fun LocalMusicPage(editMode: Boolean, onToggleEdit: () -> Unit, onUpload: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val songs = MusicLibrary.songs
    val cur = RoomMusicPlayer.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("All: ${songs.size}", color = MusicAccent, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            if (songs.isNotEmpty()) {
                Text(
                    if (editMode) "Done" else "Edit Song", color = MusicAccent, fontSize = 15.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33000000))
                        .clickable { onToggleEdit() }.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }
        if (songs.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No songs yet.\nTap \"Local Upload\" to add songs from your phone.",
                    color = MusicAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(songs, key = { it.id }) { s ->
                    val isCur = cur != null && cur.id == s.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (isCur) Brush.horizontalGradient(listOf(Color(0xFFD6F5A8), Color(0xFF9BE3A4))) else Brush.horizontalGradient(listOf(MusicCard, MusicCard)))
                            .clickable {
                                if (editMode) return@clickable
                                if (isCur) RoomMusicPlayer.togglePause()
                                else RoomMusicPlayer.play(context, s, songs)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = MusicText, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (s.artist.isNotBlank()) {
                                Text(s.artist, color = MusicSub, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (editMode) {
                            com.voiceludo.app.ui.voiceparty.GameCloseIcon(25.dp, Modifier.clickable {
                                    if (isCur) RoomMusicPlayer.stop()
                                    MusicLibrary.remove(context, s)
                                }.padding(8.dp))
                        } else {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFCDF3E3)),
                                contentAlignment = Alignment.Center
                            ) { PlayPauseIcon(isCur && RoomMusicPlayer.playing, 18.dp, Color(0xFF22A07C)) }
                        }
                    }
                }
            }
        }
        if (cur != null) MusicPlayerPanel()
        YellowButton(com.voiceludo.app.ui.common.cfgLabel("rmMusicUploadBtn", "Local Upload"), onUpload)
    }
}

@Composable
private fun FolderListPage(folders: List<MusicFolder>, scanning: Boolean, onScan: () -> Unit, onOpen: (MusicFolder) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        if (folders.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (scanning) "Scanning your phone for music..." else "No folders with music were found.\nTap Scan to search again.",
                    color = MusicAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(folders, key = { it.path }) { f ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MusicCard)
                            .clickable { onOpen(f) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("\uD83D\uDCC1", fontSize = 30.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = MusicText, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${f.songs.size} Song${if (f.songs.size == 1) "" else "s"}, ${f.path}",
                                color = MusicSub, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        YellowButton(if (scanning) "Scanning..." else "Scan", { if (!scanning) onScan() })
    }
}

@Composable
private fun FolderSongsPage(
    folder: MusicFolder?, picked: Set<Long>, onPickedChange: (Set<Long>) -> Unit,
    onAdd: (List<MusicSong>) -> Unit, modifier: Modifier
) {
    val songs = folder?.songs ?: emptyList()
    val added = MusicLibrary.songs.map { it.id }.toHashSet()
    val selectable = songs.filter { it.id !in added }
    val allPicked = selectable.isNotEmpty() && selectable.all { it.id in picked }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp).clickable(enabled = selectable.isNotEmpty()) {
                onPickedChange(if (allPicked) emptySet() else selectable.map { it.id }.toSet())
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = allPicked, onCheckedChange = null, enabled = selectable.isNotEmpty(),
                colors = CheckboxDefaults.colors(checkedColor = MusicYellow, uncheckedColor = MusicAccent, checkmarkColor = Color(0xFF7A5200))
            )
            Spacer(Modifier.width(8.dp))
            Text("Select All", color = MusicAccent, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text("${songs.size} songs", color = MusicAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(songs, key = { it.id }) { s ->
                val isAdded = s.id in added
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MusicCard)
                        .clickable(enabled = !isAdded) {
                            onPickedChange(if (s.id in picked) picked - s.id else picked + s.id)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isAdded || s.id in picked, onCheckedChange = null, enabled = !isAdded,
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF22A07C), uncheckedColor = MusicSub, checkmarkColor = Color.White)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = MusicText, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (s.artist.isNotBlank()) s.artist + "  \u2022  " else "") + fmtTime(s.durationMs),
                            color = MusicSub, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isAdded) Text("Added", color = MusicSub, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        val n = picked.size
        YellowButton(
            if (n > 0) "Add Selected ($n)" else "Add Selected",
            { if (n > 0) onAdd(songs.filter { it.id in picked }) },
            enabled = n > 0
        )
    }
}

// Player: title, seek bar, loop / previous / play / next, volume.
@Composable
private fun MusicPlayerPanel() {
    val context = LocalContext.current
    val song = RoomMusicPlayer.current ?: return
    val dur = RoomMusicPlayer.durationMs
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val frac = if (dur > 0) (RoomMusicPlayer.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White, activeTrackColor = PlayerCyan, inactiveTrackColor = com.voiceludo.app.ui.common.cfgColor("mu_track", Color(0x553A6670))
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp)).background(PlayerBg).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                song.title, color = PlayerCyan, fontSize = 17.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            // stop = switch the music off for the room
            Box(
                Modifier.cfgElement("rmMusicStop").size(34.dp).clip(CircleShape).clickable { RoomMusicPlayer.stop() }.cfgOverride("rmMusicStop"),
                contentAlignment = Alignment.Center
            ) {
                val stopArt = com.voiceludo.app.ui.common.cfgImage("rmMusicStop")
                if (stopArt.isNotBlank()) com.voiceludo.app.ui.common.RemoteArt(stopArt, Modifier.size(24.dp), androidx.compose.ui.layout.ContentScale.Fit)
                else Text("\u25A0", color = PlayerCyan, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
        Slider(
            value = if (dragging) dragValue else frac,
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = { RoomMusicPlayer.seekTo((dragValue * dur).toLong()); dragging = false },
            colors = sliderColors, modifier = Modifier.fillMaxWidth().height(24.dp)
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmtTime(if (dragging) (dragValue * dur).toLong() else RoomMusicPlayer.positionMs), color = com.voiceludo.app.ui.common.cfgColor("mu_playerTime", Color(0xFF6FA7B5)), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(fmtTime(dur), color = com.voiceludo.app.ui.common.cfgColor("mu_playerTime", Color(0xFF6FA7B5)), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) {
            val loopKey = if (RoomMusicPlayer.loopMode == LoopMode.ONE) "rmMusicLoopOne" else "rmMusicLoopAll"
            val loopArt = com.voiceludo.app.ui.common.cfgImage(loopKey)
            if (loopArt.isNotBlank()) {
                Box(Modifier.cfgElement(loopKey).size(40.dp).clickable { RoomMusicPlayer.toggleLoop() }.cfgOverride(loopKey), contentAlignment = Alignment.Center) {
                    com.voiceludo.app.ui.common.RemoteArt(loopArt, Modifier.size(28.dp), androidx.compose.ui.layout.ContentScale.Fit)
                }
            } else Text(
                if (RoomMusicPlayer.loopMode == LoopMode.ONE) "\uD83D\uDD02" else "\uD83D\uDD01", fontSize = 24.sp,
                modifier = Modifier.cfgElement(loopKey).clickable {
                    RoomMusicPlayer.toggleLoop()
                    Toast.makeText(
                        context,
                        if (RoomMusicPlayer.loopMode == LoopMode.ONE) "Repeat: current song" else "Repeat: all songs",
                        Toast.LENGTH_SHORT
                    ).show()
                }.cfgOverride(loopKey).padding(8.dp)
            )
            Box(Modifier.cfgElement("rmMusicPrev").size(44.dp).clickable { RoomMusicPlayer.skip(-1) }.cfgOverride("rmMusicPrev"), contentAlignment = Alignment.Center) { SkipIcon(false, 26.dp, PlayerCyan) }
            Box(
                Modifier.cfgElement(if (RoomMusicPlayer.playing) "rmMusicPause" else "rmMusicPlay").size(56.dp).clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(com.voiceludo.app.ui.common.cfgColor("mu_playTop", Color(0xFF1E9BE0)), com.voiceludo.app.ui.common.cfgColor("mu_playBottom", Color(0xFF2FD0D8)))))
                    .clickable { RoomMusicPlayer.togglePause() }.cfgOverride(if (RoomMusicPlayer.playing) "rmMusicPause" else "rmMusicPlay"),
                contentAlignment = Alignment.Center
            ) { PlayPauseIcon(RoomMusicPlayer.playing, 26.dp, Color.White) }
            Box(Modifier.cfgElement("rmMusicNext").size(44.dp).clickable { RoomMusicPlayer.skip(1) }.cfgOverride("rmMusicNext"), contentAlignment = Alignment.Center) { SkipIcon(true, 26.dp, PlayerCyan) }
            Spacer(Modifier.width(40.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.rmb_speaker_on), null, Modifier.size(14.dp).alpha(0.6f))
            Slider(
                value = RoomMusicPlayer.volume, onValueChange = { RoomMusicPlayer.volume = it },
                colors = sliderColors, modifier = Modifier.weight(1f).height(24.dp).padding(horizontal = 6.dp)
            )
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.rmb_speaker_on), null, Modifier.size(20.dp).alpha(0.9f))
        }
    }
}

@Composable
private fun YellowButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.55f)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(com.voiceludo.app.ui.common.cfgColor("mu_btnTop", Color(0xFFFFF04D)), MusicYellowDark)))
                .clickable(enabled = enabled) { onClick() },
            contentAlignment = Alignment.Center
        ) { Text(text, color = com.voiceludo.app.ui.common.cfgColor("mu_btnText", Color(0xFF9A6A00)), fontSize = 22.sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun PlayPauseIcon(playing: Boolean, dp: Dp, color: Color) {
    val art = com.voiceludo.app.ui.common.cfgImage(if (playing) "rmMusicPause" else "rmMusicPlay")
    if (art.isNotBlank()) { com.voiceludo.app.ui.common.RemoteArt(art, Modifier.size(dp), androidx.compose.ui.layout.ContentScale.Fit); return }
    Canvas(Modifier.size(dp)) {
        val w = size.width
        if (playing) {
            drawRect(color, Offset(w * 0.2f, w * 0.14f), Size(w * 0.2f, w * 0.72f))
            drawRect(color, Offset(w * 0.6f, w * 0.14f), Size(w * 0.2f, w * 0.72f))
        } else {
            val p = Path().apply {
                moveTo(w * 0.26f, w * 0.12f); lineTo(w * 0.88f, w * 0.5f); lineTo(w * 0.26f, w * 0.88f); close()
            }
            drawPath(p, color)
        }
    }
}

@Composable
private fun SkipIcon(next: Boolean, dp: Dp, color: Color) {
    val art = com.voiceludo.app.ui.common.cfgImage(if (next) "rmMusicNext" else "rmMusicPrev")
    if (art.isNotBlank()) { com.voiceludo.app.ui.common.RemoteArt(art, Modifier.size(dp), androidx.compose.ui.layout.ContentScale.Fit); return }
    Canvas(Modifier.size(dp)) {
        val w = size.width
        fun fx(x: Float) = if (next) x * w else w - x * w
        val p = Path().apply {
            moveTo(fx(0.1f), w * 0.15f); lineTo(fx(0.7f), w * 0.5f); lineTo(fx(0.1f), w * 0.85f); close()
        }
        drawPath(p, color)
        val barX = if (next) w * 0.76f else w * 0.14f
        drawRect(color, Offset(barX, w * 0.15f), Size(w * 0.1f, w * 0.7f))
    }
}


// Room mein Music icon par tap (jab music chal raha ho): neeche poora player khulta hai —
// gaane ka naam, ⚙ (gaano ki list), ⏻ (music band), chalne ki patti + waqt, repeat (1 = yahi gaana),
// pichla / play-pause / agla, ☰♪ (playlist), aur awaaz ki patti. Bahar tap = band (music chalta rehta hai).
@Composable
fun RoomMusicMini(modifier: Modifier = Modifier, onClose: () -> Unit, onOpenList: () -> Unit) {
    val context = LocalContext.current
    val song = RoomMusicPlayer.current ?: return
    val dur = RoomMusicPlayer.durationMs
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val frac = if (dur > 0) (RoomMusicPlayer.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val timeColor = com.voiceludo.app.ui.common.cfgColor("mu_playerTime", Color(0xFF6FA7B5))
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White, activeTrackColor = PlayerCyan,
        inactiveTrackColor = com.voiceludo.app.ui.common.cfgColor("mu_track", Color(0x553A6670))
    )
    val noRipple = remember { MutableInteractionSource() }
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(com.voiceludo.app.ui.common.cfgColor("mu_miniBg", Color(0xF5101C24)))
            .clickable(interactionSource = noRipple, indication = null) { } // panel par tap se band na ho
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
    ) {
        // ---- naam + ⚙ + ⏻ ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                song.title, color = PlayerCyan, fontSize = 18.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { onOpenList() }, contentAlignment = Alignment.Center) {
                MiniGearIcon(28.dp, PlayerCyan)
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { RoomMusicPlayer.stop(); onClose() },
                contentAlignment = Alignment.Center
            ) { MiniPowerIcon(28.dp, PlayerCyan) }
        }
        // Mic mute ho to gaana room tak nahi jata (VoiceEngine) — user ko saaf batao
        if (!com.voiceludo.app.audio.VoiceEngine.micOn) {
            Text(
                "\uD83D\uDD07 Mic is muted \u2014 only you hear this song. Unmute to play it for the room.",
                color = Color(0xFFFFC94D), fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        // ---- chalne ki patti ----
        Slider(
            value = if (dragging) dragValue else frac,
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = { RoomMusicPlayer.seekTo((dragValue * dur).toLong()); dragging = false },
            colors = sliderColors, modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmtTime(if (dragging) (dragValue * dur).toLong() else RoomMusicPlayer.positionMs), color = timeColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(fmtTime(dur), color = timeColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        // ---- repeat / pichla / play / agla / playlist ----
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable {
                    RoomMusicPlayer.toggleLoop()
                    Toast.makeText(
                        context,
                        if (RoomMusicPlayer.loopMode == LoopMode.ONE) "Repeat: current song" else "Repeat: all songs",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                contentAlignment = Alignment.Center
            ) {
                MiniRepeatIcon(32.dp, PlayerCyan)
                if (RoomMusicPlayer.loopMode == LoopMode.ONE) Text("1", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            Box(Modifier.size(52.dp).clip(CircleShape).clickable { RoomMusicPlayer.skip(-1) }, contentAlignment = Alignment.Center) { SkipIcon(false, 30.dp, PlayerCyan) }
            Box(
                Modifier.size(80.dp).clip(CircleShape).background(PlayerCyan.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(com.voiceludo.app.ui.common.cfgColor("mu_playTop", Color(0xFF1E9BE0)), com.voiceludo.app.ui.common.cfgColor("mu_playBottom", Color(0xFF2FD0D8)))))
                        .clickable { RoomMusicPlayer.togglePause() },
                    contentAlignment = Alignment.Center
                ) { PlayPauseIcon(RoomMusicPlayer.playing, 28.dp, Color.White) }
            }
            Box(Modifier.size(52.dp).clip(CircleShape).clickable { RoomMusicPlayer.skip(1) }, contentAlignment = Alignment.Center) { SkipIcon(true, 30.dp, PlayerCyan) }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { onOpenList() }, contentAlignment = Alignment.Center) {
                MiniPlaylistIcon(32.dp, PlayerCyan)
            }
        }
        // ---- awaaz ----
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { RoomMusicPlayer.volume = (RoomMusicPlayer.volume - 0.1f).coerceIn(0f, 1f) },
                contentAlignment = Alignment.Center
            ) { MiniSpeakerIcon(24.dp, PlayerCyan.copy(alpha = 0.75f), loud = false) }
            Slider(
                value = RoomMusicPlayer.volume, onValueChange = { RoomMusicPlayer.volume = it },
                colors = sliderColors, modifier = Modifier.weight(1f).height(28.dp).padding(horizontal = 6.dp)
            )
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { RoomMusicPlayer.volume = (RoomMusicPlayer.volume + 0.1f).coerceIn(0f, 1f) },
                contentAlignment = Alignment.Center
            ) { MiniSpeakerIcon(26.dp, PlayerCyan.copy(alpha = 0.75f), loud = true) }
        }
    }
}

// ---- player ke chhote icons (khud bane hue — koi kati hui tasveer nahi) ----
@Composable
private fun MiniGearIcon(dp: Dp, color: Color) {
    Canvas(Modifier.size(dp)) {
        val w = size.width
        val c = Offset(w / 2f, w / 2f)
        val stroke = w * 0.11f
        for (i in 0 until 8) {
            rotate(i * 45f, c) {
                drawRoundRect(
                    color, topLeft = Offset(w * 0.42f, w * 0.04f), size = Size(w * 0.16f, w * 0.2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.04f)
                )
            }
        }
        drawCircle(color, radius = w * 0.3f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawCircle(color, radius = w * 0.1f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 0.8f))
    }
}

@Composable
private fun MiniPowerIcon(dp: Dp, color: Color) {
    Canvas(Modifier.size(dp)) {
        val w = size.width
        val st = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.11f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(color, -60f, 300f, false, topLeft = Offset(w * 0.12f, w * 0.14f), size = Size(w * 0.76f, w * 0.76f), style = st)
        drawLine(color, Offset(w / 2f, w * 0.06f), Offset(w / 2f, w * 0.46f), strokeWidth = w * 0.11f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

@Composable
private fun MiniRepeatIcon(dp: Dp, color: Color) {
    Canvas(Modifier.size(dp)) {
        val w = size.width
        val sw = w * 0.09f
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        // upar: baayen se daayen, phir teer
        drawLine(color, Offset(w * 0.18f, w * 0.56f), Offset(w * 0.18f, w * 0.34f), sw, cap)
        drawLine(color, Offset(w * 0.18f, w * 0.34f), Offset(w * 0.74f, w * 0.34f), sw, cap)
        drawPath(Path().apply { moveTo(w * 0.70f, w * 0.20f); lineTo(w * 0.88f, w * 0.34f); lineTo(w * 0.70f, w * 0.48f); close() }, color)
        // neeche: daayen se baayen, phir teer
        drawLine(color, Offset(w * 0.82f, w * 0.44f), Offset(w * 0.82f, w * 0.66f), sw, cap)
        drawLine(color, Offset(w * 0.82f, w * 0.66f), Offset(w * 0.26f, w * 0.66f), sw, cap)
        drawPath(Path().apply { moveTo(w * 0.30f, w * 0.52f); lineTo(w * 0.12f, w * 0.66f); lineTo(w * 0.30f, w * 0.80f); close() }, color)
    }
}

@Composable
private fun MiniPlaylistIcon(dp: Dp, color: Color) {
    Canvas(Modifier.size(dp)) {
        val w = size.width
        val sw = w * 0.09f
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        drawLine(color, Offset(w * 0.1f, w * 0.2f), Offset(w * 0.9f, w * 0.2f), sw, cap)
        drawLine(color, Offset(w * 0.1f, w * 0.42f), Offset(w * 0.9f, w * 0.42f), sw, cap)
        drawLine(color, Offset(w * 0.1f, w * 0.64f), Offset(w * 0.5f, w * 0.64f), sw, cap)
        drawLine(color, Offset(w * 0.1f, w * 0.86f), Offset(w * 0.44f, w * 0.86f), sw, cap)
        // ♪
        drawCircle(color, radius = w * 0.11f, center = Offset(w * 0.66f, w * 0.84f))
        drawLine(color, Offset(w * 0.76f, w * 0.84f), Offset(w * 0.76f, w * 0.52f), sw * 0.9f, cap)
        drawLine(color, Offset(w * 0.76f, w * 0.52f), Offset(w * 0.92f, w * 0.60f), sw * 0.9f, cap)
    }
}

@Composable
private fun MiniSpeakerIcon(dp: Dp, color: Color, loud: Boolean) {
    Canvas(Modifier.size(dp)) {
        val w = size.width
        drawPath(Path().apply {
            moveTo(w * 0.08f, w * 0.38f); lineTo(w * 0.28f, w * 0.38f); lineTo(w * 0.52f, w * 0.16f)
            lineTo(w * 0.52f, w * 0.84f); lineTo(w * 0.28f, w * 0.62f); lineTo(w * 0.08f, w * 0.62f); close()
        }, color)
        val st = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.08f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(color, -45f, 90f, false, topLeft = Offset(w * 0.40f, w * 0.30f), size = Size(w * 0.40f, w * 0.40f), style = st)
        if (loud) drawArc(color, -45f, 90f, false, topLeft = Offset(w * 0.34f, w * 0.14f), size = Size(w * 0.72f, w * 0.72f), style = st)
    }
}
