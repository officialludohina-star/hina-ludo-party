package com.voiceludo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// App crash ho to error (stack trace) ek file mein save hota hai; agli baar app kholne par
// wahi error screen par dikhta hai (screenshot / copy kar ke bhej sakte ho).
//
// NAYA (3 Dec 2026):
//  1) Main thread guard: kisi button / screen mein error aaye to app "Close app" ke saath band NAHI hoti —
//     error pakda jata hai, server ko report jati hai, aur app saaf dobara khul jati hai (splash -> home).
//     Agar 60 sec mein 4 baar error aaye (app sambhal hi nahi pa rahi) to asli crash hone dete hain (warna loop).
//  2) Har crash ki report khud server par jati hai (POST /crash) — admin /admin/crashes par dekh sakta hai:
//     kaun sa error, kitni baar, kis phone par, kis screen par. Users ko copy karke bhejna nahi padta.
object CrashCatcher {
    private const val FILE = "last_crash.txt"
    private const val PENDING = "crash_pending.txt"   // fatal crash jo abhi server ko nahi gaya (agli baar khulne par jata hai)
    private const val MAX_CHARS = 12000
    private const val GUARD_WINDOW_MS = 60_000L
    private const val GUARD_MAX = 4
    private var installed = false

    // Abhi kaun si screen khuli hai (MainActivity nav se bharta hai) — report mein "Screen:" line
    @Volatile var screen: String = ""
    // Chalti MainActivity (dobara kholne ke liye)
    @Volatile var activityRef: java.lang.ref.WeakReference<android.app.Activity>? = null

