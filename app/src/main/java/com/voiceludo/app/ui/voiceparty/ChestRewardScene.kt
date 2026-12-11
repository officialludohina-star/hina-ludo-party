package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Dabba khulne ki POORI screen (Gold Chest, Daily Tasks ke dabbe, Day 7 chest) — asli jaisi:
//   1) andhera kamra, upar se dabbe par spotlight; dabba upar se gir kar zameen par TAKRATA hai (dhool uthti hai)
//   2) dabba hilta hai, darzon se sunehri roshni jhaankti hai (ChestOpenFx.kt)
//   3) KHULTA hai: poori screen par safed chamak, zameen hilti hai (screen shake), roshni ki lehar (shockwave) bahar,
//      andar se roshni ka sutoon, coins / heere fawware ki tarah uchhalte hain
//   4) peeche poora stage roshan: ghoomti sunehri kirnein, dhadakti roshni, uthte zarre (StageFx.kt)
//   5) upar se coins / heeron ki baarish (2-3 sec)
//   6) neeche se inaam ka card uchhal kar aata hai: har inaam ka dabba (icon + 0 se ginti), card par chamak guzarti hai
//   7) "Tap anywhere to collect" jhilmilata hai
// Tasveer game ki apni chest (assets/img/shop), koi nakli icon nahi.
// ============================================================================

