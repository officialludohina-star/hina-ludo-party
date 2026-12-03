package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import kotlinx.coroutines.delay

// ============================================================================
// Search + User profile
//
//   vp_search        -> SearchScreen      : numeric Game ID likho -> Rooms / Users tabs
//   vp_user/{gameId} -> UserProfileScreen : naam, bio, ID, male/female, win rate, won/lost, chat room
//
// Backend: usersearch.go  (search_user -> user_search).  Sirf poora numeric Game ID chalta hai.
// ============================================================================

private val SrMint = Color(0xFFD8FFF1)
private val SrTealDark = Color(0xFF0E6B50)
private val SrTealText = Color(0xFF2E7F69)
private val SrGlow = Color(0xFF55E3AA)
private val SrOrange = Color(0xFFE6A23C)
private val SrTabSelected = Brush.verticalGradient(listOf(Color(0xFF3CE8B8), Color(0xFF14B88C)))

private fun srToast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

// Pichli search ki hui IDs (sirf wo jo mili) — upar 4 tak yaad rehti hain, app band hone par bhi.
private object RecentSearches {
    private val PREFS: String get() = "voiceludo_recent_search_${BackendClient.gameId}"
    private const val KEY = "ids"
    private const val MAX = 4
    fun load(ctx: Context): List<String> =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
            .split(",").filter { it.isNotBlank() }.take(MAX)
    private fun save(ctx: Context, list: List<String>) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, list.joinToString(",")).apply()
    }
    // Nayi ID sabse upar; wahi ID dobara search ho to purani jagah se hat kar upar aati hai.
    fun add(ctx: Context, id: String) { save(ctx, (listOf(id) + load(ctx).filter { it != id }).take(MAX)) }
    fun remove(ctx: Context, id: String) { save(ctx, load(ctx).filter { it != id }) }
    fun clear(ctx: Context) { save(ctx, emptyList()) }
}

// ----------------------------------------------------------------------------
// Chhote drawn icons
// ----------------------------------------------------------------------------
@Composable
private fun SrCloseIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.16f
        drawLine(color, Offset(w * 0.22f, w * 0.22f), Offset(w * 0.78f, w * 0.78f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, w * 0.22f), Offset(w * 0.22f, w * 0.78f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SrSearchIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.28f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(w * 0.1f))
        drawLine(color, Offset(w * 0.63f, w * 0.63f), Offset(w * 0.88f, w * 0.88f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

@Composable
private fun SrInfoIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.44f, center = Offset(w / 2f, w / 2f), style = Stroke(w * 0.07f))
        drawCircle(color, radius = w * 0.055f, center = Offset(w / 2f, w * 0.3f))
        drawLine(color, Offset(w / 2f, w * 0.44f), Offset(w / 2f, w * 0.72f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

@Composable
private fun SrSignalIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bw = w * 0.16f
        listOf(0.35f, 0.6f, 0.85f, 1.0f).forEachIndexed { i, f ->
            val x = w * (0.08f + i * 0.24f)
            drawLine(color, Offset(x, h), Offset(x, h * (1f - f * 0.85f)), strokeWidth = bw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun SrPersonIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.2f, center = Offset(w / 2f, w * 0.32f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.16f, w * 0.58f), size = androidx.compose.ui.geometry.Size(w * 0.68f, w * 0.7f)
        )
    }
}

@Composable
private fun SrCopyIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.08f
        drawRoundRect(
            color, topLeft = Offset(w * 0.1f, w * 0.1f), size = androidx.compose.ui.geometry.Size(w * 0.5f, w * 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(sw)
        )
        drawRoundRect(
            color, topLeft = Offset(w * 0.38f, w * 0.3f), size = androidx.compose.ui.geometry.Size(w * 0.5f, w * 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f, w * 0.08f)
        )
    }
}

// Dheemi diamond-pattern + beech mein halki chamak (Search screen ka background)
@Composable
private fun SrBackground(modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.verticalGradient(listOf(Color(0xFF15594D), Color(0xFF1E7A62), Color(0xFF134F44)))
        )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 58.dp.toPx()
            val lineColor = Color.White.copy(alpha = 0.07f)
            val stroke = Stroke(1.dp.toPx())
            var y = 0f
            while (y < size.height + step) {
                var x = 0f
                while (x < size.width + step) {
                    val p = Path().apply {
                        moveTo(x, y - step / 2f)
                        lineTo(x + step / 2f, y)
                        lineTo(x, y + step / 2f)
                        lineTo(x - step / 2f, y)
                        close()
                    }
                    drawPath(p, lineColor, style = stroke)
                    x += step
                }
                y += step
            }
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x7755E3AA), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.42f),
                    radius = size.width * 0.95f
                )
            )
        }
    }
}

