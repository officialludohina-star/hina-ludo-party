package com.voiceludo.app.net

import android.net.Uri
import com.voiceludo.app.audio.VoiceEngine
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

// ============================================================================
// Party room ki awaz ke liye alag-alag WebSockets (backend ws_voice.go):
//   LISTEN  wss://<host>/ws/room/<roomID>/listen?token=...   sirf sunna (room mein aate hi chalu)
//   SPEAK   wss://<host>/ws/room/<roomID>/speak?token=...    sirf bolna (sirf mic seat par baithte hi)
// Dono ReconnectingSocket hain: net jaye/aaye to khud foran reconnect. Seat chhodte hi SPEAK band.
// Game (Ludo) rooms ki awaz bhi ab yahin se guzarti hai (room id = game ka room_id) — main /ws par ab koi awaz nahi.
// Awaz ka host main backend se ALAG hai (naya voice server); woh main se sirf API ke zariye poochta hai (verify-user).
// ============================================================================

// Naya voice server (Railway par alag service). Deploy ke baad apna domain yahan likho — poore app mein sirf yahi ek jagah.
// Format: "wss://<voice-host>" (aakhir mein / nahi, /ws bhi nahi).
private const val VOICE_WS_BASE = "wss://voiceservergame-production.up.railway.app"
object VoiceSockets {
    // Network Test (Settings) ke liye: voice server ka https pata
    val HTTP_BASE: String get() = VOICE_WS_BASE.trimEnd('/').replaceFirst("wss://", "https://").replaceFirst("ws://", "http://")
    private val client = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
        // 4 sec bohat kam tha: door ke mulkon (Iraq / Europe) se Singapore tak net ke jhatkon mein pong 4 sec se late aata
        // to socket baar baar tootta (har baar awaaz ruk-ti). 10 sec: asli mara hua socket phir bhi ~10-20 sec mein pakda jata hai,
        // aur bolne wala atka socket ReconnectingSocket.send ka 3 sec watchdog pakadta hai.
        .pingInterval(10, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile private var roomId: String? = null
    @Volatile private var mySeat = -1
    @Volatile private var othersMicOn = false
    @Volatile private var lastListenRx = 0L
    @Volatile private var lastListenKick = 0L
    @Volatile private var lastNoSeatKick = 0L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private fun now() = android.os.SystemClock.elapsedRealtime()

    private fun url(mode: String): String? {
        val rid = roomId ?: return null
        val token = BackendClient.authToken ?: return null
        val base = VOICE_WS_BASE.trimEnd('/')
        return "$base/ws/room/${Uri.encode(rid)}/$mode?token=${Uri.encode(token)}"
    }

    // Server se aane wala binary = [1 byte: seat][payload] — wahi format jo VoiceEngine.onIncoming leta hai.
    private val listen = ReconnectingSocket(
        "VoiceListen", client, { url("listen") },
        onBinary = { lastListenRx = now(); VoiceEngine.onIncoming(it) },
        onText = { lastListenRx = now() }, // "listening" hello / server keep-alive bhi zinda hone ka saboot
        authRetryMs = 4000L
    )
    private val speak = ReconnectingSocket("VoiceSpeak", client, { url("speak") }, onText = { onSpeakText(it) }, authRetryMs = 4000L)

    // FIX "mic on hai magar meri awaz jati nahi": voice server SPEAK socket ke shuru mein seat poochta hai. Seat baad mein
    // mili / badli / net toot kar wapis aayi to server purani baat ("seat nahi") par atka reh sakta tha aur har frame phenkta
    // ("no_seat"). App ke hisaab se seat HAI aur server "no_seat" bole -> SPEAK socket naya (server seat dobara poochta hai).
    private fun onSpeakText(t: String) {
        if (!t.contains("no_seat") || mySeat < 0) return
        val n = now()
        if (n - lastNoSeatKick < 6000L) return
        lastNoSeatKick = n
        main.post { speak.kick() }
    }

    // FIX "1-2 minute awaz aati hai phir band": LISTEN socket "zinda" dikhta hai (ping/pong chal rahe) magar server ki
    // taraf se awaz aana band (server ne listener chhod diya / raasta atka). Koi aur mic par KHULA hai aur 20 sec se is
    // socket par kuch nahi aaya -> naya LISTEN socket (zyada se zyada 45 sec mein ek baar; chup bolne wale par bhi nuksan nahi).
    private val watchdog = object : Runnable {
        override fun run() {
            val n = now()
            if (listen.wanted) {
                if (listen.connected && othersMicOn && n - lastListenRx > 20_000L && n - lastListenKick > 45_000L) {
                    lastListenKick = n
                    lastListenRx = n
                    listen.kick()
                }
                main.postDelayed(this, 5000L)
            }
        }
    }
    private fun armWatchdog() {
        main.removeCallbacks(watchdog)
        lastListenRx = now()
        main.postDelayed(watchdog, 5000L)
    }

    // party_state aane par (BackendClient.parse se): room mein ho to sunna chalu; seat ho to bolna bhi.
    @Synchronized
    fun onPartyState(room: String, mySeat: Int, othersMicOn: Boolean = false) {
        val wasSeat = this.mySeat
        this.mySeat = mySeat
        this.othersMicOn = othersMicOn
        if (roomId != room) {
            listen.stop()
            speak.stop()
            roomId = room
        }
        if (!listen.wanted) armWatchdog()
        listen.start()
        if (mySeat >= 0) {
            // Seat BADLI (ya abhi mili) aur SPEAK pehle se chal raha tha: naya socket taake server nayi seat jaane
            if (wasSeat >= 0 && wasSeat != mySeat && speak.wanted) speak.kick() else speak.start()
        } else speak.stop()
    }

    // Game (Ludo) room: matched / resumed aate hi — sunna aur bolna dono chalu (mic ki ijazat voice server khud check karta hai).
    @Synchronized
    fun onGameRoom(room: String) {
        mySeat = -1
        othersMicOn = false
        if (roomId != room) {
            listen.stop()
            speak.stop()
            roomId = room
        }
        listen.start()
        speak.start()
    }

    @Synchronized
    fun leaveRoom() {
        roomId = null
        mySeat = -1
        othersMicOn = false
        main.removeCallbacks(watchdog)
        listen.stop()
        speak.stop()
    }

    // Network badla / app background se wapis aayi — dono sockets foran naye.
    fun kick() {
        listen.kick()
        speak.kick()
    }

    // Login/auth hone ke baad: jo socket gira hua hai (jaise token ghalat tha) usay dobara try karo.
    fun kickIfDown() {
        listen.kickIfDown()
        speak.kickIfDown()
    }

    // true = frame SPEAK socket se chala gaya (ya jaan-boojh kar chhoda gaya); false = SPEAK socket abhi juda nahi.
    // ~16 frame (~320 ms) se zyada peeche ho jayein to naye frame chhod do (Opus frame ~55-70 byte ka hota hai; receiver ka PLC/FEC gum frame sambhal leta hai)
    fun sendFrame(data: ByteArray): Boolean = speak.send(data, maxBacklogBytes = 16 * 70L)
}
