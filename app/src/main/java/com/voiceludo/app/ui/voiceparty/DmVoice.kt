package com.voiceludo.app.ui.voiceparty

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.audio.VoiceEngine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import java.io.File

// ============================================================================
// DM Voice message
//   Neeche bar mein mic button -> tap = recording shuru (max 60 sec) -> Send (ya X = cancel).
//   Recording .m4a (AAC) -> POST /voice (BackendClient.uploadVoice) -> id -> DM mein token "[[VPVOICE|<id>|<sec>]]".
//   Chat mein token ki jagah play button + lehrein + waqt wala bubble. Sunna: GET /voice/<id> (backend dm_voice.go).
//   Server clip 30 din baad mita deta hai — phir bubble par tap se "no longer available".
// ============================================================================
object DmVoice {
    private const val P = "[[VPVOICE|"
    const val MAX_SECONDS = 60
    private val IdRe = Regex("^[0-9a-f]{24}$")

    data class Ref(val id: String, val seconds: Int) {
        val url: String get() = com.voiceludo.app.net.HTTP_BASE + "/voice/" + id
    }

    fun encode(id: String, seconds: Int) = "$P$id|${seconds.coerceIn(1, MAX_SECONDS)}]]"

    fun parse(text: String): Ref? {
        val t = text.trim()
        if (!t.startsWith(P) || !t.endsWith("]]")) return null
        val parts = t.removePrefix(P).removeSuffix("]]").split("|")
        if (parts.size != 2 || !IdRe.matches(parts[0])) return null
        val secs = parts[1].toIntOrNull() ?: return null
        return if (secs in 1..MAX_SECONDS) Ref(parts[0], secs) else null
    }

    fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
}

// Mic se recording (ek waqt mein ek). Room ka mic chal raha ho to pehle use rok do (VoiceEngine.pauseForDmRecording),
// warna Android 10+ par recording mein sirf khamoshi aati hai.
internal object DmVoiceRecorder {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val active: Boolean get() = rec != null

    // Room ka mic DM recording ke liye roko. Room chal raha ho to true (tab mic chhutne ke liye ~250 ms ruk kar start() karo).
    fun holdRoomMic(): Boolean {
        val running = VoiceEngine.isRunning
        VoiceEngine.pauseForDmRecording(true)
        return running
    }

    private fun releaseRoomMic() {
        VoiceEngine.pauseForDmRecording(false)
    }

    fun start(ctx: Context): Boolean {
        dropCurrent()
        VoiceEngine.pauseForDmRecording(true)
        val f = File(ctx.cacheDir, "dm_voice_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(22050)
            r.setAudioEncodingBitRate(32000) // 60 sec ~ 240KB (server max 700KB; Mongo ki jagah bachao)
            r.setMaxDuration(DmVoice.MAX_SECONDS * 1000 + 800) // hifazat: UI 60 sec par khud rok deti hai
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r; file = f; startedAt = SystemClock.elapsedRealtime()
            true
        } catch (_: Exception) {
            try { r.release() } catch (_: Exception) { }
            f.delete()
            releaseRoomMic()
            false
        }
    }

    fun elapsedMs(): Long = if (rec != null) SystemClock.elapsedRealtime() - startedAt else 0L

    // Recording band karke (bytes, seconds) — 1 sec se chhoti / kharab ho to null.
    fun stop(): Pair<ByteArray, Int>? {
        val r = rec ?: run { releaseRoomMic(); return null }
        val f = file
        val ms = elapsedMs()
        rec = null; file = null
        val ok = try { r.stop(); true } catch (_: Exception) { false } // bilkul data na ho to stop() exception deta hai
        try { r.release() } catch (_: Exception) { }
        releaseRoomMic()
        if (!ok || f == null || ms < 1000L) { f?.delete(); return null }
        val bytes = try { f.readBytes() } catch (_: Exception) { null }
        f.delete()
        // Sirf header wali (~1 KB se kam) file = mic se kuch nahi aaya
        if (bytes == null || bytes.size < 1024) return null
        return bytes to ((ms + 500L) / 1000L).toInt().coerceIn(1, DmVoice.MAX_SECONDS)
    }

    private fun dropCurrent() {
        val r = rec
        val f = file
        rec = null; file = null
        if (r != null) {
            try { r.stop() } catch (_: Exception) { }
            try { r.release() } catch (_: Exception) { }
        }
        f?.delete()
    }

