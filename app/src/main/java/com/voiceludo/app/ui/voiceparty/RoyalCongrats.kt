package com.voiceludo.app.ui.voiceparty

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGACallback
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Royal "Congratulations" animation — jab kisi user ka Royal 1 / 2 / 3 / 4 / 5 khule, poori screen ke upar
// uska apna congrats SVGA ek dafa chalta hai — SERVER se aata hai, APK mein nahi: admin panel (Shop -> Royal Level -> Royal SVGA
// animations) ki Library file, khali ho to backend royal/congrats_1..5.svga.
// Server (royal.go) Royal level badalte hi "royal_state" bhejta hai — yahan har user ka aakhri dekha hua level
// (SharedPreferences) yaad rakha jata hai: level uske upar jaye to congrats, warna kuch nahi.
// Pehli dafa (is update ke baad pehla login) sirf level yaad kiya jata hai, taake pehle se Royal wale user ko
// bina wajah congrats na dikhe.
// ============================================================================
object RoyalCongratsStore {
    // 0 = kuch nahi chal raha, 1..5 = us Royal ka congrats chal raha hai
    var playing by mutableStateOf(0)

    private var installed = false
    private var appCtx: Context? = null
    private val main = Handler(Looper.getMainLooper())

    fun play(level: Int) {
        if (level in 1..5) main.post { playing = level }
    }

    fun stop() { main.post { playing = 0 } }

    private fun prefetch(level: Int) {
        val ctx = appCtx ?: return
        val url = royalCongratsUrlFor(level)
        if (congratsCache.containsKey(url)) return
        main.post {
            runCatching {
                SVGAParser(ctx).decodeFromURL(java.net.URL(url), object : SVGAParser.ParseCompletion {
                    override fun onComplete(videoItem: SVGAVideoEntity) { congratsCache[url] = videoItem }
                    override fun onError() {}
                })
            }
        }
    }

    fun install(context: Context) {
        if (installed) return
        installed = true
        appCtx = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences("royal_congrats", Context.MODE_PRIVATE)
        BackendClient.addListener { m ->
            val level = when (m) {
                is ServerMessage.ShopStateMsg -> m.s.royal.level
                is ServerMessage.RoyalStateMsg -> m.r.level
                else -> return@addListener
            }
            // Agla Royal level kholne se pehle hi uska congrats download kar lo (khulte hi foran chale)
            if (level < 5) prefetch(level + 1)
            val gid = BackendClient.gameId
            if (gid == 0L) return@addListener
            val key = "seen_$gid"
            val seen = prefs.getInt(key, -1)
            if (seen == -1 || level < seen) {
                prefs.edit().putInt(key, level).apply()
            } else if (level > seen) {
                prefs.edit().putInt(key, level).apply()
                play(level)
            }
        }
    }
}

private val congratsCache = HashMap<String, SVGAVideoEntity>()

// Poori app ke upar (MainActivity se). Animation khatam hote hi ya tap karte hi band.
@Composable
fun RoyalCongratsOverlay() {
    val level = RoyalCongratsStore.playing
    if (level !in 1..5) return
    val asset = royalCongratsUrlFor(level)
    Box(
        Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            RoyalCongratsStore.stop()
        }
    ) {
        key(level) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    SVGAImageView(ctx).apply {
                        loops = 1 // sirf ek dafa
                        clearsAfterStop = true
                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                        isClickable = false
                        isFocusable = false
                        val self = this
                        callback = object : SVGACallback {
                            override fun onPause() {}
                            override fun onFinished() { RoyalCongratsStore.stop() }
                            override fun onRepeat() {}
                            override fun onStep(frame: Int, percentage: Double) {}
                        }
                        val cached = congratsCache[asset]
                        if (cached != null) {
                            self.setVideoItem(cached)
                            self.startAnimation()
                        } else runCatching {
                            SVGAParser(ctx).decodeFromURL(
                                java.net.URL(asset),
                                object : SVGAParser.ParseCompletion {
                                    override fun onComplete(videoItem: SVGAVideoEntity) {
                                        congratsCache[asset] = videoItem
                                        self.setVideoItem(videoItem)
                                        self.startAnimation()
                                    }

                                    override fun onError() { RoyalCongratsStore.stop() }
                                }
                            )
                        }.onFailure { RoyalCongratsStore.stop() }
                    }
                }
            )
        }
    }
}
