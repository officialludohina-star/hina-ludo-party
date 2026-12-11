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
// Dabba khulne ki animation — game ka APNA asli (3D) dabba: lakdi ke phatte, dhaat ki pattiyan, kile, taala.
// Har dabba 10 tasveeron (frames) mein: f00 = band, f09 = poora khula (dhakkan 0° -> 108°, andar coins / heere).
//   assets/img/chest/chest_<kism>_f00..f09.webp   (kism: gold = laal+sona, blue = neela+chandi (heere), wood = lakdi+loha)
//   1) dabba band aata hai, 2) teen baar hilta hai (dhakkan halka sa uthta, darz se roshni), 3) dhakkan asli tarah
//   qabze par peeche murta hai (frames), halka sa uchhal kar rukta hai, 4) roshni ka sutoon + coins / heere udte hain.
// Pehle ek hi khule dabbe ki tasveer ko kaat kar ghumaya jata tha (cartoon / ajeeb).
// ============================================================================

private const val CHEST_SPLIT = 0.52f  // dabbe ka munh (upar se) — roshni / coins yahin se
private const val CHEST_CX = 0.47f     // dabbe ka beech (left se)
private const val CHEST_FRAMES = 10
private const val CHEST_DIR = "file:///android_asset/img/chest/chest_"

internal fun chestKindOf(art: String, gems: Boolean): String = when {
    "diamond" in art || gems -> "blue"
    "coin_5" in art -> "wood"
    else -> "gold"
}

internal fun chestFrame(kind: String, i: Int): String =
    CHEST_DIR + kind + "_f" + i.coerceIn(0, CHEST_FRAMES - 1).toString().padStart(2, '0') + ".webp"

@Composable
internal fun ChestOpenFx(art: String, gems: Boolean, width: Dp = 170.dp, height: Dp = 140.dp, startDelayMs: Long = 380L, onOpened: () -> Unit) {
    val kind = chestKindOf(art, gems)
    val frame = remember { Animatable(0f) }       // 0 = band ... 9 = poora khula
    val shake = remember { Animatable(0f) }
    val leak = remember { Animatable(0f) }        // band dabbe ki darz se roshni
    val beam = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(kind) {
        // saare frames pehle se memory mein (khulte waqt jhapak na ho)
        val loader = coil.Coil.imageLoader(ctx)
        for (i in 0 until CHEST_FRAMES) loader.enqueue(coil.request.ImageRequest.Builder(ctx).data(chestFrame(kind, i)).build())
    }
    LaunchedEffect(art) {
        delay(startDelayMs) // gir kar aane ka waqt (popup / scene khud girata hai)
        for (k in 1..3) {
            val amp = 2.5f + k * 2f
            launch { leak.animateTo((0.35f * k).coerceAtMost(1f), tween(120)) }
            launch { frame.animateTo(0.6f, tween(60)); frame.animateTo(0f, tween(110)) } // dhakkan andar se dhakka kha kar uthta
            repeat(2 + k) {
                shake.animateTo(amp, tween(45)); shake.animateTo(-amp, tween(45))
            }
            shake.animateTo(0f, tween(40))
            launch { leak.animateTo(0.15f * k, tween(200)) }
            delay(if (k < 3) 170L else 60L)
        }
        // dabba dab kar phir khulta hai
        squash.animateTo(0.94f, tween(90))
        SoundManager.playClick()
        launch { squash.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
        launch { leak.animateTo(0f, tween(200)) }
        launch { beam.animateTo(1f, tween(320)); delay(700); beam.animateTo(0.35f, tween(900)) }
        launch { burst.animateTo(1f, tween(1500, easing = LinearEasing)) }
        launch {
            frame.animateTo((CHEST_FRAMES - 1).toFloat(), tween(380, easing = FastOutSlowInEasing))
            frame.animateTo(CHEST_FRAMES - 2.4f, tween(110))      // qabze par halka uchhal
            frame.animateTo((CHEST_FRAMES - 1).toFloat(), tween(170))
        }
        delay(160)
        onOpened()
    }
    val coins = remember(gems) {
        List(16) { i ->
            // kon (upar ki taraf, -60..60 degree), raftaar, kism (true = heera)
            Triple(-60f + (i * 53 % 120), 0.75f + ((i * 37) % 10) / 22f, if (gems) i % 3 != 2 else i % 5 == 4)
        }
    }
    val cur = kotlin.math.round(frame.value).toInt().coerceIn(0, CHEST_FRAMES - 1)
    Box(
        Modifier.size(width, height).graphicsLayer(
            rotationZ = shake.value, scaleY = squash.value, scaleX = 2f - squash.value,
            transformOrigin = TransformOrigin(CHEST_CX, 0.95f)
        ),
        contentAlignment = Alignment.Center
    ) {
        // roshni ka sutoon (dabbe ke andar se upar)
        if (beam.value > 0f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val cx = size.width * CHEST_CX
                val baseY = size.height * CHEST_SPLIT
                val topY = baseY - size.height * 2.2f * beam.value
                val bw = size.width * 0.34f
                val p = Path().apply {
                    moveTo(cx - bw / 2f, baseY); lineTo(cx + bw / 2f, baseY)
                    lineTo(cx + bw * 1.1f, topY); lineTo(cx - bw * 1.1f, topY); close()
                }
                drawPath(p, Brush.verticalGradient(listOf(Color(0x00FFF3B0), Color(0xCCFFE27A).copy(alpha = (0.8f * beam.value).coerceIn(0f, 1f)), Color(0xFFFFFFFF).copy(alpha = beam.value.coerceIn(0f, 1f))), startY = topY, endY = baseY))
            }
        }
        // dabba — saare frames ek ke upar ek (sirf maujooda dikhta hai, baqi pehle se load = jhapak nahi)
        for (i in 0 until CHEST_FRAMES) {
            RemoteArt(
                chestFrame(kind, i),
                Modifier.fillMaxSize().graphicsLayer { alpha = if (i == cur) 1f else 0f },
                ContentScale.Fit
            )
        }
        // andar se chamak (khulte hi)
        if (beam.value > 0f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width * CHEST_CX, size.height * CHEST_SPLIT)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = (0.55f * beam.value).coerceIn(0f, 1f)), Color(0x00FFD54A)), center = c, radius = size.width * 0.32f), size.width * 0.32f, c)
            }
        }
        // darz se jhaankti roshni (band dabba hilte waqt)
        if (leak.value > 0f && cur < 3) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val y = size.height * 0.555f // saamne wale munh ki darz
                drawRect(
                    Brush.verticalGradient(listOf(Color(0x00FFE27A), Color(0xFFFFE27A).copy(alpha = leak.value.coerceIn(0f, 1f)), Color(0x00FFE27A)), startY = y - 8f, endY = y + 8f),
                    topLeft = Offset(size.width * 0.13f, y - 8f), size = Size(size.width * 0.53f, 16f)
                )
            }
        }
        // coins / heere ka fawwara
        val b = burst.value
        if (b > 0f && b < 1f) {
            SafeCanvas(Modifier.fillMaxSize()) {
                val ox = size.width * CHEST_CX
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