@Composable
internal fun ChestRewardPopup(heading: String, sub: String, c: Long, d: Long, art: String, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val gems = d > 0L && c <= d
    val drop = remember { Animatable(-1f) }   // -1 = screen ke upar, 0 = zameen par
    val dust = remember { Animatable(0f) }
    val opened = remember { mutableStateOf(false) }
    val stage = remember { Animatable(0f) }
    val shock = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    val rain = remember { Animatable(0f) }
    val cardIn = remember { Animatable(0f) }
    val count = remember { Animatable(0f) }
    val ready = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        drop.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 300f))
    }
    LaunchedEffect(Unit) {
        delay(230) // zameen par pehli takkar
        dust.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(opened.value) {
        if (!opened.value) return@LaunchedEffect
        launch { flash.snapTo(0.9f); flash.animateTo(0f, tween(650)) }
        launch { shock.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch {
            val amps = listOf(14f, -12f, 10f, -8f, 6f, -4f, 2f, 0f)
            for (a in amps) shake.animateTo(a, tween(40))
        }
        launch { stage.animateTo(1f, tween(800)) }
        launch { rain.animateTo(1f, tween(2800, easing = LinearEasing)) }
        delay(380)
        launch { cardIn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
        delay(200)
        count.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        ready.value = true
    }

    val inf = rememberInfiniteTransition(label = "chestScene")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val shine by inf.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "shine")

    Box(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF2A1758), Color(0xFF120A2C), Color(0xF5000000))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    ) {
        // ---- 4) roshan stage (khulne ke baad) ----
        StageFx(
            remember { StageFxStyle(Color(0xFFFFD54A), Color(0xFFFFF1B0), rays = true, pedestal = true, vignette = true, particles = 34, cx = 0.5f, cy = 0.34f, strength = 1f) },
            Modifier.fillMaxSize().alpha(stage.value)
        )
        // ---- 1) spotlight (khulne se pehle) ----
        if (stage.value < 1f) {
            SafeCanvas(Modifier.fillMaxSize().alpha(1f - stage.value)) {
                val cx = size.width / 2f
                val gy = size.height * 0.40f
                val cone = Path().apply {
                    moveTo(cx - size.width * 0.06f, 0f); lineTo(cx + size.width * 0.06f, 0f)
                    lineTo(cx + size.width * 0.34f, gy); lineTo(cx - size.width * 0.34f, gy); close()
                }
                drawPath(cone, Brush.verticalGradient(listOf(Color(0x40FFF6D8), Color(0x18FFF6D8)), endY = gy))
                drawOval(
                    Brush.radialGradient(listOf(Color(0x55FFF6D8), Color.Transparent), center = Offset(cx, gy), radius = size.width * 0.34f),
                    topLeft = Offset(cx - size.width * 0.34f, gy - size.height * 0.03f), size = Size(size.width * 0.68f, size.height * 0.06f)
                )
            }
        }

        Column(
            Modifier.fillMaxSize().graphicsLayer { translationX = shake.value * density.density; translationY = abs(shake.value) * 0.4f * density.density },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(330.dp, 300.dp), contentAlignment = Alignment.Center) {
                // ghoomti sunehri kirnein (khulne ke baad)
                if (stage.value > 0f) {
                    SafeCanvas(Modifier.size(330.dp).alpha(stage.value).graphicsLayer { rotationZ = spin }) {
                        val cx = size.width / 2f; val cy = size.height / 2f; val r = size.minDimension / 2f
                        for (i in 0 until 16) {
                            val a0 = (i * 2.0 * PI / 16).toFloat(); val a1 = a0 + (PI / 16 * 0.8).toFloat()
                            drawPath(Path().apply {
                                moveTo(cx, cy); lineTo(cx + r * cos(a0), cy + r * sin(a0)); lineTo(cx + r * cos(a1), cy + r * sin(a1)); close()
                            }, Brush.radialGradient(listOf(Color(0xAAFFE27A), Color(0x00FFE27A)), center = Offset(cx, cy), radius = r))
                        }
                    }
                }
                // dhadakti roshni ka gola
                Box(
                    Modifier.size((170 + 26 * pulse).dp).alpha(0.35f + 0.65f * stage.value).clip(RoundedCornerShape(50))
                        .background(Brush.radialGradient(listOf(Color(0xAAFFD54A), Color(0x00FFD54A))))
                )
                // dhool (zameen par takkar)
                if (dust.value > 0f && dust.value < 1f) {
                    SafeCanvas(Modifier.size(300.dp, 80.dp).graphicsLayer { translationY = 70.dp.toPx() }) {
                        val p = dust.value
                        for (i in 0 until 9) {
                            val side = if (i % 2 == 0) -1f else 1f
                            val x = size.width / 2f + side * (20f + p * size.width * (0.18f + (i % 4) * 0.07f))
                            val y = size.height * 0.6f - p * (8f + (i % 3) * 10f)
                            drawCircle(Color(0xFFD8CBB0).copy(alpha = 0.45f * (1f - p)), (8f + p * 22f) * (1f + (i % 3) * 0.2f), Offset(x, y))
                        }
                    }
                }
                // dabba (gir kar aata hai, phir ChestOpenFx khud hilta / khulta hai)
                Box(Modifier.graphicsLayer { translationY = drop.value * 900.dp.toPx() }) {
                    ChestOpenFx(art, gems = gems, width = 230.dp, height = 190.dp, startDelayMs = 900L) { opened.value = true }
                }
                // roshni ki lehar (shockwave)
                if (shock.value > 0f && shock.value < 1f) {
                    SafeCanvas(Modifier.size(330.dp, 300.dp)) {
                        val p = shock.value
                        val r = size.maxDimension * (0.15f + p * 0.9f)
                        drawCircle(Color(0xFFFFF3B0).copy(alpha = 0.8f * (1f - p)), r, center, style = Stroke((10f * (1f - p) + 2f).dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.5f * (1f - p)), r * 0.82f, center, style = Stroke((4f * (1f - p) + 1f).dp.toPx()))
                    }
                }
            }

            // ---- 6) inaam ka card ----
            Column(
                Modifier
                    .graphicsLayer {
                        translationY = (1f - cardIn.value) * 260.dp.toPx()
                        alpha = cardIn.value.coerceIn(0f, 1f)
                        val s = 0.82f + 0.18f * cardIn.value
                        scaleX = s; scaleY = s
                    }
                    .padding(horizontal = 26.dp)
                    .shadow(16.dp, RoundedCornerShape(26.dp), ambientColor = Color(0xFFFFB300), spotColor = Color(0xFFFFB300))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF5A3FC0), Color(0xFF2A1670), Color(0xFF1A0D4A))))
                    .border(2.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFC62E), Color(0xFFB8780A))), RoundedCornerShape(26.dp))
                    .drawWithContent {
                        drawRect(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.45f))
                        drawContent()
                        val x = size.width * shine
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x40FFFFFF), Color.Transparent),
                            start = Offset(x - 90f, 0f), end = Offset(x + 90f, size.height)))
                    }
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ChestTitle(heading)
                if (sub.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(sub, color = Color(0xFFDCD6FF), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (c > 0L) ChestRewardTile(isCoin = true, amount = (c * count.value).toLong(), pop = count.value)
                    if (d > 0L) ChestRewardTile(isCoin = false, amount = (d * count.value).toLong(), pop = count.value)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Tap anywhere to collect", color = Color.White.copy(alpha = if (ready.value) 0.45f + 0.5f * pulse else 0f),
                fontSize = 14.sp, fontWeight = FontWeight.Bold
            )
        }

        // ---- 5) coins / heeron ki baarish ----
        if (rain.value > 0f && rain.value < 1f) {
            SafeCanvas(Modifier.fillMaxSize()) { drawRewardRain(rain.value, gems, d > 0L) }
        }
        // ---- 3) poori screen par safed chamak ----
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
    }
}

