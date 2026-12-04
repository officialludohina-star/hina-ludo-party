package com.voiceludo.app.ui.voiceparty

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import androidx.navigation.NavController
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.key
import coil.compose.AsyncImage
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.EntryFxStore
import com.voiceludo.app.ui.common.safePop
import kotlin.math.abs
import kotlin.math.tan

// Entry Effects screen (Store shelf ke "Entry Effects" par tap se khulti hai).
// User jo effects Royal level se khol chuka hai unme se jo chahe chun sakta hai; jo chuna wahi room mein aate waqt sab ko dikhta hai.
//   Default      — apne Royal level ki patti (pehle jaisa)
//   Royal 3/4/5  — purple / hara / laal patti (Royal level se khulti hai)
//   Red Banner   — gulab wali laal animated patti (Royal 5)

private const val FX_BANNER_ASSET = "img/entry_banner_red.png"

// ---- Animated Red Banner (animated_banner.svg ka Compose version: glow, tairta banner, shine, sparkles, gulab ki patiyan) ----
private class Petal(val x0: Float, val x1: Float, val x2: Float, val scale: Float, val dur: Float, val begin: Float)

private val BannerPetals = listOf(
    Petal(180f, 194f, 173f, 0.9f, 5.5f, 0.0f), Petal(260f, 246f, 267f, 1.2f, 6.5f, 1.2f),
    Petal(340f, 354f, 333f, 1.5f, 5.0f, 2.4f), Petal(430f, 416f, 437f, 0.9f, 7.0f, 0.6f),
    Petal(520f, 534f, 513f, 1.2f, 5.8f, 3.1f), Petal(610f, 596f, 617f, 1.5f, 6.2f, 1.8f),
    Petal(700f, 714f, 693f, 0.9f, 5.2f, 4.0f), Petal(780f, 766f, 787f, 1.2f, 6.8f, 2.7f),
    Petal(230f, 244f, 223f, 1.5f, 6.0f, 4.4f), Petal(660f, 646f, 667f, 0.9f, 5.6f, 0.9f)
)

// (x, y, begin) — 4 konon wale chamakte sitare
private val BannerSparkles = listOf(
    Triple(190f, 130f, 0.0f), Triple(410f, 85f, 0.7f), Triple(600f, 140f, 1.4f), Triple(740f, 95f, 2.1f),
    Triple(95f, 150f, 2.8f), Triple(330f, 150f, 1.1f), Triple(770f, 150f, 0.3f)
)

// 0..1..0 (triangle) — phase 0..1
private fun tri(p: Float): Float = if (p < 0.5f) p * 2f else (1f - p) * 2f

private fun loopPhase(t: Float, begin: Float, dur: Float): Float {
    val x = (t - begin) % dur
    return (if (x < 0f) x + dur else x) / dur
}

