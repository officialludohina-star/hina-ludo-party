package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity

// ============================================================================
// SvgaMem — app ke andar (assets/) ki SVGA ek hi dafa decode ho kar memory mein. Sab jagah (SvgaAssetFill, SvgaAssetBadge,
// Royal crown) yahin se lete hain. Ek hi file do jagah ek saath maangi jaye to decode do dafa nahi hota (intezar wali list).
// App khulte hi SvgaMem.warmStartup(): Home ke 6 SVGA (chand-taare + 5 mode card) aur Royal crown / VIP tag pehle se tayyar —
// Home khulte hi sab foran chalta hai, khali dabbe nahi.
// ============================================================================
object SvgaMem {
    private val cache = HashMap<String, SVGAVideoEntity>()
    private val waiting = HashMap<String, MutableList<(SVGAVideoEntity) -> Unit>>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    // Home tab (YallaHomeScreen): sab se pehle yeh
    val HOME = listOf(
        "svga/mode_2ren.svga", "svga/mode_4ren.svga", "svga/mode_championship.svga",
        "svga/mode_phone.svga", "svga/mode_vip.svga", "svga/hall_title_bg.svga"
    )
    // Home ke baad khulne wali screens (mode select ka "hot", matching) — chhoti files
    val NEXT = listOf("svga/hot.svga", "svga/match.svga")
    val ROYAL = (1..5).map { "svga_royal/r$it.svga" } + listOf("svga_royal/vip_knight_tag.svga", "svga_royal/vip_baron_tag.svga")

    fun cached(asset: String): SVGAVideoEntity? = cache[asset]

    // cb hamesha main thread par
    fun load(context: android.content.Context, asset: String, cb: (SVGAVideoEntity) -> Unit) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            main.post { load(context, asset, cb) }
            return
        }
        cache[asset]?.let { cb(it); return }
        waiting[asset]?.let { it.add(cb); return }
        waiting[asset] = mutableListOf(cb)
        val app = context.applicationContext
        runCatching {
            SVGAParser(app).decodeFromAssets(asset, object : SVGAParser.ParseCompletion {
                override fun onComplete(videoItem: SVGAVideoEntity) {
                    main.post {
                        cache[asset] = videoItem
                        waiting.remove(asset)?.forEach { f -> runCatching { f(videoItem) } }
                    }
                }

                override fun onError() {
                    main.post { waiting.remove(asset) }
                }
            })
        }.onFailure { waiting.remove(asset) }
    }

    fun warm(context: android.content.Context, assets: List<String>) {
        for (a in assets) load(context, a) { }
    }

    // MainActivity.onCreate: pehle Home wale, phir Royal
    fun warmStartup(context: android.content.Context) {
        warm(context, HOME)
        warm(context, ROYAL)
        warm(context, NEXT)
        // Crown / VIP tag ke halke frames bhi pehle se (chat / mic par pehli dafa khali jagah na dikhe)
        main.postDelayed({ runCatching { (ROYAL + NEXT).forEach { SvgaFrames.get(context, it) } } }, 1500L)
    }
}

// assets/ ki .svga file ko diye gaye modifier (size) mein loop mein chalata hai.
// SvgaAssetBadge (RoyalBadges.kt) jaisa hi hai, bas size modifier se aata hai (card jaisi chaukor / aspect-ratio jagahon ke liye).

