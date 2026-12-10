package com.voiceludo.app.net

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest

// AppGate — server ko batata hai ye kaunsi app hai (version + APK signature), aur server mana kare to
// poori app par dialog: purani app = "Update required", modded (edit ki hui) APK = "No connection".
// Asal rok SERVER par hai (app_gate.go): yahan se ye code hata do tab bhi server connection nahi kholta.
object AppGate {
    data class Block(val kind: String, val message: String, val url: String)

    // Server ne roka (null = sab theek). MainActivity isay dekh kar dialog dikhati hai.
    var block by mutableStateOf<Block?>(null)

    @Volatile private var cached: Map<String, String>? = null

    // ---- App ke andar ki apni rok (internet ke baghair bhi) ----
    // Asli APK signature / package yahan Kotlin mein NAHI, native (.so) mein hai:
    // app/src/main/cpp/appguard.c ke EXPECTED_CERTS / EXPECTED_PKG (XOR-obfuscated).
    // Hash daalne / badalne ke liye: scripts/appguard_gen.py --cert "<Play Console ka SHA-256>" chalao
    // aur jo print ho wo appguard.c mein paste karo. Dono khali = ye rok band (jaisa pehle tha).

    // MainActivity onCreate mein: badli hui APK? to block (dialog + app band)
    fun checkLocal(ctx: Context) {
        if (!AppGuardNative.loaded) return
        val mine = runCatching { certSha256(ctx) }.getOrDefault("")
        val code = runCatching { AppGuardNative.checkIdentity(mine, ctx.packageName) }.getOrDefault(0)
        if (code == 2) {
            block = Block("tampered", "This app has been modified and cannot run. Please install the original app from Google Play.", "")
        }
        // code == 0 -> native mein kuch set nahi (khali), code == 1 -> asli: dono surat mein block nahi
    }

    // ---- Signed token + network capture ki rok (server: app_token.go) ----
    // Server ke waqt se farq (phone ki ghari aage / peeche ho to token "waqt ghalat" na ho)
    @Volatile private var timeOffsetMs = 0L

    fun noteServerTimeMs(ms: Long) {
        if (ms > 1_600_000_000_000L) timeOffsetMs = ms - System.currentTimeMillis()
    }

    // HTTP "Date" header (har server jawab mein) se waqt ka farq
    fun noteServerDate(date: String?) {
        if (date.isNullOrBlank()) return
        runCatching {
            val f = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
            f.timeZone = java.util.TimeZone.getTimeZone("GMT")
            f.parse(date)?.time?.let { noteServerTimeMs(it) }
        }
    }

