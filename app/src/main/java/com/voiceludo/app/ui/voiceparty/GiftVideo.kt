package com.voiceludo.app.ui.voiceparty

import android.content.Context
import android.graphics.PixelFormat
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.widget.VideoView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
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
//  * Login ke baad aur har room kholte waqt saari videos peeche (background) mein download ho jati hain — sirf Wi-Fi / unmetered network par,
//    taake mobile data na jaye. Mobile data par sirf wahi video aati hai jo gift aane par chahiye.
//  * Phone par saved videos ki limit 800 MB; usse zyada hone par sabse purani hat jati hain.
// ============================================================================
object GiftVideoQueue {
    class Item(val file: File, val times: Int, val sound: File?, val vol: Float)

    private const val MAX_QUEUE = 20
    private const val CACHE_MAX_BYTES = 800L * 1024 * 1024
    private const val MIN_FREE_BYTES = 300L * 1024 * 1024 // phone mein itni jagah na ho to bulk download nahi

    private val queue = ArrayDeque<Item>()
    var current by mutableStateOf<Item?>(null)
        private set
    private var appCtx: Context? = null
    private var active = false
    private val downloading = HashSet<String>()
    private val pending = HashSet<String>()
    private val prefetchQ = LinkedBlockingQueue<String>()
    private var worker: Thread? = null
    private var listening = false

    // filesDir (cacheDir nahi): Android cache khud saaf kar sakta hai, phir 500 MB dobara download hota
    private fun dir(ctx: Context): File = File(ctx.filesDir, "giftvideos").apply { mkdirs() }

    // "/gv/s017/1732199999.mp4" -> "gv_s017_1732199999.mp4";  "/gs/s017/173.mp3" -> "gs_s017_173.mp3"
    private fun nameOf(path: String): String = path.trimStart('/').replace('/', '_')

    private fun isMedia(n: String): Boolean =
        n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav") || n.endsWith(".m4a")

    private fun okPath(p: String): Boolean = p.startsWith("/gv/") || p.startsWith("/gs/")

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
                    if (!unmetered(c)) continue                      // mobile data: bulk download nahi (agli baar Wi-Fi par)
                    if (c.filesDir.usableSpace < MIN_FREE_BYTES) continue
                    downloadBlocking(p, File(dir(c), nameOf(p)))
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
        if (!active || !animPath.startsWith("/gv/")) return false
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
    fun playSound(item: Item) {
        val sf = item.sound ?: return
        try {
            val mp = MediaPlayer()
            mp.setDataSource(sf.absolutePath)
            mp.setVolume(item.vol, item.vol)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener { it.release() }
            mp.setOnErrorListener { m, _, _ -> m.release(); true }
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

    // Gift aane par video phone mein na ho to (mobile data par bhi) sirf wahi ek video download karo
    private fun download(path: String, dest: File) {
        Thread { downloadBlocking(path, dest) }.also { it.isDaemon = true }.start()
    }

    private fun downloadBlocking(path: String, dest: File) {
        val mine = synchronized(downloading) { downloading.add(dest.name) }
        if (!mine) return
        try {
            val conn = URL(HTTP_BASE + path).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            if (conn.responseCode != 200) {
                conn.disconnect()
                return
            }
            val total = conn.contentLengthLong
            val tmp = File(dest.parentFile, dest.name + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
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

// Room screen ke upar poori screen par gift ki video. Ek video kharab / atak jaye to 2 minute baad apne aap agli par.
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
        val played = remember(item) { intArrayOf(0) }
        key(item) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    VideoView(c).apply {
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
                }
            )
        }
    }
}
