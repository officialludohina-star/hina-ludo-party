package com.voiceludo.app.ui.voiceparty.youtube

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voiceludo.app.net.YouTubeLink
import com.voiceludo.app.net.YtEvent
import org.json.JSONObject

// ============================================================================
// YouTube co-watch sync controller (main thread par hi use karein).
//
// Rules:
//  1. Echo guard : senderId apna ho to event ignore (server sender ko echo nahi karta, phir bhi check).
//  2. Seq guard  : seq <= lastAppliedSeq ho to purana/duplicate, drop. yt_sync hamesha accept
//                  (wo poora snapshot hai) aur lastAppliedSeq ko aage le jata hai.
//  3. Remote lock: remote command apply karte waqt isApplyingRemoteSync = true.
//                  Player ke callbacks (state/tick) KABHI WebSocket par broadcast nahi karte.
//                  Broadcast sirf user ki apni action (localLoad / localPlayPause / localSeek)
//                  se hota hai. Lock ensure karta hai ki remote command ka player-reaction
//                  "user ne kiya" na samjha jaye (echo / duplicate loop se bachav).
//                  Lock 2.5 sec mein safety se khul jata hai agar player expected state na de.
//  4. Permission : control sirf owner/admin/mic seat walon ke paas (screen canControl check karti hai).
//                  Server reject kare to onServerError() local state ko pehle wale state par rollback karta hai.
//  5. Privacy    : search/browsing local hai. Room mein sirf load/play/pause/seek jaata hai.
// ============================================================================
class YouTubeSyncController(context: Context) {

    // ---- UI state (Compose recompose hota hai jab ye badlein) ----
    var videoId by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var currentTime by mutableStateOf(0.0); private set
    var duration by mutableStateOf(0.0); private set
    var statusText by mutableStateOf(""); private set

    // ---- Sync state ----
    var roomId: String? = null; private set
    var lastAppliedSeq: Long = 0L; private set
    @Volatile var isApplyingRemoteSync: Boolean = false; private set

    // Local action ko server par bhejne ka callback (screen BackendClient.sendYt se jodegi)
    var send: ((type: String, videoId: String, position: Double, autoplay: Boolean) -> Unit)? = null

