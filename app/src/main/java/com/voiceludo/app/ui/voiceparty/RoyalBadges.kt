package com.voiceludo.app.ui.voiceparty

import com.voiceludo.app.ui.common.OfficialLogo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGACallback
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity
import com.voiceludo.app.net.HTTP_BASE

// ============================================================================
// Royal crown (Royal 1..5) aur VIP tag (Knight / Baron) — chalti hui SVGA animation.
// Files: app/src/main/assets/svga_royal/  r1..r5.svga, vip_knight_tag.svga, vip_baron_tag.svga, royalN_congrats.svga
// (Royal / VIP ki SVGA game ki baaki SVGA (assets/svga/) se alag folder mein.) App khulte hi SvgaMem.warmStartup pehle se
// decode kar ke memory mein rakh deta hai — crown / tag foran dikhta hai, pehli dafa bhi intezar nahi.
// Server (party.go / party_card.go) har user ke saath "royal" (1..5) aur "vip" ("knight"|"baron") bhejta hai.
// ============================================================================

private val svgaAssetCache = HashMap<String, SVGAVideoEntity>()

// assets/ ki ek .svga file ko loop mein chalao
@Composable
fun SvgaAssetBadge(asset: String, size: Dp, modifier: Modifier = Modifier) {
    // Chhote nishan (crown, VIP tag, hot, icons) — list / chat / mic mein darjanon hote hain: Android View nahi, halke
    // Compose frames (SvgaFrames). Bade (Home ka title, match) pehle jaise SVGAImageView mein.
    if (size <= 56.dp) {
        SvgaFramesBadge(asset, size, modifier)
        return
    }
    SvgaViewBadge(asset, size, modifier)
}

@Composable
internal fun SvgaViewBadge(asset: String, size: Dp, modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(asset) {
        AndroidView(
            modifier = modifier.size(size),
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0 // hamesha chalti rahe
                    clearsAfterStop = false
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
}

// Server (royal.go) se aati SVGA: crown / congrats. Download ek dafa hota hai (SVGAParser apna cache rakhta hai).
// Server na mile to fallbackAsset (app ke andar ki file) chalti hai; woh bhi na ho to kuch nahi.
// Server wali file badalni ho to ROYAL_SVGA_VER badha do (URL badalte hi phir se download hogi).
const val ROYAL_SVGA_VER = 2
fun royalCrownSvgaUrl(level: Int): String = "$HTTP_BASE/royal/crown_${level.coerceIn(1, 5)}.svga?v=$ROYAL_SVGA_VER"
fun royalCongratsSvgaUrl(level: Int): String = "$HTTP_BASE/royal/congrats_${level.coerceIn(1, 5)}.svga?v=$ROYAL_SVGA_VER"

// Admin panel (Shop -> Royal Level -> Royal SVGA animations) mein koi Library file chuni ho to wohi, warna server ki apni file.
private fun royalAbsUrl(u: String): String = if (u.startsWith("/")) HTTP_BASE + u else u
fun hasCustomCongrats(level: Int): Boolean =
    RoyalStore.state.levels.firstOrNull { it.level == level }?.congrats.orEmpty().isNotBlank()

fun royalCongratsUrlFor(level: Int): String {
    val u = RoyalStore.state.levels.firstOrNull { it.level == level }?.congrats.orEmpty()
    return if (u.isNotBlank()) royalAbsUrl(u) else royalCongratsSvgaUrl(level)
}
fun royalCrownUrlFor(level: Int): String {
    val u = RoyalStore.state.levels.firstOrNull { it.level == level }?.crown.orEmpty()
    return if (u.isNotBlank()) royalAbsUrl(u) else royalCrownSvgaUrl(level)
}

@Composable
fun SvgaUrlBadge(url: String, size: Dp, modifier: Modifier = Modifier, fallbackAsset: String? = null) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(url) {
        AndroidView(
            modifier = modifier.size(size),
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    val cached = svgaAssetCache[url]
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else {
                        // Download hone tak app ka apna (fallback) foran chalao — khali jagah nahi
                        var gotUrl = false
                        if (fallbackAsset != null) {
                            SvgaMem.load(ctx, fallbackAsset) { videoItem ->
                                if (!gotUrl && holder[0] === self) { self.setVideoItem(videoItem); self.startAnimation() }
                            }
                        }
                        val onFail = {
                            if (fallbackAsset != null) runCatching {
                                SVGAParser(ctx).decodeFromAssets(
                                    fallbackAsset,
                                    object : SVGAParser.ParseCompletion {
                                        override fun onComplete(videoItem: SVGAVideoEntity) {
                                            self.setVideoItem(videoItem)
                                            self.startAnimation()
                                        }

                                        override fun onError() {}
                                    }
                                )
                            }
                            Unit
                        }
                        runCatching {
                            SVGAParser(ctx).decodeFromURL(
                                java.net.URL(url),
                                object : SVGAParser.ParseCompletion {
                                    override fun onComplete(videoItem: SVGAVideoEntity) {
                                        gotUrl = true
                                        svgaAssetCache[url] = videoItem
                                        self.setVideoItem(videoItem)
                                        self.startAnimation()
                                    }

                                    override fun onError() { if (fallbackAsset == null) onFail() }
                                }
                            )
                        }.onFailure { onFail() }
                    }
                }
            }
        )
    }
}

