package com.voiceludo.app.ui.voiceparty.youtube

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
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
// Ek room = ek hi YouTube video. Video chunna aur play/pause/seek SIRF room ke owner aur admins kar sakte hain
// (server bhi yahi check karta hai). Baaki sab members dekhte hain aur sync hote hain.
//
// Rules:
//  1. Echo guard : server loader ko bhi yt_load bhejta hai (title/duration ke liye); by_game_id apna ho to us event ko
//                  dobara apply nahi karte (warna video restart hoti). Seq phir bhi aage badhta hai.
//  2. Seq guard  : seq <= lastAppliedSeq ho to purana/duplicate, drop. Snapshot (sync=true: room mein aate hi / reconnect)
//                  hamesha accept hota hai aur wahi video chal rahi ho to reload nahi hota, sirf position/state theek hoti hai.
//  3. Remote lock: remote command apply karte waqt isApplyingRemoteSync = true.
//                  Player ke callbacks (state/tick) KABHI WebSocket par broadcast nahi karte.
//                  Broadcast sirf user ki apni action (localLoad / localPlayPause / localSeek) se hota hai.
//                  Lock 2.5 sec mein safety se khul jata hai agar player expected state na de.
//  4. Permission : control sirf owner/admin (screen canControl check karti hai).
//                  Server reject kare to onServerError() local state ko pehle wale state par rollback karta hai.
//  5. Privacy    : search/browsing local hai. Room mein sirf load/play/pause/seek jaata hai.
//  6. Player init: YT.Player tabhi banta hai jab WebView ki size >= 200px ho (onWebViewSized -> ytInit).
//                  12 sec mein player ready na ho to page ek baar reload; phir bhi na ho to screen par wajah likhi aati hai.
// ============================================================================
// Subtitle / audio language ki ek entry (key = language code, audio ke liye index)
class YtTrack(val key: String, val name: String)

class YouTubeSyncController(context: Context) {

    // ---- YouTube search/browse WebView: panel band hone par destroy NAHI hota (pehli search + page wahin rehta hai) ----
    // Room chhodne / controller destroy par hi khatam. Panel dobara khule to wahi WebView wapas lagta hai.
    private val browseCtx: Context = context.applicationContext
    private var browseView: android.webkit.WebView? = null
    private var browsePick: (String) -> Unit = {}
    fun obtainBrowse(onPick: (String) -> Unit): android.webkit.WebView {
        browsePick = onPick
        browseView?.let { return it }
        val wv = createYouTubeBrowseWebView(browseCtx) { id -> browsePick(id) }
        browseView = wv
        return wv
    }

    // ---- UI state (Compose recompose hota hai jab ye badlein) ----
    var videoId by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var currentTime by mutableStateOf(0.0); private set
    var duration by mutableStateOf(0.0); private set
    var statusText by mutableStateOf(""); private set
    // Owner ke liye Prev / Next (sirf is phone par uski chalayi hui videos ki list; server ko iska pata nahi)
    var hasPrev by mutableStateOf(false); private set
    var hasNext by mutableStateOf(false); private set

    // Subtitles / audio language: har user apni marzi se badalta hai (local, room mein sync nahi hota)
    var captionTracks by mutableStateOf<List<YtTrack>>(emptyList()); private set
    var captionCurrent by mutableStateOf(""); private set          // "" = subtitles off
    var audioTracks by mutableStateOf<List<YtTrack>>(emptyList()); private set
    var audioCurrent by mutableStateOf(-1); private set
    private var trackRefreshTask: Runnable? = null
    private var trackTries = 0   // audio languages aksar video chalne ke kuch second baad aati hain: kuch dafa dobara poochho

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
    private var destroyed = false

    // Owner ki chalayi hui videos (Prev / Next ke liye)
    private val history = ArrayList<String>()
    private var historyIdx = -1

    // Page load hone se pehle JS commands (ytLoad...) yahan jama hoti hain, page ready hote hi chalti hain.
    private var pageReady = false
    private val pendingJs = ArrayList<String>()

    // Player ka lifecycle: page ready + size theek -> ytInit -> (api) -> ready
    private var sizeOk = false
    private var initSent = false
    private var playerReady = false
    private var retried = false
    private val watchdog = Runnable { onWatchdog() }

    // Player WebView. JS callbacks background thread se aate hain, isliye main par post karte hain.
    val webView: WebView = createYouTubeWebView(
        context,
        onMsg = { json -> main.post { onPlayerMessage(json) } },
        onPageReady = { main.post { onPageReady() } },
        onSized = { w, h -> main.post { onWebViewSized(w, h) } },
        onDiag = { msg, fatal -> main.post { onDiag(msg, fatal) } }
    )

