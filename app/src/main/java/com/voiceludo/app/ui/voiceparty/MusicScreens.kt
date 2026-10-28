package com.voiceludo.app.ui.voiceparty

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.audio.MusicFolder
import com.voiceludo.app.audio.MusicLibrary
import com.voiceludo.app.audio.MusicPlayer
import com.voiceludo.app.audio.MusicSong
import com.voiceludo.app.audio.SoundManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================================================================
// Room ka Music screen (reference screenshots ke mutabiq):
//   Local Music / My Playlist tabs, search, "All: N", "Edit Song", gaana + play button,
//   neeche "Local Upload"  ->  folders list (sirf wo folders jin mein music hai) + "Scan"
//   folder par tap -> uske saare gaane select (Select All) -> Add
// Gaana bajane ke liye mic seat par baithna zaroori hai (awaz room mein seat se hi jati hai).
// Saare messages official English mein.
// ============================================================================
private val MsBgTop = Color(0xFF0E5C49)
private val MsBgBottom = Color(0xFF1F8F6E)
private val MsCard = Color(0xFFE5F5EE)
private val MsTitle = Color(0xFF2F7D69)
private val MsSub = Color(0xFF6DB5A0)
private val MsAccent = Color(0xFF6FF5C0)
private val MsYellowTop = Color(0xFFFFE53B)
private val MsYellowBottom = Color(0xFFFFB300)
private val MsYellowText = Color(0xFFB36A00)

private fun msToast(ctx: android.content.Context, m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

@Composable
internal fun MusicOverlay(canPlay: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier, onPlayStarted: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    MusicLibrary.load(context)

    var hasPerm by remember { mutableStateOf(MusicLibrary.hasPermission(context)) }
    var askedOnce by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasPerm = ok
        if (!ok) msToast(context, "Permission denied. Music files cannot be shown without access to your audio files.")
    }
    LaunchedEffect(Unit) {
        if (!hasPerm && !askedOnce) { askedOnce = true; permLauncher.launch(MusicLibrary.permissionName()) }
    }
    DisposableEffect(Unit) {
        MusicPlayer.onMessage = { msToast(context, it) }
        onDispose { MusicPlayer.onMessage = null }
    }

    var page by remember { mutableStateOf(if (MusicLibrary.library.isEmpty()) "folders" else "main") } // main | folders | folder
    var tab by remember { mutableStateOf(0) } // 0 = Local Music, 1 = My Playlist
    var folders by remember { mutableStateOf<List<MusicFolder>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<MusicFolder?>(null) }

    fun scan(announce: Boolean) {
        if (scanning) return
        scanning = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { MusicLibrary.scanFolders(context) }
            folders = r
            scanning = false
            if (announce) {
                msToast(
                    context,
                    if (r.isEmpty()) "No music folders were found on this device."
                    else "Scan complete. ${r.size} folder(s) with music found."
                )
            }
        }
    }
    LaunchedEffect(hasPerm) { if (hasPerm) scan(false) }

    BackHandler {
        when (page) {
            "folder" -> page = "folders"
            "folders" -> if (MusicLibrary.library.isNotEmpty()) page = "main" else onClose()
            else -> onClose()
        }
    }

    Box(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MsBgTop, MsBgBottom)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        if (!hasPerm) {
            MsPermissionGate(
                onBack = onClose,
                onAllow = {
                    // Agar Android ab dialog nahi dikhata (do baar deny), to app settings khol do
                    permLauncher.launch(MusicLibrary.permissionName())
                },
                onSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            )
        } else when (page) {
            "folders" -> MsFoldersPage(
                folders = folders, scanning = scanning,
                onBack = { if (MusicLibrary.library.isNotEmpty()) page = "main" else onClose() },
                onScan = { scan(true) },
                onOpen = { openFolder = it; page = "folder" }
            )
            "folder" -> {
                val f = openFolder
                if (f == null) LaunchedEffect(Unit) { page = "folders" } else MsFolderPage(
                    folder = f,
                    onBack = { page = "folders" },
                    onAdd = { picked ->
                        val n = MusicLibrary.addSongs(context, picked)
                        msToast(
                            context,
                            if (n > 0) "$n song(s) added to Local Music." else "These songs are already in Local Music."
                        )
                        tab = 0
                        page = "main"
                    }
                )
            }
            else -> MsMainPage(
                canPlay = canPlay, tab = tab, onTab = { tab = it },
                onBack = onClose, onUpload = { page = "folders"; scan(false) }, onPlayStarted = onPlayStarted
            )
        }
    }
}