// Room mein entry ki patti ka peechhe ka SVGA (Royal 3 / 4 / 5): jis patti par lage use bhar deta hai (stretch).
// Admin ki chuni hui Library file ho to wohi (server se); warna entry SVGA APK ke assets/royalfx/ se (server ki ijazat par).
@Composable
fun royalEntryBgUrl(level: Int): String = RoyalStore.state.levels.firstOrNull { it.level == level }?.entry.orEmpty().let {
    if (it.isBlank()) "" else royalAbsUrl(it)
}

@Composable
fun SvgaStretch(customUrl: String, fallbackAsset: String, modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(customUrl, fallbackAsset) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_XY
                    isClickable = false
                    isFocusable = false
                    val self = this
                    fun playAsset() {
                        runCatching {
                            SVGAParser(ctx).decodeFromAssets(
                                fallbackAsset,
                                object : SVGAParser.ParseCompletion {
                                    override fun onComplete(videoItem: SVGAVideoEntity) {
                                        self.setVideoItem(videoItem)
                                        self.startAnimation()
                                    }

                                    override fun onError() {}
                                }
                            )
                        }
                    }
                    val cached = if (customUrl.isNotBlank()) svgaAssetCache[customUrl] else null
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else if (customUrl.isBlank()) {
                        playAsset()
                    } else runCatching {
                        SVGAParser(ctx).decodeFromURL(
                            java.net.URL(customUrl),
                            object : SVGAParser.ParseCompletion {
                                override fun onComplete(videoItem: SVGAVideoEntity) {
                                    svgaAssetCache[customUrl] = videoItem
                                    self.setVideoItem(videoItem)
                                    self.startAnimation()
                                }

                                override fun onError() { playAsset() }
                            }
                        )
                    }.onFailure { playAsset() }
                }
            }
        )
    }
}

// ---- Royal 3/4/5 ki entry-patti + take-mic SVGA: files APK ke andar (assets/royalfx/), download nahi ----
// CHECK ab bhi server karta hai (royal.go handleRoyalFx): room mein usi level ka Royal user ho tabhi "ok" aata hai.
// "ok" milte hi file apne assets se chalti hai — koi download nahi, isliye entry par delay nahi.
object RoyalFxStore {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val allowed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pending = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var registered = false
    // Server se ijazat aane par badalta hai — SvgaFx isi ko dekh kar dobara bana leta hai
    var version by androidx.compose.runtime.mutableStateOf(0)
        private set

    private fun k(kind: String, level: Int) = kind + "_" + level
    fun isAllowed(kind: String, level: Int): Boolean = allowed.contains(k(kind, level))
    fun assetPath(kind: String, level: Int): String = "royalfx/" + k(kind, level) + ".svga"

    // kind: "entry" | "takemic", level: 3..5. Pehle se ijazat ho ya maangi ja chuki ho to kuch nahi karta.
    fun request(kind: String, level: Int) {
        if (level !in 3..5) return
        val key = k(kind, level)
        if (allowed.contains(key) || !pending.add(key)) return
        if (!registered) {
            registered = true
            com.voiceludo.app.net.BackendClient.addListener { msg ->
                if (msg is com.voiceludo.app.net.ServerMessage.RoyalFx && msg.ok && msg.level in 3..5) {
                    val kk = k(msg.kind, msg.level)
                    allowed.add(kk)
                    pending.remove(kk)
                    main.post { version++ }
                }
            }
        }
        com.voiceludo.app.net.BackendClient.royalFx(kind, level)
        main.postDelayed({ pending.remove(key) }, 15000) // jawab na aaye to dobara maang sakein
    }

    // Room mein jin Royal levels ke users hain unki dono files ki ijazat pehle se le lo (patti + take-mic)
    fun prefetchFor(levels: Collection<Int>) {
        levels.map { it.coerceAtMost(5) }.filter { it >= 3 }.distinct().forEach {
            request("entry", it)
            request("takemic", it)
        }
    }
}

private val fxEntityCache = HashMap<String, SVGAVideoEntity>()

