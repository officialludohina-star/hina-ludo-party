package com.voiceludo.app.ui.voiceparty

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.ServerMessage
import kotlinx.coroutines.delay
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue

// ============================================================================
// Gift animation videos — admin panel se lagi video, room mein gift aane par chalti hai.
//  * Server gift event mein sirf video ka link ("anim") bhejta hai; video phone mein ek baar download hoke save ho jati hai.
//  * Gifts ek line (queue) mein ek ke baad ek chalte hain. Ek gift N baar laga ho to uski video min(N, anim_max) baar
//    lagataar chalti hai (anim_max panel Settings se, default 7). Screen par koi counter nahi.
//  * Video abhi phone mein nahi hai to us gift ki animation chhod di jati hai (purana sticker animation chalta hai)
//    aur video peeche download hoti rahti hai — queue kabhi rukti nahi.
//  * Login ke baad (auto-login samet) aur har room kholte waqt saari videos peeche (background) mein download ho jati hain.
//    Panel Settings "gift_prefetch_mobile" = 1 (default) to mobile data par bhi; 0 to sirf Wi-Fi / unmetered network par.
//  * Phone par saved videos ki limit 800 MB; usse zyada hone par sabse purani hat jati hain.
// ============================================================================
object GiftVideoQueue {
    class Item(val file: File, val times: Int, val sound: File?, val vol: Float)

    private const val MAX_QUEUE = 20
    private const val CACHE_MAX_BYTES = 800L * 1024 * 1024
    private const val EXT_MAX_BYTES = 80L * 1024 * 1024 // admin ke link wali ek video ki max size
    private const val MIN_FREE_BYTES = 300L * 1024 * 1024 // phone mein itni jagah na ho to bulk download nahi

    private val queue = ArrayDeque<Item>()
    var current by mutableStateOf<Item?>(null)
        private set
    private var appCtx: Context? = null
    @Volatile private var active = false // room screen khuli hai (voice chal sakti hai)
    // Room mein hon to BULK (pehle se) download itni raftaar se (bytes/sec) — warna video phone ka poora net kha leti hai aur awaaz katti hai.
    // Gift aane par jo ek video ABHI chahiye wo poori raftaar se aati hai; room ke bahar (home etc.) bulk download bhi poori raftaar se.
    private const val ROOM_BULK_BPS = 150L * 1024
    private val downloading = HashSet<String>()
    private val pending = HashSet<String>()
    private val prefetchQ = LinkedBlockingQueue<String>()
    private var worker: Thread? = null
    private var listening = false

    // filesDir (cacheDir nahi): Android cache khud saaf kar sakta hai, phir 500 MB dobara download hota
    private fun dir(ctx: Context): File = File(ctx.filesDir, "giftvideos").apply { mkdirs() }

    // "/gv/s017/1732199999.mp4" -> "gv_s017_1732199999.mp4";  "/gs/s017/173.mp3" -> "gs_s017_173.mp3"
    // Admin ne video LINK (https://...) lagaya ho to file ka naam link se banta hai: "gl_h<hash>.mp4" (link badle to nayi file)
    private fun nameOf(path: String): String {
        if (path.startsWith("https://")) {
            val h = java.security.MessageDigest.getInstance("SHA-1").digest(path.toByteArray())
                .joinToString("") { "%02x".format(it) }.take(16)
            val ext = if (path.substringBefore('?').lowercase().endsWith(".webm")) "webm" else "mp4"
            return "gl_h$h.$ext"
        }
        return path.trimStart('/').replace('/', '_')
    }

    private fun isMedia(n: String): Boolean =
        n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav") || n.endsWith(".m4a")

    private fun okPath(p: String): Boolean = p.startsWith("/gv/") || p.startsWith("/gs/") || p.startsWith("https://")

    // Room screen khulte hi true, band hote hi false (queue saaf). Main thread par bulao.
    fun setActive(ctx: Context, on: Boolean) {
        appCtx = ctx.applicationContext
        active = on
        if (!on) {
            queue.clear()
            current = null
        } else {
            startPrefetch(ctx) // room kholte hi gift list dobara mangao — admin ne nayi video lagayi ho to wo bhi aa jaye
        }
    }

    // Login ke baad / room kholne par: server se gift list (video links ke saath) mangao, jo videos phone mein nahi unhe download karo.
    fun startPrefetch(ctx: Context) {
        appCtx = ctx.applicationContext
        if (!listening) {
            listening = true
            val main = Handler(Looper.getMainLooper())
            BackendClient.addListener { msg ->
                if (msg is ServerMessage.PartyGifts) {
                    val paths = msg.gifts.flatMap { listOf(it.anim, it.snd) }.filter { it.isNotBlank() }
                    main.post { prefetch(paths) }
                }
            }
        }
        BackendClient.partyGifts()
    }

