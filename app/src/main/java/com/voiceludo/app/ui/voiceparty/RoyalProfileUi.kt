package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// ============================================================================
// Royal ke hisaab se Profile ka design (apni profile — ProfilePageUi.kt). Sab Canvas se — metal jaisi chamak:
//   - Border: do-tehi (bahar mota dhaat ka gradient + andar patli roshni ki lakeer) + card ke neeche saaya.
//   - Gem: tarashe hue (4 facet: roshan / beech / gehra) + sunehri bezel + sitara chamak.
//   - Crest (R3+): beech mein bara gem, do taraf dhaat ke par (scroll) — gehri outline + andar roshni.
//   - Kone (R2+): ghoomti sunehri bel (filigree) saaye ke saath.
//   Royal 0 saada, 1 rose-gold, 2 silver-blue, 3 purple-gold, 4 emerald-gold + chamak, 5 ruby-gold + chamak + taare.
// ============================================================================

internal class RoyalSkin(
    val metal: List<Color>,    // border / par ki dhaat (gehra -> roshan -> gehra)
    val gem: Color,            // gem ka asal rang
    val gemLight: Color,
    val gemDark: Color,
    val ribbon: List<Color>,   // "Game" / "Achievements" patti
    val cardBg: List<Color>,   // card ka andar (upar -> neeche)
    val ornaments: Int,        // 0 kuch nahi, 1 kone ke gem, 2 + bel, 3 + crest, 4 bara crest
    val shimmer: Boolean,
    val sparkle: Boolean
)

private val GoldMetal = listOf(Color(0xFF7A4E0A), Color(0xFFD9A62E), Color(0xFFFFF0B3), Color(0xFFE8B83E), Color(0xFF9C6A12), Color(0xFFF7D46A), Color(0xFF7A4E0A))

internal fun royalSkinOf(level: Int): RoyalSkin = when (level.coerceIn(0, 5)) {
    1 -> RoyalSkin(
        listOf(Color(0xFF8A4F3A), Color(0xFFE2A88C), Color(0xFFFFE6D8), Color(0xFFD69477), Color(0xFF8A4F3A)),
        Color(0xFF1FB58A), Color(0xFFB8FFE6), Color(0xFF0B6B50),
        listOf(Color(0xFF34B98F), Color(0xFF1B7F61)), listOf(Color(0xFFFFFCF6), Color(0xFFFBF2E6)), 1, false, false
    )
    2 -> RoyalSkin(
        listOf(Color(0xFF34507E), Color(0xFF9DB9E8), Color(0xFFF2F7FF), Color(0xFF7E9FD6), Color(0xFF34507E)),
        Color(0xFF2E6CF0), Color(0xFFC9DBFF), Color(0xFF16367F),
        listOf(Color(0xFF4A95FF), Color(0xFF1F57C4)), listOf(Color(0xFFFDFEFF), Color(0xFFEEF4FC)), 2, false, false
    )
    3 -> RoyalSkin(
        GoldMetal, Color(0xFF9B4DEB), Color(0xFFEBD3FF), Color(0xFF4B1688),
        listOf(Color(0xFFB673F7), Color(0xFF6E2CC2)), listOf(Color(0xFFFFFDF6), Color(0xFFF8F0E0)), 3, false, false
    )
    4 -> RoyalSkin(
        GoldMetal, Color(0xFF119E5A), Color(0xFFB9FFD9), Color(0xFF05522C),
        listOf(Color(0xFF2CC271), Color(0xFF117A42)), listOf(Color(0xFFFFFDF4), Color(0xFFF6EFD9)), 4, true, false
    )
    5 -> RoyalSkin(
        GoldMetal, Color(0xFFD7262B), Color(0xFFFFCFC9), Color(0xFF6E0A0D),
        listOf(Color(0xFFEA4A3E), Color(0xFFA3141A)), listOf(Color(0xFFFFFCF2), Color(0xFFF8EED6)), 4, true, true
    )
    else -> RoyalSkin(
        listOf(Color(0xFFB5D8D1), Color(0xFFB5D8D1)), Color(0xFF79B8A5), Color(0xFFE1FCF5), Color(0xFF3B6F61),
        listOf(Color(0xFF3FBF95), Color(0xFF2E9E7B)), listOf(Color(0xFFE6FBF5), Color(0xFFDDF4EC)), 0, false, false
    )
}

