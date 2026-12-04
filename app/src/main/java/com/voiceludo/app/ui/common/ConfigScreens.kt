package com.voiceludo.app.ui.common
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.ButtonCfg
import com.voiceludo.app.net.ConfigAssetCache
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.ScreenElCfg

// Admin panel se control hone wali cheezein: animations, SVG/image dikhana,
// tap-actions, naye pages (vp_page/<id>), game start/over screen ke layers,
// naye buttons aur gifts ki list.

// ---------------- Animations ----------------

// pulse / bounce / shake / glow / spin / float / fade / swing  (none = kuch nahi)
@Composable
fun Modifier.cfgAnimation(kind: String): Modifier {
    if (kind == "none" || kind.isBlank()) return this
    val t = rememberInfiniteTransition(label = "cfgAnim")
    return when (kind) {
        "pulse" -> {
            val v by t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "pulse")
            this.graphicsLayer { scaleX = v; scaleY = v }
        }
        "bounce" -> {
            val v by t.animateFloat(0f, -10f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "bounce")
            this.graphicsLayer { translationY = v * density }
        }
        "shake" -> {
            val v by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(120), RepeatMode.Reverse), label = "shake")
            this.graphicsLayer { rotationZ = v }
        }
        "glow" -> {
            val v by t.animateFloat(0.65f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "glow")
            this.graphicsLayer { alpha = v }
        }
        "spin" -> {
            val v by t.animateFloat(0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "spin")
            this.graphicsLayer { rotationZ = v }
        }
        "float" -> {
            val v by t.animateFloat(0f, -6f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "float")
            this.graphicsLayer { translationY = v * density }
        }
        "fade" -> {
            val v by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "fade")
            this.graphicsLayer { alpha = v }
        }
        "swing" -> {
            val v by t.animateFloat(-15f, 15f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "swing")
            this.graphicsLayer { rotationZ = v }
        }
        else -> this
    }
}

// Admin panel ke kisi bhi "element" par lagao (game board ke profile / dice / upar ke icons):
// panel ke mutabiq offset (dp), size %, dikhna/chhupna aur animation. Default (0, 0, 100) par
// kuch nahi badalta, yani panel mein kuch na chhedo to game bilkul pehle jaisa rehta hai.
@Composable
fun Modifier.cfgElement(key: String): Modifier {
    val e = AppConfigStore.element(key)
    return this
        .offset(x = e.x.dp, y = e.y.dp)
        .graphicsLayer(
            scaleX = e.size / 100f,
            scaleY = e.size / 100f,
            alpha = if (e.visible) 1f else 0f
        )
        .cfgAnimation(e.animation)
}

// Game BOARD ke liye: cfgElement jaisa hi (offset / size % / dikhna-chhupna panel se), lekin
// panel ki koi bhi ANIMATION (pulse / shake / bounce / float / spin / swing / fade / glow) board par
// kabhi nahi lagti. Board token move ya dice roll ke dauran bilkul stable rehna chahiye — zara si
// bhi hilna, shake ya zoom nahi. (Size/jagah ek fixed setting hai, wo chalti rehti hai.)
@Composable
fun Modifier.cfgElementStatic(key: String): Modifier {
    val e = AppConfigStore.element(key)
    return this
        .offset(x = e.x.dp, y = e.y.dp)
        .graphicsLayer(
            scaleX = e.size / 100f,
            scaleY = e.size / 100f,
            alpha = if (e.visible) 1f else 0f
        )
}

// Agar screen par panel ka koi dikhta hua item "Peeche jao" (back) action wala hai to
// app ka apna default close (X) button nahi dikhana chahiye — warna dono nazar aate hain.
fun screenHasBackItem(screenId: String): Boolean =
    AppConfigStore.screen(screenId)?.elements?.any { it.visible && it.action == "back" } == true

// Game start (matching) screen: 2 Player = "matching", 4 Player = "matching4" (apne items alag).
// Wallpaper: 4 Player ki apni na ho to 2 Player wali chalti hai; items kabhi share nahi hote
// (warna 2 Player ke VS / avatar 4 Player par overlap ho jate hain).
fun matchingBgId(players: Int): String {
    if (players != 4) return "matching"
    val s = AppConfigStore.screen("matching4")
    return if (s != null && (s.bgImage.isNotBlank() || s.bgColor.isNotBlank())) "matching4" else "matching"
}

