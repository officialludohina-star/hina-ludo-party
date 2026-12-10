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

    private fun url(mode: String): String? {
        val rid = roomId ?: return null
        val token = BackendClient.authToken ?: return null
        val base = VOICE_WS_BASE.trimEnd('/')
        return "$base/ws/room/${Uri.encode(rid)}/$mode?token=${Uri.encode(token)}"
    }

    // Server se aane wala binary = [1 byte: seat][payload] — wahi format jo VoiceEngine.onIncoming leta hai.
    private val listen = ReconnectingSocket("VoiceListen", client, { url("listen") }, onBinary = { VoiceEngine.onIncoming(it) }, authRetryMs = 4000L)
    private val speak = ReconnectingSocket("VoiceSpeak", client, { url("speak") }, authRetryMs = 4000L)

    // party_state aane par (BackendClient.parse se): room mein ho to sunna chalu; seat ho to bolna bhi.
    @Synchronized
    fun onPartyState(room: String, mySeat: Int) {
        if (roomId != room) {
            listen.stop()
            speak.stop()
            roomId = room
        }
        listen.start()
        if (mySeat >= 0) speak.start() else speak.stop()
    }

    // Game (Ludo) room: matched / resumed aate hi — sunna aur bolna dono chalu (mic ki ijazat voice server khud check karta hai).
    @Synchronized
    fun onGameRoom(room: String) {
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