@Composable
fun EntryBannerFx(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val img = remember {
        runCatching {
            context.assets.open(FX_BANNER_ASSET).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }.getOrNull()
    }
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { t = (it - start) / 1_000_000_000f }
        }
    }
    val star = remember {
        Path().apply {
            moveTo(0f, -9f); lineTo(2.2f, -2.2f); lineTo(9f, 0f); lineTo(2.2f, 2.2f)
            lineTo(0f, 9f); lineTo(-2.2f, 2.2f); lineTo(-9f, 0f); lineTo(-2.2f, -2.2f); close()
        }
    }
    val petal = remember {
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(4f, -7f, 11f, -5f, 10f, 2f)
            cubicTo(8f, 9f, 2f, 9f, 0f, 0f)
            close()
        }
    }
    val pill = remember {
        Path().apply { addRoundRect(RoundRect(38f, 106f, 790f, 222f, CornerRadius(56f, 56f))) }
    }
    Canvas(modifier.aspectRatio(830f / 290f)) {
        val s = size.width / 830f
        withTransform({ scale(s, s, Offset.Zero) }) {
            // pulsing glow (opacity 0.2 -> 0.6 -> 0.2, 3 sec)
            val glowA = 0.2f + 0.4f * tri(loopPhase(t, 0f, 3f))
            withTransform({ scale(1f, 62f / 400f, Offset(415f, 165f)) }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xE6FF2A44), Color(0x00FF2A44)), center = Offset(415f, 165f), radius = 400f
                    ),
                    radius = 400f, center = Offset(415f, 165f), alpha = glowA
                )
            }
            // floating banner (0 -> -5 -> 0, 3.6 sec)
            val f = tri(loopPhase(t, 0f, 3.6f))
            val dy = -5f * (f * f * (3f - 2f * f))
            withTransform({ translate(0f, dy) }) {
                if (img != null) drawImage(img, dstOffset = IntOffset(0, 0), dstSize = IntSize(830, 290))
                // shine sweep (4.5 sec): bar ke andar se guzarti tirchi chamak
                val p = loopPhase(t, 0f, 4.5f)
                val sx = when {
                    p < 0.15f -> -160f
                    p < 0.55f -> -160f + (p - 0.15f) / 0.4f * 1050f
                    else -> 890f
                }
                clipPath(pill) {
                    withTransform({ translate(sx, 0f) }) {
                        val k = tan(Math.toRadians(-22.0)).toFloat()
                        val shine = Path().apply {
                            moveTo(0f + 90f * k, 90f); lineTo(90f + 90f * k, 90f)
                            lineTo(90f + 240f * k, 240f); lineTo(0f + 240f * k, 240f); close()
                        }
                        drawPath(
                            shine,
                            brush = Brush.horizontalGradient(
                                listOf(Color(0x00FFFFFF), Color(0xA6FFFFFF), Color(0x00FFFFFF)),
                                startX = 240f * k, endX = 90f + 90f * k
                            )
                        )
                    }
                }
                // sparkles
                BannerSparkles.forEach { (x, y, begin) ->
                    if (t >= begin) {
                        val ph = loopPhase(t, begin, 2.4f)
                        val sc = tri(ph)
                        withTransform({ translate(x, y); rotate(90f * ph, Offset.Zero); scale(sc, sc, Offset.Zero) }) {
                            drawPath(star, Color.White)
                        }
                    }
                }
            }
            // gulab ki patiyan girti hui
            BannerPetals.forEach { pt ->
                if (t >= pt.begin) {
                    val ph = loopPhase(t, pt.begin, pt.dur)
                    val a = when {
                        ph < 0.1f -> ph / 0.1f * 0.95f
                        ph < 0.8f -> 0.95f
                        else -> (1f - ph) / 0.2f * 0.95f
                    }
                    val px: Float
                    val py: Float
                    if (ph < 0.5f) {
                        val q = ph * 2f
                        px = pt.x0 + (pt.x1 - pt.x0) * q; py = 30f + 115f * q
                    } else {
                        val q = (ph - 0.5f) * 2f
                        px = pt.x1 + (pt.x2 - pt.x1) * q; py = 145f + 125f * q
                    }
                    val rot = 360f * loopPhase(t, pt.begin, pt.dur * 0.7f)
                    withTransform({ translate(px, py); rotate(rot, Offset.Zero); scale(pt.scale, pt.scale, Offset.Zero) }) {
                        drawPath(petal, Color(0xFFD4102A), alpha = a)
                    }
                }
            }
        }
    }
}

// ---- Naye animated banners (assets/entryfx/<file>.svg + .webp thumbnail) ----
// Tap = chalta hua preview. Admin panel > Coming soon mein jin IDs ko khola (ya sab ke liye) wo diamonds se khareed kar
// lagate hain (server: soon_items.go, id = "fx_<file>"); baaki ko "Coming soon".
// w/h = SVG ka asli size, nameY = banner ke beech wale panel ka centre (oopar se hissa) — preview mein naam wahin likha aata hai.
internal class SoonFx(val file: String, val title: String, val w: Float, val h: Float, val nameY: Float) {
    val id: String get() = "fx_$file" // server (soon_items.go) wala id
}

internal val SoonFxList = listOf(
    SoonFx("green", "Fairy Leaf Banner", 1505f, 419f, 0.62f),
    SoonFx("purple", "Galaxy Gold Banner", 1520f, 414f, 0.58f),
    SoonFx("steel", "Frost Steel Banner", 1536f, 514f, 0.59f),
    SoonFx("pink", "Sweet Heart Banner", 1465f, 441f, 0.63f),
    SoonFx("blue", "Royal Sapphire Banner", 1516f, 439f, 0.565f),
    SoonFx("forest", "Enchanted Forest Banner", 1494f, 451f, 0.54f)
)

// Entry effect id ("fx_pink") -> banner (room mein aate waqt). Na mile to null.
internal fun soonFxOf(id: String): SoonFx? = if (id.startsWith("fx_")) SoonFxList.firstOrNull { it.id == id } else null