// Card: Royal ke hisaab se border + kone + crest (+ chamak / taare). title = upar baayein patti ("Game").
@Composable
internal fun RoyalProfileCard(level: Int, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val skin = royalSkinOf(level)
    val shape = RoundedCornerShape(14.dp)
    val anim = rememberInfiniteTransition(label = "rpc")
    val shine by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "shine")
    val twinkle by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart), label = "tw")
    val crestRoom = when (skin.ornaments) { 3 -> 12.dp; 4 -> 16.dp; else -> 0.dp }
    val bw = if (level >= 3) 4.dp else 3.dp
    Box(Modifier.padding(horizontal = 11.dp).padding(top = 6.dp + crestRoom, bottom = 7.dp).fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .shadow(if (level > 0) 7.dp else 2.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x66000000))
                .clip(shape).background(Brush.verticalGradient(skin.cardBg))
                .then(
                    if (level <= 0) Modifier.border(1.5.dp, skin.metal[0], shape)
                    else Modifier.border(bw, Brush.linearGradient(skin.metal, start = Offset.Zero, end = Offset(900f, 260f)), shape)
                )
                .drawWithContent {
                    drawContent()
                    if (level > 0) {
                        // andar ki patli roshni ki lakeer (do-tehi border ka ehsaas)
                        val inset = bw.toPx() + 2.dp.toPx()
                        drawRoundRect(
                            Color(0x88FFFFFF), topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2, size.height - inset * 2),
                            cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx())
                        )
                        drawRoundRect(
                            skin.metal[0].copy(alpha = 0.35f), topLeft = Offset(inset + 1.5f, inset + 1.5f),
                            size = Size(size.width - inset * 2 - 3f, size.height - inset * 2 - 3f),
                            cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(0.8.dp.toPx())
                        )
                    }
                    if (skin.shimmer) drawShimmer(shine, bw.toPx())
                }
                .padding(bottom = 6.dp)
        ) {
            if (title != null) RoyalRibbon(title, skin)
            content()
        }
        Canvas(Modifier.matchParentSize()) {
            if (skin.ornaments >= 2) drawFiligree(skin)
            if (skin.ornaments >= 1) drawCorners(skin)
            if (skin.ornaments >= 3) drawCrest(skin, big = skin.ornaments >= 4, pulse = if (skin.shimmer) twinkle else 0f)
            if (skin.sparkle) drawSparkles(twinkle)
        }
    }
}

// Dhaat par chalti chamak (Royal 4 / 5)
private fun DrawScope.drawShimmer(t: Float, bw: Float) {
    val w = size.width
    val x = -w * 0.4f + (w * 1.8f) * t
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color(0x00FFFFFF), Color(0xCCFFFFFF), Color(0x00FFFFFF)),
            start = Offset(x - 50f, 0f), end = Offset(x + 50f, size.height)
        ),
        cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(width = bw)
    )
}

