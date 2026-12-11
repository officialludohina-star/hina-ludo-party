package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.opensource.svgaplayer.SVGAImageView
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.SoonStore
import com.voiceludo.app.ui.common.safePop

// ============================================================================
// Royal Vehicle (Store shelf ke "Royal Vehicle" par tap se khulti hai).
// Vehicle = room mein aate waqt screen par chalne wali gaadi ki entry (gaadi aati hai, brake, naam, nikal jati hai).
// Tap karo to preview. Admin panel > Coming soon mein khule hue users diamonds se khareed kar lagate hain (id = "veh_<file>",
// server soon_items.go); laga ho to room mein aate hi sab ko gaadi dikhti hai (PartyScreens: VehicleRoomEntry).
// Files: assets/vehicle/<file>.svg (animated, 6 sec, transparent) + <file>.webp (list ki tasveer). SVG ka size 1600 x 640.
// ============================================================================

// svga = true: gaadi assets/vehicle/<file>.svga (SVGA, 720 x 300, ~2.6 sec); false: <file>.svg (animated SVG, 1600 x 640, 6 sec) + <file>.webp
// tall = poori screen wali entry (SVG 1000x2000, khada) — jaise Fire Eagle: baaz poori chaurai mein, zoom screen ke andar
// ar = SVG ki apni chaurai/oonchai (0 = purani 1600x640). Red Supercar 1536x1024.
private class VehicleItem(val file: String, val title: String, val sub: String, val svga: Boolean = false, val tall: Boolean = false, val ar: Float = 0f) {
    val id: String get() = "veh_$file"
    val aspect: Float get() = if (svga) 720f / 300f else if (tall) 1000f / 2000f else if (ar > 0f) ar else 1600f / 640f
}

private val VehicleList = listOf(
    VehicleItem("gold_supercar", "Gold Supercar", "Speeds in, hard brake with tyre smoke & sparks, headlight flash"),
    VehicleItem("flaming_supercar", "Flaming Supercar", "A flaming supercar roars in and arrives with a blaze", svga = true),
    // Fire Eagle (cheel) filhaal list se hata di (user) — files assets/vehicle/fire_eagle.* bachi hain, wapas lagani ho to ye line:
    // VehicleItem("fire_eagle", "Fire Eagle", "Royal 5 only — a blazing eagle swoops in with burning wings, a fire blast & a close-up of its eyes", tall = true),
    VehicleItem("red_supercar", "Red Supercar", "Royal 3, 4 & 5 — a red supercar drifts in with rose petals, headlight flash & speed trails", ar = 1536f / 1024f)
)

// Room mein gaadi kitni der screen par rahe (ms): SVGA ~2.6 sec ki hai, SVG 6 sec ki
// Kitni der screen par: SVG ka poora chakkar + WebView ke load ki der (bhaari SVG 0.5-1.5 sec mein khulti hai) —
// pehle 7.2 sec tha, 7 sec wali laal gaadi ka aakhri hissa kat jata tha.
internal fun vehicleShowMs(file: String): Long =
    if (VehicleList.firstOrNull { it.file == file }?.svga == true) 3600L
    else if (file == "red_supercar") 8800L
    else 7800L

// assets/ ki .svga file: once = true -> sirf EK baar chale aur khatam hote hi saaf (gaadi nikal gayi); false -> loop mein
@Composable
private fun VehicleSvga(asset: String, modifier: Modifier, once: Boolean) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SVGAImageView(ctx).apply {
                holder[0] = this
                loops = if (once) 1 else 0
                clearsAfterStop = once
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                isClickable = false
                isFocusable = false
                val self = this
                SvgaMem.load(ctx, asset) { videoItem ->
                    if (holder[0] === self) {
                        self.setVideoItem(videoItem)
                        self.startAnimation()
                    }
                }
            }
        }
    )
}

// Ek gaadi ka animation (room entry aur preview dono): SVGA ho to SVGAPlayer, warna purani animated SVG
@Composable
private fun VehicleAnim(v: VehicleItem, modifier: Modifier) {
    if (v.svga) VehicleSvga("vehicle/${v.file}.svga", modifier, once = true)
    else AssetSvgAnim("vehicle/${v.file}.svg", modifier, once = true)
}

