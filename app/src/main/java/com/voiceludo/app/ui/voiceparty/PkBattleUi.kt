package com.voiceludo.app.ui.voiceparty

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import kotlinx.coroutines.delay

// ============================================================================
// PK Battle (room mein 4 vs 4). Hisaab (timer, points, jeet) SERVER karta hai — app sirf dikhati hai.
//   - PkBattleSheet : "Battle in Room" screen (PK duration, Host settings, Start)
//   - PkRoomBoard   : room mein 8 mic — laal team (baayen) vs neeli team (daayen), PK logo + timer, neeche laal/neeli patti
// ============================================================================

private val PK_RED = Color(0xFFFF3D7F)
private val PK_RED_DARK = Color(0xFFB0124F)
private val PK_BLUE = Color(0xFF2F8BFF)
private val PK_BLUE_DARK = Color(0xFF123C9C)

// 10000 -> "10k", 1500 -> "1.5k", 1200000 -> "1.2M"
fun pkCompact(n: Long): String = when {
    n >= 1_000_000L -> trimZero("%.1f".format(n / 1_000_000.0)) + "M"
    n >= 1_000L -> trimZero("%.1f".format(n / 1_000.0)) + "k"
    else -> n.toString()
}

private fun trimZero(s: String) = if (s.endsWith(".0")) s.dropLast(2) else s

// Battle / jashn mein ab kitne second baqi (server ka remaining - jitna waqt guzra)
@Composable
private fun pkRemainingSec(p: PartyPkState): Int {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(p) { while (true) { delay(250); tick += 1 } }
    @Suppress("UNUSED_VARIABLE") val t = tick
    val el = ((SystemClock.elapsedRealtime() - p.atMs) / 1000L).toInt()
    return maxOf(0, p.remaining - el)
}

private fun pkClock(sec: Int) = "%02d:%02d".format(sec / 60, sec % 60)

// ---------------------------------------------------------------------------
// "PK" logo: gradient (gulabi -> neela), dhadakta (pulse), chamak (shimmer) aur bijli ki jhalak
// ---------------------------------------------------------------------------
@Composable
fun PkLogo(modifier: Modifier = Modifier, size: Int = 40) {
    val inf = rememberInfiniteTransition(label = "pkLogo")
    val pulse by inf.animateFloat(
        0.94f, 1.08f,
        infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    val glow by inf.animateFloat(
        0.35f, 1f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "glow"
    )
    val sweep by inf.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "sweep"
    )
    val flick by inf.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "flick"
    )
    Box(modifier.scale(pulse), contentAlignment = Alignment.Center) {
        // Bijli: har chakkar mein do baar tez jhalak
        val bolt = if (flick in 0.10f..0.16f || flick in 0.22f..0.27f) 1f else 0.0f
        Canvas(Modifier.size((size * 1.9f).dp, (size * 1.5f).dp)) {
            val w = this.size.width
            val h = this.size.height
            val p = Path().apply {
                moveTo(w * 0.50f, 0f)
                lineTo(w * 0.42f, h * 0.30f)
                lineTo(w * 0.55f, h * 0.36f)
                lineTo(w * 0.44f, h * 0.68f)
                lineTo(w * 0.60f, h * 0.74f)
                lineTo(w * 0.50f, h)
            }
            drawPath(p, Color(0xFF7FD6FF).copy(alpha = 0.35f * bolt), style = Stroke(9f, cap = StrokeCap.Round))
            drawPath(p, Color.White.copy(alpha = 0.95f * bolt), style = Stroke(3.5f, cap = StrokeCap.Round))
        }
        // Chamak ke liye gradient har baar thoda khiskta hai
        val shift = sweep * 160f
        Text(
            "PK",
            style = TextStyle(
                brush = Brush.linearGradient(
                    listOf(Color(0xFFFF4FA3), Color(0xFFFF8AD0), Color(0xFFB57BFF), Color(0xFF4FB4FF), Color(0xFFFF4FA3)),
                    start = Offset(-shift, 0f), end = Offset(160f - shift + 80f, 40f),
                    tileMode = androidx.compose.ui.graphics.TileMode.Mirror
                ),
                fontSize = size.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                shadow = Shadow(Color(0xFFB04DFF).copy(alpha = glow), Offset(0f, 0f), 26f)
            )
        )
    }
}