// Tarasha hua gem: 4 facet + sunehri bezel + sitara
private fun DrawScope.drawGem(c: Offset, r: Float, skin: RoyalSkin) {
    val top = Offset(c.x, c.y - r); val right = Offset(c.x + r * 0.78f, c.y)
    val bottom = Offset(c.x, c.y + r); val left = Offset(c.x - r * 0.78f, c.y)
    // bezel (sunehri) + saaya
    val bez = r * 1.28f
    val bezel = Path().apply {
        moveTo(c.x, c.y - bez); lineTo(c.x + bez * 0.8f, c.y); lineTo(c.x, c.y + bez); lineTo(c.x - bez * 0.8f, c.y); close()
    }
    translate(1.5f, 2f) { drawPath(bezel, Color(0x55000000)) }
    drawPath(bezel, Brush.linearGradient(GoldMetal, start = Offset(c.x - bez, c.y - bez), end = Offset(c.x + bez, c.y + bez)))
    drawPath(bezel, Color(0xFF5A3A06), style = Stroke(r * 0.1f))
    fun facet(a: Offset, b: Offset, col: Color) {
        drawPath(Path().apply { moveTo(c.x, c.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }, col)
    }
    facet(left, top, skin.gemLight)
    facet(top, right, skin.gem)
    facet(right, bottom, skin.gemDark)
    facet(bottom, left, Color(
        (skin.gem.red + skin.gemDark.red) / 2f, (skin.gem.green + skin.gemDark.green) / 2f, (skin.gem.blue + skin.gemDark.blue) / 2f
    ))
    // beech ka chhota table facet
    val t = r * 0.38f
    drawPath(Path().apply { moveTo(c.x, c.y - t); lineTo(c.x + t * 0.78f, c.y); lineTo(c.x, c.y + t); lineTo(c.x - t * 0.78f, c.y); close() },
        Brush.linearGradient(listOf(skin.gemLight.copy(alpha = 0.9f), skin.gem), start = Offset(c.x - t, c.y - t), end = Offset(c.x + t, c.y + t)))
    // sitara chamak
    val s = r * 0.42f
    val g = Offset(c.x - r * 0.28f, c.y - r * 0.38f)
    drawLine(Color.White, Offset(g.x - s, g.y), Offset(g.x + s, g.y), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(g.x, g.y - s), Offset(g.x, g.y + s), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
    drawCircle(Color.White, r * 0.1f, g)
}

private fun DrawScope.drawCorners(skin: RoyalSkin) {
    val r = (if (skin.ornaments >= 3) 8.dp else 6.5.dp).toPx()
    val inset = 3.dp.toPx()
    listOf(
        Offset(inset, inset), Offset(size.width - inset, inset),
        Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset)
    ).forEach { drawGem(it, r, skin) }
}

// Kono se nikalti sunehri bel (do ghoomte scroll), saaye ke saath
private fun DrawScope.drawFiligree(skin: RoyalSkin) {
    val metal = Brush.linearGradient(if (skin.ornaments >= 3) GoldMetal else skin.metal, start = Offset.Zero, end = Offset(size.width, size.height))
    val len = (if (skin.ornaments >= 3) 46.dp else 34.dp).toPx()
    val sw = (if (skin.ornaments >= 3) 2.6.dp else 2.dp).toPx()
    val corners = listOf(Offset(0f, 0f) to (1f to 1f), Offset(size.width, 0f) to (-1f to 1f),
        Offset(0f, size.height) to (1f to -1f), Offset(size.width, size.height) to (-1f to -1f))
    for ((c, d) in corners) {
        val (sx, sy) = d
        fun scroll(horizontal: Boolean): Path = Path().apply {
            if (horizontal) {
                moveTo(c.x + sx * 6f, c.y + sy * 3f)
                cubicTo(c.x + sx * len * 0.4f, c.y + sy * -2f, c.x + sx * len * 0.75f, c.y + sy * 10f, c.x + sx * len * 0.62f, c.y + sy * 14f)
                cubicTo(c.x + sx * len * 0.55f, c.y + sy * 17f, c.x + sx * len * 0.48f, c.y + sy * 11f, c.x + sx * len * 0.56f, c.y + sy * 9f)
            } else {
                moveTo(c.x + sx * 3f, c.y + sy * 6f)
                cubicTo(c.x + sx * -2f, c.y + sy * len * 0.4f, c.x + sx * 10f, c.y + sy * len * 0.75f, c.x + sx * 14f, c.y + sy * len * 0.62f)
                cubicTo(c.x + sx * 17f, c.y + sy * len * 0.55f, c.x + sx * 11f, c.y + sy * len * 0.48f, c.x + sx * 9f, c.y + sy * len * 0.56f)
            }
        }
        for (hz in listOf(true, false)) {
            val p = scroll(hz)
            translate(1.2f, 1.8f) { drawPath(p, Color(0x44000000), style = Stroke(sw, cap = StrokeCap.Round)) }
            drawPath(p, metal, style = Stroke(sw, cap = StrokeCap.Round))
            drawPath(p, Color(0x77FFFFFF), style = Stroke(sw * 0.3f, cap = StrokeCap.Round))
        }
    }
}

// Upar beech ka crest: dhaat ke par (teen tehon wale scroll) + beech mein bara gem
private fun DrawScope.drawCrest(skin: RoyalSkin, big: Boolean, pulse: Float) {
    val cx = size.width / 2f
    val cy = 0f
    val r = (if (big) 12.dp else 9.dp).toPx() * (1f + 0.05f * sin(pulse * 2f * PI.toFloat()))
    val span = if (big) 6.2f else 4.6f
    val metal = Brush.horizontalGradient(GoldMetal + GoldMetal.reversed(), startX = cx - r * span, endX = cx + r * span)
    for (side in listOf(-1f, 1f)) {
        for (layer in 0..(if (big) 1 else 0)) {
            val k = 1f - layer * 0.32f
            val lift = layer * r * 0.55f
            val wing = Path().apply {
                moveTo(cx, cy - r * 0.35f - lift)
                cubicTo(cx + side * r * 1.7f * k, cy - r * 1.6f * k - lift, cx + side * r * 3.6f * k, cy - r * 0.9f * k - lift, cx + side * r * span * k, cy - lift * 0.4f)
                cubicTo(cx + side * r * (span - 0.6f) * k, cy + r * 0.35f, cx + side * r * 2.6f * k, cy + r * 0.2f, cx + side * r * 2.2f * k, cy + r * 0.62f)
                cubicTo(cx + side * r * 1.4f, cy + r * 0.95f, cx + side * r * 0.6f, cy + r * 0.7f, cx, cy + r * 0.6f)
                close()
            }
            translate(1.5f, 2.2f) { drawPath(wing, Color(0x55000000)) }
            drawPath(wing, metal)
            drawPath(wing, Color(0xFF5A3A06), style = Stroke(1.dp.toPx()))
            // andar ki roshni ki lakeer
            val vein = Path().apply {
                moveTo(cx + side * r * 0.8f, cy - r * 0.15f - lift)
                quadraticBezierTo(cx + side * r * 2.6f * k, cy - r * 0.9f * k - lift, cx + side * r * (span - 1f) * k, cy - lift * 0.3f)
            }
            drawPath(vein, Color(0xAAFFF6D0), style = Stroke(1.1.dp.toPx(), cap = StrokeCap.Round))
        }
        if (big) drawGem(Offset(cx + side * r * 2.1f, cy + r * 0.15f), r * 0.42f, skin)
    }
    drawGem(Offset(cx, cy), r, skin)
}

// Royal 5: kinaron par jhilmilate sitare
private fun DrawScope.drawSparkles(t: Float) {
    val pts = listOf(0.12f to 0.02f, 0.84f to 0.0f, 0.985f to 0.45f, 0.015f to 0.62f, 0.5f to 1f, 0.7f to 0.985f, 0.28f to 0.99f)
    pts.forEachIndexed { i, (fx, fy) ->
        val phase = (t + i * 0.37f) % 1f
        val a = abs(sin(phase * PI.toFloat()))
        val s = (3f + 5f * a).dp.toPx()
        val c = Offset(size.width * fx, size.height * fy)
        drawCircle(Color(0xFFFFD54A).copy(alpha = 0.35f * a), s * 0.9f, c)
        rotate(20f * phase, c) {
            drawLine(Color.White.copy(alpha = a), Offset(c.x - s, c.y), Offset(c.x + s, c.y), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = a), Offset(c.x, c.y - s), Offset(c.x, c.y + s), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(Color.White.copy(alpha = a), 1.6.dp.toPx(), c)
    }
}

// "Game" / "Achievements" / "Social" patti: chamakdar, neeche moda hua kona, sunehri kinari (Royal 3+)
@Composable
internal fun RoyalRibbon(title: String, skin: RoyalSkin) {
    Box(Modifier.padding(top = 10.dp).height(34.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val body = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w - h * 0.45f, h); lineTo(0f, h); close() }
            translate(0f, 2f) { drawPath(body, Color(0x33000000)) }
            drawPath(body, Brush.verticalGradient(skin.ribbon))
            // chamak (upar ka aadha)
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w - h * 0.22f, h * 0.45f); lineTo(0f, h * 0.45f); close() },
                Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x10FFFFFF)), endY = h * 0.45f))
            if (skin.ornaments >= 3) {
                drawLine(Brush.horizontalGradient(GoldMetal), Offset(0f, 1.5f), Offset(w, 1.5f), strokeWidth = 2.dp.toPx())
                drawLine(Brush.horizontalGradient(GoldMetal), Offset(0f, h - 1.5f), Offset(w - h * 0.45f, h - 1.5f), strokeWidth = 2.dp.toPx())
            }
        }
        Text(
            title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, end = 34.dp),
            style = TextStyle(shadow = Shadow(Color(0x88000000), Offset(1f, 1.5f), 3f))
        )
    }
}