// Poori screen ki SVG (ek baar) — Compose ke BAHAR, window ke upar ek View mein jo koi touch nahi leta
// (dispatchTouchEvent = false): neeche room ke sab button / patti / mic seat chalte rahte hain. Compose ka AndroidView
// poori screen par hota to 6 sec tak room mein kuch dab nahi sakta tha.
@Composable
internal fun PassThroughSvgOverlay(path: String) {
    val view = androidx.compose.ui.platform.LocalView.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(path) {
        val root = view.rootView as? android.view.ViewGroup
        val svg = svgPlayOnce(ctx, path, false)
        if (root == null || svg == null) return@DisposableEffect onDispose { }
        val html = "<!DOCTYPE html><html><head>" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">" +
            "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden}" +
            "#s{position:fixed;left:0;top:0;right:0;bottom:0}#s svg{display:block;width:100%;height:100%}</style></head>" +
            "<body><div id=\"s\">$svg</div></body></html>"
        val wv = android.webkit.WebView(ctx).apply {
            webViewClient = com.voiceludo.app.ui.common.SafeWebViewClient() // renderer gire to app crash na ho
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            isClickable = false
            isFocusable = false
            settings.javaScriptEnabled = false
            settings.allowFileAccess = true
            settings.setSupportZoom(false)
            loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
        }
        val holder = object : android.widget.FrameLayout(ctx) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean = false // har tap neeche chala jaye
        }
        holder.isClickable = false
        holder.isFocusable = false
        holder.addView(wv, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(holder, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        onDispose {
            root.removeView(holder)
            try { wv.destroy() } catch (_: Throwable) { }
        }
    }
}

// Server ka vehicle id ("veh_gold_supercar") -> assets/vehicle ki file ("gold_supercar"); na mile to null
internal fun vehicleFileOf(id: String): String? =
    if (id.startsWith("veh_")) VehicleList.firstOrNull { it.id == id }?.file else null

// Room mein aate waqt: gaadi poori chaurai mein + naam wali patti (preview jaisa). SVG khud 6 sec chalti hai.
@Composable
internal fun VehicleRoomEntry(file: String, name: String, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    // Sirf gaadi, EK baar (once = true: SVG ka 6 sec ka chakkar dohraya nahi jata). Neeche wali sunehri
    // "entered the room" patti ab nahi (user ne bola: jo entry lagayi hai bas wahi dikhe).
    val v = VehicleList.firstOrNull { it.file == file } ?: return
    if (v.tall) {
        // Poori screen par (baaz ke par aur zoom kahin kat-te nahi). Baaz ALAG parde (window ke upar) mein chalta hai jo
        // koi tap nahi pakadta — room ke sab button, entry patti (tap = @naam) waghera chalte rahte hain.
        // Baaz ke beech (jism) par tap = us ka @naam.
        PassThroughSvgOverlay("vehicle/${v.file}.svg")
        Box(Modifier.fillMaxSize()) {
            if (onTap != null) Box(
                Modifier.align(Alignment.Center).fillMaxWidth(0.7f).fillMaxHeight(0.3f).clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null
                ) { onTap() }
            )
        }
        return
    }
    if (!v.svga) {
        // SVG gaadi bhi alag parde mein (koi tap nahi pakadta): gaadi ke neeche wali entry patti / mic / chat sab chalte rahte hain.
        // Gaadi wali jagah par tap = @naam.
        PassThroughSvgOverlay("vehicle/${v.file}.svg")
        if (onTap != null) Box(
            modifier.fillMaxWidth(0.8f).aspectRatio(v.aspect * 1.6f).clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null
            ) { onTap() }
        )
        return
    }
    Box(modifier.fillMaxWidth().aspectRatio(v.aspect)) {
        VehicleAnim(v, Modifier.fillMaxSize())
        // Entry par tap = us bande ka @naam chat box mein (jaise "entered the room" patti par). Upar parda — WebView tap na khaye.
        if (onTap != null) Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null
            ) { onTap() }
        )
    }
}

