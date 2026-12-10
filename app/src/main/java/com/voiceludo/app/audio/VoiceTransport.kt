package com.voiceludo.app.audio

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

// ============================================================================
// Voice ke liye do alag WebSockets (game/auth wale /ws se bilkul alag, taake wahan ka traffic awaz ko na roke):
//   SPEAK  : app -> server, sirf upload.   Frame: [2 byte seq][opus]
//   LISTEN : server -> app, sirf download. Frame: [1 byte slot][2 byte seq][opus]
// Dono apne aap reconnect hote hain (backoff + jitter), network badalne par foran dobara judte hain.
// ============================================================================

// Backend ke raste yahin ek jagah hain — agar Go server mein path / token ka tareeqa alag ho to sirf yeh object badlen.
object VoiceEndpoints {
    @Volatile var baseUrl: String = "wss://voice-party-bekend-sarver-production-a0c849ad.up.railway.app"
    const val LISTEN_PATH = "/listen"
    const val SPEAK_PATH = "/speak"

    // URL ke peeche lagne wala hissa, jaise "?token=...&room=..." (BackendClient ke session se bharen).
    @Volatile var queryProvider: () -> String = { "" }

    // Agar server socket khulte hi pehla TEXT message (login/room join) maangta hai to yahan se do; null = kuch nahi.
    @Volatile var helloProvider: (String) -> String? = { _ -> null }   // arg: "LISTEN" ya "SPEAK"

    internal fun url(path: String): String = baseUrl.trimEnd('/') + path + queryProvider()
}