// ---------------------------------------------------------------------------
// Neeche ki laal / neeli patti: points ke hisaab se chaudai halat hui, narm animation, chamakti lakeer, beech mein spark
// ---------------------------------------------------------------------------
@Composable
fun PkScoreBar(red: Long, blue: Long, modifier: Modifier = Modifier) {
    val total = red + blue
    val target = if (total <= 0L) 0.5f else (red.toFloat() / total.toFloat()).coerceIn(0.08f, 0.92f)
    val frac by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "pkFrac")
    val inf = rememberInfiniteTransition(label = "pkBar")
    val shimmer by inf.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "shimmer"
    )
    val spark by inf.animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "spark"
    )
    Box(modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2F55))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val x = w * frac
            drawRect(Brush.horizontalGradient(listOf(Color(0xFFFF6FA5), PK_RED, Color(0xFFE0215E))), size = Size(x, h))
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF2E86F5), Color(0xFF4FA8FF), Color(0xFF7CC4FF)), startX = x, endX = w), topLeft = Offset(x, 0f), size = Size(w - x, h))
            // Upar ki halki chamak (gloss)
            drawRect(Color.White.copy(alpha = 0.18f), size = Size(w, h * 0.42f))
            // Chalti hui roshni ki patti
            val band = w * 0.22f
            val sx = shimmer * (w + band) - band
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent), startX = sx, endX = sx + band),
                size = Size(w, h)
            )
            // Dono ke beech spark
            drawCircle(Color.White.copy(alpha = 0.35f * spark), radius = h * 0.95f, center = Offset(x, h / 2f))
            drawRect(Color.White, topLeft = Offset(x - 2f, 0f), size = Size(4f, h))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(pkCompact(red), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(1f, 1f), 3f)))
            Spacer(Modifier.weight(1f))
            Text(pkCompact(blue), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(1f, 1f), 3f)))
        }
    }
}

// Seat ke neeche gift ka dabba: gift icon + kitne points mile (0 bhi dikhta hai). Chhoti jagah mein bhi number kat'ta nahi.
@Composable
private fun PkGiftPill(score: Long, red: Boolean) {
    val fill = if (red) Color(0xE6C93A68) else Color(0xE63A6FD0)
    val rim = if (red) Color(0xFFFF9DBB) else Color(0xFF9CC4FF)
    Row(
        Modifier
            .padding(top = 3.dp)
            .wrapContentWidth(unbounded = true)
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .border(BorderStroke(1.dp, rim.copy(alpha = 0.55f)), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.yalla_room_gift), null, Modifier.size(14.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(3.dp))
        Text(pkCompact(score), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun PkTeamPanel(
    red: Boolean, seats: List<Int>, pk: PartyPkState, win: Boolean, lose: Boolean,
    seatSlot: @Composable (Int) -> Unit, seatTaken: (Int) -> Boolean, seatGameId: (Int) -> Long,
    modifier: Modifier
) {
    val inf = rememberInfiniteTransition(label = "pkWin")
    val winGlow by inf.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "winGlow")
    val base = if (red) PK_RED_DARK else PK_BLUE_DARK
    val rim = if (red) Color(0x66FF8FB2) else Color(0x667FB4FF)
    Column(
        modifier
            .alpha(if (lose) 0.78f else 1f)
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
            .background(Brush.verticalGradient(listOf(base.copy(alpha = 0.78f), base.copy(alpha = 0.30f))))
            .border(
                BorderStroke(if (win) 2.dp else 1.dp, if (win) Color(0xFFFFD84A).copy(alpha = winGlow) else rim),
                RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
            )
            .padding(start = if (red) 4.dp else 20.dp, end = if (red) 20.dp else 4.dp, top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (row in seats.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                for (i in row) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.height(96.dp)) {
                        seatSlot(i)
                        PkGiftPill(if (seatTaken(i)) (pk.scores[seatGameId(i)] ?: 0L) else 0L, red) // har seat ke neeche (khali par 0)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Room ka PK board (10 mic ki jagah): laal team seat 1-4 (baayen), neeli team seat 5-8 (daayen), "With host" mein upar Host seat
// ---------------------------------------------------------------------------
@Composable
fun PkRoomBoard(
    pk: PartyPkState,
    seatSlot: @Composable (Int) -> Unit,
    seatTaken: (Int) -> Boolean,
    seatGameId: (Int) -> Long
) {
    val sec = pkRemainingSec(pk)
    val celebrate = pk.phase == "celebrate"
    val redWin = celebrate && pk.winner == "red"
    val blueWin = celebrate && pk.winner == "blue"
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp)) {
        if (pk.host) {
            Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Host", color = Color(0xFF5A3A00), fontSize = 11.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFFD36B), Color(0xFFFFA83A))))
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    seatSlot(8)
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PkTeamPanel(true, listOf(0, 1, 2, 3), pk, redWin, blueWin, seatSlot, seatTaken, seatGameId, Modifier.weight(1f))
                PkTeamPanel(false, listOf(4, 5, 6, 7), pk, blueWin, redWin, seatSlot, seatTaken, seatGameId, Modifier.weight(1f))
            }
            // Beech mein PK logo + timer (ya jashn)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                if (celebrate) {
                    Image(painterResource(R.drawable.yalla_pk_celebration), "Celebration", Modifier.width(92.dp), contentScale = ContentScale.FillWidth)
                    Text(
                        when (pk.winner) { "red" -> "RED WINS"; "blue" -> "BLUE WINS"; else -> "DRAW" },
                        color = when (pk.winner) { "red" -> Color(0xFFFF7FA8); "blue" -> Color(0xFF7FBAFF); else -> Color(0xFFFFD84A) },
                        fontSize = 13.sp, fontWeight = FontWeight.Black,
                        style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(1f, 1f), 4f))
                    )
                } else PkLogo(size = 38)
                val low = !celebrate && sec <= 10
                val blink by rememberInfiniteTransition(label = "pkBlink").animateFloat(
                    0.35f, 1f, infiniteRepeatable(tween(400, easing = LinearEasing), RepeatMode.Reverse), label = "blink"
                )
                Text(
                    pkClock(sec),
                    color = if (low) Color(0xFFFF5252) else Color.White,
                    fontSize = 16.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.alpha(if (low) blink else 1f),
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(1f, 1f), 5f))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        PkScoreBar(pk.red, pk.blue)
    }
}

