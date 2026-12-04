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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Level Reward ko asli feel: game ki apni level tasveerein (res/drawable-nodpi/icon_level_*.webp — 1-9, 10-19 ... 90+).
//   - LevelTierStrip: saari level shields ki seedhi (1-9 ... 90+). Jo mil chuki roshan, apni wali bari + dhadakti roshni + "YOU",
//     aage wali madham + taala. Khulte hi apni shield par scroll.
//   - LevelRewardPopup: Collect par "LEVEL UP" screen — stage roshan, game ki level shield ghoom kar (3D) aati hai, safed chamak,
//     roshni ki lehar, ghoomti kirnein, coins / heeron ki baarish, neeche inaam ka card (0 se ginti).
// ============================================================================

private data class LvTier(val from: Long, val to: Long, val label: String)

private val LV_TIERS = listOf(
    LvTier(1, 9, "1-9"), LvTier(10, 19, "10-19"), LvTier(20, 29, "20-29"), LvTier(30, 39, "30-39"),
    LvTier(40, 49, "40-49"), LvTier(50, 59, "50-59"), LvTier(60, 69, "60-69"), LvTier(70, 89, "70-89"), LvTier(90, 100, "90+")
)

@Composable
internal fun LevelTierStrip(level: Long) {
    val cur = LV_TIERS.indexOfLast { level >= it.from }.coerceAtLeast(0)
    val list = rememberLazyListState()
    LaunchedEffect(cur) { list.animateScrollToItem((cur - 1).coerceAtLeast(0)) }
    val inf = rememberInfiniteTransition(label = "tier")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "p")
    val shine by inf.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "s")
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).shadow(5.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF123F35), Color(0xFF0A2A23))))
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFE9A6), Color(0x66B8860B))), RoundedCornerShape(16.dp))
            .drawWithContent {
                drawContent()
                val x = size.width * shine
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x22FFFFFF), Color.Transparent),
                    start = Offset(x - 80f, 0f), end = Offset(x + 80f, size.height)))
            }
            .padding(vertical = 10.dp)
    ) {
        Text("LEVEL BADGES", color = Color(0xFFFFE27A), fontSize = 12.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp), style = TextStyle(letterSpacing = 1.5.sp))
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LV_TIERS.size) { i ->
                val t = LV_TIERS[i]
                val reached = level >= t.from
                val mine = i == cur
                Column(Modifier.width(66.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(64.dp, 56.dp), contentAlignment = Alignment.Center) {
                        if (mine) Box(
                            Modifier.size((52 + 10 * pulse).dp).clip(RoundedCornerShape(50))
                                .background(Brush.radialGradient(listOf(Color(0xBBFFE27A), Color(0x00FFE27A))))
                        )
                        Image(
                            painterResource(levelIconRes(t.from)), "Level ${t.label}",
                            Modifier.height(if (mine) 50.dp else 40.dp).alpha(if (reached) 1f else 0.38f)
                                .graphicsLayer { if (mine) { val s = 1f + 0.06f * pulse; scaleX = s; scaleY = s } },
                            contentScale = ContentScale.Fit
                        )
                        if (!reached) Image(painterResource(R.drawable.seat_lock_yellow), null, Modifier.size(16.dp).align(Alignment.BottomEnd))
                    }
                    Text(
                        if (mine) "YOU" else t.label,
                        color = if (mine) Color(0xFFFFE27A) else if (reached) Color(0xFFD6F5EA) else Color(0x80D6F5EA),
                        fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1
                    )
                }
            }
        }
    }
}

// Level row ke liye chamakti kinari: tayyar (Collect) row par sunehri roshni dhadakti hai
@Composable
internal fun levelReadyGlow(): Float {
    val inf = rememberInfiniteTransition(label = "rowGlow")
    val g by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")
    return g
}