    private fun prefetch(paths: List<String>) {
        val ctx = appCtx ?: return
        for (p in paths) {
            if (!okPath(p)) continue
            val f = File(dir(ctx), nameOf(p))
            if (f.exists() && f.length() > 0L) continue
            val isNew = synchronized(pending) { pending.add(p) }
            if (!isNew) continue
            prefetchQ.add(p)
        }
        ensureWorker()
    }

    // Panel Settings "gift_prefetch_mobile": 1 (default) = mobile data par bhi pehle se download; 0 = sirf Wi-Fi
    private fun allowMobile(): Boolean = AppConfigStore.setting("gift_prefetch_mobile", "1").trim() != "0"

    private fun unmetered(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return try { !cm.isActiveNetworkMetered } catch (e: Exception) { false }
    }

    private fun ensureWorker() {
        if (worker?.isAlive == true) return
        worker = Thread {
            while (true) {
                val p = try { prefetchQ.take() } catch (e: InterruptedException) { return@Thread }
                try {
                    val c = appCtx ?: continue
                    if (!unmetered(c) && !allowMobile()) continue    // panel ne mobile data band kiya ho to sirf Wi-Fi par
                    if (c.filesDir.usableSpace < MIN_FREE_BYTES) continue
                    downloadBlocking(p, File(dir(c), nameOf(p)), paceInRoom = true)
                    // Do videos ke beech 3 second ruko — server par ek saath bojh na pade
                    try { Thread.sleep(3000) } catch (e: InterruptedException) { return@Thread }
                } finally {
                    synchronized(pending) { pending.remove(p) }
                }
            }
        }.also {
            it.isDaemon = true
            it.start()
        }
    }

    // true = video phone mein hai aur queue mein lag gayi; false = abhi nahi hai (download shuru) ya room screen band hai.
    fun enqueue(animPath: String, soundPath: String, vol: Int, count: Int, animMax: Int): Boolean {
        val ctx = appCtx ?: return false
        if (!active || !(animPath.startsWith("/gv/") || animPath.startsWith("https://"))) return false
        // Sound ho to wo bhi phone mein honi chahiye; abhi nahi hai to download shuru, is baar sirf video
        var sf: File? = null
        if (soundPath.startsWith("/gs/")) {
            val s = File(dir(ctx), nameOf(soundPath))
            if (s.exists() && s.length() > 0L) sf = s else download(soundPath, s)
        }
        val f = File(dir(ctx), nameOf(animPath))
        if (!f.exists() || f.length() == 0L) {
            download(animPath, f)
            return false
        }
        if (queue.size >= MAX_QUEUE) return false
        val cap = if (animMax > 0) animMax else 7
        val times = count.coerceAtLeast(1).coerceAtMost(cap)
        f.setLastModified(System.currentTimeMillis())
        sf?.setLastModified(System.currentTimeMillis())
        queue.addLast(Item(f, times, sf, (vol.coerceIn(0, 100)) / 100f))
        pump()
        return true
    }

    // Gift ki sound (volume % ke saath). Video har baar shuru hone par ek baar bajti hai.
    // Gift ki alag sound ka player (skip par roka jata hai)
    @Volatile private var soundMp: MediaPlayer? = null

    fun playSound(item: Item) {
        val sf = item.sound ?: return
        try {
            val mp = MediaPlayer()
            soundMp = mp
            mp.setDataSource(sf.absolutePath)
            mp.setVolume(item.vol, item.vol)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener { it.release(); if (soundMp === it) soundMp = null }
            mp.setOnErrorListener { m, _, _ -> m.release(); if (soundMp === m) soundMp = null; true }
            mp.prepareAsync()
        } catch (e: Exception) {
            // sound na chale to koi baat nahi, video chalti rahe
        }
    }

    private fun pump() {
        if (current == null && queue.isNotEmpty()) current = queue.removeFirst()
    }

    fun finish(item: Item) {
        if (current === item) {
            current = null
            pump()
        }
    }

    // Skip button: abhi chal rahi gift video foran gayab (uski sound bhi band). Line mein lagi agli gift ho to wo shuru hogi.
    fun skip() {
        try { soundMp?.release() } catch (e: Exception) { }
        soundMp = null
        current?.let { finish(it) }
    }

    // Gift aane par video phone mein na ho to (mobile data par bhi) sirf wahi ek video download karo
    private fun download(path: String, dest: File) {
        Thread { downloadBlocking(path, dest) }.also { it.isDaemon = true }.start()
    }