// ---------------------------------------------------------------- permission
@Composable
private fun MsPermissionGate(onBack: () -> Unit, onAllow: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        MsHeaderBar(onBack) { Text("Music", color = MsAccent, fontSize = 24.sp, fontWeight = FontWeight.Black) }
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Text("\uD83C\uDFB5", fontSize = 54.sp)
            Spacer(Modifier.height(14.dp))
            Text(
                "Allow access to your music files", color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Black, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Voice Ludo Party needs permission to read the audio files on your phone so you can play your songs in the room.",
                color = Color(0xFFCFF5E6), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            MsYellowButton("Allow Access", Modifier.width(220.dp)) { onAllow() }
            Spacer(Modifier.height(12.dp))
            Text(
                "Open App Settings", color = MsAccent, fontSize = 15.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { onSettings() }.padding(10.dp)
            )
        }
    }
}

// ---------------------------------------------------------------- Local Music / My Playlist
@Composable
private fun MsMainPage(
    canPlay: Boolean, tab: Int, onTab: (Int) -> Unit, onBack: () -> Unit, onUpload: () -> Unit, onPlayStarted: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    val base: List<MusicSong> =
        if (tab == 0) MusicLibrary.library.toList()
        else MusicLibrary.playlist.mapNotNull { u -> MusicLibrary.library.firstOrNull { it.uri == u } }
    val shown = if (query.isBlank()) base else base.filter {
        it.title.contains(query.trim(), ignoreCase = true) || it.artist.contains(query.trim(), ignoreCase = true)
    }

    fun play(s: MusicSong) {
        SoundManager.playClick()
        val cur = MusicPlayer.current
        when {
            cur?.uri == s.uri -> MusicPlayer.togglePause()
            !canPlay -> msToast(context, "Please take a mic seat to play music in the room.")
            else -> { MusicPlayer.play(context, s, shown); onPlayStarted() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        MsHeaderBar(onBack) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Local Music", "My Playlist").forEachIndexed { i, t ->
                    Text(
                        t, fontSize = 22.sp, fontWeight = FontWeight.Black,
                        color = if (tab == i) Color.White else Color(0xFF7DE0B8),
                        modifier = Modifier.clickable {
                            SoundManager.playClick(); editing = false; selected.clear(); onTab(i)
                        }.padding(vertical = 6.dp)
                    )
                }
            }
        }
        // search
        Box(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(46.dp)
                .clip(RoundedCornerShape(23.dp)).background(Color(0x66000000)).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("\uD83D\uDD0D", fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search for songs or artists", color = Color(0xFF3F8F78), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("All: ${base.size}", color = MsAccent, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF1D7C63))
                    .border(1.dp, Color(0xFF2FA183), RoundedCornerShape(16.dp))
                    .clickable { SoundManager.playClick(); editing = !editing; selected.clear() }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) { Text(if (editing) "Done" else "Edit Song", color = Color(0xFFB8F5DF), fontSize = 17.sp, fontWeight = FontWeight.Black) }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (shown.isEmpty()) {
                Text(
                    when {
                        query.isNotBlank() -> "No songs match your search."
                        tab == 0 -> "No songs yet.\nTap Local Upload to add songs from your phone."
                        else -> "Your playlist is empty.\nTap Edit Song, select songs in Local Music and add them to My Playlist."
                    },
                    color = Color(0xFFCFF5E6), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.uri }) { s ->
                        val isCurrent = MusicPlayer.current?.uri == s.uri
                        val isSel = s.uri in selected
                        Row(
                            Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isCurrent) Brush.horizontalGradient(listOf(Color(0xFFCFF7A6), Color(0xFF7FD99A)))
                                    else Brush.verticalGradient(listOf(MsCard, Color(0xFFD7EEE5)))
                                )
                                .clickable {
                                    if (editing) { if (isSel) selected.remove(s.uri) else selected.add(s.uri) } else play(s)
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (editing) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape)
                                        .background(if (isSel) Color(0xFF2FB98B) else Color.Transparent)
                                        .border(2.dp, Color(0xFF2FB98B), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { if (isSel) Text("\u2713", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    s.title, color = MsTitle, fontSize = 19.sp, fontWeight = FontWeight.Black,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                if (s.artist.isNotBlank()) {
                                    Text(
                                        s.artist, color = if (isCurrent) Color(0xFF3F9C6B) else MsSub, fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!editing) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).background(Color(0xFFC2F2E1))
                                        .border(1.dp, Color(0xFF9EE3CA), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (MusicPlayer.isPlaying(s)) "\u275A\u275A" else "\u25B6",
                                        color = Color(0xFF2FB98B), fontSize = 17.sp, fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // bottom bar
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            if (editing) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (tab == 0) {
                        MsYellowButton("Add to Playlist", Modifier.width(170.dp), enabled = selected.isNotEmpty()) {
                            val n = MusicLibrary.addToPlaylist(context, selected.toSet())
                            msToast(context, if (n > 0) "$n song(s) added to My Playlist." else "These songs are already in My Playlist.")
                            selected.clear(); editing = false
                        }
                        MsRedButton("Delete", Modifier.width(120.dp), enabled = selected.isNotEmpty()) {
                            val gone = selected.toSet()
                            if (MusicPlayer.current?.uri in gone) MusicPlayer.stop()
                            MusicLibrary.deleteSongs(context, gone)
                            msToast(context, "${gone.size} song(s) removed from the list.")
                            selected.clear(); editing = false
                        }
                    } else {
                        MsRedButton("Remove from Playlist", Modifier.width(240.dp), enabled = selected.isNotEmpty()) {
                            MusicLibrary.removeFromPlaylist(context, selected.toSet())
                            msToast(context, "Removed from My Playlist.")
                            selected.clear(); editing = false
                        }
                    }
                }
            } else if (tab == 0) {
                MsYellowButton("Local Upload", Modifier.width(240.dp)) { onUpload() }
            }
        }
    }
}

// ---------------------------------------------------------------- folders (Local Upload)
@Composable
private fun MsFoldersPage(
    folders: List<MusicFolder>, scanning: Boolean,
    onBack: () -> Unit, onScan: () -> Unit, onOpen: (MusicFolder) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        MsHeaderBar(onBack) { Text("Local Upload", color = MsAccent, fontSize = 26.sp, fontWeight = FontWeight.Black) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (folders.isEmpty()) {
                Text(
                    if (scanning) "Scanning your phone for music..."
                    else "No music folders found yet.\nTap Scan to search your phone again.",
                    color = Color(0xFFCFF5E6), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { it.path }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(Brush.verticalGradient(listOf(MsCard, Color(0xFFD7EEE5))))
                                .clickable { SoundManager.playClick(); onOpen(f) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("\uD83D\uDCC1", fontSize = 34.sp)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, color = MsTitle, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${f.songs.size} ${if (f.songs.size == 1) "Song" else "Songs"}, ${f.path}",
                                    color = Color(0xFF2FB98B), fontSize = 13.sp, fontWeight = FontWeight.Black,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            MsYellowButton(if (scanning) "Scanning..." else "Scan", Modifier.width(240.dp), enabled = !scanning) { onScan() }
        }
    }
}

// ---------------------------------------------------------------- ek folder: Select All + Add
@Composable
private fun MsFolderPage(folder: MusicFolder, onBack: () -> Unit, onAdd: (List<MusicSong>) -> Unit) {
    val selected = remember(folder.path) { mutableStateListOf<String>().also { l -> folder.songs.forEach { l.add(it.uri) } } }
    val allOn = selected.size == folder.songs.size
    Column(Modifier.fillMaxSize()) {
        MsHeaderBar(onBack) {
            Text(folder.name, color = MsAccent, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                .clickable {
                    SoundManager.playClick()
                    if (allOn) selected.clear() else { selected.clear(); folder.songs.forEach { selected.add(it.uri) } }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            MsCheck(allOn)
            Spacer(Modifier.width(10.dp))
            Text("Select All", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text("${selected.size}/${folder.songs.size}", color = MsAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(folder.songs, key = { it.uri }) { s ->
                val on = s.uri in selected
                Row(
                    Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp))
                        .background(Brush.verticalGradient(listOf(MsCard, Color(0xFFD7EEE5))))
                        .clickable { if (on) selected.remove(s.uri) else selected.add(s.uri) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MsCheck(on)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = MsTitle, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (s.artist.isNotBlank()) Text(s.artist, color = MsSub, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            MsYellowButton("Add (${selected.size})", Modifier.width(240.dp), enabled = selected.isNotEmpty()) {
                onAdd(folder.songs.filter { it.uri in selected })
            }
        }
    }
}

// ---------------------------------------------------------------- chhote helpers
@Composable
private fun MsCheck(on: Boolean) {
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .background(if (on) Color(0xFF2FB98B) else Color.Transparent)
            .border(2.dp, Color(0xFF2FB98B), CircleShape),
        contentAlignment = Alignment.Center
    ) { if (on) Text("\u2713", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
}

@Composable
private fun MsHeaderBar(onBack: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).background(Color(0x33000000)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).clickable { SoundManager.playClick(); onBack() }, contentAlignment = Alignment.Center) {
            Text("\u2190", color = MsAccent, fontSize = 30.sp, fontWeight = FontWeight.Black)
        }
        Box(Modifier.weight(1f).padding(end = 56.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun MsYellowButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(16.dp))
            .background(
                if (enabled) Brush.verticalGradient(listOf(MsYellowTop, MsYellowBottom))
                else Brush.verticalGradient(listOf(Color(0xFFBFC9C5), Color(0xFF8FA39C)))
            )
            .clickable(enabled = enabled) { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) MsYellowText else Color(0xFF5E6F69), fontSize = 21.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun MsRedButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(16.dp))
            .background(
                if (enabled) Brush.verticalGradient(listOf(Color(0xFFFF7A7A), Color(0xFFD94444)))
                else Brush.verticalGradient(listOf(Color(0xFFBFC9C5), Color(0xFF8FA39C)))
            )
            .clickable(enabled = enabled) { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Color.White else Color(0xFF5E6F69), fontSize = 18.sp, fontWeight = FontWeight.Black)
    }
}


// ============================================================================
// Player panel (neeche se): gaane ka naam, progress, repeat / previous / play / next / list, volume.
//  - gear  : Music Settings (room ko sunana ya sirf apne phone par)
//  - power : music band
//  - bahar tap : panel chhup jata hai (music chalta rehta hai; Music icon se wapis khulta hai)
// ============================================================================
private val PlBg = Color(0xF2101C24)
private val PlBlue = Color(0xFF2FA8E8)
private val PlTeal = Color(0xFF2FD3D3)
private val PlDim = Color(0xFF3E7C94)

private fun plTime(ms: Long): String {
    val t = (ms / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(t / 60L, t % 60L)
}

@Composable
internal fun MusicPlayerPanel(onHide: () -> Unit, onOpenList: () -> Unit, modifier: Modifier = Modifier) {
    val song = MusicPlayer.current ?: return
    val context = LocalContext.current
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableStateOf(0f) }
    var showSettings by remember { mutableStateOf(false) }
    val dur = MusicPlayer.durationMs.coerceAtLeast(1L)
    val progress = if (dragging) dragPos else (MusicPlayer.positionMs.toFloat() / dur).coerceIn(0f, 1f)
    val none = remember { MutableInteractionSource() }

    Box(
        modifier.fillMaxSize().clickable(interactionSource = none, indication = null) { onHide() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().background(PlBg)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding().padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    song.title, color = Color(0xFF2FB5E8), fontSize = 20.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Box(Modifier.size(44.dp).clickable { SoundManager.playClick(); showSettings = true }, contentAlignment = Alignment.Center) {
                    Text("\u2699", color = PlBlue, fontSize = 30.sp)
                }
                Box(Modifier.size(44.dp).clickable { SoundManager.playClick(); MusicPlayer.stop(); onHide() }, contentAlignment = Alignment.Center) {
                    PlIcon("power", 26.dp, PlBlue)
                }
            }
            Spacer(Modifier.height(10.dp))
            Slider(
                value = progress,
                onValueChange = { dragging = true; dragPos = it },
                onValueChangeFinished = { MusicPlayer.seekTo((dragPos * dur).toLong()); dragging = false },
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF8FEFFF), activeTrackColor = PlBlue, inactiveTrackColor = Color(0xFF1F3F4F)
                )
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(plTime(if (dragging) (dragPos * dur).toLong() else MusicPlayer.positionMs), color = PlDim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(plTime(MusicPlayer.durationMs), color = PlDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(
                    Modifier.size(46.dp).clickable { SoundManager.playClick(); msToast(context, MusicPlayer.cycleRepeat()) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (MusicPlayer.repeatMode) { 0 -> "\u21BB"; 1 -> "\u21BB\u00B9"; else -> "\u21C4" },
                        color = PlTeal, fontSize = 32.sp, fontWeight = FontWeight.Black
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    Box(Modifier.size(46.dp).clickable { SoundManager.playClick(); MusicPlayer.previous() }, contentAlignment = Alignment.Center) {
                        PlIcon("prev", 32.dp, PlBlue)
                    }
                    Box(
                        Modifier.size(62.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(PlBlue, PlTeal)))
                            .clickable { SoundManager.playClick(); MusicPlayer.togglePause() },
                        contentAlignment = Alignment.Center
                    ) { PlIcon(if (MusicPlayer.paused) "play" else "pause", 30.dp, Color.White) }
                    Box(Modifier.size(46.dp).clickable { SoundManager.playClick(); MusicPlayer.next() }, contentAlignment = Alignment.Center) {
                        PlIcon("next", 32.dp, PlBlue)
                    }
                }
                Box(Modifier.size(46.dp).clickable { SoundManager.playClick(); onOpenList() }, contentAlignment = Alignment.Center) {
                    PlIcon("list", 32.dp, PlBlue)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlIcon("spk", 24.dp, PlDim)
                Slider(
                    value = MusicPlayer.volume, onValueChange = { MusicPlayer.updateVolume(it) },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White, activeTrackColor = PlBlue, inactiveTrackColor = Color(0xFF1F3F4F)
                    )
                )
                PlIcon("spk2", 24.dp, PlDim)
            }
        }
    }

    if (showSettings) {
        RoomChoiceDialog(
            "Music Settings",
            listOf("on" to "Play for everyone in the room", "off" to "Play only on my phone"),
            if (MusicPlayer.shareToRoom) "on" else "off",
            onPick = {
                MusicPlayer.setShare(it == "on")
                msToast(context, if (it == "on") "Everyone in the room can hear your music." else "Music is playing only on your phone.")
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun PlIcon(kind: String, sz: Dp, color: Color) {
    Canvas(Modifier.size(sz)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        when (kind) {
            "play" -> drawPath(Path().apply {
                moveTo(w * 0.28f, h * 0.15f); lineTo(w * 0.86f, h * 0.5f); lineTo(w * 0.28f, h * 0.85f); close()
            }, color)
            "pause" -> {
                drawRoundRect(color, Offset(w * 0.22f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.2f, h * 0.7f), androidx.compose.ui.geometry.CornerRadius(w * 0.05f))
                drawRoundRect(color, Offset(w * 0.58f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.2f, h * 0.7f), androidx.compose.ui.geometry.CornerRadius(w * 0.05f))
            }
            "next" -> {
                drawPath(Path().apply { moveTo(w * 0.1f, h * 0.15f); lineTo(w * 0.7f, h * 0.5f); lineTo(w * 0.1f, h * 0.85f); close() }, color)
                drawRoundRect(color, Offset(w * 0.78f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.7f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f))
            }
            "prev" -> {
                drawPath(Path().apply { moveTo(w * 0.9f, h * 0.15f); lineTo(w * 0.3f, h * 0.5f); lineTo(w * 0.9f, h * 0.85f); close() }, color)
                drawRoundRect(color, Offset(w * 0.08f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.7f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f))
            }
            "list" -> {
                drawLine(color, Offset(w * 0.05f, h * 0.2f), Offset(w * 0.8f, h * 0.2f), sw * 1.4f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.05f, h * 0.45f), Offset(w * 0.6f, h * 0.45f), sw * 1.4f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.05f, h * 0.7f), Offset(w * 0.4f, h * 0.7f), sw * 1.4f, StrokeCap.Round)
                drawCircle(color, w * 0.12f, Offset(w * 0.68f, h * 0.72f))
                drawLine(color, Offset(w * 0.78f, h * 0.72f), Offset(w * 0.78f, h * 0.38f), sw * 1.2f, StrokeCap.Round)
            }
            "power" -> {
                drawArc(
                    color, startAngle = -60f, sweepAngle = 300f, useCenter = false,
                    topLeft = Offset(w * 0.12f, h * 0.16f), size = androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.76f),
                    style = Stroke(width = sw * 1.5f, cap = StrokeCap.Round)
                )
                drawLine(color, Offset(w * 0.5f, h * 0.05f), Offset(w * 0.5f, h * 0.5f), sw * 1.5f, StrokeCap.Round)
            }
            "spk", "spk2" -> {
                drawRoundRect(color, Offset(w * 0.12f, h * 0.36f), androidx.compose.ui.geometry.Size(w * 0.2f, h * 0.28f), androidx.compose.ui.geometry.CornerRadius(w * 0.03f))
                drawPath(Path().apply { moveTo(w * 0.3f, h * 0.36f); lineTo(w * 0.58f, h * 0.15f); lineTo(w * 0.58f, h * 0.85f); lineTo(w * 0.3f, h * 0.64f); close() }, color)
                drawArc(color, -45f, 90f, false, Offset(w * 0.5f, h * 0.3f), androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.4f), style = Stroke(sw, cap = StrokeCap.Round))
                if (kind == "spk2") {
                    drawArc(color, -50f, 100f, false, Offset(w * 0.5f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.46f, h * 0.7f), style = Stroke(sw, cap = StrokeCap.Round))
                }
            }
        }
    }
}
