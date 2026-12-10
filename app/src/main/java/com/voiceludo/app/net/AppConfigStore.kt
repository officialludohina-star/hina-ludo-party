package com.voiceludo.app.net

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

// Admin panel (/admin) se aane wali settings. App khulte hi aur har dafa panel
// mein "Save" hone par (server "configUpdated" bhejta hai) /config dobara
// fetch hota hai, aur Compose screens khud update ho jati hain — APK dobara
// build nahi karna parta.

data class ElementCfg(
    val visible: Boolean = true,
    val x: Int = 0,
    val y: Int = 0,
    val size: Int = 100,
    val animation: String = "none",
    val label: String = "",
    val image: String = "",
    val action: String = "",
    val fontSize: Int = 0
)

data class GiftCfg(
    val id: String,
    val name: String,
    val price: Long,
    val currency: String,
    val image: String,
    val animation: String,
    val animImage: String,
    val enabled: Boolean
)

data class ButtonCfg(
    val id: String,
    val label: String,
    val image: String,
    val x: Int,
    val y: Int,
    val size: Int,
    val animation: String,
    val action: String,
    val visible: Boolean,
    val layer: String = "front",
    val fontSize: Int = 0
)

// Page / screen ka ek item (image, svg, text ya button). x/y screen ke percent
// (item ka center), w/h dp mein.
data class ScreenElCfg(
    val id: String,
    val type: String,
    val src: String,
    val text: String,
    val color: String,
    val fontSize: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val rotation: Int,
    val opacity: Int,
    val animation: String,
    val action: String,
    val visible: Boolean,
    val layer: String = "front"
)

// Khaas ids: "matching" (game start screen), "result" (game over screen).
// Baaki "page_..." ids apne banaye hue pages hain (route: vp_page/<id>).
data class ScreenCfg(
    val name: String,
    val bgColor: String,
    val bgImage: String,
    val elements: List<ScreenElCfg>
)

data class AppConfig(
    val version: Long = 0,
    val elements: Map<String, ElementCfg> = emptyMap(),
    val gifts: List<GiftCfg> = emptyList(),
    val buttons: List<ButtonCfg> = emptyList(),
    val screens: Map<String, ScreenCfg> = emptyMap(),
    val settings: Map<String, String> = emptyMap(),
    // Admin "Custom ID" page par kisi user ke ID ke liye khud chuni hui GIF: game ID -> 0 (koi GIF nahi) / 1..3 (ID badge GIF N).
    // Jo ID is list mein nahi, us par pehle jaisa digits wala niyam (idbadge_max1..3) lagta hai.
    val idBadges: Map<Long, Int> = emptyMap()
)

object AppConfigStore {
    private const val TAG = "AppConfigStore"
    private const val PREFS = "app_config"
    private const val KEY_JSON = "json"
    private const val KEY_AT = "json_at"
    // /config (static admin-panel settings + image/SVG/SVGA links): is waqt ke andar dobara fetch nahi hota.
    // Admin panel mein Save hone par server "configUpdated" bhejta hai -> refresh(force = true) foran.
    private const val CONFIG_TTL_MS = 15 * 60_000L

    // Server na mile (ya pehli dafa offline khule) to yehi pehle se baked
    // positions chalti hain — bilkul purani screen jaisi.
    private val DEFAULT_ELEMENTS: Map<String, ElementCfg> = mapOf(
        "avatar" to ElementCfg(x = -8, y = 5, size = 100),
        "coinPill" to ElementCfg(x = -2, y = 7, size = 100),
        "gemPill" to ElementCfg(x = -1, y = 7, size = 100),
        "shop" to ElementCfg(x = 3, y = 8, size = 159),
        "settings" to ElementCfg(x = 2, y = 5, size = 108),
        "modeCard1" to ElementCfg(x = -9, y = 196, size = 104),
        "modeCard2" to ElementCfg(x = 7, y = 195, size = 104),
        "navEvents" to ElementCfg(x = -23, y = 6, size = 93),
        "navBattle" to ElementCfg(x = -32, y = 13, size = 104),
        "navChat" to ElementCfg(x = -19, y = 8, size = 112),
        "navSocial" to ElementCfg(x = -1, y = 11, size = 106)
    )

    // Compose state — isay padhne wali har screen config badalte hi khud redraw hoti hai.
    var config by mutableStateOf(AppConfig(elements = DEFAULT_ELEMENTS))
        private set

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private var prefs: SharedPreferences? = null
    @Volatile private var lastFetchMs = 0L
    @Volatile private var fetching = false

    private var appCtx: Context? = null