// ---------------------------------------------------------------------------
// "Battle in Room" screen — Fun Center ke PK Battle par tap karte hi khulti hai
// ---------------------------------------------------------------------------
@Composable
private fun PkCheck(selected: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (enabled) { SoundManager.playClick(); onClick() } },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF14303F))
                .border(BorderStroke(2.dp, Color(0xFF3E7C9A)), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("\u2714", color = Color(0xFF39D353), fontSize = 26.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.5f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PkBattleSheet(canControl: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val running = PartyStore.pk
    var mins by remember { mutableStateOf(10) }
    var withHost by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF12303F), Color(0xFF0B1B26))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth()) {
                Text("Battle in Room", color = Color(0xFFBFF3FF), fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
                Text(
                    "\u2715", color = Color(0xFF3D7BFF), fontSize = 26.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.CenterEnd).clickable { SoundManager.playClick(); onDismiss() }.padding(4.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Image(painterResource(R.drawable.yalla_pk_icon), "PK Battle", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            Spacer(Modifier.height(10.dp))
            Text(
                "Under the Battle mode, the mic mode is a special 8-mic mode. There is a red team and a blue team, battling for Battle Points by receiving gifts on the mic. The Battle duration can be set to 5/10 mins. After the Battle ends, the team with more Battle Points wins. There will be a 2-minute celebration time for the 2 teams to interact. (Tips: Sending gifts to all on the mic or all in the room will not increase the Battle Points)",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 21.sp
            )
            Spacer(Modifier.height(12.dp))
            Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                drawLine(Color(0xFF2F5568), Offset(0f, 1f), Offset(size.width, 1f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
            Spacer(Modifier.height(12.dp))
            val editable = running == null
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("PK duration", color = Color(0xFF7FC4FF), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(112.dp))
                PkCheck(mins == 5, editable, "5 Mins") { mins = 5 }
                Spacer(Modifier.weight(1f))
                PkCheck(mins == 10, editable, "10 Mins") { mins = 10 }
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Host settings", color = Color(0xFF7FC4FF), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(112.dp))
                PkCheck(!withHost, editable, "No host") { withHost = false }
                Spacer(Modifier.weight(1f))
                PkCheck(withHost, editable, "With host") { withHost = true }
            }
            Spacer(Modifier.height(16.dp))
            val endMode = running != null
            Box(
                Modifier.fillMaxWidth(0.62f).height(54.dp).clip(RoundedCornerShape(16.dp))
                    .background(
                        if (endMode) Brush.verticalGradient(listOf(Color(0xFFFF7A7A), Color(0xFFD62F3F)))
                        else Brush.verticalGradient(listOf(Color(0xFFFFE45C), Color(0xFFFFB800)))
                    )
                    .alpha(if (canControl) 1f else 0.55f)
                    .clickable {
                        SoundManager.playClick()
                        if (!canControl) {
                            Toast.makeText(ctx, "Only the room owner or admins can start a battle", Toast.LENGTH_SHORT).show()
                        } else if (endMode) {
                            BackendClient.partyPkEnd(); onDismiss()
                        } else {
                            BackendClient.partyPkStart(mins * 60, withHost); onDismiss()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (endMode) "End Battle" else "Start",
                    color = if (endMode) Color.White else Color(0xFF8A5A00), fontSize = 26.sp, fontWeight = FontWeight.Black
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

// ============================================================================
// Gift Scoring: timer chuno (5 min se 1 ghanta), mic par baithe har bande ke neeche points ka dabba, ginti chalti rehti hai
// ============================================================================
@Composable
fun GsPill(points: Long) {
    Row(
        Modifier.padding(top = 3.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xCC7A4DE0))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.yalla_room_gift), null, Modifier.size(13.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(3.dp))
        Text(pkCompact(points), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun gsRemainingSec(g: PartyGsState): Int {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(g) { while (g.phase == "run") { delay(250); tick += 1 } }
    @Suppress("UNUSED_VARIABLE") val t = tick
    if (g.phase != "run") return 0
    val el = ((SystemClock.elapsedRealtime() - g.atMs) / 1000L).toInt()
    return maxOf(0, g.remaining - el)
}

// Seats ke upar chhoti patti: Gift Scoring + baqi waqt (ya "Time up")
@Composable
fun GsBanner(g: PartyGsState) {
    val sec = gsRemainingSec(g)
    val done = g.phase != "run"
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painterResource(R.drawable.yalla_game_gift_scoring), null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(6.dp))
            Text("Gift Scoring", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(8.dp))
            Text(
                if (done) "Time up" else "%02d:%02d".format(sec / 60, sec % 60),
                color = if (done || sec <= 10) Color(0xFFFF5252) else Color(0xFFFFD93B), fontSize = 14.sp, fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun GsChip(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF2F7BFF) else Color(0xFF14303F))
            .border(BorderStroke(1.5.dp, if (selected) Color(0xFF8CC0FF) else Color(0xFF3E7C9A)), RoundedCornerShape(10.dp))
            .clickable { if (enabled) { SoundManager.playClick(); onClick() } },
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.5f), fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun GsSheet(canControl: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val g = PartyStore.gs
    val running = g != null && g.phase == "run"
    var mins by remember { mutableStateOf(10) }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF12303F), Color(0xFF0B1B26))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth()) {
                Text("Gift Scoring", color = Color(0xFFBFF3FF), fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
                Text(
                    "\u2715", color = Color(0xFF3D7BFF), fontSize = 26.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.CenterEnd).clickable { SoundManager.playClick(); onDismiss() }.padding(4.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Image(painterResource(R.drawable.yalla_game_gift_scoring), "Gift Scoring", Modifier.size(72.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(8.dp))
            Text(
                "Pick a timer and start. Every user on the mic gets a box under them that counts the points they receive from gifts (1 diamond = 10 points, 1000 coins = 20 points). Counting stops when the timer ends.",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 21.sp
            )
            Spacer(Modifier.height(12.dp))
            Text("Timer", color = Color(0xFF7FC4FF), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            for (row in (1..12).map { it * 5 }.chunked(4)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in row) {
                        GsChip(if (m == 60) "1 hour" else "$m min", mins == m, !running, Modifier.weight(1f)) { mins = m }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth(0.62f).height(54.dp).clip(RoundedCornerShape(16.dp))
                    .background(
                        if (running) Brush.verticalGradient(listOf(Color(0xFFFF7A7A), Color(0xFFD62F3F)))
                        else Brush.verticalGradient(listOf(Color(0xFFFFE45C), Color(0xFFFFB800)))
                    )
                    .alpha(if (canControl) 1f else 0.55f)
                    .clickable {
                        SoundManager.playClick()
                        if (!canControl) {
                            Toast.makeText(ctx, "Only the room owner or admins can use Gift Scoring", Toast.LENGTH_SHORT).show()
                        } else if (running) {
                            BackendClient.partyGsEnd(); onDismiss()
                        } else {
                            BackendClient.partyGsStart(mins * 60); onDismiss()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (running) "End" else "Start", color = if (running) Color.White else Color(0xFF8A5A00), fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
            if (g != null && !running && canControl) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Clear results", color = Color(0xFF7FC4FF), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { SoundManager.playClick(); BackendClient.partyGsEnd(); onDismiss() }.padding(8.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