    // Recording radd + room ka mic wapas (user ne room mein mic on rakha tha to on hi hoga)
    fun cancel() {
        dropCurrent()
        releaseRoomMic()
    }
}

// Voice bubble chalane wala (ek waqt mein ek clip; doosri par tap = pehli band).
// Pehle MediaPlayer seedha URL se stream karta tha: MediaRecorder ki .m4a mein "moov" (index) file ke AAKHIR mein hota hai,
// to player ko server se Range request karni padti thi — kai phones / kamzor net par yeh fail hota aur awaz nahi aati thi.
// Ab clip pehle OkHttp se poori download (cache mein) hoti hai, phir phone ki file se bajti hai. Dobara tap = foran.
internal object DmVoicePlayer {
    var playingId by mutableStateOf("")
        private set
    var loadingId by mutableStateOf("")
        private set
    private var mp: MediaPlayer? = null
    private var call: Call? = null
    private val main = Handler(Looper.getMainLooper())
    private val http by lazy {
        OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun cacheFile(ctx: Context, id: String): File {
        val dir = File(ctx.cacheDir, "dm_voice_rx")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$id.m4a")
    }

    fun toggle(ctx: Context, ref: DmVoice.Ref, onError: (String) -> Unit) {
        if (playingId == ref.id || loadingId == ref.id) { stop(); return }
        stop()
        val app = ctx.applicationContext
        loadingId = ref.id
        val f = cacheFile(app, ref.id)
        if (f.exists() && f.length() > 0) { playFile(app, ref, f, onError); return }
        trimCache(app)
        // Login token bhi saath (server GET par token maangta ho to bhi chale; na maange to farq nahi padta)
        val tok = com.voiceludo.app.net.BackendClient.authToken
        val url = if (tok.isNullOrEmpty()) ref.url else ref.url + "?token=" + android.net.Uri.encode(tok)
        val c = http.newCall(Request.Builder().url(url).build())
        call = c
        c.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                main.post {
                    if (loadingId != ref.id || call.isCanceled()) return@post
                    stop(); onError("Couldn't load the voice message. Check your internet.")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val ok = try {
                    response.use { resp ->
                        if (resp.code == 404 || resp.code == 410) false
                        else if (!resp.isSuccessful) null
                        else {
                            val bytes = resp.body?.bytes()
                            if (bytes == null || bytes.isEmpty()) null
                            else {
                                val tmp = File(f.parentFile, f.name + ".part")
                                tmp.writeBytes(bytes)
                                tmp.renameTo(f)
                            }
                        }
                    }
                } catch (_: Exception) { null }
                main.post {
                    if (loadingId != ref.id || call.isCanceled()) return@post
                    when (ok) {
                        true -> playFile(app, ref, f, onError)
                        false -> { stop(); onError("This voice message is no longer available") }
                        else -> { stop(); onError("Couldn't load the voice message (code $code). Try again.") }
                    }
                }
            }
        })
    }

    private fun playFile(ctx: Context, ref: DmVoice.Ref, f: File, onError: (String) -> Unit) {
        val p = MediaPlayer()
        mp = p
        // Room / game ki awaz chal rahi ho (call mode) to clip bhi usi rasta + volume se bajao — warna kai phones par
        // MEDIA awaz call mode mein dab jati hai / bilkul nahi aati.
        val inCall = VoiceEngine.inCallMode // room LOUD (media) mode mein ho to clip bhi media par (unchi)
        val usage = if (inCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA
        val stream = if (inCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            p.setOnPreparedListener {
                if (mp === it) {
                    loadingId = ""; playingId = ref.id
                    try { it.start() } catch (_: Exception) { stop(); onError("Couldn't play the voice message") }
                }
            }
            p.setOnCompletionListener { if (mp === it) stop() }
            p.setOnErrorListener { which, _, _ ->
                if (mp === which) {
                    stop()
                    f.delete() // kharab download ho to agli baar dobara le
                    onError("Couldn't play the voice message")
                }
                true
            }
            p.setDataSource(f.absolutePath)
            p.prepareAsync()
            // Volume bilkul zero ho to batao (log samajhte hain awaz aa hi nahi rahi)
            runCatching {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if (am.getStreamVolume(stream) == 0) onError("Your volume is off — turn up the volume to hear it")
            }
        } catch (_: Exception) {
            stop()
            onError("Couldn't play the voice message")
        }
    }

    // Cache 20 MB se upar jaye to purani clips hata do
    private fun trimCache(ctx: Context) {
        runCatching {
            val files = File(ctx.cacheDir, "dm_voice_rx").listFiles() ?: return
            var total = files.sumOf { it.length() }
            if (total < 20L * 1024 * 1024) return
            for (x in files.sortedBy { it.lastModified() }) {
                if (total < 10L * 1024 * 1024) break
                total -= x.length(); x.delete()
            }
        }
    }

    // 0..1 kitna chal chuka (lehron ka rang isi se)
    fun fraction(): Float {
        val p = mp ?: return 0f
        if (playingId.isEmpty()) return 0f
        return try {
            val d = p.duration
            if (d > 0) (p.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
        } catch (_: Exception) { 0f }
    }

    fun stop() {
        call?.let { runCatching { it.cancel() } }
        call = null
        mp?.let { p ->
            try { p.stop() } catch (_: Exception) { }
            try { p.release() } catch (_: Exception) { }
        }
        mp = null
        playingId = ""
        loadingId = ""
    }
}

private val VoiceBtn = Color(0xFF239363)
private val VoiceWaveDone = Color(0xFF1C6B4A)
private val VoiceWaveLeft = Color(0x664A3F2A)

// Chat ke andar voice bubble ka maal: ▶ / ❚❚  |  lehrein  |  0:12
@Composable
internal fun DmVoiceBubble(ref: DmVoice.Ref, textColor: Color, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    val playing = DmVoicePlayer.playingId == ref.id
    val loading = DmVoicePlayer.loadingId == ref.id
    var frac by remember(ref.id) { mutableStateOf(0f) }
    LaunchedEffect(playing) {
        if (playing) while (true) { frac = DmVoicePlayer.fraction(); delay(100) } else frac = 0f
    }
    // Lambi clip = zyada lehrein (12..26); unchai har clip ki apni (id se) taake sab ek jaisi na lagein
    val bars = (12 + ref.seconds / 3).coerceAtMost(26)
    val heights = remember(ref.id) {
        val seed = ref.id.take(8).toLong(16)
        List(bars) { i -> 6 + ((seed shr (i % 28)) xor (i * 7L)).and(0xFL).toInt() }
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { SoundManager.playClick(); DmVoicePlayer.toggle(ctx, ref, onError) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(VoiceBtn), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp).alpha(if (loading) 0.5f else 1f)) {
                if (playing) {
                    val w = size.width * 0.32f
                    drawRoundRect(Color.White, Offset(0f, 0f), Size(w, size.height), CornerRadius(2f, 2f))
                    drawRoundRect(Color.White, Offset(size.width - w, 0f), Size(w, size.height), CornerRadius(2f, 2f))
                } else {
                    val path = Path().apply {
                        moveTo(size.width * 0.15f, 0f); lineTo(size.width, size.height / 2f)
                        lineTo(size.width * 0.15f, size.height); close()
                    }
                    drawPath(path, Color.White)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            heights.forEachIndexed { i, h ->
                val done = playing && (i + 0.5f) / bars <= frac
                Box(Modifier.width(3.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(if (done) VoiceWaveDone else VoiceWaveLeft))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (loading) "..." else DmVoice.clock(ref.seconds),
            color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Black
        )
    }
}

// Recording chal rahi ho to neeche ki poori bar: ● 0:07 / 1:00  |  X (cancel)  |  Send
@Composable
internal fun DmVoiceRecordingBar(seconds: Int, onCancel: () -> Unit, onSend: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "recDot").animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "recDotA"
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(10.dp))
                .background(Color.White).border(1.5.dp, Color(0xFFBFD8CC), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(10.dp).alpha(pulse).clip(CircleShape).background(Color(0xFFE53935)))
            Spacer(Modifier.width(8.dp))
            Text(
                DmVoice.clock(seconds) + " / " + DmVoice.clock(DmVoice.MAX_SECONDS),
                color = Color(0xFF333333), fontSize = 15.sp, fontWeight = FontWeight.Black
            )
            Spacer(Modifier.width(8.dp))
            Text("Recording...", color = Color(0xFF9A9A9A), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        // Cancel: laal gol + safed X
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFE5533D))
                .clickable { SoundManager.playClick(); onCancel() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(14.dp)) {
                drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = 5f)
                drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 5f)
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(42.dp).clip(CircleShape).clickable { SoundManager.playClick(); onSend() },
            contentAlignment = Alignment.Center
        ) {
            Image(painterResource(R.drawable.room_ic_message_send), "Send voice", Modifier.size(34.dp), contentScale = ContentScale.Fit)
        }
    }
}
