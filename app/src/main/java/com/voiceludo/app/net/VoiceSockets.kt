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
// Game (Ludo) rooms ki awaz abhi purane main /ws par hi hai.
// ============================================================================
object VoiceSockets {
    private val client = OkHttpClient.Builder()
        .pingInterval(4, TimeUnit.SECONDS)      // pong na aaye to ~4-8 sec mein socket dead -> foran reconnect
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile private var roomId: String? = null

    private fun url(mode: String): String? {
        val rid = roomId ?: return null
        val token = BackendClient.authToken ?: return null
        val base = HTTP_BASE.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        return "$base/ws/room/${Uri.encode(rid)}/$mode?token=${Uri.encode(token)}"
    }

    // Server se aane wala binary = [1 byte: seat][payload] — wahi format jo VoiceEngine.onIncoming leta hai.
    private val listen = ReconnectingSocket("VoiceListen", client, { url("listen") }, onBinary = { VoiceEngine.onIncoming(it) })
    private val speak = ReconnectingSocket("VoiceSpeak", client, { url("speak") })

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

    // true = frame SPEAK socket se chala gaya (purane /ws wale raste par bhejne ki zaroorat nahi).
    // ~16 frame (~320 ms) se zyada peeche ho jayein to naye frame chhod do (ADPCM frame khud-mukammal hai, drop se awaaz nahi bigadti)
    fun sendFrame(data: ByteArray): Boolean = speak.send(data, maxBacklogBytes = 16 * 170L)
}