// Sunehra moti likhai: gehri kinari + upar roshan -> neeche gehra sunehra
@Composable
private fun ChestTitle(text: String) {
    val strokePx = with(LocalDensity.current) { 3.dp.toPx() }
    Box(contentAlignment = Alignment.Center) {
        Text(
            text, color = Color(0xFF4A2200), textAlign = TextAlign.Center,
            style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Black,
                drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round), shadow = Shadow(Color(0xAA000000), Offset(0f, 3f), 5f))
        )
        Text(
            text, textAlign = TextAlign.Center,
            style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Black,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFDA6A), Color(0xFFE59A0C))))
        )
    }
}

// Ek inaam ka dabba: game ka coin / heera + ginti (0 se badhti), aate waqt halka sa uchhalta hai
@Composable
private fun ChestRewardTile(isCoin: Boolean, amount: Long, pop: Float) {
    val s = 1f + 0.12f * sin(pop * PI.toFloat())
    Column(
        Modifier.graphicsLayer { scaleX = s; scaleY = s }
            .width(108.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(if (isCoin) listOf(Color(0xFF7A4BE0), Color(0xFF3B1E96)) else listOf(Color(0xFF3B7BE0), Color(0xFF1B3E96))))
            .border(1.5.dp, Color(0x99FFF3C4), RoundedCornerShape(18.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(50)).background(Brush.radialGradient(listOf(Color(0x88FFE27A), Color(0x00FFE27A)))))
            if (isCoin) EvCoin(44.dp) else EvGem(40.dp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "+" + evNum(amount), color = if (isCoin) Color(0xFFFFE27A) else Color(0xFF8FEAFF), fontSize = 20.sp, fontWeight = FontWeight.Black,
            style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 4f))
        )
    }
}