@Composable
fun RoyalVehiclesScreen(navController: NavController) {
    BackHandler { navController.safePop() }
    var preview by remember { mutableStateOf<VehicleItem?>(null) }
    preview?.let { VehiclePreview(it) { preview = null } }
    SoonShopEffects() // khareeda / qeemat ka hal + khareedne ka jawab

    StoreInnerScreen(
        "Royal Vehicle",
        // Gaadiyan ab "Coming soon" nahi — sab khareed sakte hain (15,000 diamonds, server soon_items.go Open)
        "Plays on screen when you enter a room. Tap to preview, buy with diamonds.",
        navController
    ) {
        StoreSubHeader("Available")
        VehicleList.forEach { v ->
            val vInUse = SoonStore.vehicle == v.id
            StoreShowcaseCard(
                v.title, inUse = vInUse, locked = false, onClick = { preview = v }, sub = v.sub,
                art = {
                    if (v.svga) {
                        // SVGA gaadi: list mein loop mein chalti hai (alag tasveer ki zarurat nahi)
                        VehicleSvga("vehicle/${v.file}.svga", Modifier.fillMaxWidth().aspectRatio(2.4f).padding(horizontal = 8.dp), once = false)
                    } else AsyncImage(
                        model = "file:///android_asset/vehicle/${v.file}.webp", contentDescription = v.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2.4f).padding(horizontal = 8.dp)
                    )
                },
                action = {
                    SoonItemButton(
                        v.id, v.title, inUse = vInUse,
                        onUse = { BackendClient.soonUse(v.id) }, onOff = { BackendClient.soonUse("off:vehicle") }
                    )
                }
            )
        }
    }
}

// Preview: andheri screen par gaadi ki entry (SVG apne aap 6 sec mein dohrati hai) + user ka naam wali sunehri patti
// usi waqt jab gaadi rukti hai (1.3s se 4.2s tak) — room mein bilkul aise dikhega.
@Composable
private fun VehiclePreview(v: VehicleItem, onDismiss: () -> Unit) {
    var replay by remember { mutableStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xF0120C22), Color(0xF02A1640))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            StorePreviewBackdrop()
            if (v.tall) {
                // Poori screen wali entry: room jaisi hi poori screen par (tap neeche ke buttons tak jata hai)
                key(replay) { PassThroughSvgOverlay("vehicle/${v.file}.svg") }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().let { if (v.tall) it.fillMaxHeight().padding(vertical = 40.dp) else it }, verticalArrangement = if (v.tall) Arrangement.SpaceBetween else Arrangement.Top) {
                StorePreviewTitle(v.title, v.sub)
                Spacer(Modifier.height(4.dp))
                SoonItemButton(
                    v.id, v.title, inUse = SoonStore.vehicle == v.id,
                    onUse = { BackendClient.soonUse(v.id) }, onOff = { BackendClient.soonUse("off:vehicle") }
                )
                Spacer(Modifier.height(30.dp))
                if (!v.tall) {
                    key(replay) {
                        // Room jaisa: gaadi ek baar guzarti hai (dobara dekhne ke liye Replay)
                        Box(Modifier.fillMaxWidth().aspectRatio(v.aspect)) {
                            VehicleAnim(v, Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.height(36.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    StoreReplayButton { replay++ }
                    GameCloseIcon(42.dp, Modifier.clickable { onDismiss() })
                }
            }
        }
    }
}

// Sunehri patti: [DP] <naam> entered the room — gaadi rukne par aati hai, nikalne se pehle chali jati hai (6 sec ka chakkar)
@Suppress("unused") // ab room / preview mein nahi dikhti (user ne hatwayi) — wapas chahiye ho to VehicleRoomEntry mein lagao
@Composable
private fun VehicleNameTag(name: String) {
    val t = rememberInfiniteTransition(label = "vehTag")
    val a by t.animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 6000
                0f at 0; 0f at 1250; 1f at 1500; 1f at 4100; 0f at 4450; 0f at 6000
            }, RepeatMode.Restart
        ), label = "vehTagA"
    )
    val sc by t.animateFloat(
        initialValue = 0.6f, targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 6000
                0.6f at 0; 0.6f at 1250; 1.08f at 1500 with LinearEasing; 1f at 1680; 1f at 4100; 0.9f at 4450; 0.6f at 6000
            }, RepeatMode.Restart
        ), label = "vehTagS"
    )
    Row(
        Modifier.graphicsLayer { alpha = a; scaleX = sc; scaleY = sc }
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(Color(0xFF8A5A00), Color(0xFFF5B50A), Color(0xFF8A5A00))))
            .border(1.5.dp, Color(0xFFFFF3C4), RoundedCornerShape(50))
            .padding(start = 5.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).border(1.5.dp, Color.White, CircleShape)) {
            AvatarImage(BackendClient.myAvatar, 30.dp, BackendClient.gameId)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "$name  entered the room", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