    // ------------------------------------------------------------------
    // Page / player lifecycle
    // ------------------------------------------------------------------
    private fun onPageReady() {
        if (destroyed) return
        pageReady = true
        val list = pendingJs.toList()
        pendingJs.clear()
        list.forEach { webView.evaluateJavascript(it, null) }
        requestInit()
    }

    private fun onWebViewSized(w: Int, h: Int) {
        if (destroyed) return
        sizeOk = w >= YT_MIN_PLAYER_PX && h >= YT_MIN_PLAYER_PX
        if (!sizeOk) return
        requestInit()
        if (initSent) runJs("ytResize($w, $h)")   // size badli: player ko explicit px size do
    }

    private fun requestInit() {
        if (!pageReady || !sizeOk || initSent) return
        initSent = true
        webView.evaluateJavascript("ytInit(${webView.width}, ${webView.height})", null)   // WebView ki asli pixel size ke saath
        main.removeCallbacks(watchdog)
        main.postDelayed(watchdog, INIT_TIMEOUT_MS)
    }

    private fun onWatchdog() {
        if (destroyed || playerReady) return
        if (!retried) {
            retried = true
            Log.w(TAG, "player not ready in ${INIT_TIMEOUT_MS}ms - reloading page once")
            reloadPage()
            return
        }
        statusText = "YouTube player could not start. Check your internet and update \"Android System WebView\", then reopen the room."
    }

    // WebView page dobara (video ka state yaad rakh kar)
    private fun reloadPage() {
        pageReady = false
        initSent = false
        playerReady = false
        main.removeCallbacks(watchdog)
        val k = known
        pendingJs.clear()
        if (k != null && YouTubeLink.isValidId(k.videoId)) {
            pendingJs.add("ytLoad('${k.videoId}', ${num(currentTime)}, ${k.playing})")
        }
        loadYouTubePage(webView)
    }

    private fun onDiag(msg: String, fatal: Boolean) {
        Log.w(TAG, msg)
        if (fatal && !playerReady && !destroyed) statusText = msg
    }

    // ------------------------------------------------------------------
    // Room lifecycle
    // ------------------------------------------------------------------
    fun setRoom(id: String?) {
        if (id == roomId) return
        val hadRoom = roomId != null
        roomId = id
        lastAppliedSeq = 0L
        known = null
        rollback = null
        releaseRemoteLock()
        // Room badla ya chhoda: purane room ki video yahan na chale (na awaz aaye), aur uski Prev/Next history bhi na rahe.
        // Naye room ki video (agar chal rahi ho) server ka snapshot (sync) laa kar load kar deta hai.
        history.clear()
        historyIdx = -1
        updateNav()
        if (hadRoom || id == null) applyStopped()
    }

    fun destroy() {
        destroyed = true
        pendingJs.clear()
        main.removeCallbacks(watchdog)
        releaseRemoteLock()
        webView.stopLoading()
        webView.destroy()
        browseView?.let { b ->
            (b.parent as? android.view.ViewGroup)?.removeView(b)
            b.stopLoading()
            b.destroy()
        }
        browseView = null
    }

    // ------------------------------------------------------------------
    // Server se aaya event (BackendClient listener se; main thread par)
    // ------------------------------------------------------------------
    fun onRemote(ev: YtEvent, myGameId: Long) {
        if (destroyed || roomId == null || ev.roomId != roomId) return
        if (!ev.sync && ev.seq > 0 && ev.seq <= lastAppliedSeq) return              // 2. seq guard
        if (ev.seq > 0) lastAppliedSeq = maxOf(lastAppliedSeq, ev.seq)
        if (!ev.sync && myGameId > 0L && ev.senderId == myGameId.toString()) return  // 1. echo guard

        // Owner ne video band ki: sab ke liye video screen hat jati hai
        if (ev.type == "yt_stop") {
            applyStopped()
            return
        }

        val vid = ev.videoId.ifEmpty { videoId.orEmpty() }
        if (!YouTubeLink.isValidId(vid)) return

        val willPlay = when (ev.type) {
            "yt_load", "yt_sync" -> ev.autoplay  // server ka "playing"
            "yt_play"  -> true
            "yt_pause" -> false
            "yt_seek"  -> ev.autoplay            // seek ke baad state wahi jo server ne bheji
            else       -> return
        }

        // Latency compensation: server ne jab event bheja, us ke baad ka waqt position mein jod do
        // (sirf chalte video ke liye). Clock skew bade ho to compensation skip (safe).
        var pos = ev.position.coerceAtLeast(0.0)
        if (willPlay && ev.serverTs > 0) {
            val lagMs = System.currentTimeMillis() - ev.serverTs
            if (lagMs in 0..MAX_LAG_MS) pos += lagMs / 1000.0
        }

        // Snapshot (sync) aur wahi video pehle se chal rahi ho to reload nahi, sirf seek/state theek karo.
        val needLoad = vid != videoId || (ev.type == "yt_load" && !ev.sync)
        applyRemote(vid, pos, willPlay, needLoad)
    }