    private fun downloadBlocking(path: String, dest: File, paceInRoom: Boolean = false) {
        val mine = synchronized(downloading) { downloading.add(dest.name) }
        if (!mine) return
        try {
            val external = path.startsWith("https://")
            val conn = URL(if (external) path else HTTP_BASE + path).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            if (conn.responseCode != 200) {
                conn.disconnect()
                return
            }
            val total = conn.contentLengthLong
            // Admin ke link wali video bahut badi ho to phone ka net / jagah na khaye: EXT_MAX_BYTES se badi chhod do
            if (external && total > EXT_MAX_BYTES) {
                conn.disconnect()
                return
            }
            val tmp = File(dest.parentFile, dest.name + ".part")
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        // Room mein ho to dheere (awaaz ke liye net bachao), warna poori raftaar
                        if (paceInRoom && active) Thread.sleep(n * 1000L / ROOM_BULK_BPS)
                    }
                }
            }
            conn.disconnect()
            if (total > 0 && tmp.length() != total) {
                tmp.delete()
                return
            }
            if (!tmp.renameTo(dest)) {
                tmp.delete()
                return
            }
            cleanup(dest)
        } catch (e: Exception) {
            // net / disk masla — agli baar dobara koshish hogi
        } finally {
            synchronized(downloading) { downloading.remove(dest.name) }
        }
    }

    // Isi gift ki purani video hatao (admin ne badli ho), phir 300 MB ki limit lagao
    private fun cleanup(keep: File) {
        val dir = keep.parentFile ?: return
        val prefix = keep.name.substringBeforeLast('_') + "_"
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f != keep && f.name.startsWith(prefix) && isMedia(f.name) && f.name.removePrefix(prefix).substringBefore('.').all { it.isDigit() }) f.delete()
        }
        val vids = (dir.listFiles() ?: return).filter { isMedia(it.name) }
        var total = vids.sumOf { it.length() }
        if (total <= CACHE_MAX_BYTES) return
        for (f in vids.sortedBy { it.lastModified() }) {
            if (total <= CACHE_MAX_BYTES) break
            if (f == keep) continue
            total -= f.length()
            f.delete()
        }
    }
}

// Panel Settings ("Gift animation video") ka number: min..max ke andar, na ho / galat ho to 0.
private fun giftAnimSetting(key: String, min: Int, max: Int, def: Int = 0): Int =
    AppConfigStore.setting(key, def.toString()).trim().toIntOrNull()?.coerceIn(min, max) ?: def

// Ek gift ki video ka VideoView (pehle wala hi code, bas alag function mein taake do jagah kaam aaye).
private fun makeGiftVideoView(c: Context, item: GiftVideoQueue.Item, played: IntArray): VideoView =
    VideoView(c).apply {
        // VideoView khud focus le leta hai (chat ka keyboard band ho jata) — yeh sirf dikhane ke liye hai
        isFocusable = false
        isFocusableInTouchMode = false
        clearFocus()
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        // Video ki apni awaaz bhi isi volume % par
        setOnPreparedListener { mp -> mp.setVolume(item.vol, item.vol) }
        setOnCompletionListener {
            played[0] = played[0] + 1
            if (played[0] < item.times) {
                seekTo(0)
                start()
                GiftVideoQueue.playSound(item)
            } else {
                GiftVideoQueue.finish(item)
            }
        }
        setOnErrorListener { _, _, _ ->
            GiftVideoQueue.finish(item)
            true
        }
        setVideoPath(item.file.absolutePath)
        start()
        GiftVideoQueue.playSound(item)
    }

// TextureView wala player: opacity (alpha) aur crop/shift sab phones par sahi chalte hain (SurfaceView/VideoView par alpha bharosemand nahi).
// Video poori band mein "fit" hoti hai (VideoView ki tarah aspect ratio barqarar).
private fun fitCenter(tv: TextureView, vw: Int, vh: Int) {
    val w = tv.width.toFloat()
    val h = tv.height.toFloat()
    if (vw <= 0 || vh <= 0 || w <= 0f || h <= 0f) return
    val s = minOf(w / vw, h / vh)
    val m = Matrix()
    m.setScale(vw * s / w, vh * s / h, w / 2f, h / 2f)
    tv.setTransform(m)
}