    // 1 VPN · 2 proxy · 4 root · 8 hook tool · 16 user ka CA certificate (4 / 8 native se)
    private fun netFlags(ctx: Context): Int {
        var f = 0
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) f = f or 1
            val lp = cm.getLinkProperties(cm.activeNetwork)
            if (lp?.httpProxy != null && !lp.httpProxy?.host.isNullOrBlank()) f = f or 2
        }
        if (!System.getProperty("http.proxyHost").isNullOrBlank() || !System.getProperty("https.proxyHost").isNullOrBlank()) f = f or 2
        runCatching {
            val ks = java.security.KeyStore.getInstance("AndroidCAStore")
            ks.load(null)
            val e = ks.aliases()
            while (e.hasMoreElements()) if (e.nextElement().startsWith("user:")) { f = f or 16; break }
        }
        if (AppGuardNative.loaded) f = f or runCatching { AppGuardNative.nativeFlags() }.getOrDefault(0)
        return f
    }

    private val rnd = java.security.SecureRandom()

    private fun signed(ctx: Context, base: Map<String, String>, path: String): Map<String, String> {
        if (!AppGuardNative.loaded) return emptyMap()
        val ts = (System.currentTimeMillis() + timeOffsetMs).toString()
        val nb = ByteArray(16).also { rnd.nextBytes(it) }
        val nonce = nb.joinToString("") { "%02x".format(it) }
        val flags = netFlags(ctx).toString()
        val msg = "v1|$ts|$nonce|${base["X-App-Version"].orEmpty()}|$path|$flags|${base["X-App-Pkg"].orEmpty()}"
        val sig = runCatching { AppGuardNative.signReq(ctx, msg) }.getOrDefault("")
        if (sig.length != 64) return emptyMap()
        return mapOf("X-App-Ts" to ts, "X-App-Nonce" to nonce, "X-App-Flags" to flags, "X-App-Token" to sig)
    }

    // Server request ke saath jane wale headers (path = "/ws", "/avatar", "/voice" — token usi ke liye banta hai)
    fun headers(path: String = "/ws"): Map<String, String> {
        val base = cached ?: run {
            val ctx = ClientCache.appContext() ?: return emptyMap()
            val m = runCatching {
                mapOf(
                    "X-App-Version" to versionCode(ctx).toString(),
                    "X-App-Cert" to certSha256(ctx),
                    "X-App-Pkg" to ctx.packageName,
                    "X-Install-Id" to installId(ctx)
                )
            }.getOrDefault(emptyMap())
            if (m.isNotEmpty()) cached = m
            m
        }
        val ctx = ClientCache.appContext()
        val pass = ctx?.let { prefs(it).getString("ipass", null) }.orEmpty()
        val withPass = if (pass.isNotEmpty()) base + ("X-Integrity-Pass" to pass) else base
        if (ctx == null || base.isEmpty()) return withPass
        return withPass + signed(ctx, base, path) // har dafa naya token (ek dafa hi chalta hai)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vp_gate", Context.MODE_PRIVATE)

    // Is install ki apni pehchaan (random, phone mein save) — server ka "pass" isi se bandha hota hai
    private fun installId(ctx: Context): String {
        val p = prefs(ctx)
        p.getString("iid", null)?.let { return it }
        val id = java.util.UUID.randomUUID().toString()
        p.edit().putString("iid", id).apply()
        return id
    }

    // Server ne pass diya (Google ne app asli maani) — agle connections par Google ko dobara nahi poochna padta
    fun savePass(pass: String) {
        val ctx = ClientCache.appContext() ?: return
        prefs(ctx).edit().putString("ipass", pass).apply()
    }

    // Server ka challenge: Google Play Integrity se token mango aur server ko bhejo
    fun onChallenge(nonce: String, project: Long) {
        val ctx = ClientCache.appContext() ?: return
        prefs(ctx).edit().remove("ipass").apply() // purana pass bekar tha
        fun reply(token: String, err: String) {
            BackendClient.sendNow(org.json.JSONObject().put("type", "integrity").put("integrity_token", token).put("text", err.take(200)))
        }
        runCatching {
            val mgr = com.google.android.play.core.integrity.IntegrityManagerFactory.create(ctx)
            val req = com.google.android.play.core.integrity.IntegrityTokenRequest.builder().setNonce(nonce)
            if (project > 0L) req.setCloudProjectNumber(project)
            mgr.requestIntegrityToken(req.build())
                .addOnSuccessListener { r -> reply(r.token(), "") }
                .addOnFailureListener { e -> reply("", e.message ?: "integrity error") }
        }.onFailure { e -> reply("", e.message ?: "integrity error") }
    }

    private fun versionCode(ctx: Context): Long {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    // APK ke signing certificate ka SHA-256 (chhote hex). APK edit karke dobara sign karo to ye badal jata hai.
    // Hashing native (.so) mein hoti hai (AppGuardNative.certSha256Hex) — library load na ho to Kotlin
    // wala MessageDigest fallback chalta hai, taake purane / cmake-se-pehle wale builds bhi na toote.
    private fun certSha256(ctx: Context): String {
        val pm = ctx.packageManager
        val sig: android.content.pm.Signature = (if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }) ?: return ""
        val bytes = sig.toByteArray()
        if (AppGuardNative.loaded) {
            runCatching { AppGuardNative.certSha256Hex(bytes) }.getOrNull()?.let { if (it.isNotEmpty()) return it }
        }
        val d = MessageDigest.getInstance("SHA-256").digest(bytes)
        return d.joinToString("") { "%02x".format(it) }
    }

    // WebSocket handshake fail hua: server ne roka tha? (426 = purani app, 403 = modded). true = haan, roka.
    fun onHandshakeFail(code: Int, kindHeader: String?, msgHeader: String?, urlHeader: String?): Boolean {
        val kind = kindHeader?.trim().orEmpty()
        if (kind.isEmpty() && code != 426 && code != 403) return false
        if (kind.isEmpty() && code == 403) return false // koi aur 403 (proxy waghera) — app ko na roko
        fun dec(s: String?) = runCatching { java.net.URLDecoder.decode(s ?: "", "UTF-8") }.getOrDefault("")
        val k = kind.ifEmpty { "update" }
        val msg = dec(msgHeader).ifBlank {
            if (k == "update") "A new version of the app is available. Please update to continue."
            else "No internet connection. Please check your connection and try again."
        }
        block = Block(k, msg, dec(urlHeader))
        return true
    }
}