@Composable
fun SvgaAssetFill(asset: String, modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(asset) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0 // hamesha chalti rahe
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    // Pehle se tayyar (SvgaMem.warmStartup) ho to isi frame mein chal padti hai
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

// ============================================================================
// SvgaFrames — CHHOTE chalte nishan (Royal crown, VIP tag, "hot", gift / group icon) ab Android View (SVGAImageView) mein
// NAHI chalte. Pehle har chat line, mic seat, users list, leaderboard row mein ek alag SVGAImageView banta tha (list scroll
// par baar baar bante / toot-te) — bhari room mein darjanon View + animator = lag aur memory khatam -> app crash.
// Ab: har .svga file EK dafa (background thread par) 128px ke ~30 frames mein ban jati hai aur memory mein rehti hai;
// har jagah sirf Compose Canvas us waqt ka frame draw karta hai (koi View nahi, koi recomposition nahi).
// ============================================================================
object SvgaFrames {
    class FrameSet(val frames: Array<androidx.compose.ui.graphics.ImageBitmap>, val durationMs: Int)

    private const val PX = 128
    private const val MAX_FRAMES = 30
    private val cache = HashMap<String, FrameSet>()
    private val busy = HashSet<String>()
    private val failed = HashSet<String>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val exec = java.util.concurrent.Executors.newSingleThreadExecutor()
    var ready by androidx.compose.runtime.mutableStateOf(0) // naya set tayyar -> jo intezar mein the dobara dekhein
        private set

    fun isFailed(asset: String) = asset in failed

    // Sirf main thread se
    fun get(ctx: android.content.Context, asset: String): FrameSet? {
        cache[asset]?.let { return it }
        if (asset in failed || !busy.add(asset)) return null
        SvgaMem.load(ctx, asset) { v ->
            exec.execute {
                val set = render(v)
                main.post {
                    busy.remove(asset)
                    if (set != null) cache[asset] = set else failed.add(asset)
                    ready++
                }
            }
        }
        return null
    }

    // SVGADrawable.currentFrame ka setter library mein "internal" hai — reflection se (proguard: svgaplayer keep hai)
    private val frameSetter: java.lang.reflect.Method? by lazy {
        try {
            com.opensource.svgaplayer.SVGADrawable::class.java.methods.firstOrNull {
                it.name.startsWith("setCurrentFrame") && it.parameterTypes.size == 1
            } ?: com.opensource.svgaplayer.SVGADrawable::class.java.declaredMethods.firstOrNull {
                it.name.startsWith("setCurrentFrame") && it.parameterTypes.size == 1
            }?.apply { isAccessible = true }
        } catch (_: Throwable) { null }
    }
    private val frameField: java.lang.reflect.Field? by lazy {
        try { com.opensource.svgaplayer.SVGADrawable::class.java.getDeclaredField("currentFrame").apply { isAccessible = true } } catch (_: Throwable) { null }
    }
    // SVGADrawable naya banta hai to "cleared" = true hota hai; aise mein draw() seedha return kar deta hai aur bitmap
    // khaali rehti hai (gift / crown / VIP icon gayab). Draw se pehle ise false karna zaroori hai.
    private val clearedField: java.lang.reflect.Field? by lazy {
        try { com.opensource.svgaplayer.SVGADrawable::class.java.getDeclaredField("cleared").apply { isAccessible = true } } catch (_: Throwable) { null }
    }
    private fun setDrawableFrame(d: com.opensource.svgaplayer.SVGADrawable, f: Int) {
        val m = frameSetter
        if (m != null) { m.invoke(d, f); return }
        frameField?.setInt(d, f)
    }

    private fun isBlank(b: android.graphics.Bitmap): Boolean {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.none { (it ushr 24) > 8 }
    }

    private fun render(v: SVGAVideoEntity): FrameSet? = try {
        val total = maxOf(1, v.frames)
        val fps = maxOf(1, v.FPS)
        val count = minOf(total, MAX_FRAMES)
        val step = total.toFloat() / count
        val d = com.opensource.svgaplayer.SVGADrawable(v)
        try { clearedField?.setBoolean(d, false) } catch (_: Throwable) {}
        d.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        d.setBounds(0, 0, PX, PX)
        val bmps = Array(count) { i ->
            val b = android.graphics.Bitmap.createBitmap(PX, PX, android.graphics.Bitmap.Config.ARGB_8888)
            setDrawableFrame(d, (i * step).toInt().coerceIn(0, total - 1))
            d.draw(android.graphics.Canvas(b))
            b
        }
        // Hifazat: saare frames khaali (transparent) bane to ye tareeqa is phone par kaam nahi kar raha — null
        // (failed) do, taake crown / VIP / gift icon asli SVGA player se dikhe, kabhi gayab na ho.
        if (bmps.all { isBlank(it) }) null
        else FrameSet(Array(count) { bmps[it].asImageBitmap() }, (total * 1000 / fps).coerceIn(300, 8000))
    } catch (_: Throwable) { null }
}

@Composable
fun SvgaFramesBadge(asset: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tick = SvgaFrames.ready
    val set = remember(asset, tick) { SvgaFrames.get(ctx, asset) }
    if (set == null) {
        // Frame player se na bane to asli SVGA player se dikhao (icon kabhi khaali na rahe); warna abhi load ho raha hai
        if (SvgaFrames.isFailed(asset)) SvgaViewBadge(asset, size, modifier)
        else androidx.compose.foundation.layout.Spacer(modifier.size(size))
        return
    }
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "svgaFrames")
    val p = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(set.durationMs, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "p"
    )
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        // frame sirf DRAW mein padha jata hai — har frame par recomposition nahi
        val n = set.frames.size
        val idx = (p.value * n).toInt().coerceIn(0, n - 1)
        drawImage(
            set.frames[idx],
            dstSize = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
    }
}