    private val caughtTimes = ArrayList<Long>()
    @Volatile private var inGuard = false
    @Volatile private var lastRestartAt = 0L

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        appCtx = app
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // Background thread (socket / awaz / network) ka error: sirf likh lo, poori app band na karo.
            // (Room mein app background par ho to aise errors se "App band ho gayi" aata tha.) Main thread ka crash asli crash hai.
            if (t !== android.os.Looper.getMainLooper().thread && e !is OutOfMemoryError) {
                runCatching { note(e, t.name) }
                return@setDefaultUncaughtExceptionHandler
            }
            runCatching {
                val text = format(app, t.name, e).take(MAX_CHARS)
                File(app.filesDir, FILE).writeText(text)
                File(app.filesDir, PENDING).writeText(text)
            }
            // Android ka apna crash handling bhi chalne do (process band hoga)
            prev?.uncaughtException(t, e)
        }
        installMainGuard(app)
        // Pichli baar app band hui thi (fatal) aur report nahi gayi — ab bhejo (login token aa jaye, isliye thora ruk kar)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ sendPendingFatal(app) }, 8_000L)
    }

    fun format(app: Context, thread: String, e: Throwable): String {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return "Time: $time\n" +
            "Thread: $thread\n" +
            "Screen: $screen\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})\n" +
            "App: ${runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()}\n\n" +
            sw.toString()
    }

    // Main thread ka apna loop: har message (tap, frame, callback) isi try ke andar chalta hai.
    private fun installMainGuard(app: Context) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        main.post {
            while (true) {
                try {
                    android.os.Looper.loop()
                    return@post // main looper kabhi quit nahi hota; hua to normal raasta
                } catch (e: Throwable) {
                    if (!onMainCaught(app, e)) throw e // bahut baar — asli crash (default handler file likhega)
                }
            }
        }
    }

    // true = sambhal liya (app chalti rahe), false = asli crash hone do
    private fun onMainCaught(app: Context, e: Throwable): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        // Compose ke draw mein koi error aaye to uska RenderNode "recording" haalat mein atak jata hai aur har frame par
        // "Recording currently in progress" aata rehta hai (ek hi galti ke 100 nakli errors). Pehla (asli) error pehle hi
        // pakda ja chuka hota hai — ye baad wale sirf shor hain: na ginti mein lo, na dobara report/restart karo
        // (warna 4 baar ginti poori ho kar app asli crash ho jati thi).
        val stuckDraw = e is IllegalStateException && e.message.orEmpty().contains("Recording currently in progress")
        if (stuckDraw && now - lastRestartAt < 5_000L) return true
        caughtTimes.removeAll { now - it > GUARD_WINDOW_MS }
        caughtTimes.add(now)
        val text = runCatching { format(app, "main (caught)", e).take(MAX_CHARS) }.getOrNull() ?: return false
        // Asli error ko baad ke "stuck draw" error se overwrite na karo
        if (!stuckDraw) runCatching { File(app.filesDir, BG_FILE).writeText(text) }
        if (caughtTimes.size >= GUARD_MAX || inGuard) return false
        send(app, text, "caught")
        // System ki taraf se aaya service wala error (jaise ForegroundServiceDidNotStartInTime) — screen theek hai,
        // dobara kholne ki zaroorat nahi; bas app band hone se bacha lo.
        if (e.javaClass.name.startsWith("android.app.RemoteServiceException")) return true
        inGuard = true
        try {
            lastRestartAt = now
            runCatching { Toast.makeText(app, "Something went wrong — reopening", Toast.LENGTH_SHORT).show() }
            restartActivity(app)
        } finally {
            inGuard = false
        }
        return true
    }

    // Kharab halat wali screen (Compose state) phenk kar app saaf dobara kholo — splash -> auto login -> home.
    private fun restartActivity(app: Context) {
        val act = activityRef?.get()
        // App background mein ho to Android naya screen kholne nahi deta — tab sirf error nigal lo; wapas aane par
        // screen phir bhi kharab hui to dobara yahin aayegi aur tab saaf khul jayegi.
        val visible = (act as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.currentState
            ?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) == true
        if (!visible) return
        val i = android.content.Intent(app, MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching { (act ?: app).startActivity(i) }
        runCatching { act?.finish() }
    }

    private val http by lazy {
        okhttp3.OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    // Server ko report (background thread par). onDone(true) = pahunch gayi.
    fun send(app: Context, text: String, kind: String, onDone: ((Boolean) -> Unit)? = null) {
        runCatching {
            val tok = com.voiceludo.app.net.BackendClient.authToken
            val url = com.voiceludo.app.net.HTTP_BASE + "/crash?kind=" + kind +
                (if (!tok.isNullOrEmpty()) "&token=" + android.net.Uri.encode(tok) else "")
            val body = text.take(MAX_CHARS).toRequestBody("text/plain; charset=utf-8".toMediaTypeOrNull())
            http.newCall(okhttp3.Request.Builder().url(url).post(body).build()).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) { onDone?.invoke(false) }
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    val ok = response.isSuccessful
                    response.close()
                    onDone?.invoke(ok)
                }
            })
        }.onFailure { onDone?.invoke(false) }
    }

    private fun sendPendingFatal(app: Context) {
        val f = File(app.filesDir, PENDING)
        val text = runCatching { if (f.exists()) f.readText() else null }.getOrNull()
        if (text.isNullOrBlank()) return
        send(app, text, "fatal") { ok -> if (ok) runCatching { f.delete() } }
    }

    private var appCtx: Context? = null
    private const val BG_FILE = "last_bg_error.txt"

    // Bacha liya gaya error (app band nahi hui) — alag file mein, crash screen par nahi dikhta
    fun note(e: Throwable, thread: String = Thread.currentThread().name) {
        val app = appCtx ?: return
        runCatching {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(app.filesDir, BG_FILE).writeText(("Time: $time\nThread: $thread\n\n" + sw).take(MAX_CHARS))
        }
    }

    fun read(ctx: Context): String? = runCatching {
        val f = File(ctx.applicationContext.filesDir, FILE)
        if (f.exists()) f.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun clear(ctx: Context) {
        runCatching { File(ctx.applicationContext.filesDir, FILE).delete() }
    }
}

@Composable
fun CrashReportScreen(report: String, onContinue: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(Color(0xFF1A0505)).statusBarsPadding().padding(14.dp)
    ) {
        Text("App crash hui thi", color = Color(0xFFFF6B6B), fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(4.dp))
        Text(
            "Neeche ka error ka screenshot (ya Copy kar ke) Claude ko bhejo.",
            color = Color(0xFFE0C0C0), fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.weight(1f).fillMaxSize().background(Color(0xFF000000)).padding(8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(report, color = Color(0xFFFFFFFF), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                runCatching {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("crash", report))
                    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Copy") }
            Button(onClick = onContinue) { Text("Continue") }
        }
    }
}