fun parseConfigColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

// ---------------- Image / GIF / SVG ----------------

// Apni uploaded SVG (…/a/<id>.svg) WebView mein chalti hai, taake SVG ke andar ki
// apni animation (SMIL/CSS) bhi chale. Baaki sab (png/jpg/gif/webp, bahari svg)
// Coil se dikhte hain.
@Composable
fun RemoteArt(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    contentDescription: String? = null,
    onAspect: ((Float) -> Unit)? = null   // image ki asli chaurai/unchai (sirf png/jpg/gif/webp) — light ko image par fit karne ke liye
) {
    if (url.startsWith(HTTP_BASE) && url.contains("/a/") && url.endsWith(".svga")) {
        SvgaArt(url, modifier, cover = contentScale == ContentScale.Crop)
    } else if (url.startsWith(HTTP_BASE) && url.contains("/a/") && url.endsWith(".svg")) {
        SvgWebArt(url, modifier, cover = contentScale == ContentScale.Crop)
    } else {
        // Image bade size mein decode hoti hai (1024 tak) — panel se Size % bada karne par (graphicsLayer scale) blur / dhundhli na ho.
        val ctx = LocalContext.current
        val req = remember(url) {
            coil.request.ImageRequest.Builder(ctx).data(url).size(coil.size.Size(1024, 1024)).build()
        }
        AsyncImage(
            model = req,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            onSuccess = onAspect?.let { cb ->
                { st: coil.compose.AsyncImagePainter.State.Success ->
                    val sz = st.painter.intrinsicSize
                    if (sz.width > 0f && sz.height > 0f) cb(sz.width / sz.height)
                }
            }
        )
    }
}

// .svga (YY SVGA animation) — SVGAPlayer-Android se, loop mein chalti hai.
@Composable
private fun SvgaArt(url: String, modifier: Modifier, cover: Boolean) {
    val holder = remember { arrayOfNulls<com.opensource.svgaplayer.SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(url) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                com.opensource.svgaplayer.SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0 // 0 = hamesha chalti rahe
                    clearsAfterStop = false
                    scaleType = if (cover) android.widget.ImageView.ScaleType.CENTER_CROP
                    else android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    val cachedEntity = ConfigAssetCache.svgaEntity(url)
                    if (cachedEntity != null) {
                        self.setVideoItem(cachedEntity)
                        self.startAnimation()
                    } else runCatching {
                        val cb = object : com.opensource.svgaplayer.SVGAParser.ParseCompletion {
                            override fun onComplete(videoItem: com.opensource.svgaplayer.SVGAVideoEntity) {
                                ConfigAssetCache.putSvga(url, videoItem)
                                self.setVideoItem(videoItem)
                                self.startAnimation()
                            }

                            override fun onError() {}
                        }
                        val localName = com.voiceludo.app.net.BundledAssets.nameOf(url)
                        if (localName != null) {
                            // APK ke andar wali copy — server ka intezar nahi
                            com.opensource.svgaplayer.SVGAParser(ctx).decodeFromAssets("admin/$localName", cb)
                        } else {
                            com.opensource.svgaplayer.SVGAParser(ctx).decodeFromURL(java.net.URL(url), cb)
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun SvgWebArt(url: String, modifier: Modifier, cover: Boolean) {
    // Pehle se download hui SVG (data URI) mil jaye to foran dikhti hai
    val srcUrl = ConfigAssetCache.svgDataUri(url) ?: url
    // Static (bina animation wali) SVG: har icon ke liye alag WebView banana bahut dheema tha —
    // ab seedha Coil se (memory cache mein, pehle frame par hi) dikhti hai. Animated SVG neeche WebView mein chalti hai.
    val raw = if (srcUrl != url && !ConfigAssetCache.svgIsAnimated(url)) ConfigAssetCache.svgRaw(url) else null
    if (raw != null) {
        val ctx = LocalContext.current
        val req = remember(url, raw.size) {
            coil.request.ImageRequest.Builder(ctx)
                .data(java.nio.ByteBuffer.wrap(raw))
                .memoryCacheKey("svg:$url:${raw.size}")
                .size(coil.size.Size(1024, 1024))
                .build()
        }
        AsyncImage(
            model = req,
            contentDescription = null,
            modifier = modifier,
            contentScale = if (cover) ContentScale.Crop else ContentScale.Fit
        )
        return
    }
    val holder = remember { arrayOfNulls<WebView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.destroy()
            holder[0] = null
        }
    }
    key(srcUrl) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                WebView(ctx).apply {
                    holder[0] = this
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    isClickable = false
                    isFocusable = false
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    val fit = if (cover) "cover" else "contain"
                    loadDataWithBaseURL(
                        "$HTTP_BASE/",
                        "<html><body style=\"margin:0;background:transparent;overflow:hidden\">" +
                            "<img src=\"$srcUrl\" style=\"width:100vw;height:100vh;object-fit:$fit\"></body></html>",
                        "text/html",
                        "utf-8",
                        null
                    )
                }
            }
        )
    }
}