    private class Known(val videoId: String, val position: Double, val playing: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private var releaseLockTask: Runnable? = null
    private var lastLocalSentAt = 0L
    private var known: Known? = null      // room ka aakhri state (accepted remote + apni action)
    private var rollback: Known? = null   // apni aakhri action se PEHLE wala state (reject hone par yahan wapas)

    // Page load hone se pehle JS commands (ytLoad...) yahan jama hoti hain, page ready hote hi chalti hain.
    // Bina iske remote user ke liye pehla yt_load gum ho jata tha (WebView naya bana, ytLoad abhi define nahi).
    private var pageReady = false
    private val pendingJs = ArrayList<String>()

    // Player WebView. JS callbacks background thread se aate hain, isliye main par post karte hain.
    val webView: WebView = createYouTubeWebView(
        context,
        onMsg = { json -> main.post { onPlayerMessage(json) } },
        onPageReady = { main.post { onPageReady() } }
    )

    private fun onPageReady() {
        pageReady = true
        val list = pendingJs.toList()
        pendingJs.clear()
        list.forEach { webView.evaluateJavascript(it, null) }
    }

    // ------------------------------------------------------------------
    // Room lifecycle
    // ------------------------------------------------------------------
    fun setRoom(id: String?) {
        if (id == roomId) return
        roomId = id
        lastAppliedSeq = 0L
        known = null
        rollback = null
        releaseRemoteLock()
        if (id == null) {
            videoId = null
            playing = false
            runJs("ytStop()")
        }
    }

    fun destroy() {
        pendingJs.clear()
        releaseRemoteLock()
        webView.stopLoading()
        webView.destroy()
    }

    // ------------------------------------------------------------------
    // Server se aaya event (BackendClient listener se; main thread par)
    // ------------------------------------------------------------------
    fun onRemote(ev: YtEvent, myId: String?) {
        if (roomId == null || ev.roomId != roomId) return
        if (ev.senderId.isNotEmpty() && ev.senderId == myId) return                 // 1. echo guard
        if (ev.type != "yt_sync" && ev.seq > 0 && ev.seq <= lastAppliedSeq) return  // 2. seq guard
        if (ev.seq > 0) lastAppliedSeq = maxOf(lastAppliedSeq, ev.seq)

        val vid = ev.videoId.ifEmpty { videoId.orEmpty() }
        if (!YouTubeLink.isValidId(vid)) return

        val willPlay = when (ev.type) {
            "yt_load"  -> ev.autoplay
            "yt_play"  -> true
            "yt_pause" -> false
            "yt_seek"  -> playing          // seek ke baad state wahi rahe
            "yt_sync"  -> ev.autoplay      // late joiner: server ka current state
            else       -> return
        }

        // Latency compensation: server ne jab event bheja, us ke baad ka waqt position mein jod do
        // (sirf chalte video ke liye). Clock skew bade ho to compensation skip (safe).
        var pos = ev.position.coerceAtLeast(0.0)
        if (willPlay && ev.serverTs > 0) {
            val lagMs = System.currentTimeMillis() - ev.serverTs
            if (lagMs in 0..MAX_LAG_MS) pos += lagMs / 1000.0
        }

        val needLoad = ev.type == "yt_load" || vid != videoId
        applyRemote(vid, pos, willPlay, needLoad)
    }

    // Server ka error. Agar hamari hi action ke turant baad aaya ho to true (state rollback ho chuka).
    // Server ka permission-denied wala text ya yt_error jo bhi ho, yeh window mein handle hota hai.
    fun onServerError(message: String): Boolean {
        if (System.currentTimeMillis() - lastLocalSentAt > REJECT_WINDOW_MS) return false
        lastLocalSentAt = 0L
        statusText = message.ifBlank { "You do not have permission to control the video" }
        rollback?.let { r -> applyRemote(r.videoId, r.position, r.playing, r.videoId != videoId) }
        rollback = null
        return true
    }

    // ------------------------------------------------------------------
    // Local user actions (sirf yahin se broadcast hota hai)
    // ------------------------------------------------------------------
    fun localLoad(id: String, autoplay: Boolean = true) {
        if (!YouTubeLink.isValidId(id)) { statusText = "This is not a valid YouTube link"; return }
        videoId = id
        runJs("ytLoad('$id', 0, $autoplay)")
        emit("yt_load", id, 0.0, autoplay)
    }

    fun localPlayPause(play: Boolean) {
        getTime { t ->
            runJs("ytApply($t, $play)")
            emit(if (play) "yt_play" else "yt_pause", videoId, t, play)
        }
    }

    fun localSeek(toSec: Double) {
        val t = toSec.coerceAtLeast(0.0)
        runJs("ytApply($t, $playing)")
        emit("yt_seek", videoId, t, playing)
    }

    fun note(msg: String) { statusText = msg }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------
    private fun applyRemote(vid: String, pos: Double, play: Boolean, load: Boolean) {
        beginRemoteLock()
        if (load) {
            videoId = vid
            runJs("ytLoad('$vid', $pos, $play)")
        } else {
            runJs("ytApply($pos, $play)")
        }
        known = Known(vid, pos, play)
    }

    private fun emit(type: String, vid: String?, pos: Double, autoplay: Boolean) {
        val v = vid ?: return
        if (roomId == null) return
        lastLocalSentAt = System.currentTimeMillis()
        rollback = known
        known = Known(v, pos, autoplay)
        send?.invoke(type, v, pos, autoplay)
    }

    // Player callbacks: sirf UI state update. Broadcast kabhi nahi.
    private fun onPlayerMessage(o: JSONObject) {
        when (o.optString("ev")) {
            "tick" -> {
                currentTime = o.optDouble("t", currentTime)
                duration = o.optDouble("d", duration)
            }
            "state" -> onPlayerState(
                state = o.optInt("state", -99),
                time = o.optDouble("time", currentTime),
                dur = o.optDouble("duration", duration)
            )
            "error" -> statusText = errorText(o.optInt("code"))
        }
    }

    // YouTube IFrame error codes (100 / 101 / 150 / 152 / 153)
    private fun errorText(code: Int): String = when (code) {
        100 -> "Video not found, or it is private or removed"
        101, 150 -> "The owner of this video does not allow it to be played in other apps. Please choose another video"
        152, 153 -> "This video cannot be played here (player setup error $code). Please try another video"
        else -> "Could not play this video (code $code)"
    }

    // YT state: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
    private fun onPlayerState(state: Int, time: Double, dur: Double) {
        currentTime = time
        duration = dur
        playing = state == 1
        if (isApplyingRemoteSync && (state == 1 || state == 2 || state == 5)) releaseRemoteLock()
        if (state == 0) statusText = "Video ended"
    }

    private fun beginRemoteLock() {
        releaseRemoteLock()
        isApplyingRemoteSync = true
        val r = Runnable { isApplyingRemoteSync = false; releaseLockTask = null }
        releaseLockTask = r
        main.postDelayed(r, REMOTE_LOCK_MAX_MS)
    }

    private fun releaseRemoteLock() {
        releaseLockTask?.let { main.removeCallbacks(it) }
        releaseLockTask = null
        isApplyingRemoteSync = false
    }

    private fun getTime(cb: (Double) -> Unit) {
        if (!pageReady) { cb(currentTime); return }
        webView.evaluateJavascript("ytGetTime()") { raw ->
            cb(raw?.trim('"')?.toDoubleOrNull() ?: currentTime)
        }
    }

    private fun runJs(js: String) {
        if (!pageReady) { pendingJs.add(js); return }
        webView.evaluateJavascript(js, null)
    }

    // Compose ke DisposableEffect se controller band hone par WebView bhi band
    companion object {
        private const val MAX_LAG_MS = 10_000L
        private const val REJECT_WINDOW_MS = 3_000L
        private const val REMOTE_LOCK_MAX_MS = 2_500L
    }
}