// Upar se girte coins / heere (alag raftaar, ghoomte hue), aakhir mein madham
private fun DrawScope.drawRewardRain(t: Float, gemsFirst: Boolean, hasGems: Boolean) {
    val n = 30
    for (i in 0 until n) {
        val fx = ((i * 37 + 11) % 100) / 100f
        val start = -0.15f - ((i * 53) % 100) / 100f * 0.6f
        val speed = 1.1f + ((i * 29) % 10) / 12f
        val y = size.height * (start + t * speed * 1.4f)
        if (y < -40f || y > size.height + 40f) continue
        val x = size.width * fx + sin((t * 6f + i) * 1.3f) * 14f
        val r = (8f + (i % 4) * 2.5f) * density
        val a = (if (t > 0.8f) (1f - t) / 0.2f else 1f).coerceIn(0f, 1f)
        val gem = hasGems && (if (gemsFirst) i % 3 != 2 else i % 4 == 3)
        val c = Offset(x, y)
        if (gem) {
            rotate((t * 360f + i * 40f) % 360f, c) {
                val p = Path().apply { moveTo(c.x, c.y - r * 1.2f); lineTo(c.x + r, c.y - r * 0.2f); lineTo(c.x, c.y + r * 1.2f); lineTo(c.x - r, c.y - r * 0.2f); close() }
                drawPath(p, Brush.linearGradient(listOf(Color(0xFFE6FBFF), Color(0xFF55D6FF), Color(0xFF1C7FD8)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), alpha = a)
            }
        } else {
            val flip = abs(cos((t * 10f + i) * 1.1f))
            val w = r * 2f * (0.25f + 0.75f * flip)
            drawOval(Color(0xFF9A5B00), topLeft = Offset(c.x - w / 2f, c.y - r + r * 0.14f), size = Size(w, r * 2f), alpha = a)
            drawOval(
                Brush.linearGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFC62E), Color(0xFFE08A00)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)),
                topLeft = Offset(c.x - w / 2f, c.y - r), size = Size(w, r * 2f), alpha = a
            )
        }
        if (i % 5 == 0) drawSparkle(Offset(x + r, y - r), r * 0.8f * a, Color.White.copy(alpha = a))
    }
}

// Daily Tasks ki line wala dabba — "zinda": tayyar ho (Claim) to peeche dhadakti sunehri roshni, har thodi der baad hilta hai
// aur chhote taare jhilmilate hain (pata chale ke khul sakta hai), tap karo to bhi khulta hai. Khul chuka = madham.
// Baaki (abhi tayyar nahi) = halka sa upar-neeche saans leta hai.
@Composable
internal fun LiveBoxArt(art: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, ready: Boolean, done: Boolean, onClick: () -> Unit = {}) {
    val inf = rememberInfiniteTransition(label = "liveBox")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t")
    val bob by inf.animateFloat(-2f, 2f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "bob")
    // hilna: chakkar ke pehle 25% mein teen jhatke, phir aaram
    val wob = if (ready && t < 0.25f) sin(t / 0.25f * 6f * PI.toFloat()) * 9f * (1f - t / 0.25f) else 0f
    Box(
        Modifier.size(width * 1.15f, height * 1.15f)
            .then(if (ready) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (ready) {
            val pulse = 0.5f + 0.5f * sin(t * 2f * PI.toFloat())
            Box(
                Modifier.size(width * (0.95f + 0.12f * pulse)).clip(RoundedCornerShape(50))
                    .background(Brush.radialGradient(listOf(Color(0xCCFFE27A), Color(0x00FFE27A))))
            )
        }
        // Game ka apna asli (3D) dabba (ChestOpenFx wale frames)
        val kind = chestKindOf(art, false)
        Box(
            Modifier.size(width, height).graphicsLayer {
                rotationZ = wob
                translationY = if (done) 0f else (if (ready) 0f else bob * density)
                alpha = if (done) 0.55f else 1f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.9f)
            }
        ) {
            // band = pehla frame, khul chuka = aakhri (poora khula, coins / heere)
            com.voiceludo.app.ui.common.RemoteArt(
                chestFrame(kind, if (done) 9 else 0),
                Modifier.fillMaxSize(),
                androidx.compose.ui.layout.ContentScale.Fit
            )
        }
        if (ready) {
            SafeCanvas(Modifier.size(width * 1.15f, height * 1.15f)) {
                val pts = listOf(0.15f to 0.2f, 0.85f to 0.15f, 0.9f to 0.75f, 0.1f to 0.8f)
                pts.forEachIndexed { i, (fx, fy) ->
                    val ph = (t + i * 0.27f) % 1f
                    val a = sin(ph * PI.toFloat()).coerceAtLeast(0f)
                    drawSparkle(Offset(size.width * fx, size.height * fy), (3f + 5f * a) * density, Color.White.copy(alpha = a))
                }
            }
        }
        if (done) {
            Text("✔", color = Color(0xFF13B83A), fontSize = 20.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.BottomEnd),
                style = TextStyle(shadow = Shadow(Color.White, Offset(0f, 0f), 6f)))
        }
    }
}