@Composable
internal fun LevelRewardPopup(level: Long, heading: String, c: Long, d: Long, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val enter = remember { Animatable(0f) }
    val spinY = remember { Animatable(540f) }
    val flash = remember { Animatable(0f) }
    val shock = remember { Animatable(0f) }
    val stage = remember { Animatable(0f) }
    val rain = remember { Animatable(0f) }
    val cardIn = remember { Animatable(0f) }
    val count = remember { Animatable(0f) }
    val ready = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        launch { stage.animateTo(1f, tween(700)) }
        launch { enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f)) }
        spinY.animateTo(0f, tween(1100, easing = FastOutSlowInEasing))
        com.voiceludo.app.audio.SoundManager.playClick()
        launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(600)) }
        launch { shock.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch { rain.animateTo(1f, tween(2600, easing = LinearEasing)) }
        delay(250)
        launch { cardIn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
        delay(200)
        count.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        ready.value = true
    }
    val inf = rememberInfiniteTransition(label = "lvUp")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val float by inf.animateFloat(-5f, 5f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "float")
    val shine by inf.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "shine")

    Box(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF2A1758), Color(0xFF120A2C), Color(0xF5000000))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    ) {
        StageFx(
            remember { StageFxStyle(Color(0xFFFFD54A), Color(0xFFFFF1B0), rays = true, pedestal = true, vignette = true, particles = 34, cx = 0.5f, cy = 0.33f) },
            Modifier.fillMaxSize().alpha(stage.value)
        )
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            LvUpTitle("LEVEL UP!", Modifier.graphicsLayer { val s = 0.6f + 0.4f * enter.value; scaleX = s; scaleY = s; alpha = enter.value.coerceIn(0f, 1f) })
            Box(Modifier.size(330.dp, 270.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(330.dp).alpha(stage.value).graphicsLayer { rotationZ = spin }) {
                    val cx = size.width / 2f; val cy = size.height / 2f; val r = size.minDimension / 2f
                    for (i in 0 until 16) {
                        val a0 = (i * 2.0 * PI / 16).toFloat(); val a1 = a0 + (PI / 16 * 0.8).toFloat()
                        drawPath(Path().apply {
                            moveTo(cx, cy); lineTo(cx + r * cos(a0), cy + r * sin(a0)); lineTo(cx + r * cos(a1), cy + r * sin(a1)); close()
                        }, Brush.radialGradient(listOf(Color(0xAAFFE27A), Color(0x00FFE27A)), center = Offset(cx, cy), radius = r))
                    }
                }
                Box(
                    Modifier.size((180 + 24 * pulse).dp).clip(RoundedCornerShape(50))
                        .background(Brush.radialGradient(listOf(Color(0xAAFFD54A), Color(0x00FFD54A))))
                )
                // game ki level shield: 3D ghoom kar aati hai, phir halka tairti hai
                Box(Modifier.graphicsLayer {
                    rotationY = spinY.value
                    cameraDistance = 16f * density.density
                    val s = 0.3f + 0.7f * enter.value
                    scaleX = s; scaleY = s
                    translationY = float * density.density
                }) { LevelBadge(level.coerceAtLeast(1L), 150.dp) }
                if (shock.value > 0f && shock.value < 1f) {
                    Canvas(Modifier.size(330.dp, 270.dp)) {
                        val p = shock.value
                        val r = size.maxDimension * (0.15f + p * 0.9f)
                        drawCircle(Color(0xFFFFF3B0).copy(alpha = 0.8f * (1f - p)), r, center, style = Stroke((10f * (1f - p) + 2f).dp.toPx()))
                    }
                }
            }
            Column(
                Modifier
                    .graphicsLayer {
                        translationY = (1f - cardIn.value) * 240.dp.toPx()
                        alpha = cardIn.value.coerceIn(0f, 1f)
                    }
                    .padding(horizontal = 26.dp)
                    .shadow(16.dp, RoundedCornerShape(26.dp), ambientColor = Color(0xFFFFB300), spotColor = Color(0xFFFFB300))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF5A3FC0), Color(0xFF2A1670), Color(0xFF1A0D4A))))
                    .border(2.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFC62E), Color(0xFFB8780A))), RoundedCornerShape(26.dp))
                    .drawWithContent {
                        drawContent()
                        val x = size.width * shine
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x40FFFFFF), Color.Transparent),
                            start = Offset(x - 90f, 0f), end = Offset(x + 90f, size.height)))
                    }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(heading, color = Color(0xFFFFE27A), fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 4f)))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (c > 0L) LvRewardTile(true, (c * count.value).toLong(), count.value)
                    if (d > 0L) LvRewardTile(false, (d * count.value).toLong(), count.value)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Tap anywhere to collect", color = Color.White.copy(alpha = if (ready.value) 0.45f + 0.5f * pulse else 0f),
                fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        if (rain.value > 0f && rain.value < 1f) LevelRain(rain.value, d > 0L && c <= d, d > 0L)
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
    }
}