object VoiceTransport {
    private const val TAG = "VoiceTransport"
    // SPEAK ki queue is se bhari ho (~30 packet) to naya packet hata do — purani awaz late bhejne se behtar hai.
    private const val MAX_SEND_QUEUE_BYTES = 2_000L
    private const val MAX_BACKOFF_MS = 8_000L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)          // websocket: read timeout nahi
            .pingInterval(15, TimeUnit.SECONDS)             // dead connection jaldi pakadne ke liye
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile private var onListenFrame: ((ByteArray) -> Unit)? = null
    private val listenSock = VoiceSocket("LISTEN", VoiceEndpoints.LISTEN_PATH) { b -> onListenFrame?.invoke(b) }
    private val speakSock = VoiceSocket("SPEAK", VoiceEndpoints.SPEAK_PATH, null)

    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var cm: ConnectivityManager? = null
    private var lastNetwork: Network? = null
    private var started = false

    @Synchronized
    fun start(ctx: Context, speak: Boolean, onListen: (ByteArray) -> Unit) {
        onListenFrame = onListen
        if (!started) {
            started = true
            registerNetworkWatcher(ctx.applicationContext)
        }
        listenSock.enable()
        setSpeakEnabled(speak)
    }

    fun setSpeakEnabled(on: Boolean) {
        if (on) speakSock.enable() else speakSock.disable()
    }

    @Synchronized
    fun stop() {
        started = false
        onListenFrame = null
        try { netCb?.let { cm?.unregisterNetworkCallback(it) } } catch (_: Exception) {}
        netCb = null; cm = null; lastNetwork = null
        listenSock.disable()
        speakSock.disable()
    }

    // false = bheja nahi (socket abhi juda nahi ya queue bhari) — frame chhor dena hi sahi hai.
    fun sendSpeak(frame: ByteString): Boolean = speakSock.send(frame)

    val listenConnected: Boolean get() = listenSock.connected
    val speakConnected: Boolean get() = speakSock.connected

    // WiFi <-> mobile data badalne par purana socket marta nahi dikhta (ping timeout tak) — naye network par foran dobara judo.
    private fun registerNetworkWatcher(app: Context) {
        try {
            val m = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm = m
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val prev = lastNetwork
                    lastNetwork = network
                    if (prev != null && prev != network) {
                        Log.d(TAG, "network changed -> reconnect")
                        listenSock.reconnectNow()
                        speakSock.reconnectNow()
                    } else if (prev == null) {
                        // pehli dafa: agar socket pehle se gir chuka hai to retry timer ka intezaar mat karo
                        listenSock.kick(); speakSock.kick()
                    }
                }
            }
            netCb = cb
            if (Build.VERSION.SDK_INT >= 24) {
                m.registerDefaultNetworkCallback(cb)
            } else {
                m.registerNetworkCallback(
                    NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "network watcher unavailable: ${e.message}")   // ACCESS_NETWORK_STATE na ho to bhi baqi sab chalta rahe
        }
    }

    private class VoiceSocket(
        private val name: String,
        private val path: String,
        private val onBinary: ((ByteArray) -> Unit)?
    ) {
        private val handler = Handler(Looper.getMainLooper())
        private val lock = Any()
        @Volatile private var ws: WebSocket? = null
        private var gen = 0
        private var attempt = 0
        @Volatile private var wanted = false
        @Volatile var connected = false
            private set

        private val retry = Runnable { open() }

        fun enable() { wanted = true; open() }

        fun disable() {
            wanted = false
            handler.removeCallbacks(retry)
            closeCurrent(cancel = false)
        }

        fun reconnectNow() {
            if (!wanted) return
            handler.removeCallbacks(retry)
            synchronized(lock) { attempt = 0 }
            closeCurrent(cancel = true)
            open()
        }

        // Retry timer ka intezaar kiye bagair, agar abhi juda nahi hai to foran koshish.
        fun kick() {
            if (wanted && !connected) { handler.removeCallbacks(retry); open() }
        }

        fun send(frame: ByteString): Boolean {
            val w = ws ?: return false
            if (!connected) return false
            if (w.queueSize() > MAX_SEND_QUEUE_BYTES) return false
            return w.send(frame)
        }

        private fun open() {
            synchronized(lock) {
                if (!wanted || ws != null) return
                val req = try {
                    Request.Builder().url(VoiceEndpoints.url(path)).build()
                } catch (e: Exception) {
                    Log.w(TAG, "$name bad url: ${e.message}")
                    scheduleRetryLocked()
                    return
                }
                val myGen = ++gen
                ws = client.newWebSocket(req, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (!isCurrent(myGen)) { webSocket.cancel(); return }
                        synchronized(lock) { attempt = 0 }
                        connected = true
                        try { VoiceEndpoints.helloProvider(name)?.let { webSocket.send(it) } } catch (_: Exception) {}
                        Log.d(TAG, "$name connected")
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        if (!isCurrent(myGen)) return
                        try { onBinary?.invoke(bytes.toByteArray()) } catch (e: Throwable) {
                            Log.w(TAG, "$name frame error: ${e.message}")
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        try { webSocket.close(1000, null) } catch (_: Exception) {}
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = down(myGen, "closed $code")

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = down(myGen, t.message ?: "failure")
                })
            }
        }

        private fun isCurrent(g: Int) = synchronized(lock) { g == gen }

        private fun down(g: Int, why: String) {
            synchronized(lock) {
                if (g != gen) return          // purana (band kiya hua) socket — ignore
                ws = null
                connected = false
                Log.d(TAG, "$name down: $why")
                scheduleRetryLocked()
            }
        }

        private fun scheduleRetryLocked() {
            if (!wanted) return
            val base = minOf(MAX_BACKOFF_MS, 300L shl minOf(attempt, 5))
            val delay = base + (0..250).random()
            attempt++
            handler.removeCallbacks(retry)
            handler.postDelayed(retry, delay)
        }

        private fun closeCurrent(cancel: Boolean) {
            val w: WebSocket?
            synchronized(lock) {
                gen++
                w = ws
                ws = null
                connected = false
            }
            try { if (cancel) w?.cancel() else w?.close(1000, "bye") } catch (_: Exception) {}
        }
    }
}