// ---------------- Tap actions ----------------

fun runConfigAction(
    action: String,
    navController: NavController,
    context: Context,
    onOpenSettings: () -> Unit = {},
    onOpenGifts: () -> Unit = {}
) {
    when {
        action == "back" -> navController.safePop()
        action == "openSettings" -> onOpenSettings()
        action == "openGifts" -> onOpenGifts()
        action == "openShop" -> navController.safeNavigate("vp_shop") { launchSingleTop = true }
        action == "openProfile" -> navController.safeNavigate("vp_profile_edit") { launchSingleTop = true }
        action == "openModeSelect" -> navController.safeNavigate("ludo_mode_select") { launchSingleTop = true }
        action == "openTeam" || action == "startMode:team" -> navController.safeNavigate("team_mode_select") { launchSingleTop = true }
        action == "openHome" -> navController.safeNavigate("vp_home") { launchSingleTop = true }
        action == "openParty" -> navController.safeNavigate("vp_party") { launchSingleTop = true }
        action == "openEvents" -> navController.safeNavigate("vp_events") { launchSingleTop = true }
        action.startsWith("openPage:") -> {
            val id = action.removePrefix("openPage:")
            navController.safeNavigate("vp_page/$id") { launchSingleTop = true }
        }
        // Room / Add friend: admin panel se "Tap par kaam" mein chune ja sakte hain
        action == "openSearch" -> navController.safeNavigate("vp_search") { launchSingleTop = true }
        action == "addOwnerFriend" -> {
            val owner = com.voiceludo.app.ui.voiceparty.PartyStore.state?.ownerGameId ?: 0L
            if (owner != 0L) {
                com.voiceludo.app.net.BackendClient.sendFriendRequest(owner)
                Toast.makeText(context, "Friend request bhej di", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Room owner not found", Toast.LENGTH_SHORT).show()
            }
        }
        action.startsWith("startMode:") -> navController.safeNavigate("ludo_mode_select")
        action.startsWith("url:https://") -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(action.removePrefix("url:")))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

// ---------------- Pages / game start / game over ----------------

// Page ka background (rang + image/GIF/SVG). Page panel mein na bana ho to kuch nahi
// dikhta (app ki apni default screen chalti hai).
@Composable
fun ConfigScreenBackground(screenId: String) {
    val sc = AppConfigStore.screen(screenId) ?: return
    // bgColor khali ho to rang nahi lagta — neeche ki app ki apni default background dikhti rehti hai.
    val base = if (sc.bgColor.isNotBlank()) {
        Modifier.fillMaxSize().background(parseConfigColor(sc.bgColor, Color(0xFF0B2A22)))
    } else {
        Modifier.fillMaxSize()
    }
    Box(modifier = base) {
        if (sc.bgImage.isNotBlank()) {
            RemoteArt(sc.bgImage, Modifier.fillMaxSize(), ContentScale.Crop)
        }
    }
}

// Page ke items: X/Y screen ke percent (item ka center), W/H dp, rotation, opacity,
// animation aur tap-action — sab panel ke preview jaisa.
@Composable
fun ConfigScreenElements(
    screenId: String,
    navController: NavController,
    layer: String? = null,
    // null = sab items; true = sirf "Peeche jao" (back) wale; false = unke bina
    backAction: Boolean? = null
) {
    val sc = AppConfigStore.screen(screenId) ?: return
    val context = LocalContext.current
    var showGifts by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        sc.elements.filter {
            it.visible && (layer == null || it.layer == layer) &&
                (backAction == null || (it.action == "back") == backAction)
        }.forEach { e ->
            key(e.id) {
                val w = e.w.dp
                val h = e.h.dp
                val tap: Modifier = if (e.action.isNotBlank()) {
                    Modifier.clickable {
                        runConfigAction(e.action, navController, context, onOpenGifts = { showGifts = true })
                    }
                } else {
                    Modifier
                }
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * (e.x / 100f) - w / 2, y = maxHeight * (e.y / 100f) - h / 2)
                        .size(w, h)
                        .graphicsLayer(rotationZ = e.rotation.toFloat(), alpha = e.opacity / 100f)
                        .cfgAnimation(e.animation)
                        .then(tap),
                    contentAlignment = Alignment.Center
                ) {
                    ScreenItemContent(e)
                }
            }
        }
    }
    if (showGifts) GiftsDialog(onDismiss = { showGifts = false })
}