// Naam ka rang / chamak: Royal 4 = chandi-neeli chamak, Royal 5 = sunehri chamak (Shining Nickname), baaki saada
internal fun royalNameStyle(level: Int, base: Color): Pair<Color, Shadow?> = when {
    level >= 5 -> Color(0xFFFFC233) to Shadow(Color(0xFFFF8F00), Offset.Zero, 14f)
    level == 4 -> Color(0xFFB5C9FF) to Shadow(Color(0xFF4F6FFF), Offset.Zero, 14f)
    else -> base to null
}

// Upar ke banner (gehra hissa) par asli roshni: har Royal par — upar se aati narm kirnein, uthte jugnu / bokeh,
// guzarti chamak aur kinaron par halka andhera (gehrai). Royal 0-3 halka, Royal 4 neela-hara, Royal 5 sunehra aur sab se zyada.
@Composable
internal fun BoxScope.RoyalBannerFx(level: Int) {
    val lv = level.coerceIn(0, 5)
    val base = royalStageStyle(lv, pedestal = false)
    val style = remember(lv) {
        StageFxStyle(
            glow = base.glow, particle = base.particle, rays = lv >= 3, pedestal = false, vignette = true,
            particles = if (lv >= 5) 26 else if (lv >= 4) 20 else 12,
            cx = 0.5f, cy = -0.15f, strength = if (lv >= 4) 0.9f else 0.55f
        )
    }
    StageFx(style, Modifier.matchParentSize())
}

