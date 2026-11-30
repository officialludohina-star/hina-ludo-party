package com.voiceludo.app.ui.voiceparty

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.voiceludo.app.net.AppConfigStore
import kotlinx.coroutines.delay

// ============================================================================
// Money gun — room mein 17 ya us se zyada gift ek saath lagein to lal LUDO money-gun aati hai, paise udati hai aur chali jati hai.
//  * Video: assets/fx/money_rain.mp4 (3.4 sec, shuru mein halka fade-in, ant mein fade-out) 2 baar lagataar. Kali background "screen" blend se gayab ho jati hai
//    (screen par koi blur / parda nahi aata, sirf gun aur paise dikhte hain).
//  * Panel Settings (optional): money_rain_min (default 17) = kitne gift par chale, money_rain_loops (default 2) = kitni baar.
//  * Touch KABHI nahi rokti (neeche ke buttons / mic / chat chalte rehte hain).
// ============================================================================
object MoneyRain {
    var trigger by mutableStateOf(0L)   // naya number = nayi barish shuru
    fun fire() { trigger = System.nanoTime() }
    fun done(id: Long) { if (trigger == id) trigger = 0L }
    fun minGifts(): Int = AppConfigStore.setting("money_rain_min", "17").trim().toIntOrNull()?.coerceAtLeast(1) ?: 17
    fun loops(): Int = AppConfigStore.setting("money_rain_loops", "2").trim().toIntOrNull()?.coerceIn(1, 4) ?: 2
}

private const val MONEY_ASSET = "fx/money_rain.mp4"

private class MoneyPassFrame(c: Context) : FrameLayout(c) {
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false
}

private fun Context.moneyActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun moneyFit(tv: TextureView, vw: Int, vh: Int) {
    val w = tv.width.toFloat()
    val h = tv.height.toFloat()
    if (vw <= 0 || vh <= 0 || w <= 0f || h <= 0f) return
    val s = minOf(w / vw, h / vh)
    val m = Matrix()
    m.setScale(vw * s / w, vh * s / h, w / 2f, h / 2f)
    tv.setTransform(m)
}

private fun makeMoneyTextureView(c: Context, id: Long, loops: Int): TextureView {
    val tv = TextureView(c)
    tv.isOpaque = false
    // SCREEN blend: video ki kali jagah bilkul gayab, sirf note dikhte hain (video mein transparency nahi hoti)
    tv.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) })
    var mp: MediaPlayer? = null
    var surface: Surface? = null
    tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
            try {
                val p = MediaPlayer()
                mp = p
                val sf = Surface(st)
                surface = sf
                p.setSurface(sf)
                val afd = c.assets.openFd(MONEY_ASSET)
                p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                p.setVolume(0f, 0f)
                p.setOnVideoSizeChangedListener { _, vw, vh -> moneyFit(tv, vw, vh) }
                p.setOnPreparedListener { it.start() }
                var played = 0
                p.setOnCompletionListener {
                    played++
                    if (played < loops) {
                        it.seekTo(0)
                        it.start()
                    } else {
                        MoneyRain.done(id)
                    }
                }
                p.setOnErrorListener { _, _, _ -> MoneyRain.done(id); true }
                p.prepareAsync()
            } catch (e: Exception) {
                MoneyRain.done(id)
            }
        }

        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            try { mp?.release() } catch (e: Exception) { }
            mp = null
            try { surface?.release() } catch (e: Exception) { }
            surface = null
            return true
        }

        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    }
    return tv
}

@Composable
fun MoneyRainOverlay() {
    val ctx = LocalContext.current
    // Room screen se nikalte hi barish band (wapas aane par dobara na chale)
    DisposableEffect(Unit) { onDispose { MoneyRain.trigger = 0L } }
    val id = MoneyRain.trigger
    if (id == 0L) return
    LaunchedEffect(id) {
        delay(20_000L) // koi masla ho to bhi 20 sec baad apne aap band
        MoneyRain.done(id)
    }
    DisposableEffect(id) {
        val act = ctx.moneyActivity()
        val root = act?.findViewById<ViewGroup>(android.R.id.content)
        if (act == null || root == null) {
            MoneyRain.done(id)
            return@DisposableEffect onDispose { }
        }
        val layer = MoneyPassFrame(act).apply {
            isClickable = false
            isFocusable = false
        }
        layer.addView(
            makeMoneyTextureView(act, id, MoneyRain.loops()),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(layer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        onDispose {
            try {
                layer.removeAllViews()
                root.removeView(layer)
            } catch (e: Exception) { }
        }
    }
}