private fun makeGiftTextureView(c: Context, item: GiftVideoQueue.Item, played: IntArray, opacityPct: Int): TextureView {
    val tv = TextureView(c)
    tv.alpha = opacityPct.coerceIn(0, 100) / 100f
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
                p.setDataSource(item.file.absolutePath)
                p.setVolume(item.vol, item.vol) // Video ki apni awaaz bhi isi volume % par
                p.setOnVideoSizeChangedListener { _, vw, vh -> fitCenter(tv, vw, vh) }
                p.setOnPreparedListener {
                    it.start()
                    GiftVideoQueue.playSound(item)
                }
                p.setOnCompletionListener {
                    played[0] = played[0] + 1
                    if (played[0] < item.times) {
                        it.seekTo(0)
                        it.start()
                        GiftVideoQueue.playSound(item)
                    } else {
                        GiftVideoQueue.finish(item)
                    }
                }
                p.setOnErrorListener { _, _, _ ->
                    GiftVideoQueue.finish(item)
                    true
                }
                p.prepareAsync()
            } catch (e: Exception) {
                GiftVideoQueue.finish(item)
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

// Activity ka Context nikalo (Compose ka context ContextWrapper ho sakta hai)
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

// Gift video ka parda: touch KABHI nahi leta (dispatchTouchEvent = false), isliye tap seedha neeche ke Compose buttons /
// mic / chat bar tak jata hai. (Pehle video Compose ke AndroidView mein thi, jo poori screen ka touch rok leta tha.)
private class GiftPassThroughFrame(c: Context) : FrameLayout(c) {
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false
}

// Room screen ke upar gift ki video. Ek video kharab / atak jaye to 2 minute baad apne aap agli par.
// Video Compose ke bahar, Activity ke content par ek non-touch parde mein chalti hai (upar GiftPassThroughFrame).
// Panel Settings (Gift animation video):
//  * gift_anim_opacity = video kitni saaf dikhe (100 = poori, kam karo to halki aur peeche game nazar aata hai)
//  * gift_anim_hide_top / gift_anim_hide_bottom = video ka upar / neeche ka itna % hissa chhup jata hai (peeche game dikhta hai)
//  * gift_anim_shift = video ko upar (minus) / neeche (plus) khiskao, screen height ke %
//  Opacity 100 aur baaki teeno 0 hon to bilkul pehle jaisa (poori screen).
@Composable
fun GiftVideoOverlay() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        GiftVideoQueue.setActive(ctx, true)
        onDispose { GiftVideoQueue.setActive(ctx, false) }
    }
    val item = GiftVideoQueue.current
    if (item != null) {
        LaunchedEffect(item) {
            delay(120_000L)
            GiftVideoQueue.finish(item)
        }
        val hideTop = giftAnimSetting("gift_anim_hide_top", 0, 60)
        val hideBottom = giftAnimSetting("gift_anim_hide_bottom", 0, 60).coerceAtMost(90 - hideTop)
        val shift = giftAnimSetting("gift_anim_shift", -50, 50)
        val opacity = giftAnimSetting("gift_anim_opacity", 5, 100, 100)
        DisposableEffect(item) {
            val act = ctx.findActivity()
            val root = act?.findViewById<ViewGroup>(android.R.id.content)
            if (act == null || root == null) {
                GiftVideoQueue.finish(item)
                return@DisposableEffect onDispose { }
            }
            val played = intArrayOf(0)
            val layer = GiftPassThroughFrame(act).apply {
                isClickable = false
                isFocusable = false
            }
            if (hideTop == 0 && hideBottom == 0 && shift == 0 && opacity >= 100) {
                layer.addView(
                    makeGiftVideoView(act, item, played),
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            } else {
                val fullPx = root.height.takeIf { it > 0 } ?: act.resources.displayMetrics.heightPixels
                val topPx = fullPx * hideTop / 100
                val botPx = fullPx * hideBottom / 100
                val shiftPx = fullPx * shift / 100
                val bandPx = (fullPx - topPx - botPx).coerceAtLeast(1)
                // Sirf bachi hui patti (band) dikhti hai: andar video poori height ki hai, upar ki taraf topPx khiski hui,
                // aur band se bahar ka hissa clip ho jata hai.
                val band = FrameLayout(act).apply {
                    clipChildren = true
                    addView(
                        makeGiftTextureView(act, item, played, opacity),
                        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, fullPx).apply { topMargin = -topPx }
                    )
                }
                layer.addView(
                    band,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bandPx).apply { topMargin = topPx + shiftPx }
                )
            }
            root.addView(layer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            // PK Battle ke score pill video ke UPAR dobara (video native layer mein hai, Compose ke upar) — gift chalte waqt bhi score nazar aaye
            val pkTop = GiftPassThroughFrame(act).apply {
                isClickable = false
                isFocusable = false
                addView(
                    androidx.compose.ui.platform.ComposeView(act).apply { setContent { PkPillTopLayer() } },
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            }
            root.addView(pkTop, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            onDispose {
                try {
                    pkTop.removeAllViews()
                    root.removeView(pkTop)
                } catch (e: Exception) { }
                try {
                    layer.removeAllViews()
                    root.removeView(layer)
                } catch (e: Exception) { }
            }
        }
    }
}