@Composable
private fun LevelRain(t: Float, gemsFirst: Boolean, hasGems: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        for (i in 0 until 26) {
            val fx = ((i * 41 + 7) % 100) / 100f
            val start = -0.15f - ((i * 59) % 100) / 100f * 0.6f
            val speed = 1.1f + ((i * 31) % 10) / 12f
            val y = size.height * (start + t * speed * 1.4f)
            if (y < -40f || y > size.height + 40f) continue
            val x = size.width * fx + sin((t * 6f + i) * 1.3f) * 14f
            val r = (8f + (i % 4) * 2.5f) * density
            val a = (if (t > 0.8f) (1f - t) / 0.2f else 1f).coerceIn(0f, 1f)
            val gem = hasGems && (if (gemsFirst) i % 3 != 2 else i % 4 == 3)
            if (gem) {
                val p = Path().apply { moveTo(x, y - r * 1.2f); lineTo(x + r, y - r * 0.2f); lineTo(x, y + r * 1.2f); lineTo(x - r, y - r * 0.2f); close() }
                drawPath(p, Brush.linearGradient(listOf(Color(0xFFE6FBFF), Color(0xFF55D6FF), Color(0xFF1C7FD8)), start = Offset(x - r, y - r), end = Offset(x + r, y + r)), alpha = a)
            } else {
                val flip = kotlin.math.abs(cos((t * 10f + i) * 1.1f))
                val w = r * 2f * (0.25f + 0.75f * flip)
                drawOval(Color(0xFF9A5B00), topLeft = Offset(x - w / 2f, y - r + r * 0.14f), size = androidx.compose.ui.geometry.Size(w, r * 2f), alpha = a)
                drawOval(
                    Brush.linearGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFC62E), Color(0xFFE08A00)), start = Offset(x - r, y - r), end = Offset(x + r, y + r)),
                    topLeft = Offset(x - w / 2f, y - r), size = androidx.compose.ui.geometry.Size(w, r * 2f), alpha = a
                )
            }
        }
    }
}

@Composable
private fun LvUpTitle(text: String, modifier: Modifier = Modifier) {
    val strokePx = with(LocalDensity.current) { 3.5.dp.toPx() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF4A2200),
            style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round), shadow = Shadow(Color(0xAA000000), Offset(0f, 4f), 6f)))
        Text(text,
            style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFDA6A), Color(0xFFE59A0C)))))
    }
}

@Composable
private fun LvRewardTile(isCoin: Boolean, amount: Long, pop: Float) {
    val s = 1f + 0.12f * sin(pop * PI.toFloat())
    Column(
        Modifier.graphicsLayer { scaleX = s; scaleY = s }
            .width(108.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(if (isCoin) listOf(Color(0xFF7A4BE0), Color(0xFF3B1E96)) else listOf(Color(0xFF3B7BE0), Color(0xFF1B3E96))))
            .border(1.5.dp, Color(0x99FFF3C4), RoundedCornerShape(18.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isCoin) EvCoin(44.dp) else EvGem(40.dp)
        Spacer(Modifier.height(4.dp))
        Text("+" + evNum(amount), color = if (isCoin) Color(0xFFFFE27A) else Color(0xFF8FEAFF), fontSize = 20.sp, fontWeight = FontWeight.Black,
            style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 4f)))
    }
}