// Animated SVG (assets se) WebView mein — SVG ki apni animation (entry zoom, chamak, taare, zarre) chalti hai.
// path = assets ke andar ka raasta, jaise "entryfx/green.svg" ya "profilecard/starry.svg"
//
// FIX (banner/card/gaadi khali dikhti thi): Compose ka AndroidView WebView ko WRAP_CONTENT layoutParams deta hai.
// WRAP_CONTENT par Android WebView page ki unchai 0 maan leta hai (forceZeroLayoutHeight) -> "100vh" = 0 -> <img> ki
// unchai 0 -> kuch nazar nahi aata. Ab: layoutParams MATCH_PARENT + img ka size seedha dp (CSS px) mein diya jata hai,
// is liye vh/% par bharosa hi nahi.
@Composable
internal fun AssetSvgAnim(path: String, modifier: Modifier, cover: Boolean = false, once: Boolean = false) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val wCss = if (constraints.hasBoundedWidth) "${maxWidth.value}px" else "100%"
        val hCss = if (constraints.hasBoundedHeight) "${maxHeight.value}px" else "100%"
        val fit = if (cover) "cover" else "contain"
        val head = "<!DOCTYPE html><html><head>" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">" +
            "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden}" +
            "img{display:block;width:$wCss;height:$hCss;object-fit:$fit}" +
            "#s{width:$wCss;height:$hCss}#s svg{display:block;width:100%;height:100%}</style></head>"
        val ctxForAsset = androidx.compose.ui.platform.LocalContext.current
        // once = true (room mein gaadi): SVG ka lamba (1 sec+) chakkar sirf EK baar chale aur aakhri haalat par ruk jaye —
        // pehle 6 sec ke baad dobara shuru ho jata tha (gaadi thori si dobara aa kar chali jati thi).
        val onceSvg = remember(path, once) { if (once) svgPlayOnce(ctxForAsset, path, cover) else null }
        val html = if (onceSvg != null) "$head<body><div id=\"s\">$onceSvg</div></body></html>"
        else "$head<body><img src=\"$path\"></body></html>"
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                android.webkit.WebView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = android.view.View.OVER_SCROLL_NEVER
                    isClickable = false
                    isFocusable = false
                    isLongClickable = false
                    setOnLongClickListener { true }
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = true // file:///android_asset ki SVG (targetSdk 30+ par default false)
                    settings.loadWithOverviewMode = false
                    settings.useWideViewPort = false
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
                }
            },
            onRelease = { it.destroy() }
        )
    }
}

