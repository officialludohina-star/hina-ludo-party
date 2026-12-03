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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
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

// Seat ke neeche gift ka dabba: gift icon + kitne points mile (0 bhi dikhta hai). PK Battle aur Gift Scoring dono yahi pill use karte hain.
@Composable
// compact = PK board (4 player) ka chhota pill — bada pill neeche wali DP ke upar chadh jata tha.
private fun PkPillBody(score: Long, red: Boolean, modifier: Modifier = Modifier, compact: Boolean = false) {
    val fill = if (red) Color(0xE6C93A68) else Color(0xE63A6FD0)
    val rim = if (red) Color(0xFFFF9DBB) else Color(0xFF9CC4FF)
    val corner = if (compact) 8.dp else 12.dp
    Row(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(fill)
            .border(BorderStroke(1.dp, rim.copy(alpha = 0.55f)), RoundedCornerShape(corner))
            .padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 0.dp else 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.yalla_room_gift), null, Modifier.size(if (compact) 10.dp else 14.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
        Text(
            pkCompact(score), color = Color.White, fontSize = if (compact) 9.sp else 12.sp, lineHeight = if (compact) 12.sp else 16.sp,
            fontWeight = FontWeight.Black, maxLines = 1, softWrap = false
        )
    }
}

// PK ke har pill ki jagah (window ke pixel) + score — taake pill ko gift video / sticker / animation ke UPAR dobara bana sakein (hamesha nazar aaye)
class PkPillPos(val x: Float, val y: Float, val w: Float, val score: Long, val red: Boolean)
object PkPillTracker {
    val pills = mutableStateMapOf<Int, PkPillPos>()
    var suppress by mutableStateOf(false) // PK result screen khuli ho to score pill uske upar na aayein
}

// trackKey = seat number (PK board ke pill) -> asli pill sirf jagah/size batata hai (chhupa hua), dikhta pill PkPillTopLayer se sab se upar bante hain.
// trackKey = null (Gift Scoring) -> pehle jaisa normal pill.
@Composable
fun PkGiftPill(score: Long, red: Boolean, trackKey: Int? = null) {
    if (trackKey == null) {
        PkPillBody(score, red, Modifier.padding(top = 3.dp).wrapContentWidth(unbounded = true).widthIn(min = 52.dp))
        return
    }
    DisposableEffect(trackKey) { onDispose { PkPillTracker.pills.remove(trackKey) } }
    PkPillBody(
        score, red,
        compact = true,
        modifier = Modifier
            .alpha(0f)
            .padding(top = 1.dp)
            .wrapContentWidth(unbounded = true)
            .widthIn(min = 36.dp)
            .onGloballyPositioned { c ->
                val r = c.boundsInWindow()
                val old = PkPillTracker.pills[trackKey]
                if (old == null || old.x != r.left || old.y != r.top || old.w != r.width || old.score != score || old.red != red) {
                    PkPillTracker.pills[trackKey] = PkPillPos(r.left, r.top, r.width, score, red)
                }
            }
    )
}

