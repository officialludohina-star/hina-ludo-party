package com.voiceludo.app.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.voiceludo.app.MainActivity
import com.voiceludo.app.net.BackendClient

// ============================================================================
// VoiceService — foreground service.
//
// 1) Background mic: Android app background mein jate hi (home / back / screen off) mic aur
//    audio band kar deta hai. Foreground service (type microphone) ke sath yeh nahi hota — mic aur
//    awaz chalti rehti hai aur upar notification dikhti hai.
// 2) Phone ka music: user "Music" dabaye aur "screen capture" allow kare to MediaProjection se
//    phone ki saari playback audio (YouTube, Spotify, gallery ... jo bhi app allow kare) capture
//    hoti hai, VoiceEngine mein mic ke sath mix hokar room mein sab ko sunai deti hai.
// ============================================================================
class VoiceService : Service() {

    private var projection: MediaProjection? = null
    private var musicThread: Thread? = null
    @Volatile private var musicRunning = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wifiLockBg: WifiManager.WifiLock? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMusicInternal()
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_MUSIC -> {
                stopMusicInternal()
                enterForeground(withProjection = false)
                return START_NOT_STICKY
            }
            ACTION_START_MUSIC -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data: Intent? = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_RESULT_DATA)
                // Android 10+: getMediaProjection se PEHLE service ko mediaProjection type ke sath foreground karna zaroori.
                enterForeground(withProjection = true)
                if (data == null || !startMusicCapture(code, data)) {
                    MusicShare.onFailed?.invoke("Could not start music capture")
                    stopMusicInternal()
                    enterForeground(withProjection = false)
                }
                return START_NOT_STICKY
            }
            else -> {
                enterForeground(withProjection = musicRunning)
                if (stopWanted) { // room isi beech chhod diya gaya — ab (startForeground ke baad) band karna mehfooz hai
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
            }
        }
        return START_NOT_STICKY
    }

    // ---------------- foreground + notification ----------------

    private fun enterForeground(withProjection: Boolean) {
        try {
            enterForegroundInner(withProjection)
        } catch (e: Exception) {
            Log.w(TAG, "enterForeground error: ${e.message}")
            // Notification / channel mein koi masla aaye to bhi startForeground ZAROOR (sab se saada notification ke sath)
            try {
                val n = NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("VOICE LUDO PARTY").build()
                startForeground(NOTIF_ID, n)
            } catch (_: Exception) { }
        } finally {
            fgPending = false
        }
    }

    private fun enterForegroundInner(withProjection: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, "Voice room", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Keeps your mic and room audio running"
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (withProjection) "Voice room and music are live" else "Voice room is live"
        val n: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("VOICE LUDO PARTY")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(open)
            .build()

        var type = 0
        if (Build.VERSION.SDK_INT >= 29) {
            val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (micOk) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (withProjection) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            // Android 14+: type zaroori hai. Sirf sunne wale (mic permission nahi) ke liye media-playback type.
            if (type == 0 && Build.VERSION.SDK_INT >= 34) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (e: Exception) {
            // App foreground mein nahi thi / permission nahi — mic type ke bagair dobara koshish
            Log.w(TAG, "startForeground failed: ${e.message}")
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(NOTIF_ID, n)
                }
            } catch (e2: Exception) {
                Log.w(TAG, "startForeground retry failed: ${e2.message}")
                // Aakhri raasta: startForegroundService ke baad startForeground ZAROOR bulana hai, warna Android poori app
                // band kar deta hai ("did not then call startForeground") — yahi background mein room ke dauran crash tha.
                // Android 14+: "short service" type (koi ijazat nahi chahiye) se foreground ho kar foran band.
                try {
                    if (Build.VERSION.SDK_INT >= 34) {
                        ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
                    }
                } catch (e3: Exception) {
                    Log.w(TAG, "short service fallback failed: ${e3.message}")
                }
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun stopForegroundCompat() {
        try { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
    }

    // Har 3 ghante mein lock dobara liya jata hai (acquire dobara karne se 4 ghante ka timeout naye sire se shuru hota hai).
    private val refreshLocks = object : Runnable {
        override fun run() {
            acquireWakeLock()
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            // Screen band hone par CPU soye nahi, warna awaz atakti hai. 4 ghante ki hadd (safety).
            val wl = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voiceludo:voice").also {
                it.setReferenceCounted(false)
                wakeLock = it
            }
            wl.acquire(4 * 60 * 60 * 1000L)
        } catch (_: Exception) {}
        // Screen off hone par WiFi power-save mein jaye to packet late aate hain (awaz atakti hai) — WiFi ko jagaye rakho.
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            val wl = wifiLock ?: wm.createWifiLock(mode, "voiceludo:voice-wifi").also {
                it.setReferenceCounted(false)
                wifiLock = it
            }
            if (!wl.isHeld) wl.acquire()
        } catch (_: Exception) {}
        // LOW_LATENCY lock sirf app saamne (foreground) hone par asar karta hai; app background mein jaye to WiFi power-save
        // mein chala jata aur packet der se aate (socket "toota" lagta, awaaz rukti). HIGH_PERF lock background mein bhi.
        if (Build.VERSION.SDK_INT >= 29) try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val wl2 = wifiLockBg ?: wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "voiceludo:voice-wifi-bg").also {
                it.setReferenceCounted(false)
                wifiLockBg = it
            }
            if (!wl2.isHeld) wl2.acquire()
        } catch (_: Exception) {}
        main.removeCallbacks(refreshLocks)
        main.postDelayed(refreshLocks, 3 * 60 * 60 * 1000L)
    }

    private fun releaseWakeLock() {
        main.removeCallbacks(refreshLocks)
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) {}
        wifiLock = null
        try { if (wifiLockBg?.isHeld == true) wifiLockBg?.release() } catch (_: Exception) {}
        wifiLockBg = null
    }

    // ---------------- phone music capture ----------------

    private fun startMusicCapture(resultCode: Int, data: Intent): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        stopMusicInternal()
        return try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mpm.getMediaProjection(resultCode, data) ?: return false
            projection = mp
            // User system se "stop sharing" kare to music bhi band.
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    main.post {
                        stopMusicInternal()
                        MusicShare.onStopped?.invoke()
                        enterForeground(withProjection = false)
                    }
                }
            }, main)

            val builder = AudioPlaybackCaptureConfiguration.Builder(mp)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            // Apni app ki awaz (room ke bolne wale / game SFX) wapis music mein na jaye (echo).
            val cfg = try { builder.excludeUid(Process.myUid()).build() } catch (_: Exception) { builder.build() }

            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(VoiceEngine.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()
            val minBuf = AudioRecord.getMinBufferSize(
                VoiceEngine.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val rec = AudioRecord.Builder()
                .setAudioFormat(fmt)
                .setAudioPlaybackCaptureConfig(cfg)
                .setBufferSizeInBytes(maxOf(minBuf, 320 * 2 * 8))
                .build()
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return false
            }

            musicRunning = true
            VoiceEngine.startMusic()
            BackendClient.partyMusic(true)
            val t = Thread({
                try {
                    rec.startRecording()
                    val buf = ShortArray(320)
                    while (musicRunning) {
                        var got = 0
                        while (got < 320 && musicRunning) {
                            val n = rec.read(buf, got, 320 - got)
                            if (n <= 0) break
                            got += n
                        }
                        if (got < 320) { Thread.sleep(10); continue }
                        VoiceEngine.pushMusicFrame(buf.copyOf())
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "music capture error: ${e.message}")
                } finally {
                    try { rec.stop() } catch (_: Exception) {}
                    try { rec.release() } catch (_: Exception) {}
                }
            }, "music-capture")
            musicThread = t
            t.start()
            MusicShare.onStarted?.invoke()
            true
        } catch (e: Exception) {
            Log.w(TAG, "startMusicCapture failed: ${e.message}")
            false
        }
    }

    private fun stopMusicInternal() {
        val wasOn = musicRunning || projection != null
        musicRunning = false
        try { musicThread?.join(300) } catch (_: InterruptedException) {}
        musicThread = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        VoiceEngine.stopMusic()
        if (wasOn) BackendClient.partyMusic(false)
    }

    // Android 14+: short service ka waqt khatam (sirf aakhri raaste mein lagta hai) — band karo, warna Android crash karta hai
    override fun onTimeout(startId: Int) {
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        fgPending = false
        stopMusicInternal()
        releaseWakeLock()
        // Service mar jaye to engine / sockets bhi band: warna mic thread, players aur audio mode atke rehte hain.
        // (VoiceEngine.stop() dobara bulane par khud ignore kar deta hai — koi loop nahi.)
        VoiceEngine.stop()
        super.onDestroy()
    }

    // App recents se swipe ho jaye to bhi room/voice band karo (warna notification atak jati hai).
    override fun onTaskRemoved(rootIntent: Intent?) {
        VoiceEngine.stop()
        stopMusicInternal()
        releaseWakeLock()
        stopForegroundCompat()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        private const val TAG = "VoiceService"
        private const val CHANNEL_ID = "voice_room"
        private const val NOTIF_ID = 4107
        const val ACTION_STOP = "com.voiceludo.app.VOICE_STOP"
        const val ACTION_STOP_MUSIC = "com.voiceludo.app.MUSIC_STOP"
        const val ACTION_START_MUSIC = "com.voiceludo.app.MUSIC_START"
        const val EXTRA_RESULT_CODE = "rc"
        const val EXTRA_RESULT_DATA = "rd"

        // CRASH FIX (ForegroundServiceDidNotStartInTimeException — Infinix / Android 13 report):
        // startForegroundService() ke baad Android 5-10 sec mein startForeground() maangta hai, warna POORI APP band kar deta hai.
        // Sasti phones par room khulte waqt main thread itni der busy rehta tha, ya room mein aate hi foran nikalne par
        // service startForeground se pehle hi band ho jati thi -> "Close app".
        // Ab: app saamne (foreground) ho to sada startService() — is mein koi time-limit / crash nahi; service khud
        // onStartCommand mein foreground ban jati hai. Sirf app background mein ho tab startForegroundService (purana raasta).
        @Volatile private var fgPending = false   // startForegroundService chala, abhi startForeground nahi hua
        @Volatile private var stopWanted = false  // isi beech band karne ko kaha gaya

        private fun launch(ctx: Context, i: Intent): Boolean {
            try {
                ctx.startService(i)
                return true
            } catch (_: Exception) {
                // IllegalStateException: app background mein hai — sada service start nahi ho sakti
            }
            return try {
                fgPending = true
                ContextCompat.startForegroundService(ctx, i)
                true
            } catch (e: Exception) {
                fgPending = false
                Log.w(TAG, "start failed: ${e.message}")
                false
            }
        }

        // Room mein aate hi (ya mic permission milte hi) service chalao / naye type ke sath dobara declare karo.
        fun ensureRunning(ctx: Context) {
            stopWanted = false
            launch(ctx, Intent(ctx, VoiceService::class.java))
        }

        fun stopService(ctx: Context) {
            stopWanted = true
            // startForeground abhi nahi hua to band mat karo (Android crash karta) — service foreground bante hi khud band hogi
            if (fgPending) return
            try { ctx.stopService(Intent(ctx, VoiceService::class.java)) } catch (_: Exception) {}
        }

        fun startMusic(ctx: Context, resultCode: Int, data: Intent) {
            stopWanted = false
            try {
                val ok = launch(
                    ctx,
                    Intent(ctx, VoiceService::class.java).setAction(ACTION_START_MUSIC)
                        .putExtra(EXTRA_RESULT_CODE, resultCode)
                        .putExtra(EXTRA_RESULT_DATA, data)
                )
                if (!ok) MusicShare.onFailed?.invoke("Could not start music")
            } catch (e: Exception) {
                Log.w(TAG, "startMusic failed: ${e.message}")
                MusicShare.onFailed?.invoke("Could not start music")
            }
        }

        fun stopMusic(ctx: Context) {
            try { ctx.startService(Intent(ctx, VoiceService::class.java).setAction(ACTION_STOP_MUSIC)) } catch (_: Exception) {}
        }
    }
}

// Service aur UI ke beech chhote callbacks (UI sirf VoiceEngine.musicOn dekhta hai; yeh sirf toast / state ke liye).
object MusicShare {
    @Volatile var onStarted: (() -> Unit)? = null
    @Volatile var onStopped: (() -> Unit)? = null
    @Volatile var onFailed: ((String) -> Unit)? = null
}