// Banner ka background (jab Profile Card na laga ho): gehre hare par halka diamond pattern + neeche roshni
internal fun DrawScope.drawBannerPattern() {
    val step = 46.dp.toPx()
    var y = -step
    var row = 0
    while (y < size.height + step) {
        var x = if (row % 2 == 0) 0f else step / 2f
        while (x < size.width + step) {
            val p = Path().apply {
                moveTo(x, y - step * 0.42f); lineTo(x + step * 0.42f, y); lineTo(x, y + step * 0.42f); lineTo(x - step * 0.42f, y); close()
            }
            drawPath(p, Color(0x12FFFFFF), style = Stroke(width = 1.2.dp.toPx()))
            x += step
        }
        y += step / 2f
        row++
    }
    drawRect(Brush.radialGradient(listOf(Color(0x5534FFB0), Color(0x0034FFB0)), center = Offset(size.width / 2f, size.height), radius = size.width * 0.6f))
}

// ============================================================================
// Royal 4 / 5 ka chamakta naam (Shining Nickname) — SAAF parhne wala:
//   peeche gehri kinari (outline) + halki roshni, upar thos rang (R5 sunehra, R4 chandi-neela),
//   aur naam par baar baar guzarti safed chamak ki patti; R5 par do chhote taare jhilmilate hain.
//   Emoji / sajawati akshar apne asal rang mein rehte hain (sirf chamak un par se guzarti hai).
// Royal 0..3: saada gehra rang (pehle jaisa).
// ============================================================================
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
internal fun RoyalNameText(name: String, level: Int, base: Color, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    if (level < 4) {
        Text(
            name, color = base, fontSize = fontSize, fontWeight = FontWeight.Black, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier
        )
        return
    }
    // Royal 4 / 5: naam ek chamakdar "nameplate" (gehri patti + sunehri kinari) par — peela naam halke hare par
    // nazar nahi aata tha, ab gehri patti par saaf. Akshar: upar roshan -> neeche gehra sunehra (dhaat jaisa),
    // gehri moti kinari, neeche chhota saaya; patti aur naam par baar baar chamak guzarti hai.
    val gold = level >= 5
    val plate = if (gold) listOf(Color(0xFF4A0710), Color(0xFF8E1622), Color(0xFF4A0710)) else listOf(Color(0xFF0B1A52), Color(0xFF26479A), Color(0xFF0B1A52))
    val rim = if (gold) GoldMetal else listOf(Color(0xFF6E86C9), Color(0xFFE4ECFF), Color(0xFF8FA6E0), Color(0xFF4E66B0))
    val fill = if (gold) listOf(Color(0xFFFFFBE0), Color(0xFFFFE07A), Color(0xFFF2A818)) else listOf(Color.White, Color(0xFFE2EBFF), Color(0xFFA9C2FF))
    val edge = if (gold) Color(0xFF2E0800) else Color(0xFF060E33)
    val glow = if (gold) Color(0xFFFFB300) else Color(0xFF6F8BFF)
    val strokePx = with(androidx.compose.ui.platform.LocalDensity.current) { 3.dp.toPx() }
    val anim = rememberInfiniteTransition(label = "rname")
    val t by anim.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "shine")
    val tw by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "twinkle")
    val plateShape = RoundedCornerShape(50)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .shadow(6.dp, plateShape, ambientColor = glow, spotColor = glow)
                .clip(plateShape)
                .background(Brush.horizontalGradient(plate))
                .border(1.6.dp, Brush.linearGradient(rim), plateShape)
                .drawWithContent {
                    // patti ke upar ka sheesha (gloss) + guzarti chamak
                    drawRect(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                    drawContent()
                    val x = size.width * t
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                            start = Offset(x - size.height, 0f), end = Offset(x + size.height, size.height)
                        )
                    )
                }
                .padding(horizontal = 16.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            // Peeche: gehri moti kinari + chhota saaya
            Text(
                name, color = edge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = TextStyle(
                    fontSize = fontSize, fontWeight = FontWeight.Black,
                    drawStyle = Stroke(width = strokePx, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                    shadow = Shadow(Color(0xAA000000), Offset(0f, 3f), 4f)
                )
            )
            // Upar: dhaat jaisa rang (gradient) + guzarti safed chamak (sirf akshar par)
            Text(
                name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Black, brush = Brush.verticalGradient(fill)),
                modifier = Modifier
                    .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val x = size.width * t
                        val band = size.height * 1.1f
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
                                start = Offset(x - band, 0f), end = Offset(x + band, size.height)
                            ),
                            blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop
                        )
                    }
            )
        }
        // Patti ke kinaron par do chhote jhilmilate taare
        Canvas(Modifier.matchParentSize()) {
            val r = size.height * 0.26f
            drawSparkle(Offset(size.width * 0.04f, size.height * 0.16f), r * tw, Color.White.copy(alpha = tw))
            drawSparkle(Offset(size.width * 0.96f, size.height * 0.84f), r * 0.8f * (1f - tw), Color.White.copy(alpha = 1f - tw))
        }
    }
}