// PK ke saare score pill sab se upar (gift video, sticker, banner ke bhi upar) — touch nahi rokta.
@Composable
fun PkPillTopLayer() {
    val pills = PkPillTracker.pills
    if (pills.isEmpty() || PkPillTracker.suppress) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        for ((k, p) in pills.entries.toList()) {
            key(k) {
                PkPillBody(
                    p.score, p.red,
                    compact = true,
                    modifier = Modifier
                        .offset { IntOffset((p.x - origin.x).toInt(), (p.y - origin.y).toInt()) }
                        .width(with(d) { p.w.toDp() })
                )
            }
        }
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
                        PkGiftPill(if (seatTaken(i)) (pk.scores[seatGameId(i)] ?: 0L) else 0L, red, trackKey = i) // har seat ke neeche (khali par 0); asli dikhne wala pill PkPillTopLayer se sab se upar
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// PK Result screen — battle khatam hote hi (jashn ke waqt): jeetne wali team ka sab se zyada score wala NUMBER 1 (bada DP + naam),
// phir baaki sab score ke hisaab se (pehle jeetne wali team, phir doosri). Neeche / upar Close button.
// ---------------------------------------------------------------------------
@Composable
fun PkResultDialog(pk: PartyPkState, onClose: () -> Unit) {
    DisposableEffect(Unit) {
        PkPillTracker.suppress = true
        onDispose { PkPillTracker.suppress = false }
    }
    val winColor = when (pk.winner) { "red" -> PK_RED; "blue" -> PK_BLUE; else -> Color(0xFFFFD84A) }
    val title = when (pk.winner) { "red" -> "RED TEAM WINS"; "blue" -> "BLUE TEAM WINS"; else -> "DRAW" }
    val top = pk.ranking.firstOrNull()
    val rest = pk.ranking.drop(1)
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF2B1B5A), Color(0xFF14103A))))
                    .border(BorderStroke(1.5.dp, winColor.copy(alpha = 0.8f)), RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    title, color = winColor, fontSize = 20.sp, fontWeight = FontWeight.Black,
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(1f, 1f), 4f))
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    pkCompact(pk.red) + "  vs  " + pkCompact(pk.blue),
                    color = Color(0xFFD8D4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                if (top != null) {
                    Spacer(Modifier.height(12.dp))
                    val topTeam = if (top.team == "red") PK_RED else PK_BLUE
                    Box(contentAlignment = Alignment.TopCenter) {
                        Box(
                            Modifier.padding(top = 18.dp).size(92.dp).clip(CircleShape)
                                .border(BorderStroke(3.dp, Color(0xFFFFD84A)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { AvatarImage(top.avatar, 86.dp) }
                        Text("\uD83D\uDC51", fontSize = 28.sp, modifier = Modifier.align(Alignment.TopCenter))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "#1  " + top.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    PkPillBody(top.score, top.team == "red")
                    Box(Modifier.padding(top = 4.dp).height(3.dp).width(46.dp).clip(RoundedCornerShape(2.dp)).background(topTeam))
                }
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (p in rest) {
                            val tc = if (p.team == "red") PK_RED else PK_BLUE
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(tc.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#" + p.rank, color = Color(0xFFFFD84A), fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(34.dp))
                                AvatarImage(p.avatar, 36.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                PkPillBody(p.score, p.team == "red")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFFD36B), Color(0xFFFFA83A))))
                        .clickable { SoundManager.playClick(); onClose() }
                        .padding(horizontal = 40.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Close", color = Color(0xFF5A3A00), fontSize = 15.sp, fontWeight = FontWeight.Black) }
            }
            // Upar-kone ka close (X)
            Text(
                "\u2715", color = Color(0xFFD8D4FF), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clickable { SoundManager.playClick(); onClose() }.padding(8.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Gift Scoring Result screen — time khatam: sab se zyada points wala "NO.1" (taaj + pankh wali frame ke andar bada DP, naam, points),
// neeche 2, 3 ... (medal icon) DP + naam + points. Upar-right gold X se band. Frame / medal / X ki images reference screenshot se kaati hui.
// ---------------------------------------------------------------------------
private val GS_GIFT_YELLOW = Color(0xFFFFE23B)
private val GS_GIFT_CYAN = Color(0xFF8FF3FF)

@Composable
private fun GsRankBadge(rank: Int) {
    if (rank in 1..3) {
        // Number icon mein pehle se bana hua hai (rank_no_1/2/3), upar alag se text nahi lagta
        val res = when (rank) { 1 -> R.drawable.rank_no_1; 2 -> R.drawable.rank_no_2; else -> R.drawable.rank_no_3 }
        Box(Modifier.width(32.dp).height(44.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(res), "Rank $rank", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    } else {
        Box(Modifier.width(32.dp).height(44.dp), contentAlignment = Alignment.Center) {
            Text("$rank", color = Color(0xFFD8FBFF), fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun GsResultDialog(g: PartyGsState, onClose: () -> Unit) {
    val top = g.ranking.firstOrNull() ?: return
    val rest = g.ranking.drop(1)
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        BoxWithConstraints(Modifier.align(Alignment.Center).fillMaxWidth()) {
            val frameW = maxWidth * 0.92f
            val frameH = frameW * (254f / 633f)
            val u = frameW / 633f // frame ke 1 pixel ke barabar dp
            Box(Modifier.fillMaxWidth()) {
                // ---- teal patti: frame ke ribbon ke beech se shuru ----
                Column(
                    Modifier.fillMaxWidth().padding(top = frameH * 0.70f).heightIn(min = 300.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xE61A9BA8), Color(0xE60E7C8A))))
                ) {
                    Spacer(Modifier.height(frameH * 0.30f + 8.dp))
                    // Naam: halki chamakti patti par
                    Box(
                        Modifier.fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(Color(0x0037E0E8), Color(0x9937E0E8), Color(0x0037E0E8))))
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            top.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp),
                            style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(1f, 1f), 3f))
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.yalla_room_gift), null, Modifier.size(22.dp), contentScale = ContentScale.Fit)
                        Spacer(Modifier.width(6.dp))
                        Text(pkCompact(top.score), color = GS_GIFT_YELLOW, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    }
                    if (rest.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (p in rest) {
                                Row(
                                    Modifier.fillMaxWidth().background(Color(0x3337E0E8)).padding(horizontal = 18.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GsRankBadge(p.rank)
                                    Spacer(Modifier.width(12.dp))
                                    AvatarImage(p.avatar, 42.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Image(painterResource(R.drawable.yalla_room_gift), null, Modifier.size(18.dp), contentScale = ContentScale.Fit)
                                    Spacer(Modifier.width(5.dp))
                                    Text(pkCompact(p.score), color = GS_GIFT_CYAN, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF7FEAF5)))
                }
                // ---- NO.1 ka DP (frame ke gol ke andar) aur uske upar frame ----
                Box(Modifier.align(Alignment.TopCenter).width(frameW).height(frameH)) {
                    Box(Modifier.offset(x = u * (316 - 90), y = u * (149 - 90)).size(u * 180).clip(CircleShape)) {
                        AvatarImage(top.avatar, u * 180)
                    }
                    Image(painterResource(R.drawable.gs_rank_frame), "No.1", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                }
                // ---- Close (gold X) screen ke right kinare par ----
                Image(
                    painterResource(R.drawable.gs_rank_close), "Close",
                    Modifier.align(Alignment.TopEnd).width(54.dp)
                        .clickable { SoundManager.playClick(); onClose() },
                    contentScale = ContentScale.FillWidth
                )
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
    // PK Battle wala hi pill (pink patti + gift ka dabba) — dono jagah bilkul ek jaisa dikhe
    PkGiftPill(points, red = true)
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