@Composable
private fun ScreenItemContent(e: ScreenElCfg) {
    when (e.type) {
        "text" -> Text(
            e.text,
            color = parseConfigColor(e.color, Color.White),
            fontSize = e.fontSize.coerceAtLeast(8).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        "button" -> {
            if (e.src.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFF7B733), Color(0xFFC46B1A)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        e.text,
                        color = parseConfigColor(e.color, Color.White),
                        fontSize = e.fontSize.coerceAtLeast(8).sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Box(contentAlignment = Alignment.Center) {
                    RemoteArt(e.src, Modifier.fillMaxSize())
                    if (e.text.isNotBlank()) {
                        Text(
                            e.text,
                            color = parseConfigColor(e.color, Color.White),
                            fontSize = e.fontSize.coerceAtLeast(8).sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        else -> if (e.src.isNotBlank()) RemoteArt(e.src, Modifier.fillMaxSize())
    }
}

// Naya page (route: vp_page/<id>) — kisi bhi icon ke "Page kholo" action se khulta hai.
@Composable
fun ConfigPageScreen(navController: NavController, pageId: String) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B2A22))) {
        ConfigScreenBackground(pageId)
        ConfigScreenElements(pageId, navController)
        if (AppConfigStore.screen(pageId) == null) {
            Text(
                "This page is not available yet",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

// ---------------- Panel ke naye buttons (home screen par) ----------------

// X/Y screen ki width/height ka percent hain, size dp mein — bilkul panel ke preview jaisa.
@Composable
fun ConfigButtonsOverlay(
    navController: NavController,
    onOpenSettings: () -> Unit,
    onOpenGifts: () -> Unit,
    layer: String = "front"
) {
    val buttons: List<ButtonCfg> = AppConfigStore.config.buttons.filter { it.visible && it.layer == layer }
    if (buttons.isEmpty()) return
    val context = LocalContext.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        buttons.forEach { b ->
            val size = b.size.dp
            Box(
                modifier = Modifier
                    .offset(
                        x = maxWidth * (b.x / 100f) - size / 2,
                        y = maxHeight * (b.y / 100f) - size / 2
                    )
                    .size(size)
                    .cfgAnimation(b.animation)
                    // Action khali ho to tap nahi pakadte — neeche ka card/button (jaise Team card) khud chalta hai
                    .then(
                        if (b.action.isNotBlank()) Modifier.clickable {
                            runConfigAction(b.action, navController, context, onOpenSettings, onOpenGifts)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (b.image.isNotBlank()) {
                    RemoteArt(b.image, Modifier.fillMaxSize(), contentDescription = b.label)
                } else {
                    Text(
                        b.label,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = (if (b.fontSize > 0) b.fontSize else 12).sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

// ---------------- Gifts ----------------

// Panel ke Gifts tab ki list. (Gift bhejna agla step hai — abhi sirf dikhte hain.)
@Composable
fun GiftsDialog(onDismiss: () -> Unit) {
    val gifts = AppConfigStore.config.gifts.filter { it.enabled }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Gifts") },
        text = {
            if (gifts.isEmpty()) {
                Text("No gifts available yet.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(gifts, key = { it.id }) { g ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(52.dp).cfgAnimation(g.animation),
                                contentAlignment = Alignment.Center
                            ) {
                                if (g.image.isNotBlank()) {
                                    RemoteArt(g.image, Modifier.fillMaxSize(), contentDescription = g.name)
                                } else {
                                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.dm_ic_gift), null, Modifier.size(34.dp)) // game ka gift icon
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(g.name, fontWeight = FontWeight.Bold)
                                Text(
                                    "${g.price} ${if (g.currency == "diamonds") "diamonds" else "coins"}",
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}


// ---------------- Room ke built-in items (admin se badlne wale) ----------------

// Tap par kaam: admin mein action set ho to wahi chalega, warna screen ka default (onTap).
// Chhupa (visible = false) ho to tap bhi nahi hota.
@Composable
fun Modifier.cfgTap(
    key: String,
    navController: NavController,
    onOpenGifts: () -> Unit = {},
    onTap: () -> Unit
): Modifier {
    val e = AppConfigStore.element(key)
    val context = LocalContext.current
    return if (!e.visible) {
        this.cfgElement(key)
    } else {
        this.cfgElement(key).clickable {
            if (e.action.isNotBlank()) runConfigAction(e.action, navController, context, onOpenGifts = onOpenGifts) else onTap()
        }
    }
}

// Built-in item jiska image bhi admin se badla ja sakta hai (khali = screen ka apna default).
@Composable
fun CfgSlot(
    key: String,
    w: Dp,
    h: Dp,
    navController: NavController,
    onTap: (() -> Unit)? = null,
    onOpenGifts: () -> Unit = {},
    // true = admin ki image content ko replace nahi karti, uske PEECHE frame ki tarah lagti hai
    // (jaise room ki DP: DP hamesha nazar aaye, admin ka frame uske upar).
    imageAsOverlay: Boolean = false,
    // null = admin ki is key ki image; "" ya koi URL = us state ki apni image (jaise mic ON / OFF alag-alag).
    imageOverride: String? = null,
    content: @Composable (com.voiceludo.app.net.ElementCfg) -> Unit
) {
    val e = AppConfigStore.element(key)
    if (!e.visible) return
    val slotImage = imageOverride ?: e.image
    val context = LocalContext.current
    val tap = when {
        e.action.isNotBlank() -> Modifier.clickable { runConfigAction(e.action, navController, context, onOpenGifts = onOpenGifts) }
        onTap != null -> Modifier.clickable { onTap() }
        else -> Modifier
    }
    Box(Modifier.size(w, h).cfgElement(key).then(tap), contentAlignment = Alignment.Center) {
        if (imageAsOverlay) {
            // Admin ki image peeche (frame / background), content (DP) hamesha uske UPAR — DP kabhi chhupti nahi.
            if (slotImage.isNotBlank()) RemoteArt(slotImage, Modifier.fillMaxSize(), ContentScale.Fit)
            content(e)
        } else if (slotImage.isNotBlank()) RemoteArt(slotImage, Modifier.fillMaxSize(), ContentScale.Fit)
        else content(e)
    }
}

// App ka NavController — jin items par admin se "Tap par kaam" laga ho, unke liye (MainActivity se milta hai).
val LocalCfgNav = androidx.compose.runtime.staticCompositionLocalOf<NavController?> { null }

// CfgSlot jaisa, par bina NavController ke (room panel / settings jaise overlays ke liye):
// admin ki image, jagah, size, animation, chhupana aur "Tap par kaam". Image khali = app ka apna icon (content).
@Composable
fun CfgIcon(key: String, w: Dp, h: Dp, onTap: (() -> Unit)? = null, useImage: Boolean = true, content: @Composable () -> Unit) {
    val e = AppConfigStore.element(key)
    if (!e.visible) return
    val nav = LocalCfgNav.current
    val context = LocalContext.current
    val tap = when {
        e.action.isNotBlank() && nav != null -> Modifier.clickable { runConfigAction(e.action, nav, context) }
        onTap != null -> Modifier.clickable { onTap() }
        else -> Modifier
    }
    Box(Modifier.size(w, h).cfgElement(key).then(tap), contentAlignment = Alignment.Center) {
        // useImage = false: panel ki image ignore (jagah / size / tap phir bhi panel ki) — jaise Royal level ka apna crown
        if (useImage && e.image.isNotBlank()) RemoteArt(e.image, Modifier.fillMaxSize(), ContentScale.Fit) else content()
    }
}

// Koi bhi item (text, tab, button, row ka hissa) — admin se: jagah (X/Y), size %, animation, chhupana,
// IMAGE (lagi ho to item ki jagah wohi image dikhti hai, item ke size mein) aur "Tap par kaam"
// (laga ho to item ke default kaam ki jagah wohi chalta hai). Kuch na chhedo to bilkul pehle jaisa.
@Composable
fun CfgItem(key: String, modifier: Modifier = Modifier, light: Boolean = false, content: @Composable () -> Unit) {
    val e = AppConfigStore.element(key)
    var aspect by remember { mutableStateOf(0f) }
    if (!e.visible) return
    val nav = LocalCfgNav.current
    val context = LocalContext.current
    val hasImg = e.image.isNotBlank()
    // Photo lagi ho to kam se kam itna bada dikhao (chhote text jaise "Hot" ki photo bhi saaf nazar aaye); phir Size slider se bada/chhota.
    val minBox = if (hasImg) Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 40.dp) else Modifier
    Box(modifier.then(minBox).cfgElement(key), contentAlignment = Alignment.Center) {
        Box(Modifier.alpha(if (hasImg) 0f else 1f)) { content() }
        if (hasImg) RemoteArt(e.image, Modifier.matchParentSize(), ContentScale.Fit, onAspect = if (light) ({ a: Float -> aspect = a }) else null)
        // light = true: item ke ird gird daurti roshni — image par bilkul fit (image ki asli shape ke hisaab se)
        if (light) {
            if (hasImg && aspect > 0f) {
                BoxWithConstraints(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                    val boxAr = maxWidth.value / maxHeight.value
                    val w = if (boxAr > aspect) maxHeight * aspect else maxWidth
                    val h = if (boxAr > aspect) maxHeight else maxWidth / aspect
                    RunningLightBorder(Modifier.size(w, h), corner = 10.dp)
                }
            } else {
                RunningLightBorder(Modifier.matchParentSize(), corner = 12.dp)
            }
        }
        if (e.action.isNotBlank() && nav != null) {
            Box(Modifier.matchParentSize().clickable { runConfigAction(e.action, nav, context) })
        }
    }
}

// Daurti hui roshni (1 rang) — rounded rectangle ke kinaray par. Chune hue tab / icon ke ird gird lagti hai.
@Composable
fun RunningLightBorder(
    modifier: Modifier = Modifier,
    color: Color = cfgColor("lb_light", Color(0xFF6BFFD0)),   // admin: Colors > Lobby > Light
    periodMs: Int = (AppConfigStore.setting("ui_lb_lightMs", "").trim().toIntOrNull() ?: 1800).coerceIn(400, 8000),   // admin: speed (ms)
    corner: Dp = 12.dp
) {
    val t = rememberInfiniteTransition(label = "runLight")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing)),
        label = "runLightP"
    )
    androidx.compose.foundation.Canvas(modifier) {
        val inset = 1.5.dp.toPx()
        val r = minOf(corner.toPx(), minOf(size.width, size.height) / 2f - inset).coerceAtLeast(0f)
        val path = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    inset, inset, size.width - inset, size.height - inset,
                    androidx.compose.ui.geometry.CornerRadius(r, r)
                )
            )
        }
        val pm = androidx.compose.ui.graphics.PathMeasure()
        pm.setPath(path, false)
        val total = pm.length
        if (total <= 0f) return@Canvas
        val head = p * total
        fun seg(frac: Float, width: Float, alpha: Float, c: Color) {
            val len = total * frac
            val start = head - len
            val dst = androidx.compose.ui.graphics.Path()
            if (start >= 0f) {
                pm.getSegment(start, head, dst, true)
            } else {
                pm.getSegment(total + start, total, dst, true)
                pm.getSegment(0f, head, dst, true)
            }
            drawPath(
                dst, c.copy(alpha = alpha),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        seg(0.34f, 7.dp.toPx(), 0.16f, color)   // halki chamak (glow)
        seg(0.24f, 4.dp.toPx(), 0.40f, color)
        seg(0.14f, 2.5.dp.toPx(), 0.90f, color)
        seg(0.04f, 1.8.dp.toPx(), 1.00f, Color.White) // sir par safed chamak
    }
}

// Jis item ka apna clickable pehle se ho (rows, music buttons): is ko chain ke AAKHIR mein lagao —
// admin mein "Tap par kaam" laga ho to default kaam ki jagah wohi chalega.
@Composable
fun Modifier.cfgOverride(key: String): Modifier {
    val e = AppConfigStore.element(key)
    val nav = LocalCfgNav.current
    val context = LocalContext.current
    return if (e.action.isNotBlank() && nav != null) this.clickable { runConfigAction(e.action, nav, context) } else this
}

// ---------------------------------------------------------------------------
// Room ke text / icon jo admin panel se badalte hain (Screens > Room: Settings / Music / Loading).
// Label khali = app ka apna official English text. Font size 0 = default.
// ---------------------------------------------------------------------------
fun cfgLabel(key: String, default: String): String = AppConfigStore.element(key).label.ifBlank { default }
fun cfgFont(key: String, default: Int): Int = AppConfigStore.element(key).fontSize.let { if (it > 0) it else default }
fun cfgVisible(key: String): Boolean = AppConfigStore.element(key).visible
fun cfgImage(key: String): String = AppConfigStore.element(key).image

// Rang: admin panel (Screens > ... > "Colors") Settings key "ui_<key>" mein #RRGGBB (ya #RRGGBBAA) rakhta hai.
// Khali / galat = app ka apna default rang.
fun cfgColor(key: String, default: Color): Color {
    val hex = AppConfigStore.setting("ui_$key", "").trim().removePrefix("#")
    if (hex.length != 6 && hex.length != 8) return default
    val v = hex.toLongOrNull(16) ?: return default
    return if (hex.length == 6) Color(0xFF000000L or v) else Color(((v and 0xFFL) shl 24) or (v shr 8))
}

// Card / row ke peeche admin ki image (khali = kuch nahi). Row ke Box ke andar sab se pehle rakho.
@Composable
fun androidx.compose.foundation.layout.BoxScope.CfgBgArt(key: String) {
    val img = cfgImage(key)
    if (img.isNotBlank()) RemoteArt(img, Modifier.matchParentSize(), ContentScale.FillBounds)
}

// Room mein aate hi dikhne wala "Loading..." popup. Admin: Screens > "Room: Loading popup"
//  - Wallpaper / rang khali ho to default halka kala parda; set ho to wahi lagta hai
//  - rmLoadBox = popup ka dabba (image), rmLoadSpinner = ghoomne wala icon, rmLoadText = likhai
@Composable
fun RoomLoadingPopup(navController: NavController) {
    val sc = AppConfigStore.screen("roomLoading")
    val customBg = sc != null && (sc.bgImage.isNotBlank() || sc.bgColor.isNotBlank())
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (customBg) Modifier else Modifier.background(Color.Black.copy(alpha = 0.55f)))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        if (customBg) ConfigScreenBackground("roomLoading")
        if (cfgVisible("rmLoadBox")) {
            val boxImg = cfgImage("rmLoadBox")
            Box(Modifier.cfgElement("rmLoadBox"), contentAlignment = Alignment.Center) {
                if (boxImg.isNotBlank()) {
                    RemoteArt(boxImg, Modifier.size(180.dp, 130.dp), ContentScale.Fit)
                } else {
                    Spacer(
                        Modifier.size(180.dp, 130.dp)
                            .background(Color(0xFF1c1c1c), RoundedCornerShape(14.dp))
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (cfgVisible("rmLoadSpinner")) {
                        Box(Modifier.size(44.dp).cfgElement("rmLoadSpinner"), contentAlignment = Alignment.Center) {
                            val spin = cfgImage("rmLoadSpinner")
                            if (spin.isNotBlank()) RemoteArt(spin, Modifier.fillMaxSize(), ContentScale.Fit)
                            else androidx.compose.material3.CircularProgressIndicator(color = Color(0xFF4CC9A0))
                        }
                    }
                    if (cfgVisible("rmLoadText")) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            cfgLabel("rmLoadText", "Loading..."),
                            color = Color.White,
                            fontSize = cfgFont("rmLoadText", 14).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.cfgElement("rmLoadText")
                        )
                    }
                }
            }
        }
        ConfigScreenElements("roomLoading", navController)
    }
}