    // Server ka error. Agar hamari hi action ke turant baad aaya ho to true (state rollback ho chuka).
    fun onServerError(message: String): Boolean {
        if (System.currentTimeMillis() - lastLocalSentAt > REJECT_WINDOW_MS) return false
        lastLocalSentAt = 0L
        statusText = message.ifBlank { "Only the room owner and deputy owner can control the video" }
        rollback?.let { r -> applyRemote(r.videoId, r.position, r.playing, r.videoId != videoId) }
        rollback = null
        return true
    }

    // ------------------------------------------------------------------
    // Local user actions (sirf owner/admin; sirf yahin se broadcast hota hai)
    // ------------------------------------------------------------------
    fun localLoad(id: String, autoplay: Boolean = true) {
        if (!YouTubeLink.isValidId(id)) { statusText = "This is not a valid YouTube link"; return }
        // History: aage ki list kaat kar nayi video jodo (same video baar baar nahi)
        if (historyIdx < history.size - 1) history.subList(historyIdx + 1, history.size).clear()
        if (history.lastOrNull() != id) history.add(id)
        historyIdx = history.size - 1
        updateNav()
        loadNow(id, autoplay)
    }

    private fun loadNow(id: String, autoplay: Boolean) {
        statusText = ""
        clearTracks()
        videoId = id
        currentTime = 0.0
        runJs("ytLoad('$id', 0, $autoplay)")
        emit("yt_load", id, 0.0, autoplay)
    }

    // Pichli video (owner/admin). Na ho to false.
    fun localPrev(): Boolean {
        if (historyIdx <= 0) return false
        historyIdx--
        updateNav()
        loadNow(history[historyIdx], true)
        return true
    }

    // Agli video (owner/admin). List mein aage kuch na ho to false -> screen YouTube chunne wala panel kholti hai.
    fun localNext(): Boolean {
        if (historyIdx >= history.size - 1) return false
        historyIdx++
        updateNav()
        loadNow(history[historyIdx], true)
        return true
    }

    // Video band: sab ke liye (server yt_stop sab ko bhejta hai). Sirf owner ka button yahan tak pahunchta hai.
    fun localClose() {
        val v = videoId ?: return
        val rid = roomId
        applyStopped()
        history.clear()
        historyIdx = -1
        updateNav()
        if (rid != null) send?.invoke("yt_stop", v, 0.0, false)
    }

    private fun applyStopped() {
        releaseRemoteLock()
        clearTracks()
        runJs("ytStop()")
        videoId = null
        playing = false
        currentTime = 0.0
        duration = 0.0
        statusText = ""
        known = null
        rollback = null
    }

    private fun updateNav() {
        hasPrev = historyIdx > 0
        hasNext = historyIdx < history.size - 1
    }

    fun localPlayPause(play: Boolean) {
        getTime { t ->
            runJs("ytApply(${num(t)}, $play)")
            emit(if (play) "yt_play" else "yt_pause", videoId, t, play)
        }
    }

    fun localSeek(toSec: Double) {
        val t = toSec.coerceAtLeast(0.0)
        runJs("ytApply(${num(t)}, $playing)")
        emit("yt_seek", videoId, t, playing)
    }

    fun note(msg: String) { statusText = msg }

    // WebView window se hat kar wapas lagi (Keep ke baad room mein wapas): agar room ki video chal rahi thi to dobara play (seek nahi).
    fun resyncAfterReattach() {
        val k = known ?: return
        if (destroyed || !k.playing || videoId == null) return
        main.postDelayed({
            if (!destroyed && playerReady && !playing && (duration <= 0.0 || duration - currentTime > 2.0)) runJs("ytApply(-1, true)")
        }, 600)
    }

    // ---- Subtitles / audio language (local) ----
    fun refreshTracks() { runJs("ytTracks()") }

    fun setCaption(code: String) {
        val safe = code.filter { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }
        captionCurrent = safe
        runJs("ytSetCaption('$safe')")
        main.postDelayed({ if (!destroyed) refreshTracks() }, 800)
    }

