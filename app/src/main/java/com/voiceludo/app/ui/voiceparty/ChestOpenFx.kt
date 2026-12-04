package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.ui.common.RemoteArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Asli dabba khulne ki animation (Daily Tasks ke dabbe — game ki apni chest tasveer se):
//   1) dabba BAND aata hai (dhakkan neeche dabba hua, andar andhera)
//   2) teen baar hilta hai — har baar zyada, darzon se sunehri roshni jhaankti hai
//   3) dhakkan jhatke se KHULTA hai (qabze par ghoom kar upar, thora uchhal kar baith jata hai)
//   4) andar se upar sunehri roshni ka sutoon (beam) nikalta hai
//   5) coins / heere fawware ki tarah upar udte hain aur gravity se neeche girte hain
// Tasveer ek hi hai: upar ka hissa = dhakkan, neeche ka = dabba (clip karke do hisse).
// ============================================================================

private const val CHEST_SPLIT = 0.50f // tasveer mein dhakkan aur dabbe ki seedhi lakeer (upar se)

@Composable
internal fun ChestOpenFx(art: String, gems: Boolean, width: Dp = 170.dp, height: Dp = 140.dp, startDelayMs: Long = 380L, onOpened: () -> Unit) {
    val lid = remember { Animatable(78f) }        // dhakkan: 78 = band (lita hua), 0 = khula
    val lidLift = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    val leak = remember { Animatable(0f) }        // band dabbe ki darzon se roshni
    val dark = remember { Animatable(1f) }        // andar andhera (band)
    val beam = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    LaunchedEffect(art) {
        delay(startDelayMs) // gir kar aane ka waqt (popup / scene khud girata hai)
        for (k in 1..3) {
            val amp = 4f + k * 3f
            launch { leak.animateTo((0.35f * k).coerceAtMost(1f), tween(120)) }
            repeat(2 + k) {
                shake.animateTo(amp, tween(45)); shake.animateTo(-amp, tween(45))
            }
            shake.animateTo(0f, tween(40))
            launch { leak.animateTo(0.15f * k, tween(200)) }
            delay(if (k < 3) 170L else 60L)
        }
        // dabba dab kar phir khulta hai
        squash.animateTo(0.9f, tween(90))
        SoundManager.playClick()
        launch { squash.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
        launch { lid.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 260f)) }
        launch { lidLift.animateTo(-14f, tween(110)); lidLift.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
        launch { dark.animateTo(0f, tween(260)) }
        launch { leak.animateTo(0f, tween(300)) }
        launch { beam.animateTo(1f, tween(260)); delay(700); beam.animateTo(0.35f, tween(900)) }
        launch { burst.animateTo(1f, tween(1500, easing = LinearEasing)) }
        delay(120)
        onOpened()
    }
    val coins = remember(gems) {
        List(16) { i ->
            // kon (upar ki taraf, -60..60 degree), raftaar, kism (true = heera)
            Triple(-60f + (i * 53 % 120), 0.75f + ((i * 37) % 10) / 22f, if (gems) i % 3 != 2 else i % 5 == 4)
        }
    }
    Box(
        Modifier.size(width, height).graphicsLayer(
            rotationZ = shake.value, scaleY = squash.value, scaleX = 2f - squash.value,
            transformOrigin = TransformOrigin(0.5f, 1f)
        ),
        contentAlignment = Alignment.Center
    ) {
        // roshni ka sutoon (dabbe ke peeche se upar)
        if (beam.value > 0f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val baseY = size.height * CHEST_SPLIT
                val topY = baseY - size.height * 2.2f * beam.value
                val bw = size.width * 0.34f
                val p = Path().apply {
                    moveTo(cx - bw / 2f, baseY); lineTo(cx + bw / 2f, baseY)
                    lineTo(cx + bw * 1.1f, topY); lineTo(cx - bw * 1.1f, topY); close()
                }
                drawPath(p, Brush.verticalGradient(listOf(Color(0x00FFF3B0), Color(0xCCFFE27A).copy(alpha = (0.8f * beam.value).coerceIn(0f, 1f)), Color(0xFFFFFFFF).copy(alpha = beam.value.coerceIn(0f, 1f))), startY = topY, endY = baseY))
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = (0.9f * beam.value).coerceIn(0f, 1f)), Color(0x00FFD54A)), center = Offset(cx, baseY), radius = size.width * 0.45f), size.width * 0.45f, Offset(cx, baseY))
            }
        }
        // dabba (neeche ka hissa)
        RemoteArt(
            art,
            Modifier.fillMaxSize().drawWithContent {
                clipRect(top = size.height * CHEST_SPLIT) { this@drawWithContent.drawContent() }
                // band ho to andar (khule munh) andhera
                if (dark.value > 0f) {
                    val y0 = size.height * CHEST_SPLIT
                    drawRect(
                        Brush.verticalGradient(listOf(Color(0xF0140800), Color(0x00140800)), startY = y0, endY = y0 + size.height * 0.16f),
                        topLeft = Offset(size.width * 0.12f, y0), size = Size(size.width * 0.76f, size.height * 0.16f), alpha = dark.value
                    )
                }
            },
            ContentScale.Fit
        )
        // darzon se jhaankti roshni (band dabba hilte waqt)
        if (leak.value > 0f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val y = size.height * CHEST_SPLIT
                drawRect(
                    Brush.verticalGradient(listOf(Color(0x00FFE27A), Color(0xFFFFE27A).copy(alpha = leak.value.coerceIn(0f, 1f)), Color(0x00FFE27A)), startY = y - 10f, endY = y + 10f),
                    topLeft = Offset(size.width * 0.1f, y - 10f), size = Size(size.width * 0.8f, 20f)
                )
            }
        }
        // dhakkan (upar ka hissa) — qabze (neeche ki lakeer) par ghoomta hai
        RemoteArt(
            art,
            Modifier.fillMaxSize()
                .graphicsLayer {
                    rotationX = lid.value
                    translationY = lidLift.value * density
                    cameraDistance = 110f * density
                    transformOrigin = TransformOrigin(0.5f, CHEST_SPLIT)
                }
                .drawWithContent { clipRect(bottom = size.height * CHEST_SPLIT) { this@drawWithContent.drawContent() } },
            ContentScale.Fit
        )
        // coins / heere ka fawwara
        val b = burst.value
        if (b > 0f && b < 1f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val ox = size.width / 2f
                val oy = size.height * CHEST_SPLIT
                val g = size.height * 3.2f
                coins.forEachIndexed { i, (deg, spd, gem) ->
                    val tt = (b * 1.6f - (i % 4) * 0.06f).coerceIn(0f, 1.6f)
                    if (tt <= 0f) return@forEachIndexed
                    val a = (deg - 90f) * (PI.toFloat() / 180f)
                    val v = size.height * 2.1f * spd
                    val x = ox + cos(a) * v * tt * 0.55f
                    val y = oy + sin(a) * v * tt + 0.5f * g * tt * tt
                    val alpha = (1f - (tt - 1.1f).coerceAtLeast(0f) * 2f).coerceIn(0f, 1f)
                    val r = size.width * (if (gem) 0.055f else 0.05f)
                    val c = Offset(x, y)
                    if (gem) {
                        val p = Path().apply { moveTo(c.x, c.y - r * 1.2f); lineTo(c.x + r, c.y - r * 0.2f); lineTo(c.x, c.y + r * 1.2f); lineTo(c.x - r, c.y - r * 0.2f); close() }
                        drawPath(p, Brush.linearGradient(listOf(Color(0xFFE6FBFF), Color(0xFF55D6FF), Color(0xFF1C7FD8)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), alpha = alpha)
                        drawPath(p, Color(0xFF0D4E8F), style = Stroke(r * 0.12f), alpha = alpha)
                    } else {
                        // sikka: ghoomta hua (chaurai badalti hai)
                        val flip = kotlin.math.abs(cos((tt * 9f + i) * 1.0f))
                        val w = r * 2f * (0.3f + 0.7f * flip)
                        drawOval(Color(0xFF9A5B00), topLeft = Offset(c.x - w / 2f, c.y - r + r * 0.12f), size = Size(w, r * 2f), alpha = alpha)
                        drawOval(Brush.linearGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFC62E), Color(0xFFE08A00)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), topLeft = Offset(c.x - w / 2f, c.y - r), size = Size(w, r * 2f), alpha = alpha)
                        drawOval(Color(0xFFB86E00), topLeft = Offset(c.x - w * 0.3f, c.y - r * 0.6f), size = Size(w * 0.6f, r * 1.2f), style = Stroke(r * 0.14f), alpha = alpha)
                    }
                    if (i % 3 == 0) drawSparkle(Offset(x + r, y - r), r * 0.9f * alpha, Color.White.copy(alpha = alpha.coerceIn(0f, 1f)))
                }
            }
        }
    }
}
