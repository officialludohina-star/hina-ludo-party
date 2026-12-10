package com.voiceludo.app.net

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import kotlin.random.Random

// ============================================================================
// Reconnect ka waqfa: pehli koshish FORAN (0 ms), phir 200, 400, 800, 1500, 3000 ms (max 3 sec,
// thoda random jitter ke sath taake sab phones ek hi lamhe par server par na toot parein).
// BackendClient (main /ws) aur VoiceSockets (listen/speak) dono yehi use karte hain.
// ============================================================================
private val BACKOFF_MS = longArrayOf(0, 200, 400, 800, 1500, 3000)

internal fun reconnectDelayMs(attempt: Int): Long {
    val base = BACKOFF_MS[minOf(maxOf(attempt, 0), BACKOFF_MS.size - 1)]
    return if (attempt >= 2) base + Random.nextLong(0, 250) else base
}

// ============================================================================
// ReconnectingSocket — ek WebSocket jo khud-b-khud zinda rehta hai:
//   * toot jaye (failure / server close / pong na aaye) to foran dobara jodta hai
//   * start() se chalu, stop() par band (phir koi retry nahi)
//   * kick() = "abhi, isi lamhe naya connection kholo" (network badla / app foreground)
//   * har connection ko "generation" milti hai — purane socket ke late callbacks ignore hote hain
//   * server 401/403 de (token ghalat / blocked) to bekar retry nahi, kick() par dobara koshish
// ============================================================================
class ReconnectingSocket(
    private val tag: String,
    private val client: OkHttpClient,
    private val urlProvider: () -> String?,
    private val onBinary: (ByteArray) -> Unit = {},
    private val onText: (String) -> Unit = {},
    // >0: 401/403 par bhi HAAR nahi maanni — itne ms baad (badhta hua, max 15 sec) dobara koshish.
    // Door ke mulkon (Iraq waghera) mein socket baar baar tootta hai; kabhi ek reconnect par server ka verify atak kar
    // 401/403 de deta tha aur awaaz HAMESHA ke liye band ho jati thi ("2 minute baad awaaz gayab"). 0 = purana tareeqa.
    private val authRetryMs: Long = 0L
) {
    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var ws: WebSocket? = null
    private var gen = 0
    private var attempt = 0

    @Volatile var wanted = false
        private set
    @Volatile var connected = false
        private set

    private val retryTask = Runnable { connectNow() }
    @Volatile private var stallSince = 0L

    fun start() {
        synchronized(lock) {
            if (wanted) return
            wanted = true
            attempt = 0
        }
        connectNow()
    }

    fun stop() {
        synchronized(lock) {
            wanted = false
            gen++
            connected = false
            ws?.cancel()
            ws = null
        }
        handler.removeCallbacks(retryTask)
    }

    // Network badla / app wapis aayi — purana (shayad mara hua) socket gira kar foran naya.
    fun kick() {
        synchronized(lock) {
            if (!wanted) return
            attempt = 0
        }
        handler.removeCallbacks(retryTask)
        connectNow()
    }

    fun kickIfDown() {
        if (wanted && !connected) kick()
    }

    // maxBacklogBytes: socket ki bhejne wali line mein itna se zyada jama ho to NAYA frame phenk do (true lautta hai = "handle ho gaya").
    // Awaaz ke liye purani baat late pahunchane se behtar hai ke wo gayab ho jaye — warna net atakne ke baad saari purani
    // awaaz ek saath aati hai aur delay badhta jata hai. Default = koi had nahi (baaki istemal pehle jaise).
    fun send(data: ByteArray, maxBacklogBytes: Long = Long.MAX_VALUE): Boolean {
        val s = ws
        if (!connected || s == null) return false
        if (s.queueSize() > maxBacklogBytes) {
            // Line 3 second se zyada atki hui hai = net ka raasta mar gaya magar socket abhi "zinda" lagta hai
            // (door ke mulkon mein aisa hota hai) -> naya socket, warna awaaz chup-chaap jati hi nahi.
            val now = android.os.SystemClock.elapsedRealtime()
            if (stallSince == 0L) stallSince = now
            else if (now - stallSince > 3000L) { stallSince = 0L; handler.post { kick() } }
            return true
        }
        stallSince = 0L
        return s.send(data.toByteString())
    }

    private fun connectNow() {
        var myGen = 0
        synchronized(lock) {
            if (!wanted) return
            ws?.cancel()
            ws = null
            connected = false
            gen++
            myGen = gen
        }
        val url = urlProvider()
        if (url == null) {
            retryLater(myGen, 1000L)
            return
        }
        val request = try {
            Request.Builder().url(url).build()
        } catch (e: Exception) {
            Log.w(tag, "bad url: ${e.message}")
            retryLater(myGen, 3000L)
            return
        }
        client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                synchronized(lock) {
                    if (gen != myGen || !wanted) {
                        webSocket.cancel()
                        return
                    }
                    ws = webSocket
                    connected = true
                    attempt = 0
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != myGen) return
                try { onText(text) } catch (e: Throwable) { android.util.Log.e(tag, "onText error", e); com.voiceludo.app.CrashCatcher.note(e) }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (gen != myGen) return
                try { onBinary(bytes.toByteArray()) } catch (e: Throwable) { android.util.Log.e(tag, "onBinary error", e); com.voiceludo.app.CrashCatcher.note(e) }
            }

            // Server ne close frame bheja — jawab dena zaroori hai, warna onClosed kabhi nahi aata.
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                down(myGen, 0)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(tag, "failure: ${t.message}")
                down(myGen, response?.code ?: 0)
            }
        })
    }

    private fun down(g: Int, httpCode: Int) {
        var delay = 0L
        synchronized(lock) {
            if (g != gen) return
            connected = false
            ws = null
            if (!wanted) return
            // 401 token ghalat / 403 blocked: retry bekar — kick() ya naya start() hi dobara try karega.
            if (httpCode == 401 || httpCode == 403) {
                if (authRetryMs <= 0L) return
                delay = minOf(authRetryMs * (attempt + 1), 15000L)
                attempt++
            } else {
                delay = if (httpCode == 404) 5000L else reconnectDelayMs(attempt++)
            }
        }
        retryLater(g, delay)
    }

    private fun retryLater(g: Int, delayMs: Long) {
        synchronized(lock) { if (g != gen || !wanted) return }
        handler.removeCallbacks(retryTask)
        handler.postDelayed(retryTask, delayMs)
    }
}