    fun setAudio(index: Int) {
        if (index < 0) return
        audioCurrent = index
        runJs("ytSetAudio($index)")
        main.postDelayed({ if (!destroyed) refreshTracks() }, 800)
    }

    private fun clearTracks() {
        captionTracks = emptyList(); captionCurrent = ""
        audioTracks = emptyList(); audioCurrent = -1
        trackTries = 0
    }

    // Video chalne ke thodi der baad YouTube se available subtitle/audio languages poochho
    private fun scheduleTrackRefresh() {
        trackRefreshTask?.let { main.removeCallbacks(it) }
        if (trackTries >= 5) return
        trackTries++
        val r = Runnable { if (!destroyed) { refreshTracks(); if (audioTracks.size < 2) scheduleTrackRefresh() } }
        trackRefreshTask = r
        main.postDelayed(r, 2000L * trackTries)
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------
    private fun applyRemote(vid: String, pos: Double, play: Boolean, load: Boolean) {
        beginRemoteLock()
        if (load) {
            clearTracks()
            videoId = vid
            runJs("ytLoad('$vid', ${num(pos)}, $play)")
        } else {
            runJs("ytApply(${num(pos)}, $play)")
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
        if (destroyed) return
        when (o.optString("ev")) {
            "api" -> Log.d(TAG, "YouTube API loaded")
            "ready" -> {
                playerReady = true
                main.removeCallbacks(watchdog)
                Log.d(TAG, "player ready")
            }
            "tick" -> {
                currentTime = o.optDouble("t", currentTime)
                duration = o.optDouble("d", duration)
            }
            "state" -> {
                val st = o.optInt("state", -99)
                onPlayerState(
                    state = st,
                    time = o.optDouble("time", currentTime),
                    dur = o.optDouble("duration", duration)
                )
            }
            "tracks" -> {
                val caps = o.optJSONArray("caps")
                captionTracks = (0 until (caps?.length() ?: 0)).mapNotNull { i ->
                    caps?.optJSONObject(i)?.let { YtTrack(it.optString("code"), it.optString("name")) }
                }.filter { it.key.isNotEmpty() }
                captionCurrent = o.optString("cap", "")
                val aud = o.optJSONArray("audio")
                audioTracks = (0 until (aud?.length() ?: 0)).mapNotNull { i ->
                    aud?.optJSONObject(i)?.let { YtTrack(it.optInt("idx", i).toString(), it.optString("name")) }
                }
                audioCurrent = o.optInt("audioCur", -1)
            }
            "error" -> statusText = errorText(o.optInt("code"))
            "blocked" -> statusText = "Autoplay was blocked. Tap Play."
            "apifail" -> if (!playerReady) statusText = "Cannot reach YouTube. Check your internet connection."
            "jserror" -> Log.w(TAG, "js error: ${o.optString("msg")}")
        }
    }

    // YouTube IFrame error codes (2 / 5 / 100 / 101 / 150 / 152 / 153)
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
        if (state == 1) {
            statusText = ""
            nudgeRepaint()
            if (audioTracks.size < 2) scheduleTrackRefresh()
        }
        if (isApplyingRemoteSync && (state == 1 || state == 2 || state == 5)) releaseRemoteLock()
        if (state == 0) statusText = "Video ended"
    }

    // Video chalte hi WebView ko layout + repaint karao (kuch phones par pehla frame tab tak nahi banta jab tak view invalidate na ho)
    private fun nudgeRepaint() {
        if (destroyed) return
        val kick = Runnable {
            if (!destroyed) {
                webView.onResume()
                webView.requestLayout()
                webView.invalidate()
                runJs("ytResize(${webView.width}, ${webView.height})")
            }
        }
        main.post(kick)
        main.postDelayed(kick, 600)
        main.postDelayed(kick, 2000)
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
        if (!pageReady || !playerReady) { cb(currentTime); return }
        webView.evaluateJavascript("ytGetTime()") { raw ->
            cb(raw?.trim('"')?.toDoubleOrNull() ?: currentTime)
        }
    }

    private fun runJs(js: String) {
        if (destroyed) return
        if (!pageReady) { pendingJs.add(js); return }
        webView.evaluateJavascript(js, null)
    }

    // JS mein number dalne se pehle: NaN/Infinity kabhi nahi
    private fun num(d: Double): String = if (d.isNaN() || d.isInfinite()) "0" else d.toString()

    companion object {
        private const val TAG = "YouTubeSync"
        private const val MAX_LAG_MS = 10_000L
        private const val REJECT_WINDOW_MS = 3_000L
        private const val REMOTE_LOCK_MAX_MS = 2_500L
        private const val INIT_TIMEOUT_MS = 12_000L
    }
}
