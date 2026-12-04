package com.voiceludo.app.ui.voiceparty

import androidx.compose.runtime.Composable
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