    fun init(context: Context) {
        if (prefs != null) return
        appCtx = context.applicationContext
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        // Pehle last-saved config (offline start par bhi panel wali settings milen)
        p.getString(KEY_JSON, null)?.let { raw -> parse(raw)?.let { config = it } }
        lastFetchMs = p.getLong(KEY_AT, 0L)
        // App khulte hi sab images / GIF / SVG / SVGA background mein pehle se load
        ConfigAssetCache.prefetch(context.applicationContext, config)
        main.post { appCtx?.let { ConfigAssetCache.prefetchBuiltIn(it); ConfigAssetCache.warmUpWebView(it) } }
        // Saved config TTL ke andar ho to app khulte hi /config dobara nahi maangte (pehli dafa / purani ho to maangte hain)
        refresh()
    }

    // Game board par chaaron players (neeche-left, upar-left, upar-right, neeche-right) ke profile / dice / icons
    // ki jagah-size-image ek hi jagah (Player 1 = neeche-left "BL") se aati hai. Panel mein ek badlo to sab par lagta hai.
    // Dayin (right) taraf ke players par left-right ulta (mirror) hota hai, taake sab ek jaise lagein.
    private val SHARED_CORNER = Regex("^(g[24])(Prof|Dice|Saved|Diamond|Arrow|Mic|Name)(TL|TR|BR)$")

    private fun rawElement(key: String): ElementCfg = config.elements[key] ?: DEFAULT_ELEMENTS[key] ?: ElementCfg()

    // Auto-discovery: jo config key app pehli baar istemal kare wo server ko bata deti hai, taake admin panel mein
    // "Naye items" mein khud aa jaye (kuch haath se add na karna pade). Chhote batch mein, 4 sec baad.
    private val seenKeys = HashSet<String>()
    private val pendingSeen = ArrayList<String>()
    private var seenFlushScheduled = false
    private val seenMain = Handler(Looper.getMainLooper())

    private fun noteSeen(key: String) {
        synchronized(seenKeys) {
            if (!seenKeys.add(key)) return
            pendingSeen.add(key)
            if (seenFlushScheduled) return
            seenFlushScheduled = true
        }
        seenMain.postDelayed({
            val batch: List<String>
            synchronized(seenKeys) {
                batch = ArrayList(pendingSeen)
                pendingSeen.clear()
                seenFlushScheduled = false
            }
            if (batch.isNotEmpty()) BackendClient.reportSeenKeys(batch)
        }, 4000)
    }

    fun element(key: String): ElementCfg {
        noteSeen(key)
        if (key.length > 6 && key[0] == 'g') {
            val m = SHARED_CORNER.matchEntire(key)
            if (m != null) {
                val base = rawElement(m.groupValues[1] + m.groupValues[2] + "BL")
                return if (m.groupValues[3] == "TL") base else base.copy(x = -base.x)
            }
        }
        return rawElement(key)
    }

    fun screen(id: String): ScreenCfg? = config.screens[id]

    fun setting(key: String, default: String): String = config.settings[key] ?: default

    fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (fetching || (!force && now - lastFetchMs < CONFIG_TTL_MS)) return
        fetching = true
        val req = Request.Builder().url("$HTTP_BASE/config").build()
        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                fetching = false
                Log.w(TAG, "config fetch fail: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    fetching = false
                    val body = if (r.isSuccessful) r.body?.string() else null
                    val parsed = body?.let { parse(it) } ?: return
                    lastFetchMs = System.currentTimeMillis()
                    prefs?.edit()?.putString(KEY_JSON, body)?.putLong(KEY_AT, lastFetchMs)?.apply()
                    main.post {
                        if (parsed != config) config = parsed
                        appCtx?.let { ConfigAssetCache.prefetch(it, parsed) }
                    }
                }
            }
        })
    }

    // /a/<id>.svg|svga = admin ki apni SVG/SVGA; .png/.jpg/.webp/.gif = imgbb down hone par server ne photo khud rakhi (Firestore fallback)
    private val ASSET_PATH = Regex("^/a/[a-f0-9]{16}\\.(svga?|png|jpg|webp|gif)$")
    // Server ki apni images (/admin/img/close.webp, player_card_bg.webp ...) — APK mein nahi, server se aati hain.
    private val SERVER_IMG = Regex("^/admin/img/[a-z0-9_.-]+\\.(webp|png|jpg)$")

    // Image link: apni SVG ("/a/<id>.svg") to poora https link bana do, baaki sirf
    // saaf-suthre https links. Kuch bhi aur (quotes, spaces, http://) khali ho jata hai.
    private fun assetUrl(s: String): String = when {
        ASSET_PATH.matches(s) || SERVER_IMG.matches(s) -> "$HTTP_BASE$s"
        s.startsWith("https://") && s.none { it == '\'' || it == '"' || it == '<' || it == '>' || it.isWhitespace() } -> s
        else -> ""
    }

    private fun parse(raw: String): AppConfig? = try {
        val o = JSONObject(raw)

        val els = HashMap<String, ElementCfg>()
        o.optJSONObject("elements")?.let { eo ->
            eo.keys().forEach { k ->
                val e = eo.optJSONObject(k) ?: return@forEach
                els[k] = ElementCfg(
                    visible = e.optBoolean("visible", true),
                    x = e.optInt("x", 0),
                    y = e.optInt("y", 0),
                    size = e.optInt("size", 100).coerceIn(1, 10000),
                    fontSize = e.optInt("fontSize", 0).coerceIn(0, 80),
                    animation = e.optString("animation", "none"),
                    label = e.optString("label", ""),
                    image = assetUrl(e.optString("image", "")),
                    action = e.optString("action", "")
                )
            }
        }

        val gifts = ArrayList<GiftCfg>()
        o.optJSONArray("gifts")?.let { a ->
            for (i in 0 until a.length()) {
                val g = a.optJSONObject(i) ?: continue
                gifts.add(
                    GiftCfg(
                        id = g.optString("id"),
                        name = g.optString("name"),
                        price = g.optLong("price", 0),
                        currency = g.optString("currency", "coins"),
                        image = assetUrl(g.optString("image", "")),
                        animation = g.optString("animation", "none"),
                        animImage = assetUrl(g.optString("animImage", "")),
                        enabled = g.optBoolean("enabled", true)
                    )
                )
            }
        }

        val buttons = ArrayList<ButtonCfg>()
        o.optJSONArray("buttons")?.let { a ->
            for (i in 0 until a.length()) {
                val b = a.optJSONObject(i) ?: continue
                buttons.add(
                    ButtonCfg(
                        id = b.optString("id"),
                        label = b.optString("label", ""),
                        image = assetUrl(b.optString("image", "")),
                        x = b.optInt("x", 50).coerceIn(-50, 150),
                        y = b.optInt("y", 50).coerceIn(-50, 150),
                        size = b.optInt("size", 80).coerceIn(1, 10000),
                        fontSize = b.optInt("fontSize", 0).coerceIn(0, 80),
                        animation = b.optString("animation", "none"),
                        action = b.optString("action", ""),
                        visible = b.optBoolean("visible", true),
                        layer = if (b.optString("layer") == "back") "back" else "front"
                    )
                )
            }
        }

        val screens = HashMap<String, ScreenCfg>()
        o.optJSONObject("screens")?.let { so ->
            so.keys().forEach { id ->
                val sc = so.optJSONObject(id) ?: return@forEach
                val items = ArrayList<ScreenElCfg>()
                sc.optJSONArray("elements")?.let { a ->
                    for (i in 0 until a.length()) {
                        val e = a.optJSONObject(i) ?: continue
                        items.add(
                            ScreenElCfg(
                                id = e.optString("id"),
                                type = e.optString("type", "image"),
                                // Player card ke {avatar} / {genderIcon} tokens ko assetUrl khali na kar de —
                                // pehle yahi wajah thi ke card mein DP aur male/female icon nazar nahi aate the.
                                src = e.optString("src", "").let { raw ->
                                    if (id == "playerCard" && (raw == "{avatar}" || raw == "{genderIcon}")) raw else assetUrl(raw)
                                },
                                text = e.optString("text", ""),
                                color = e.optString("color", ""),
                                fontSize = e.optInt("fontSize", 18),
                                x = e.optInt("x", 50).coerceIn(0, 100),
                                y = e.optInt("y", 50).coerceIn(0, 100),
                                w = e.optInt("w", 100).coerceIn(4, 10000),
                                h = e.optInt("h", 100).coerceIn(4, 10000),
                                rotation = e.optInt("rotation", 0),
                                opacity = e.optInt("opacity", 100).coerceIn(0, 100),
                                animation = e.optString("animation", "none"),
                                action = e.optString("action", ""),
                                visible = e.optBoolean("visible", true),
                                layer = when (e.optString("layer")) { "back" -> "back"; "top" -> "top"; else -> "front" }
                            )
                        )
                    }
                }
                screens[id] = ScreenCfg(
                    name = sc.optString("name", ""),
                    bgColor = sc.optString("bgColor", ""),
                    bgImage = assetUrl(sc.optString("bgImage", "")),
                    elements = items
                )
            }
        }

        val settings = HashMap<String, String>()
        o.optJSONObject("settings")?.let { so ->
            so.keys().forEach { k -> settings[k] = so.optString(k, "") }
        }

        val idBadges = HashMap<Long, Int>()
        o.optJSONObject("idBadges")?.let { bo ->
            bo.keys().forEach { k ->
                val id = k.toLongOrNull() ?: return@forEach
                val t = bo.optInt(k, -1)
                if (id > 0L && t in 0..3) idBadges[id] = t
            }
        }

        AppConfig(
            version = o.optLong("version", 0),
            elements = els,
            gifts = gifts,
            buttons = buttons,
            screens = screens,
            settings = settings,
            idBadges = idBadges
        )
    } catch (e: Exception) {
        Log.e(TAG, "config parse error: ${e.message}")
        null
    }
}