// "Official" jaisa notice card — koi record na mile, room na ho, ya error aaye to yeh dikhta hai.
@Composable
private fun SrNotice(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 22.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color(0x66083A30))
            .border(1.dp, Color(0x3355E3AA), RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SrInfoIcon(42.dp, SrGlow)
        Spacer(Modifier.height(10.dp))
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Color(0xFFB8F0DC), fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

// Room ki DP (chorus rounded square) — khali ho to halka placeholder
@Composable
private fun SrRoomImage(url: String, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Color(0xFF9FCFC0)), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            SrPersonIcon(size * 0.55f, Color(0xFFE6F7F1))
        } else {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

// ----------------------------------------------------------------------------
// Room join (Search aur Profile dono mein same) — room ban/join hote hi room screen khulti hai
// ----------------------------------------------------------------------------
internal class SrRoomJoiner(val joining: Boolean, val join: (String) -> Unit)

@Composable
internal fun rememberRoomJoiner(navController: NavController): SrRoomJoiner {
    val context = LocalContext.current
    PartyStore.ensure()
    var joining by remember { mutableStateOf(false) }

    val stateId = PartyStore.state?.roomId
    LaunchedEffect(stateId) {
        if (joining && stateId != null) {
            joining = false
            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
        }
    }
    LaunchedEffect(joining) {
        if (joining) {
            delay(20_000)
            if (joining) {
                joining = false
                srToast(context, "Network is slow. Please try again.")
            }
        }
    }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.Err) main.post {
                if (joining) {
                    joining = false
                    srToast(context, m.message)
                }
            } else if (m is ServerMessage.PartyPasswordRequired || m is ServerMessage.PartyPasswordWrong) main.post {
                joining = false // locked room: password dialog khulti hai (RoomPasswordHost)
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    return SrRoomJoiner(joining) { id ->
        if (!joining) {
            if (PartyStore.state?.roomId == id) {
                // Keep kiya hua room — seedha andar (dobara join karne par loading atak jati thi)
                navController.safeNavigate("vp_party_room") { launchSingleTop = true }
            } else {
                joining = true
                BackendClient.partyJoin(id)
            }
        }
    }
}

// ============================================================================
// 1) SEARCH SCREEN
// ============================================================================
@Composable
fun SearchScreen(navController: NavController) {
    val context = LocalContext.current
    PartyStore.ensure()
    val joiner = rememberRoomJoiner(navController)

    var text by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf("idle") }          // idle | loading | done | error
    var result by remember { mutableStateOf<ServerMessage.UserSearch?>(null) }
    var errorText by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Rooms") }           // Rooms | Users
    var lastQuery by remember { mutableStateOf("") }
    var recents by remember { mutableStateOf(RecentSearches.load(context)) }

    val doSearch: (String) -> Unit = { raw ->
        val q = raw.trim()
        if (q.isEmpty()) {
            phase = "idle"
            result = null
        } else if (!q.all { it.isDigit() }) {
            // Sirf numeric ID chalti hai — server ko bhejne ki zaroorat nahi
            lastQuery = q
            result = ServerMessage.UserSearch(q, false)
            tab = "Rooms"
            phase = "done"
        } else {
            lastQuery = q
            phase = "loading"
            BackendClient.searchUser(q)
        }
    }

    // Server ka jawab
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            main.post {
                when (m) {
                    is ServerMessage.UserSearch -> if (m.query == lastQuery) {
                        result = m
                        tab = "Rooms"
                        phase = "done"
                        if (m.found) { RecentSearches.add(context, m.query); recents = RecentSearches.load(context) }
                    }
                    is ServerMessage.Err -> if (phase == "loading") {
                        errorText = m.message
                        phase = "error"
                    }
                    else -> {}
                }
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }

    // Likhna ruk jaye (0.8 sec) to khud search (kam se kam 4 digit)
    LaunchedEffect(text) {
        if (text.isBlank()) {
            phase = "idle"
            result = null
            lastQuery = ""
        } else if (text.trim().length >= 4 && text.trim() != lastQuery) {
            delay(800)
            doSearch(text)
        }
    }
    // Net slow ho to hamesha ke liye na atke
    LaunchedEffect(phase) {
        if (phase == "loading") {
            delay(15_000)
            if (phase == "loading") {
                errorText = "Network is slow. Please try again."
                phase = "error"
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SrBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // ---- Header: "Search" + X ----
            Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x66000000))))
            ) {
                Text(
                    "Search", color = Color(0xFF9CF3CF), fontSize = 24.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center)
                )
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(44.dp).clip(CircleShape)
                        .clickable { SoundManager.playClick(); navController.safePop() },
                    contentAlignment = Alignment.Center
                ) { SrCloseIcon(30.dp, Color(0xFFB6F7D8)) }
            }

            // ---- Search box ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp).height(46.dp)
                    .clip(RoundedCornerShape(23.dp)).background(Color(0x99062E26)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SrSearchIcon(22.dp, Color(0xFF2FD3A0))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it.isWhitespace() }.take(20) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { doSearch(text) }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty()) {
                                Text("Search for rooms or users", color = Color(0xFF2E8B72), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            inner()
                        }
                    }
                )
                if (text.isNotEmpty()) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF1FA27F))
                            .clickable { text = "" },
                        contentAlignment = Alignment.Center
                    ) { SrCloseIcon(18.dp, Color(0xFF062E26)) }
                }
            }

            // ---- Result ----
            val res = result
            when {
                phase == "idle" -> {
                    if (recents.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent", color = Color(0xFF9CF3CF), fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                            Text(
                                "Clear", color = Color(0xFF3CC9A2), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { RecentSearches.clear(context); recents = emptyList() }
                            )
                        }
                        recents.forEach { id ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x66083A30))
                                    .clickable { SoundManager.playClick(); text = id; doSearch(id) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SrSearchIcon(18.dp, Color(0xFF2FD3A0))
                                Spacer(Modifier.width(10.dp))
                                Text("ID: $id", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Box(
                                    Modifier.size(28.dp).clip(CircleShape).clickable { RecentSearches.remove(context, id); recents = RecentSearches.load(context) },
                                    contentAlignment = Alignment.Center
                                ) { SrCloseIcon(16.dp, Color(0xFF3CC9A2)) }
                            }
                        }
                    }
                }
                phase == "loading" -> {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SrGlow, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                    }
                }
                phase == "error" -> {
                    SrNotice(
                        title = "Something went wrong",
                        message = errorText.ifBlank { "Please try again." },
                        modifier = Modifier.clickable { doSearch(text) }
                    )
                }
                res == null || !res.found || res.card == null -> {
                    SrNotice(
                        title = "No record found",
                        message = "No user or room matches this ID. Please check the ID and try again."
                    )
                }
                else -> {
                    // Rooms | Users
                    Row(
                        Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 14.dp)
                            .clip(RoundedCornerShape(22.dp)).background(Color(0x66083A30))
                    ) {
                        listOf("Rooms", "Users").forEach { t ->
                            val sel = tab == t
                            Box(
                                Modifier.width(112.dp).height(40.dp)
                                    .background(if (sel) SrTabSelected else SolidColor(Color.Transparent))
                                    .clickable { SoundManager.playClick(); tab = t },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    t, fontSize = 17.sp, fontWeight = FontWeight.Black,
                                    color = if (sel) Color.White else Color(0xFF3CC9A2)
                                )
                            }
                        }
                    }

                    val r = res!!
                    val card = r.card!!
                    if (tab == "Rooms") {
                        val room = r.room
                        if (room == null) {
                            SrNotice(
                                title = "No room yet",
                                message = "This user hasn't created a room yet."
                            )
                        } else {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                                    .clip(RoundedCornerShape(12.dp)).background(SrMint)
                                    .clickable { SoundManager.playClick(); joiner.join(room.roomId) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SrRoomImage(room.avatar, 58.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        room.name, color = SrTealText, fontSize = 18.sp, fontWeight = FontWeight.Black,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    val rid = if (room.ownerGameId != 0L) room.ownerGameId else card.gameId
                                    if (idBadgeTier(rid, needImage = true) > 0) {
                                        GameIdLabel(rid, 15.sp, SrOrange, FontWeight.Bold) // chhota ID = ID badge GIF
                                    } else Row {
                                        Text("ID:", color = Color(0xFF6FAF9B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            rid.toString(),
                                            color = SrOrange, fontSize = 15.sp, fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                SrSignalIcon(20.dp, Color(0xFF1FB6A0))
                                Spacer(Modifier.width(6.dp))
                                Text(room.membersLabel(), color = SrTealDark, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(12.dp)).background(SrMint)
                                .clickable {
                                    SoundManager.playClick()
                                    val id = if (card.gameId != 0L) card.gameId.toString() else r.query
                                    navController.safeNavigate("vp_user/$id") { launchSingleTop = true }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarImage(card.avatar, 58.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    card.name, color = SrTealText, fontSize = 18.sp, fontWeight = FontWeight.Black,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                if (card.gameId != 0L && idBadgeTier(card.gameId, needImage = true) > 0) {
                                    GameIdLabel(card.gameId, 15.sp, SrOrange, FontWeight.Bold) // chhota ID = ID badge GIF
                                } else Row {
                                    Text("ID:", color = Color(0xFF6FAF9B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (card.gameId != 0L) card.gameId.toString() else r.query,
                                        color = SrOrange, fontSize = 15.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            SrGenderBadge(card.gender, 26.dp)
                        }
                    }
                }
            }
        }

        if (joiner.joining) com.voiceludo.app.ui.common.LoadingOverlay("Joining room...")
    }
}

// Male / female nishan (neela / gulabi gol badge)
@Composable
private fun SrGenderBadge(gender: String, size: Dp) {
    val female = gender == "female"
    Box(
        Modifier.size(size).clip(CircleShape).background(if (female) Color(0xFFFF6FA8) else Color(0xFF4FA3FF)),
        contentAlignment = Alignment.Center
    ) {
        Text(if (female) "\u2640" else "\u2642", color = Color.White, fontSize = (size.value * 0.62f).sp, fontWeight = FontWeight.Black)
    }
}

// ============================================================================
// 2) USER PROFILE SCREEN  (Search -> Users tab -> user par tap)
// ============================================================================
@Composable
fun UserProfileScreen(navController: NavController, gameId: String) {
    val context = LocalContext.current
    PartyStore.ensure()
    val joiner = rememberRoomJoiner(navController)
    val clipboard = LocalClipboardManager.current

    var phase by remember { mutableStateOf("loading") }       // loading | done | error
    var result by remember { mutableStateOf<ServerMessage.UserSearch?>(null) }
    var errorText by remember { mutableStateOf("") }
    var attempt by remember { mutableStateOf(0) }
    // Add Friend: self | friend | pending_out | pending_in | none ("" = abhi pata nahi / purana server)
    var relation by remember { mutableStateOf("") }
    var friendBusy by remember { mutableStateOf(false) }
    // Is user ko mile hue gifts (server se) — profile ke neeche "Gifts" card mein
    var recvGifts by remember { mutableStateOf<List<ServerMessage.ReceivedGift>>(emptyList()) }
    var recvTotal by remember { mutableStateOf(0L) }
    var recvLoaded by remember { mutableStateOf(false) }
    // Royal "Photo Enlarge": DP par tap se badi photo (Royal 1 se)
    var enlargeUrl by remember { mutableStateOf<String?>(null) }
    RoyalPhotoViewer(enlargeUrl) { enlargeUrl = null }

    DisposableEffect(Unit) {
        FriendsStore.ensure(context)
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            main.post {
                when (m) {
                    is ServerMessage.UserSearch -> if (m.query == gameId) {
                        result = m
                        relation = m.relation
                        phase = "done"
                    }
                    is ServerMessage.FriendResult -> {
                        val shownId = result?.card?.gameId ?: 0L
                        if (m.gameId.toString() == gameId || (shownId != 0L && m.gameId == shownId)) {
                            friendBusy = false
                            if (m.relation.isNotBlank()) relation = m.relation
                            srToast(context, m.message)
                        }
                    }
                    is ServerMessage.PartyUserGifts -> {
                        val shownId = result?.card?.gameId ?: 0L
                        if (m.gameId.toString() == gameId || (shownId != 0L && m.gameId == shownId)) {
                            recvGifts = m.gifts
                            recvTotal = m.total
                            recvLoaded = true
                        }
                    }
                    is ServerMessage.Err -> if (phase == "loading") {
                        errorText = m.message
                        phase = "error"
                    }
                    else -> {}
                }
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    // Server jawab na de to button hamesha ke liye "busy" na rahe
    LaunchedEffect(friendBusy) {
        if (friendBusy) {
            delay(8_000)
            friendBusy = false
        }
    }
    // Screen khulte hi (ya Retry par) profile mangwao
    LaunchedEffect(gameId, attempt) {
        phase = "loading"
        BackendClient.searchUser(gameId)
        delay(15_000)
        if (phase == "loading") {
            errorText = "Network is slow. Please try again."
            phase = "error"
        }
    }

    // Profile aate hi is user ke gifts mangao
    LaunchedEffect(phase) {
        if (phase == "done") {
            val sid = result?.card?.gameId ?: 0L
            BackendClient.partyUserGifts(if (sid != 0L) sid else (gameId.toLongOrNull() ?: 0L))
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFDDF3EA))) {
        // ---- Banner ----
        Box(
            Modifier.fillMaxWidth().height(196.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF2E2358), Color(0xFF7A3B4E), Color(0xFFA2553B))))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // halke chamakte tare/bokeh
                listOf(
                    Offset(0.12f, 0.2f) to 5f, Offset(0.3f, 0.12f) to 3f, Offset(0.55f, 0.28f) to 4f,
                    Offset(0.78f, 0.15f) to 6f, Offset(0.9f, 0.4f) to 3f, Offset(0.2f, 0.5f) to 3f, Offset(0.65f, 0.55f) to 4f
                ).forEach { (o, r) ->
                    drawCircle(Color.White.copy(alpha = 0.35f), radius = r.dp.toPx(), center = Offset(size.width * o.x, size.height * o.y))
                }
            }
        }

        // ---- Content ----
        val res = result
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 134.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                phase == "loading" -> {
                    Spacer(Modifier.height(80.dp))
                    CircularProgressIndicator(color = SrTealDark, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                }
                phase == "error" -> {
                    Spacer(Modifier.height(70.dp))
                    SrLightNotice(
                        "Something went wrong", errorText.ifBlank { "Please try again." },
                        Modifier.clickable { attempt += 1 }
                    )
                    Text("Tap to retry", color = SrTealText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                res == null || !res.found || res.card == null -> {
                    Spacer(Modifier.height(70.dp))
                    SrLightNotice("User not found", "This account could not be found. It may no longer exist.")
                }
                else -> {
                    val r = res!!
                    val card = r.card!!
                    val room = r.room
                    val idText = if (card.gameId != 0L) card.gameId.toString() else gameId

                    // Avatar
                    Box(
                        Modifier.size(112.dp).clip(CircleShape).background(Color.White)
                            .border(4.dp, Color(0xFF2FD3A0), CircleShape)
                            .clickable { royalEnlargeTap(context, card.avatar) { enlargeUrl = it } }
                            .padding(5.dp),
                        contentAlignment = Alignment.Center
                    ) { AvatarImage(card.avatar, 98.dp) }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        card.name, color = SrTealText, fontSize = 22.sp, fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 30.dp)
                    )
                    Spacer(Modifier.height(6.dp))

                    // ID + copy
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            clipboard.setText(AnnotatedString(idText))
                            srToast(context, "ID copied")
                        }.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val idNum = idText.toLongOrNull() ?: 0L
                        if (idNum > 0L) GameIdLabel(idNum, 17.sp, Color(0xFF3FBF9A), FontWeight.Bold)
                        else Text("ID:$idText", color = Color(0xFF3FBF9A), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        SrCopyIcon(20.dp, Color(0xFF3FBF9A))
                    }

                    // Gender + flag
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (card.flagIcon.isNotBlank()) {
                            if (card.flagIcon.startsWith("http")) {
                                AsyncImage(model = card.flagIcon, contentDescription = null, modifier = Modifier.size(width = 34.dp, height = 24.dp))
                            } else {
                                Text(card.flagIcon, fontSize = 22.sp)
                            }
                        }
                        SrGenderBadge(card.gender, 30.dp)
                    }

                    // Bio
                    Spacer(Modifier.height(10.dp))
                    Text(
                        card.bio.ifBlank { "This user hasn't added a bio yet." },
                        color = if (card.bio.isBlank()) Color(0xFF8DB9AB) else Color(0xFF4F8F7C),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 36.dp)
                    )

                    // ---- Game card ----
                    Spacer(Modifier.height(18.dp))
                    SrSectionCard("Game") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            SrStat("Total", "${card.games}", Modifier.weight(1f))
                            SrStat("Win Rate", "${card.winRate}%", Modifier.weight(1f))
                        }
                        SrDivider()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            SrStat("Won", "${card.wins}", Modifier.weight(1f))
                            SrStat("Lost", "${card.losses}", Modifier.weight(1f))
                        }
                    }

                    // ---- Social card (chat room) ----
                    Spacer(Modifier.height(16.dp))
                    SrSectionCard("Social") {
                        if (room == null) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SrInfoIcon(26.dp, Color(0xFF6FAF9B))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "This user hasn't created a chat room yet.",
                                    color = Color(0xFF6FAF9B), fontSize = 15.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { SoundManager.playClick(); joiner.join(room.roomId) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Chat room", color = SrTealText, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(104.dp))
                                SrRoomImage(room.avatar, 48.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    room.name, color = Color(0xFF6FAF9B), fontSize = 16.sp, fontWeight = FontWeight.Black,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                SrPersonIcon(20.dp, Color(0xFF3FBF9A))
                                Spacer(Modifier.width(4.dp))
                                Text(room.membersLabel(), color = SrTealText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    // ---- Gifts card (is user ko mile hue gifts) ----
                    Spacer(Modifier.height(16.dp))
                    SrSectionCard(if (recvTotal > 0) "Gifts ($recvTotal)" else "Gifts") {
                        if (recvGifts.isEmpty()) {
                            Text(
                                if (recvLoaded) "No gifts yet" else "Loading...",
                                color = Color(0xFF6FAF9B), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            )
                        } else {
                            recvGifts.chunked(4).forEach { rowItems ->
                                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                    rowItems.forEach { g ->
                                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(
                                                Modifier.size(62.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AsyncImage(
                                                    model = stickerUrl(g.id), contentDescription = null,
                                                    contentScale = ContentScale.Fit, modifier = Modifier.size(54.dp)
                                                )
                                            }
                                            Text(
                                                g.name, color = Color(0xFF4F8F7C), fontSize = 10.sp,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                                            )
                                            Text("x${g.count}", color = SrTealText, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }

                    // ---- Add Friend / Request Sent / Accept / Message ----
                    val targetId = if (card.gameId != 0L) card.gameId else (gameId.toLongOrNull() ?: 0L)
                    if (relation != "self" && targetId != 0L) {
                        Spacer(Modifier.height(22.dp))
                        val (label, enabled) = when (relation) {
                            "pending_out" -> "Request Sent" to false
                            "pending_in" -> "Accept Friend Request" to true
                            "friend" -> "Message" to true
                            else -> "Add Friend" to true
                        }
                        SrFriendButton(label, enabled && !friendBusy, friendBusy) {
                            SoundManager.playClick()
                            when (relation) {
                                "pending_in" -> { friendBusy = true; FriendsStore.accept(targetId) }
                                "friend" -> navController.safeNavigate("vp_dm/$targetId") { launchSingleTop = true }
                                else -> { friendBusy = true; BackendClient.sendFriendRequest(targetId) }
                            }
                        }
                    }
                }
            }
        }

        // ---- Close (X) ----
        Box(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, end = 10.dp)
                .size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFD9622B))
                .border(2.dp, Color(0xFFFFB46B), RoundedCornerShape(12.dp))
                .clickable { SoundManager.playClick(); navController.safePop() },
            contentAlignment = Alignment.Center
        ) { SrCloseIcon(28.dp, Color.White) }

        if (joiner.joining) com.voiceludo.app.ui.common.LoadingOverlay("Joining room...")
    }
}

// Profile ke neeche ka bada peela button (Go Find Rooms jaisa) — Add Friend / Request Sent / Accept / Message.
@Composable
private fun SrFriendButton(label: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val bg = if (enabled || busy) Brush.verticalGradient(listOf(Color(0xFFFFD84A), Color(0xFFFFC21A)))
    else Brush.verticalGradient(listOf(Color(0xFFC9D8D2), Color(0xFFB4C5BD)))
    Box(
        Modifier.fillMaxWidth(0.78f).height(58.dp).clip(shape).background(bg)
            .border(2.dp, if (enabled || busy) Color(0xFFD9A100) else Color(0xFF9DB1A8), shape)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color(0xFF9A5B00), strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
        } else {
            Text(
                label, color = if (enabled) Color(0xFF9A5B00) else Color(0xFF6F8279),
                fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1
            )
        }
    }
}

@Composable
private fun SrLightNotice(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFFEAFAF4))
            .border(1.dp, Color(0xFFBDE5D6), RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SrInfoIcon(42.dp, Color(0xFF3FBF9A))
        Spacer(Modifier.height(10.dp))
        Text(title, color = SrTealText, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Color(0xFF6FAF9B), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

// "Game" / "Social" jaise ribbon label wala card
@Composable
private fun SrSectionCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Box(
            Modifier.clip(RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF2CB68B), Color(0xFF58D6AE))))
                .padding(start = 18.dp, end = 34.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                .background(Color(0xFFEAFAF4))
                .border(1.dp, Color(0xFFBDE5D6), RoundedCornerShape(topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) { content() }
    }
}

@Composable
private fun SrStat(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = SrTealText, fontSize = 17.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(10.dp))
        Text(value, color = Color(0xFFE8A200), fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SrDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Color(0xFFBFE0D3)))
}
