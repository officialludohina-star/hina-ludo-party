package com.voiceludo.app.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import coil.Coil
import coil.request.ImageRequest
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

// Admin panel ki images / GIF / SVG / SVGA ko app khulte hi (login/splash ke
// dauran) background mein pehle se load kar lete hain, taake Home/Profile
// kholte hi woh foran dikhein — pehle har screen khulne par network se utarti
// aur WebView / SVGA decode hoti thin, isi liye der se nazar aati thin.
object ConfigAssetCache {
    private const val TAG = "ConfigAssetCache"
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(2)
    // Hamare server ki 404 (asset nahi mila) 5 min yaad rakhta hai — dobara maangne se server par Firestore lookup hota hai
    private val http = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).addInterceptor(AssetNegativeCache.interceptor).build()
    private val started = ConcurrentHashMap.newKeySet<String>()
    // Jin raster images (png/webp/jpg/gif) ka load khatam ho chuka (memory/disk cache mein aa gayi ya error) — splash inka intezar karta hai
    private val loaded = ConcurrentHashMap.newKeySet<String>()

    private fun prefetchReq(app: Context, url: String): ImageRequest =
        ImageRequest.Builder(app).data(url)
            // RemoteArt bhi 1024 size se load karta hai — same size se cache ka entry foran mil jata hai
            .size(coil.size.Size(1024, 1024))
            .listener(object : ImageRequest.Listener {
                override fun onSuccess(request: ImageRequest, result: coil.request.SuccessResult) { loaded.add(url) }
                override fun onError(request: ImageRequest, result: coil.request.ErrorResult) { loaded.add(url) }
                override fun onCancel(request: ImageRequest) { started.remove(url) }
            })
            .build()

    // SVG: url -> data URI (state map, taake aate hi screen khud update ho jaye)
    private val svgData = mutableStateMapOf<String, String>()
    // SVGA: decoded entity (sirf main thread se chhua jata hai)
    private val svgaMem = HashMap<String, SVGAVideoEntity>()

    // SVG ke asli bytes + "animated hai ya nahi" — static SVG ko WebView ki jagah seedha (tez) Coil se dikhate hain,
    // sirf animated SVG (SMIL / CSS animation) WebView mein chalti hai.
    private val svgBytes = ConcurrentHashMap<String, ByteArray>()
    private val svgAnimated = ConcurrentHashMap.newKeySet<String>()

    fun svgDataUri(url: String): String? = svgData[url]
    // Sirf svgDataUri(url) != null hone ke baad bulao
    fun svgRaw(url: String): ByteArray? = svgBytes[url]
    fun svgIsAnimated(url: String): Boolean = url in svgAnimated

    private fun noteSvg(url: String, bytes: ByteArray) {
        svgBytes[url] = bytes
        val head = String(bytes, Charsets.UTF_8).lowercase()
        val animated = head.contains("<animate") || head.contains("<set ") || head.contains("@keyframes") ||
            head.contains("animation:") || head.contains("animation-name") || head.contains("<script")
        if (animated) svgAnimated.add(url) else svgAnimated.remove(url)
    }
    fun svgaEntity(url: String): SVGAVideoEntity? = svgaMem[url]
    fun putSvga(url: String, e: SVGAVideoEntity) { svgaMem[url] = e }

    private fun urlsOf(cfg: AppConfig): Set<String> {
        val s = LinkedHashSet<String>()
        cfg.elements.values.forEach { s.add(it.image) }
        cfg.gifts.forEach { s.add(it.image); s.add(it.animImage) }
        cfg.buttons.forEach { s.add(it.image) }
        cfg.screens.values.forEach { sc ->
            s.add(sc.bgImage)
            sc.elements.forEach { s.add(it.src) }
        }
        s.remove("")
        return s
    }

    // App ke andar likhe huay (hardcoded) bahari image links — Profile / Home / Mode screens.
    private val BUILTIN_URLS = listOf(
        "https://i.postimg.cc/65CVg5SN/male.webp",
        "https://i.postimg.cc/PrbZKVL7/IMG-20260831-WA0011.jpg",
        "https://i.postimg.cc/SKgfdTvw/female.webp",
        "https://i.postimg.cc/T335q8LT/horse-chat.webp",
        "https://i.postimg.cc/T3C5ckRd/file-000000000da882088a81c4962bde4afa.png",
        "https://i.postimg.cc/W4MZk05H/file-00000000076882088e096a6ce8072b70.png",
        "https://i.postimg.cc/hGXpXvTZ/IMG-20260902-WA0005.jpg",
        "https://i.postimg.cc/kggkYCRb/IMG-20260902-WA0005.jpg",
        "https://i.postimg.cc/qMtCGcNh/bg-associate-watch-vs.webp",
        "https://i.postimg.cc/vZTDxWkg/img8-static.png",
        "https://i.postimg.cc/zfFtpYyw/match.gif"
    )

    fun prefetchBuiltIn(ctx: Context) {
        val app = ctx.applicationContext
        for (url in BUILTIN_URLS) {
            if (!started.add(url)) continue
            runCatching {
                Coil.imageLoader(app).enqueue(prefetchReq(app, url))
            }.onFailure { started.remove(url) }
        }
    }

    // App ke andar (assets/img) ki SAARI images app khulte hi memory cache mein — taake kisi bhi tab / screen par
    // tap karte hi icon, background aur card foran nazar aayein (koi reload / khali jagah nahi).
    // Pehle woh jo Home / bottom nav / Events par lagti hain, phir baaki.
    private val LOCAL_FIRST = listOf(
        "login_bg_blue.png", "gmail_login_btn.png", "facebook_login_btn.png", "google_login_btn.png",
        "lobby_bg.png", "mode_select_bg.webp", "ludo_mode_bg.webp", "bg-add-coin.png", "coin-v.png", "plus-coin.webp", "plus.png", "diamond_game.png",
        "shop-cart.png", "setting-icon.webp", "user-icon.png", "2-4-players.png", "team.png",
        "Events.png", "Battle.png", "Chat.png", "Social.png", "selected-light-green-glow-transparent.png",
        "ev_card_chest.webp", "ev_card_vip.webp", "ev_card_tasks.webp", "ev_card_daily.webp", "ev_card_level.webp",
        "ev_banner.webp"
    )

    private val SKIP_PREFETCH = setOf("img/login_bg.png", "img/jungle_bg.jpg")

    fun prefetchLocalAssets(ctx: Context) {
        val app = ctx.applicationContext
        io.execute {
            val all = ArrayList<String>()
            fun walk(dir: String) {
                val names = runCatching { app.assets.list(dir) }.getOrNull() ?: return
                for (n in names) {
                    val path = "$dir/$n"
                    val low = n.lowercase()
                    if (low.endsWith(".png") || low.endsWith(".webp") || low.endsWith(".jpg") || low.endsWith(".jpeg")) all.add(path)
                    else if (!n.contains('.')) walk(path)
                }
            }
            walk("img")
            val first = LOCAL_FIRST.mapNotNull { n -> all.firstOrNull { it == "img/$n" } }
            // Kahin istemal na hone wali bhari (MB-size) tasveerein memory/CPU na khayen
            val rest = all.filter { it !in first && it !in SKIP_PREFETCH }
            fun enqueue(path: String) {
                val url = "file:///android_asset/$path"
                if (!started.add(url)) return
                runCatching { Coil.imageLoader(app).enqueue(prefetchReq(app, url)) }.onFailure { started.remove(url) }
            }
            main.post {
                // Pehli screens ki images (splash / login / home / mode) PEHLE aur akeli — tab tak baaki decode nahi hoti
                first.forEach { enqueue(it) }
                // Baaki images chhote chhote batch mein, taake startup par saare decode ek saath na chalein
                // aur pehli screen ki apni images / SVG ka raasta na rukey.
                rest.chunked(4).forEachIndexed { i, batch ->
                    main.postDelayed({ batch.forEach { enqueue(it) } }, 400L + i * 120L)
                }
            }
        }
    }

    // Main thread se bulao.
    fun prefetch(ctx: Context, cfg: AppConfig) {
        val app = ctx.applicationContext
        for (url in urlsOf(cfg)) {
            if (AssetNegativeCache.isMissing(url)) continue // pichle 5 min mein 404 mili — dobara nahi maangte
            if (!started.add(url)) continue
            val own = url.startsWith(HTTP_BASE)
            when {
                own && url.endsWith(".svga") -> runCatching {
                    val cb = object : SVGAParser.ParseCompletion {
                        override fun onComplete(videoItem: SVGAVideoEntity) { svgaMem[url] = videoItem }
                        override fun onError() {
                            started.remove(url)
                            probeMissing(url)
                        }
                    }
                    val localName = BundledAssets.nameOf(url)
                    if (localName != null) SVGAParser(app).decodeFromAssets("admin/$localName", cb)
                    else SVGAParser(app).decodeFromURL(java.net.URL(url), cb)
                }.onFailure { started.remove(url) }

                own && url.endsWith(".svg") -> {
                    // APK ke andar wali SVG ho to foran wahin se (na server, na disk cache ka intezar)
                    val bundled = BundledAssets.nameOf(url)
                    val bytes = if (bundled != null) runCatching { app.assets.open("admin/$bundled").use { it.readBytes() } }.getOrNull() else null
                    if (bytes != null && bytes.isNotEmpty()) { noteSvg(url, bytes); svgData[url] = svgUri(bytes); continue }
                    // Disk par pehle se saved SVG chhoti hoti hai — main thread par hi foran padh kar
                    // data-URI bana do, taake pehli screen banne se PEHLE hi icon tayyar ho (app khulte hi).
                    val f = svgCacheFile(app, url)
                    if (f.exists() && f.length() > 0 && Looper.myLooper() == Looper.getMainLooper()) {
                        runCatching { val b = f.readBytes(); noteSvg(url, b); svgData[url] = svgUri(b) }.onFailure { io.execute { loadSvg(app, url) } }
                    } else io.execute { loadSvg(app, url) }
                }

                else -> runCatching {
                    Coil.imageLoader(app).enqueue(prefetchReq(app, url))
                }.onFailure { started.remove(url) }
            }
        }
    }

    // SVGAParser apna HttpURLConnection chalata hai (hamara interceptor nahi dekhta) — decode fail ho to ek halka HEAD
    // se pata karo ke asset sach mein 404 hai; haan to AssetNegativeCache yaad rakh leta hai (network error par kuch nahi).
    private fun probeMissing(url: String) {
        if (!url.startsWith(HTTP_BASE)) return
        io.execute {
            runCatching { http.newCall(Request.Builder().url(url).head().build()).execute().close() }
        }
    }

    private fun svgCacheFile(app: Context, url: String): File {
        val dir = File(app.cacheDir, "cfg_assets").apply { mkdirs() }
        return File(dir, url.substringAfterLast('/').filter { it.isLetterOrDigit() || it == '.' })
    }

    private fun svgUri(bytes: ByteArray) = "data:image/svg+xml;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)

    // Splash ke liye: panel ki saari apni SVG icons tayyar ho chuki hain ya nahi.
    fun ownSvgsReady(cfg: AppConfig): Boolean = urlsOf(cfg).none {
        it.startsWith(HTTP_BASE) && it.endsWith(".svg") && svgData[it] == null
    }

    // Home screen ki images (icons, 2&4 players / Team cards, buttons, background) memory mein tayyar hain ya nahi.
    // Splash itni der ruk jata hai (max 2.5 sec) — taake Home khulte hi sab icon foran nazar aayen, backend ka intezar na ho.
    fun homeAssetsReady(cfg: AppConfig): Boolean {
        val urls = LinkedHashSet<String>()
        cfg.elements.values.forEach { urls.add(it.image) }
        cfg.buttons.forEach { urls.add(it.image) }
        cfg.screens["home"]?.let { sc -> urls.add(sc.bgImage); sc.elements.forEach { urls.add(it.src) } }
        urls.remove("")
        return urls.all { u ->
            val own = u.startsWith(HTTP_BASE)
            when {
                own && u.endsWith(".svga") -> svgaMem.containsKey(u)
                own && u.endsWith(".svg") -> svgData[u] != null
                !u.startsWith("http") && !u.startsWith("file:") -> true
                else -> u in loaded
            }
        }
    }

    // Pehli WebView banne mein der lagti hai (Chromium init) — app khulte hi ek khali WebView bana kar
    // chhod dete hain, taake login par SVG icons wali WebView foran ban jaye.
    fun warmUpWebView(ctx: Context) {
        val app = ctx.applicationContext
        main.post { runCatching { android.webkit.WebView(app).destroy() } }
    }

    private fun loadSvg(app: Context, url: String) {
        try {
            val f = svgCacheFile(app, url)
            if (f.exists() && f.length() > 0) {
                publishSvg(url, f.readBytes())
                return
            }
            http.newCall(Request.Builder().url(url).build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { started.remove(url) }
                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        val bytes = if (r.isSuccessful) r.body?.bytes() else null
                        if (bytes == null || bytes.isEmpty()) { started.remove(url); return }
                        runCatching { f.writeBytes(bytes) }
                        publishSvg(url, bytes)
                    }
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "svg prefetch fail: ${e.message}")
            started.remove(url)
        }
    }

    private fun publishSvg(url: String, bytes: ByteArray) {
        noteSvg(url, bytes)
        val uri = svgUri(bytes)
        main.post { svgData[url] = uri }
    }
}
