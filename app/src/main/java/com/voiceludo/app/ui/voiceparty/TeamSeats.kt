package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min

// ---- Team Mode: 10 mic 2-2 ki jodi mein. Har jodi ke peeche halki kali patti, beech mein dhadkan (heartbeat) ki line ----
// Line ki animation wahi hai jo HTML wali coding mein thi: laal roshni line par baayen se daayen, phir daayen se baayen chalti hai.
private const val HB_CYC = 3.6f   // ek chakkar (seconds)
private const val HB_LEG = 2.8f   // ek taraf ka safar (seconds), baaki waqt roshni bujhti hai
private val HB_COL = Color(0xFFFF2D55)

// Saari jodiyon ke liye ek hi clock (seconds) — sab ek saath chalti hain
@Composable
fun rememberHeartClock(): State<Float> {
    val t = remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { t.value = (it - start) / 1_000_000_000f }
        }
    }
    return t
}

private fun hbEase(t: Float): Float {
    if (t < 0.5f) return 4f * t * t * t
    val q = -2f * t + 2f
    return 1f - q * q * q / 2f
}

// Dhadkan ki line (HTML wale path jaisi), width w, unchai a
private fun ecgPath(w: Float, a: Float): Path {
    val lp = w
    var u = a * 3.4f
    val n = maxOf(2, Math.round(lp / u))
    u = lp / n
    val p = Path()
    p.moveTo(0f, 0f)
    for (i in 0 until n) {
        val x = i * u
        p.lineTo(x + .12f * u, 0f)
        p.quadraticBezierTo(x + .17f * u, -.2f * a, x + .22f * u, 0f)
        p.lineTo(x + .30f * u, 0f)
        p.lineTo(x + .34f * u, .16f * a)
        p.lineTo(x + .42f * u, -a)
        p.lineTo(x + .50f * u, .48f * a)
        p.lineTo(x + .55f * u, 0f)
        p.lineTo(x + .64f * u, 0f)
        p.quadraticBezierTo(x + .74f * u, -.34f * a, x + .84f * u, 0f)
        p.lineTo(x + u, 0f)
    }
    return p
}

@Composable
private fun HeartLine(clock: State<Float>, width: Dp, modifier: Modifier = Modifier) {
    val d = LocalDensity.current
    val wPx = with(d) { width.toPx() }
    val aPx = with(d) { 8.dp.toPx() }
    val path = remember(wPx, aPx) { ecgPath(wPx, aPx) }
    val pm = remember(path) { PathMeasure().apply { setPath(path, false) } }
    val total = remember(pm) { pm.length }
    val seg = remember { Path() }
    Canvas(modifier.width(width).height(30.dp)) {
        val t = clock.value
        val k = floor(t / HB_CYC).toInt()
        val loc = t - k * HB_CYC
        val dir = k % 2
        val e: Float
        var r = 0f
        if (loc < HB_LEG) e = hbEase(loc / HB_LEG) else { e = 1f; r = (loc - HB_LEG) / (HB_CYC - HB_LEG) }
        val head = if (dir == 1) (1f - e) * total else e * total
        val tl = total * 0.3f
        val len: Float
        val s: Float
        if (dir == 0) { len = min(tl, head) * (1f - r); s = head - len }
        else { len = min(tl, total - head) * (1f - r); s = head }
        translate(top = size.height / 2f) {
            // Halki (bujhi hui) line
            drawPath(path, Color.White.copy(alpha = 0.16f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Chalti hui laal roshni (glow + tez line)
            if (len > 0.5f && total > 0f) {
                seg.rewind()
                pm.getSegment(s, s + len, seg, true)
                drawPath(seg, HB_COL.copy(alpha = 0.35f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(seg, HB_COL, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// Mic ke beech ka fasla (jodi ke andar bhi aur do jodiyon ke beech bhi ek jaisa) — dono taraf deewar se ~14dp.
// 360dp screen par ~36dp; badi/chhoti screen par 20..44dp ke beech apne aap.
@Composable
fun teamSeatGap(): Dp {
    val sw = LocalConfiguration.current.screenWidthDp
    return (((sw - 28) - 4 * 56) / 3).coerceIn(20, 44).dp
}

// Do mic ek jodi: peeche halki kali patti (dono ko jodti hui), beech mein dhadkan ki line.
// left / right = seat ka composable (MicSeat, 56dp chaudi, upar 54dp ka gola). gap = dono golon ke beech ka fasla.
@Composable
fun TeamPairSlot(clock: State<Float>, gap: Dp, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    val seatW = 56.dp
    val pairW = seatW * 2 + gap
    Box(Modifier.width(pairW)) {
        // Kali patti: left gole ke centre se right gole ke centre tak
        Box(
            Modifier.align(Alignment.TopStart).padding(start = seatW / 2, top = 7.dp)
                .width(pairW - seatW).height(40.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0x73000000))
        )
        // Dhadkan ki line: dono golon ke beech
        Box(
            Modifier.align(Alignment.TopStart).padding(start = seatW).width(gap).height(54.dp),
            contentAlignment = Alignment.Center
        ) { HeartLine(clock, gap) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            left()
            right()
        }
    }
}