// Royal SVGA (APK ke assets/royalfx/ se) chalao. once = true: ek baar (take-mic), asal aspect barqarar; false: loop + patti par fit (entry).
// Server ki ijazat ("ok") abhi na aayi ho to maang leta hai aur aate hi chalane lagta hai. Na aaye/kharab ho to once par onDone() chalta hai.
@Composable
// preview = true: Entry Effects (shop) screen ka dikhawa — file APK mein hi hai, server ki ijazat (room wali) nahi maangte.
fun SvgaFx(kind: String, level: Int, modifier: Modifier = Modifier, once: Boolean = false, preview: Boolean = false, onDone: () -> Unit = {}) {
    val ver = RoyalFxStore.version
    val ok = preview || remember(ver, kind, level) { RoyalFxStore.isAllowed(kind, level) }
    LaunchedEffect(kind, level) { if (!preview) RoyalFxStore.request(kind, level) }
    if (!ok) return
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(kind, level) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = if (once) 1 else 0
                    clearsAfterStop = once
                    scaleType = if (once) android.widget.ImageView.ScaleType.FIT_CENTER else android.widget.ImageView.ScaleType.FIT_XY
                    isClickable = false
                    isFocusable = false
                    val self = this
                    callback = object : SVGACallback {
                        override fun onPause() {}
                        override fun onFinished() { if (once) onDone() }
                        override fun onRepeat() {}
                        override fun onStep(frame: Int, percentage: Double) {}
                    }
                    val ck = kind + "_" + level
                    val cached = fxEntityCache[ck]
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else runCatching {
                        SVGAParser(ctx).decodeFromAssets(
                            RoyalFxStore.assetPath(kind, level),
                            object : SVGAParser.ParseCompletion {
                                override fun onComplete(videoItem: SVGAVideoEntity) {
                                    fxEntityCache[ck] = videoItem
                                    self.setVideoItem(videoItem)
                                    self.startAnimation()
                                }

                                override fun onError() { if (once) onDone() }
                            }
                        )
                    }.onFailure { if (once) onDone() }
                }
            }
        )
    }
}

// Jo Royal khula hai uska chalta hua crown — server se (fallback: app ke andar r1..r5)
@Composable
fun RoyalCrownLive(level: Int, size: Dp, modifier: Modifier = Modifier) {
    if (level !in 1..5) return
    // Admin panel ne apna crown chuna ho tabhi server se (pehle app ka crown foran, download hote hi wala badal jata hai);
    // warna seedha app ke andar ka crown (assets/svga_royal) — koi intezar nahi.
    val custom = RoyalStore.state.levels.firstOrNull { it.level == level }?.crown.orEmpty()
    if (custom.isNotBlank()) SvgaUrlBadge(royalCrownUrlFor(level), size, modifier, "svga_royal/r$level.svga")
    else SvgaAssetBadge("svga_royal/r$level.svga", size, modifier)
}

// Royal level 1..5 ka crown (0 ya is se bahar => kuch nahi)
@Composable
fun RoyalCrown(level: Int, size: Dp, modifier: Modifier = Modifier) {
    if (level in 1..5) SvgaAssetBadge("svga_royal/r$level.svga", size, modifier)
}

// VIP tag: "knight" | "baron" (khali => kuch nahi)
@Composable
fun VipTag(tier: String, size: Dp, modifier: Modifier = Modifier) {
    val t = tier.lowercase()
    if (t == "knight" || t == "baron") SvgaAssetBadge("svga_royal/vip_${t}_tag.svga", size, modifier)
}

// DP ke NEECHE chhota badge.
//   roomMode = true  (room: DP row, mic seat, join banner): Royal hai to SIRF Royal (thoda bada, upar-right), warna sirf VIP.
//   roomMode = false (profile card): dono saath (VIP left, Royal uske saath).
@Composable
fun DpBadgeRow(royal: Int, vip: String, vipSize: Dp, modifier: Modifier = Modifier, royalSize: Dp = vipSize, roomMode: Boolean = false, official: Boolean = false, gap: Dp = 2.dp, royalLift: Dp = 0.dp) {
    val t = vip.lowercase()
    val hasVip = t == "knight" || t == "baron"
    val hasRoyal = royal in 1..5
    if (!hasVip && !hasRoyal && !official) return
    if (roomMode) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (hasRoyal) RoyalCrown(royal, royalSize + 4.dp, Modifier.offset(x = 12.dp, y = (-3).dp))
            else if (hasVip) VipTag(t, vipSize)
            if (official) OfficialLogo(height = 14.dp)
        }
        return
    }
    // Official ke saath Royal / VIP hon to teeno ek row mein bina kate fit hon (profile column ~138dp): sab thode chhote + barabar gap.
    val withOthers = official && (hasVip || hasRoyal)
    val vs = if (withOthers) minOf(vipSize, 26.dp) else vipSize
    val rs = if (withOthers) minOf(royalSize, 26.dp) else royalSize
    val oh = if (withOthers) 20.dp else vipSize * 0.8f
    // gap: VIP aur Royal ke beech ka faasla; royalLift: sirf Royal crown ko upar uthane ke liye (dono default = pehle jaisa)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (withOthers) 5.dp else gap), verticalAlignment = Alignment.CenterVertically) {
        if (hasVip) VipTag(t, vs)
        if (hasRoyal) RoyalCrown(royal, rs, if (royalLift > 0.dp) Modifier.offset(y = -royalLift) else Modifier)
        if (official) OfficialLogo(height = oh)
    }
}

// Purana naam — ab SvgaMem.warmStartup (SvgaAssetFill.kt) Home + Royal dono pehle se tayyar karta hai.
object RoyalSvgaPreload {
    fun warm(context: android.content.Context) = SvgaMem.warmStartup(context)
}