// SVG asset ko "ek baar" wala bana do: jin animations ka dur >= 1 sec aur repeatCount="indefinite" hai unhein
// repeatCount="1" fill="freeze" (aakhri frame par ruk jao). Chhoti jhatke wali (0.16s vibration) waisi hi chalti rahein.
internal fun svgPlayOnce(ctx: android.content.Context, path: String, cover: Boolean): String? = try {
    var svg = ctx.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }
    svg = Regex("""dur="([0-9.]+)(ms|s)"(\s+)repeatCount="indefinite"""").replace(svg) { m ->
        val v = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val sec = if (m.groupValues[2] == "ms") v / 1000.0 else v
        if (sec >= 1.0) "dur=\"${m.groupValues[1]}${m.groupValues[2]}\"${m.groupValues[3]}repeatCount=\"1\" fill=\"freeze\"" else m.value
    }
    // XML header hatao aur <svg> ko dabbe ke hisaab se phailao (contain / cover)
    svg = svg.replace(Regex("""<\?xml[^>]*\?>"""), "")
    val par = if (cover) "xMidYMid slice" else "xMidYMid meet"
    svg = Regex("""<svg\b[^>]*>""").find(svg)?.let { m ->
        var tag = m.value.replace(Regex("""\s(width|height|preserveAspectRatio)="[^"]*""""), "")
        tag = tag.removeSuffix(">") + " width=\"100%\" height=\"100%\" preserveAspectRatio=\"$par\">"
        svg.replaceRange(m.range, tag)
    } ?: svg
    svg
} catch (_: Exception) { null }

// Tap par: poori screen par banner chalta hua, beech mein user ka naam (jaise room mein aate waqt dikhega)
@Composable
private fun SoonFxPreview(fx: SoonFx, onDismiss: () -> Unit) {
    var replay by remember { mutableStateOf(0) }
    val name = BackendClient.myName.ifBlank { "Your Name" }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xE6120C22)).clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(fx.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(4.dp))
                // Khareedo / Lagao (diamonds) — ya "Coming soon"
                SoonItemButton(
                    fx.id, fx.title, inUse = EntryFxStore.active == fx.id,
                    onUse = { BackendClient.soonUse(fx.id) }
                )
                Spacer(Modifier.height(26.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(fx.w / fx.h)) {
                    key(replay) { AssetSvgAnim("entryfx/${fx.file}.svg", Modifier.fillMaxSize()) }
                    // Naam: banner ke panel ke beech (room mein entry ke waqt yahin aayega)
                    Text(
                        "$name  entered the room",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 6f)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = maxWidth * 0.14f)
                            .align(Alignment.TopCenter).padding(top = maxHeight * fx.nameY - 12.dp)
                    )
                }
                Spacer(Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C))))
                            .clickable { replay++ }.padding(horizontal = 22.dp, vertical = 9.dp)
                    ) { Text("\u21BB Replay", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55FFFFFF))
                            .clickable { onDismiss() }.padding(horizontal = 22.dp, vertical = 9.dp)
                    ) { Text("Close", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

// ---- Screen ----

private class FxCard(val id: String, val title: String, val sub: String, val need: Int)

private val FxCards = listOf(
    FxCard("royal3", "Royal 3 Entry", "Purple entry strip", 3),
    FxCard("royal4", "Royal 4 Entry", "Green entry strip", 4),
    FxCard("royal5", "Royal 5 Entry", "Red entry strip", 5),
    FxCard(EntryFxStore.BANNER_RED, "Red Rose Banner", "Animated rose banner", 5)
)

@Composable
fun EntryEffectsScreen(navController: NavController) {
    val context = LocalContext.current
    BackHandler { navController.safePop() }
    LaunchedEffect(Unit) { BackendClient.entryFxGet() }
    SoonShopEffects() // naye banners ka hal (khareeda / qeemat) + khareedne ka jawab

    var previewFx by remember { mutableStateOf<SoonFx?>(null) }
    previewFx?.let { fx -> SoonFxPreview(fx) { previewFx = null } }

    val active = EntryFxStore.active
    val royal = EntryFxStore.royal
    // Asli entry patti ka dikhawa: apni DP + naam (room mein bilkul aisa hi dikhta hai)
    val me = PartyJoinBanner(
        name = BackendClient.myName.ifBlank { "Your Name" }, avatar = BackendClient.myAvatar, role = "", seq = 0L,
        royal = royal, gameId = BackendClient.gameId
    )
    fun owned(c: FxCard): Boolean = EntryFxStore.list.firstOrNull { it.id == c.id }?.owned ?: (royal >= c.need)

    Column(Modifier.fillMaxSize().background(Color(0xFF177656)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable { navController.safePop() }, contentAlignment = Alignment.Center) {
                Text("\u2039", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Text(
                "Entry Effects", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center
            )
            Spacer(Modifier.size(44.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Default
            FxFrame(selected = active.isBlank(), locked = false) {
                Column(Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 14.dp)) {
                    Text("Default", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("Your Royal level's own entry strip", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                }
                FxAction(
                    Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                    selected = active.isBlank(), locked = false, needText = ""
                ) { BackendClient.entryFxUse("") }
            }
            FxCards.forEach { c ->
                val ok = owned(c)
                FxFrame(selected = active == c.id, locked = !ok) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        // Wahi asli patti jo room mein entry par chalti hai (Royal 3/4/5 = APK ki SVGA, Red Rose = gulab wala banner)
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).alpha(if (ok) 1f else 0.85f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (c.id == EntryFxStore.BANNER_RED) BannerEnterPanel(me, "")
                            else RoyalEnterPanel(me.copy(royal = c.need), c.need, "", preview = true)
                        }
                        Text(c.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Text(c.sub, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    FxAction(
                        Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp),
                        selected = active == c.id, locked = !ok, needText = "Royal " + c.need
                    ) {
                        if (ok) BackendClient.entryFxUse(c.id)
                        else Toast.makeText(context, "Royal " + c.need + " required", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            // ---- Coming soon (tap = preview) ----
            Text(
                SoonGate.label(), color = Color(0xFFFFD54A), fontSize = 17.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                if (SoonGate.open()) "Tap a banner to preview. Buy with diamonds and use it forever." else "Tap a banner to see it in action",
                color = Color(0xCCFFFFFF), fontSize = 12.sp
            )
            SoonFxList.forEach { fx ->
                val fxInUse = active == fx.id
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33000000))
                        .border(if (fxInUse) 2.dp else 1.dp, if (fxInUse) Color(0xFFFFD54A) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                        .clickable { previewFx = fx }
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        AsyncImage(
                            model = "file:///android_asset/entryfx/${fx.file}.webp", contentDescription = fx.title,
                            modifier = Modifier.fillMaxWidth().aspectRatio(fx.w / fx.h)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(fx.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Text("Tap to preview", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    SoonItemButton(
                        fx.id, fx.title, inUse = fxInUse,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp),
                        onUse = { BackendClient.soonUse(fx.id) }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FxFrame(selected: Boolean, locked: Boolean, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Color(0x33000000))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color(0xFFFFD54A) else Color(0x33FFFFFF), RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
private fun FxAction(modifier: Modifier, selected: Boolean, locked: Boolean, needText: String, onClick: () -> Unit) {
    val label = when {
        selected -> "In use"
        locked -> needText
        else -> "Use"
    }
    val bg = when {
        selected -> Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB300)))
        locked -> Brush.verticalGradient(listOf(Color(0xFF7A7A7A), Color(0xFF555555)))
        else -> Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C)))
    }
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(bg)
            .clickable(enabled = !selected) { onClick() }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            (if (locked) "\uD83D\uDD12 " else "") + label, color = if (selected) Color(0xFF5A3A00) else Color.White,
            fontSize = 13.sp, fontWeight = FontWeight.Black
        )
    }
}
