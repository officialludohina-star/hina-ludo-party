package com.voiceludo.app.ui.voiceparty

import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// StageFx: "asli" stage jaisi roshni (Royal screen, VIP stage, profile ka upar wala banner).
//   - peeche dheere ghoomti narm kirnein (rays) — beech se bahar
//   - beech mein dhadakti roshni (glow) + neeche chabutre (pedestal) ki chamak
//   - neeche se upar uthte roshni ke zarre (bokeh / jugnu), har ek ki apni raftaar, jhilmilate hue
//   - tircha guzarti chamak ki patti
// Sab Canvas se, koi nayi tasveer nahi. Loop seamless hai (har zarre ki raftaar poori ginti mein).
// ============================================================================

internal class StageFxStyle(
    val glow: Color,              // beech ki roshni / kirnon ka rang
    val particle: Color,          // zarron ka rang
    val rays: Boolean = true,     // ghoomti kirnein
    val pedestal: Boolean = false,// neeche chabutre ki chamak
    val vignette: Boolean = false,// kinare halke gehre (gehrai ka ehsaas)
    val particles: Int = 22,
    val cx: Float = 0.5f,         // roshni ka markaz (0..1)
    val cy: Float = 0.42f,
    val strength: Float = 1f      // 0.4 halka ... 1 poora
)

internal fun royalStageStyle(level: Int, pedestal: Boolean = true, cy: Float = 0.38f): StageFxStyle = when (level.coerceIn(0, 5)) {
    0 -> StageFxStyle(Color(0xFF9CFFD9), Color(0xFFDFFFF2), pedestal = pedestal, cy = cy, strength = 0.55f, particles = 14)
    1 -> StageFxStyle(Color(0xFFFFD2B8), Color(0xFFFFF0E6), pedestal = pedestal, cy = cy, strength = 0.7f, particles = 16)
    2 -> StageFxStyle(Color(0xFFB8DCFF), Color(0xFFEAF5FF), pedestal = pedestal, cy = cy, strength = 0.8f, particles = 18)
    3 -> StageFxStyle(Color(0xFFE2B8FF), Color(0xFFFFE9A6), pedestal = pedestal, cy = cy, strength = 0.9f, particles = 22)
    4 -> StageFxStyle(Color(0xFFB9FFD9), Color(0xFFFFF3B0), pedestal = pedestal, cy = cy, strength = 1f, particles = 26)
    else -> StageFxStyle(Color(0xFFFFD54A), Color(0xFFFFF1B0), pedestal = pedestal, cy = cy, strength = 1f, particles = 30)
}

// Canvas jo draw ke andar aaye error ko wahin pakad leta hai. Compose ka draw agar beech mein toot jaye to uska RenderNode
// "recording" mein atak jata hai aur har frame par naya error aata hai (poori app crash). Yahan pakadne se frame poora hota hai —
// sirf wo ek chamak/effect skip hota hai, app nahi girti.
@Composable
internal fun SafeCanvas(modifier: Modifier, onDraw: DrawScope.() -> Unit) {
    Canvas(modifier) {
        try {
            onDraw()
        } catch (e: Exception) {
            com.voiceludo.app.CrashCatcher.note(e, "draw")
        }
    }
}

