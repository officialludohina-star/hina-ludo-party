package com.voiceludo.app.net

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.ConcurrentHashMap

// ============================================================================
// AssetNegativeCache — hamare server (HTTP_BASE) ki jo image / SVG / SVGA 404 (nahi mili) de, use 5 minute tak
// dobara na maango. Server ke /a/<id>.* par har baar asset ko Firestore mein dhoondhna parta hai, isliye jo cheez
// hai hi nahi (hata di gayi / purani config) uske baar-baar ke GET sab ek Firestore read ban jate hain.
//   * Coil (MainActivity ka ImageLoader) aur ConfigAssetCache dono isi interceptor se guzarte hain.
//   * Sirf asli 404 yaad rakhta hai — network error / timeout / 5xx kabhi "nahi mila" nahi samjha jata.
//   * Admin panel mein Save ("configUpdated") par poora saaf, taake nayi upload foran dikhe.
// ============================================================================
object AssetNegativeCache {
    private const val TTL_MS = 5 * 60_000L
    private const val MAX = 500
    private val missing = ConcurrentHashMap<String, Long>() // url -> kab tak "nahi mila"

    // Sirf apna server — baaki hosts (postimg, imgbb ...) par Firestore nahi hai.
    private fun applies(url: String) = url.startsWith(HTTP_BASE)

    fun isMissing(url: String): Boolean {
        if (!applies(url)) return false
        val until = missing[url] ?: return false
        if (System.currentTimeMillis() < until) return true
        missing.remove(url)
        return false
    }

    fun markMissing(url: String) {
        if (!applies(url)) return
        if (missing.size >= MAX) {
            val now = System.currentTimeMillis()
            missing.entries.removeAll { it.value <= now }
            if (missing.size >= MAX) missing.clear()
        }
        missing[url] = System.currentTimeMillis() + TTL_MS
    }

    fun clear() { missing.clear() }

    val interceptor = Interceptor { chain ->
        val req = chain.request()
        val url = req.url.toString()
        if (isMissing(url)) {
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found (cached)")
                .body("".toResponseBody(null)).build()
        } else {
            val resp = chain.proceed(req)
            if (resp.code == 404) markMissing(url)
            resp
        }
    }

    // Coil ke ImageLoader ke liye (bina OkHttp disk cache ke — Coil ka apna disk cache pehle se hai).
    // Dispatcher: OkHttp ka default ek host par sirf 5 request ek saath deta hai — room mein 10-20 DP ek saath aayein to
    // baaki line mein ruki rehti thin (khali DP). Ab 24 ek saath; timeout bhi saaf (dheeme net par beech mein na tootein).
    fun newClient(): OkHttpClient = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 24 })
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
        .addInterceptor(interceptor)
        .build()
}
