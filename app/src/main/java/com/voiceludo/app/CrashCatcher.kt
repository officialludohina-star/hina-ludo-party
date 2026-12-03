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
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// App crash ho to error (stack trace) ek file mein save hota hai; agli baar app kholne par
// wahi error screen par dikhta hai (screenshot / copy kar ke bhej sakte ho).
object CrashCatcher {
    private const val FILE = "last_crash.txt"
    private const val MAX_CHARS = 12000
    private var installed = false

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
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "Time: $time\n" +
                    "Thread: ${t.name}\n" +
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})\n" +
                    "App: ${runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()}\n\n" +
                    sw.toString()
                File(app.filesDir, FILE).writeText(text.take(MAX_CHARS))
            }
            // Android ka apna crash handling bhi chalne do (process band hoga)
            prev?.uncaughtException(t, e)
        }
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