@Composable
internal fun StageFx(style: StageFxStyle, modifier: Modifier = Modifier) {
    val anim = rememberInfiniteTransition(label = "stagefx")
    // 24 sec ka ek chakkar; kirnein 1 baar ghoomti hain, zarre 2-5 baar uthte hain (poori ginti = seamless)
    val t by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val pulse by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse")
    val seeds = remember(style.particles) {
        List(style.particles) { i ->
            // x (0..1), kitni dafa uthe (2..5), shuru ka hissa, size (0..1), jhoolne ka hissa
            floatArrayOf(((i * 61 + 13) % 100) / 100f, (2 + (i * 7) % 4).toFloat(), ((i * 37) % 100) / 100f, ((i * 23 + 5) % 10) / 10f, ((i * 17) % 100) / 100f)
        }
    }
    SafeCanvas(modifier) {
        val s = style.strength
        val c = Offset(size.width * style.cx, size.height * style.cy)
        if (style.rays) drawStageRays(c, t * 360f, style.glow, s)
        // dhadakti roshni
        val gr = size.minDimension * (0.42f + 0.05f * pulse)
        drawCircle(Brush.radialGradient(listOf(style.glow.copy(alpha = 0.42f * s), style.glow.copy(alpha = 0.12f * s), Color.Transparent), center = c, radius = gr), gr, c)
        if (style.pedestal) {
            // neeche chabutre ki chamak (beyzawi)
            val pw = size.width * 0.62f
            val ph = size.height * 0.11f
            val pc = Offset(c.x, size.height * 0.80f)
            drawOval(
                Brush.radialGradient(listOf(style.glow.copy(alpha = (0.55f + 0.2f * pulse) * s), Color.Transparent), center = pc, radius = pw / 2f),
                topLeft = Offset(pc.x - pw / 2f, pc.y - ph / 2f), size = Size(pw, ph)
            )
            drawOval(
                Color.White.copy(alpha = 0.22f * s), topLeft = Offset(pc.x - pw * 0.28f, pc.y - ph * 0.18f), size = Size(pw * 0.56f, ph * 0.36f)
            )
        }
        // uthte zarre (jugnu / bokeh)
        seeds.forEach { sd ->
            val ph = (t * sd[1] + sd[2]) % 1f
            val fade = sin(ph * PI.toFloat()).coerceAtLeast(0f)
            val x = size.width * sd[0] + sin((ph * 2f + sd[4]) * 2f * PI.toFloat()) * 10.dp.toPx()
            val y = size.height * (1.05f - ph * 1.1f)
            val big = sd[3] > 0.72f
            val r = if (big) (5f + 6f * sd[3]).dp.toPx() else (1.2f + 2.2f * sd[3]).dp.toPx()
            val tw = 0.6f + 0.4f * abs(sin((ph * 6f + sd[4]) * PI.toFloat()))
            val p = Offset(x, y)
            if (big) {
                // narm bokeh gola
                drawCircle(Brush.radialGradient(listOf(style.particle.copy(alpha = 0.32f * fade * s), Color.Transparent), center = p, radius = r), r, p)
            } else {
                drawCircle(style.glow.copy(alpha = 0.35f * fade * tw * s), r * 2.6f, p)
                drawCircle(style.particle.copy(alpha = 0.95f * fade * tw), r, p)
                if (sd[3] > 0.5f) drawSparkle(p, r * 3.2f * tw, Color.White.copy(alpha = 0.8f * fade * tw))
            }
        }
        // tircha guzarti chamak
        val sx = -size.width * 0.6f + size.width * 2.2f * ((t * 4f) % 1f)
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.10f * s), Color.Transparent),
                start = Offset(sx - 120f, 0f), end = Offset(sx + 120f, size.height)
            )
        )
        if (style.vignette) {
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color(0x55000000)),
                    center = Offset(size.width / 2f, size.height * 0.45f), radius = size.maxDimension * 0.75f
                )
            )
        }
    }
}

private fun DrawScope.drawStageRays(c: Offset, deg: Float, col: Color, s: Float) {
    val r = size.maxDimension * 0.95f
    val n = 12
    rotate(deg, c) {
        for (i in 0 until n) {
            val a0 = (i * 2.0 * PI / n).toFloat()
            val a1 = a0 + (PI / n * 0.75).toFloat()
            val p = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + r * cos(a0), c.y + r * sin(a0))
                lineTo(c.x + r * cos(a1), c.y + r * sin(a1))
                close()
            }
            drawPath(p, Brush.radialGradient(listOf(col.copy(alpha = 0.30f * s), col.copy(alpha = 0.06f * s), Color.Transparent), center = c, radius = r * 0.8f))
        }
    }
}

// 4 nok wala chhota taara
internal fun DrawScope.drawSparkle(c: Offset, r: Float, col: Color) {
    if (r <= 0.5f) return
    val k = r * 0.22f
    val p = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
        lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
    }
    drawPath(p, col)
}
