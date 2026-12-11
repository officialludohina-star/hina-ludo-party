package com.voiceludo.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioDeviceCallback
import android.os.Build
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.voiceludo.app.net.BackendClient
import okio.ByteString
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import java.util.TreeMap
import kotlin.math.abs

// ============================================================================
// Live voice chat — Opus. Bhejna: BackendClient.sendVoiceFrame -> VoiceSockets SPEAK socket (naya voice server, /ws/room/<id>/speak?token=..;
// party aur game dono). Sunna: VoiceSockets LISTEN socket -> onIncoming(). Main /ws par ab awaz nahi.
//
//  App -> Server (SPEAK)  : BINARY, har 20 ms (DTX mein khamoshi par kuch nahi): [2 byte seq][opus]
//  Server -> App (LISTEN) : BINARY: [1 byte bolne wale ka slot][2 byte seq][opus]
//                           slot: 0=RED 1=GREEN 2=YELLOW 3=BLUE (game) / 0..14 (party seats)
//
// Codec: Opus 16 kHz mono, 20 ms frame, ~22 kbps, in-band FEC + DTX (OpusCodec.kt) — ADPCM (~66 kbps) se ~3 guna halka.
// Receive: har seat ka apna decoder + jitter buffer (80–120 ms, max 400 ms) + AudioTrack.
// ============================================================================
object VoiceEngine {
    private const val TAG = "VoiceEngine"
    const val SAMPLE_RATE = 16000
    private const val FRAME_SAMPLES = 320                       // 20 ms
    private const val FRAME_MS = 20L
    private const val LISTEN_HEADER = 3                         // slot(1) + seq(2)
    private const val MAX_RX_OPUS = 400                         // is se bada packet kharab maan kar chhor do
    const val SELF_SLOT = -1

    private val main = Handler(Looper.getMainLooper())

    // ---- UI ke liye (Compose state) ----
    // User ne mic chalu rakha hai ya band (permission se alag).
    var micOn by mutableStateOf(true)
        private set
    // RECORD_AUDIO permission mili hui hai ya nahi.
    var hasPermission by mutableStateOf(false)
        private set
    // Room ki awaz band (speaker icon) — aane wali awaz drop hoti hai, apna mic is se alag hai.
    var roomMuted by mutableStateOf(false)

    // Abhi asal mein mic chal raha hai (permission bhi hai AUR user ne on rakha hai).
    val micEffective: Boolean get() = micOn && hasPermission
    // Jo slots (0..3 game, 0..14 party seats) abhi bol rahe hain; SELF_SLOT = main khud.
    var speaking by mutableStateOf<Set<Int>>(emptySet())
        private set

    @Volatile private var running = false
    @Volatile private var muted = false
    @Volatile private var capturing = false
    private var captureThread: Thread? = null
    @Volatile private var captureGen = 0

    private val lastHeard = ConcurrentHashMap<Int, Long>()
    @Volatile private var selfLevelUntil = 0L

    private var audioManager: AudioManager? = null
    private var savedMode = AudioManager.MODE_NORMAL
    private var savedSpeaker = false
    private var changedAudioMode = false
    private var appContext: Context? = null
    // Abhi kaun si output device (headphone / bluetooth / usb) chuni gayi — null = phone ka speaker.
    @Volatile private var currentOut: AudioDeviceInfo? = null
    private var deviceCallback: AudioDeviceCallback? = null

    // ---- Phone ka music room ko sunana (MusicShare / VoiceService se frames aate hain) ----
    // true = music share chal raha hai (UI mein music-notes, mic mute ho tab bhi frames jate hain).
    var musicOn by mutableStateOf(false)
        private set
    private val musicQueue = ArrayBlockingQueue<ShortArray>(12) // ~240 ms se zyada jama nahi hota

    private val players = arrayOfNulls<Player>(15) // 0..3 game seats, 0..14 party mic seats

    // Kisi doosre player ko mute karna (sirf mere liye — us ki awaz mujhe nahi sunai degi).
    // Slot: game mein 0=RED 1=GREEN 2=YELLOW 3=BLUE (LudoColor.ordinal), party mein seat number.
    // Muted slot ke frames onListenFrame mein hi gira diye jate hain (decode/play nahi hote).
    private val mutedSlots = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    fun setSlotMuted(slot: Int, muted: Boolean) {
        if (muted) mutedSlots.add(slot) else mutedSlots.remove(slot)
    }
    fun isSlotMuted(slot: Int): Boolean = mutedSlots.contains(slot)
    fun clearMutedSlots() = mutedSlots.clear()

    // ------------------------------------------------------------------
    // Start / stop
    // ------------------------------------------------------------------
    fun start(context: Context) {
        val app = context.applicationContext
        appContext = app
        hasPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (!running) {
            callMode = try {
                app.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE).getBoolean("call_mode", false)
            } catch (_: Exception) { false }
            running = true
            roomMuted = false
            muted = !micOn || dmPause
            routeAudio(app)
            main.post(sweeper)
        }
        // Sockets yahan nahi kholte: LISTEN/SPEAK sockets (room id + token ke sath) VoiceSockets / BackendClient khud chalate hain
        // (party: party_state aate hi, game: matched/resumed aate hi) — dono naye voice server par.
        if (hasPermission) startCapture()
        // Foreground service: app background/screen off hone par bhi mic aur awaz chalti rahe.
        VoiceService.ensureRunning(app)
    }

    // Runtime permission dialog ka natija.
    fun onPermissionResult(context: Context, granted: Boolean) {
        hasPermission = granted
        if (granted && running) {
            micOn = true
            muted = dmPause
            startCapture()
            // Permission ab mili hai: service ko microphone type ke sath dobara declare karo.
            VoiceService.ensureRunning(context.applicationContext)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        capturing = false
        synchronized(this) { captureGen++ }
        main.removeCallbacks(sweeper)
        val t = captureThread
        captureThread = null
        try { t?.join(300) } catch (_: InterruptedException) {}
        releaseAllPlayers()
        lastHeard.clear()
        stopMusic()
        restoreAudio()
        speaking = emptySet()
        appContext?.let { VoiceService.stopService(it) }
    }

    // Mic on/off. Naya effective status wapis deta hai (permission na ho to false).
    fun setMic(on: Boolean): Boolean {
        micOn = on
        muted = !on || dmPause
        if (!on) selfLevelUntil = 0L
        return micEffective
    }

    fun toggleMic(): Boolean = setMic(!micOn)

    // Room / game ki awaz chal rahi hai ya nahi.
    val isRunning: Boolean get() = running

    // Awaz ka mode:
    //  false (default) = LOUD / MEDIA: bolne walon ki awaz phone ke media speaker se, media volume par (poori unchi).
    //                    Volume button media ka. Echo-canceller + noise-suppressor phir bhi mic par lagte hain.
    //  true            = purana CALL mode (MODE_IN_COMMUNICATION): awaz call stream par — kai phones par bahut dheemi.
    //  SharedPreferences "voice_prefs" -> "call_mode" (kisi phone par echo ho to true kar sakte hain). Room shuru hote waqt padha jata hai.
    @Volatile var callMode = false
        private set
    // Room chal raha hai AUR call mode — DM voice / game ki awazein isi se apna rasta chunti hain.
    val inCallMode: Boolean get() = running && callMode

    // DM voice message record karte waqt room ka mic thori der ke liye band (user ka mic-on setting nahi badalta).
    // Wajah: room ka AudioRecord (VOICE_COMMUNICATION) mic pakde rakhta hai -> Android 10+ par DM ki recording
    // mein sirf khamoshi aati thi (saamne wale ko kuch sunai nahi deta tha), aur DM ki baat room mein bhi chali jati thi.
    @Volatile private var dmPause = false
    fun pauseForDmRecording(pause: Boolean) {
        dmPause = pause
        muted = !micOn || pause
    }

    // ------------------------------------------------------------------
    // Awaz ka rasta (headphone / bluetooth / speaker)
    // Pehle yeh sirf room mein aate waqt ek baar chalta tha, isliye headphone baad mein lagane par
    // (ya bluetooth par, jo MODE_IN_COMMUNICATION mein SCO maangta hai) awaz speaker se hi aati rehti thi.
    // Ab device ke aane-jaane par (AudioDeviceCallback) har baar dobara rasta chuna jata hai.
    // ------------------------------------------------------------------
    private fun isWired(t: Int) = t == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_USB_HEADSET ||
            t == AudioDeviceInfo.TYPE_USB_DEVICE
    private fun isBluetooth(t: Int) = t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= 31 && (t == AudioDeviceInfo.TYPE_BLE_HEADSET || t == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
            t == AudioDeviceInfo.TYPE_HEARING_AID

    // Headphone ho to wohi (wired > usb > bluetooth), warna null (= phone ka speaker).
    private fun pickHeadset(am: AudioManager): AudioDeviceInfo? {
        return try {
            val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
                ?: outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
                ?: outs.firstOrNull { isBluetooth(it.type) }
        } catch (_: Exception) { null }
    }

    // Bluetooth headphone abhi connected hai? (Android 12+ par uske liye "Nearby devices" permission chahiye.)
    fun bluetoothOutputPresent(context: Context): Boolean = try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isBluetooth(it.type) }
    } catch (_: Exception) { false }

    // Room screen ne BLUETOOTH_CONNECT permission le li — rasta dobara chuno.
    fun onBluetoothPermissionResult() { if (running) main.post { applyRoute() } }

    private fun applyRoute() {
        val am = audioManager ?: return
        if (!callMode) { applyMediaRoute(am); return }
        try {
            val head = pickHeadset(am)
            currentOut = head
            if (Build.VERSION.SDK_INT >= 31) {
                val target: AudioDeviceInfo? = if (head == null) {
                    am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    // Bluetooth A2DP communication device nahi hota — us ke liye SCO / BLE headset chuno.
                    am.availableCommunicationDevices.firstOrNull { it.id == head.id }
                        ?: am.availableCommunicationDevices.firstOrNull { d ->
                            when {
                                isWired(head.type) -> isWired(d.type)
                                else -> d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                        d.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                        d.type == AudioDeviceInfo.TYPE_HEARING_AID
                            }
                        }
                }
                if (target != null) {
                    if (!am.setCommunicationDevice(target)) Log.w(TAG, "setCommunicationDevice refused (${target.type})")
                } else {
                    am.clearCommunicationDevice()
                    am.isSpeakerphoneOn = head == null
                }
            } else {
                when {
                    head == null -> {
                        try { am.stopBluetoothSco() } catch (_: Exception) {}
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = true
                    }
                    isWired(head.type) -> {
                        try { am.stopBluetoothSco() } catch (_: Exception) {}
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = false
                    }
                    else -> { // bluetooth: call-mode mein SCO chalana padta hai
                        am.isSpeakerphoneOn = false
                        try { am.startBluetoothSco(); am.isBluetoothScoOn = true } catch (_: Exception) {}
                    }
                }
            }
            // Chalte hue players ko bhi seedha is device par lagao (kuch phones mode ke bawajood speaker lete hain).
            val prefer = if (head != null && !isBluetooth(head.type)) head else if (head != null && head.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) head else null
            synchronized(players) {
                for (pl in players) pl?.setPreferred(prefer)
            }
        } catch (e: Exception) {
            Log.w(TAG, "applyRoute failed: ${e.message}")
        }
    }

    // LOUD / MEDIA mode: phone ka normal mode, awaz media stream par. Headphone / bluetooth (A2DP) laga ho to Android
    // khud wahan bhejta hai; warna phone ka bara (media) speaker — call wala earpiece / dheema call volume nahi.
    private fun applyMediaRoute(am: AudioManager) {
        try {
            val head = pickHeadset(am)
            currentOut = head
            if (Build.VERSION.SDK_INT >= 31) {
                try { am.clearCommunicationDevice() } catch (_: Exception) {}
            }
            try { am.stopBluetoothSco() } catch (_: Exception) {}
            try { am.isBluetoothScoOn = false } catch (_: Exception) {}
            synchronized(players) {
                for (pl in players) pl?.setPreferred(head)
            }
        } catch (e: Exception) {
            Log.w(TAG, "applyMediaRoute failed: ${e.message}")
        }
    }

    private fun routeAudio(app: Context) {
        try {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager = am
            savedMode = am.mode
            savedSpeaker = am.isSpeakerphoneOn
            if (!callMode) {
                // LOUD / MEDIA mode: mode NORMAL hi rehta hai (pichli app ne call mode chhoda ho to wapis normal).
                if (am.mode == AudioManager.MODE_IN_COMMUNICATION) am.mode = AudioManager.MODE_NORMAL
                am.isSpeakerphoneOn = false
                changedAudioMode = true
                applyMediaRoute(am)
                val cb = object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { applyRoute() }
                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { applyRoute() }
                }
                deviceCallback = cb
                am.registerAudioDeviceCallback(cb, main)
                SoundManager.setCallActive(false) // game ki awazein bhi normal (unchi) rahein
                return
            }
            // CALL mode: MODE_IN_COMMUNICATION se phone ka echo-canceller sahi kaam karta hai (lekin awaz call volume par).
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            changedAudioMode = true
            applyRoute()
            // Headphone / bluetooth baad mein lagao ya nikalo — foran rasta badlo.
            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { applyRoute() }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { applyRoute() }
            }
            deviceCallback = cb
            am.registerAudioDeviceCallback(cb, main)
            // Game ki awazein bhi ab call stream mein (call ke sath mix, dabi hui).
            SoundManager.setCallActive(true)
        } catch (e: Exception) {
            Log.w(TAG, "routeAudio failed: ${e.message}")
        }
    }

    private fun restoreAudio() {
        if (!changedAudioMode) return
        SoundManager.setCallActive(false)
        try {
            audioManager?.let {
                deviceCallback?.let { cb -> it.unregisterAudioDeviceCallback(cb) }
                if (Build.VERSION.SDK_INT >= 31) it.clearCommunicationDevice()
                try { it.stopBluetoothSco() } catch (_: Exception) {}
                it.isBluetoothScoOn = false
                it.isSpeakerphoneOn = savedSpeaker
                it.mode = savedMode
            }
        } catch (_: Exception) {}
        deviceCallback = null
        currentOut = null
        changedAudioMode = false
    }

    // ------------------------------------------------------------------
    // Phone ka music (MediaProjection playback-capture) -> mic ke sath mix hokar room mein
    // ------------------------------------------------------------------
    // VoiceService ka capture thread har 20 ms ka 320-sample frame yahan deta hai.
    fun pushMusicFrame(pcm: ShortArray) {
        if (!musicOn) return
        if (!musicQueue.offer(pcm)) { musicQueue.poll(); musicQueue.offer(pcm) }
    }

    fun startMusic() {
        musicQueue.clear()
        musicOn = true
        startCapture() // loop chalta rahe (mic mute ho to music ke frames phenke jate hain — room tak nahi jate)
    }

    fun stopMusic() {
        musicOn = false
        musicQueue.clear()
    }

    // ------------------------------------------------------------------
    // Capture (mic -> server)
    // ------------------------------------------------------------------
    @Synchronized
    private fun startCapture() {
        if (capturing || !running) return
        capturing = true
        val gen = ++captureGen
        val t = Thread({ captureLoop(gen) }, "voice-capture")
        captureThread = t
        t.start()
    }

    // Mic chalane wala thread. NAYA (self-heal): AudioRecord kabhi kabhi chup-chaap MAR jata hai — app background mein
    // gayi, call aayi, WhatsApp / doosri app ne mic le liya, ya phone ne mic "silence" kar diya. Pehle loop wahi mara hua
    // recorder parhta rehta tha: mic ON dikhta, magar awaz kabhi nahi jati (jab tak room dobara na khole). Ab har aisi halat
    // pakad kar recorder NAYA bana dete hain (encoder wahi rehta hai, seq nahi tootta).
    private fun captureLoop(gen: Int) {
        // Awaaz ka thread sab se unchi priority par — video / UI ki wajah se phone busy ho to bhi mic ke frame na chhutein
        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (_: Exception) { }
        val alive = { running && gen == captureGen }
        try {
            val enc = OpusFrameEncoder()
            var lastZeroRebuild = 0L
            var quickFails = 0 // recorder foran hi mar jaye (doosri app ne mic pakda hua) to intezaar badhao (max 3 sec)
            while (alive()) {
                val r = buildRecorder()
                if (r == null) {
                    try { Thread.sleep(1000) } catch (_: InterruptedException) { break }
                    continue
                }
                val startedAt = SystemClock.elapsedRealtime()
                val why = runRecorder(r.first, enc, alive, lastZeroRebuild)
                quickFails = if (why != REBUILD_NONE && SystemClock.elapsedRealtime() - startedAt < 2000L) (quickFails + 1).coerceAtMost(4) else 0
                try { r.first.stop() } catch (_: Exception) {}
                try { r.second?.release() } catch (_: Exception) {}
                try { r.third?.release() } catch (_: Exception) {}
                try { r.first.release() } catch (_: Exception) {}
                if (why == REBUILD_ZERO) {
                    lastZeroRebuild = SystemClock.elapsedRealtime()
                    if (!micFallback) { micFallback = true; Log.w(TAG, "mic silent -> MIC source fallback") }
                }
                if (why != REBUILD_NONE) Log.w(TAG, "mic recorder rebuilt (reason $why)")
                if (alive()) try { Thread.sleep(minOf(250L shl quickFails, 3000L)) } catch (_: InterruptedException) { break }
            }
        } catch (e: Throwable) {   // Throwable: Opus library na mile (NoClassDefFoundError) to bhi app crash na ho
            Log.w(TAG, "capture error: ${e.message}")
        } finally {
            if (gen == captureGen) capturing = false
        }
    }

    private const val REBUILD_NONE = 0
    private const val REBUILD_ERROR = 1
    private const val REBUILD_SILENCED = 2
    private const val REBUILD_ZERO = 3

    // BLUETOOTH FIX: Bluetooth headphone / earbuds lage hon to kai phones VOICE_COMMUNICATION ki recording Bluetooth ke
    // (call wale / SCO) mic se karne ki koshish karte hain — wo chalu hi nahi hota (media mode mein SCO band) -> mic se
    // sirf khamoshi jati thi, saamne walon ko awaz nahi aati thi. Ab recording hamesha PHONE ke apne mic se (awaz
    // Bluetooth par sunai deti rehti hai). Sirf purane CALL mode + Bluetooth mein Bluetooth ka mic (SCO chalu hota hai).
    // Phir bhi khamoshi aaye (zero frames) to agli dafa seedha MIC source (micFallback).
    @Volatile private var micFallback = false

    private fun builtInMic(): AudioDeviceInfo? = try {
        audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
    } catch (_: Exception) { null }

    private fun bluetoothCallMic(): Boolean = callMode && currentOut?.let { isBluetooth(it.type) } == true

    private fun buildRecorder(): Triple<AudioRecord, AcousticEchoCanceler?, NoiseSuppressor?>? {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) { Log.w(TAG, "bad min buffer"); return null }
        val rec = try {
            AudioRecord(
                if (micFallback) MediaRecorder.AudioSource.MIC else MediaRecorder.AudioSource.VOICE_COMMUNICATION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, FRAME_SAMPLES * 2 * 4)
            )
        } catch (e: Exception) { Log.w(TAG, "AudioRecord create failed: ${e.message}"); return null }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            Log.w(TAG, "AudioRecord init failed")
            try { rec.release() } catch (_: Exception) {}
            return null
        }
        if (!bluetoothCallMic()) {
            builtInMic()?.let { d -> try { rec.setPreferredDevice(d) } catch (_: Exception) {} }
        }
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        try {
            if (AcousticEchoCanceler.isAvailable()) { aec = AcousticEchoCanceler.create(rec.audioSessionId); aec?.enabled = true }
        } catch (_: Exception) {}
        try {
            if (NoiseSuppressor.isAvailable()) { ns = NoiseSuppressor.create(rec.audioSessionId); ns?.enabled = true }
        } catch (_: Exception) {}
        return Triple(rec, aec, ns)
    }

    // Ek recorder chalata hai jab tak sab theek; lautta hai kyun band hua (REBUILD_* = naya recorder chahiye).
    private fun runRecorder(rec: AudioRecord, enc: OpusFrameEncoder, alive: () -> Boolean, lastZeroRebuild: Long): Int {
        val pcm = ShortArray(FRAME_SAMPLES)
        var recording = false
        var errors = 0          // lagataar ghalat read
        var empties = 0         // lagataar khali (0) read
        var zeroFrames = 0      // lagataar bilkul 0 wale frame (phone ne mic chup kara diya)
        var silencedSince = 0L
        var lastSilenceCheck = 0L
        while (alive()) {
            if (muted) {
                if (recording) {
                    try { rec.stop() } catch (_: Exception) {}
                    recording = false
                }
                if (musicOn) {
                    // Mic MUTE hai to song room mein NAHI jata (sirf apne phone par bajta hai).
                    // Music ke frames phenk dete hain — taake mic khulte hi purana jama hua gaana ek saath na nikle.
                    musicQueue.clear()
                    try { Thread.sleep(40) } catch (_: InterruptedException) { return REBUILD_NONE }
                    continue
                }
                try { Thread.sleep(60) } catch (_: InterruptedException) { return REBUILD_NONE }
                continue
            }
            if (!recording) {
                try {
                    rec.startRecording()
                    recording = rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
                } catch (_: IllegalStateException) {
                    recording = false
                }
                if (!recording) {
                    // Mic shuru hi nahi ho raha (doosri app ne pakda hua / recorder mara) -> naya recorder
                    return REBUILD_ERROR
                }
                errors = 0; empties = 0; zeroFrames = 0; silencedSince = 0L
            }
            var got = 0
            var bad = false
            while (got < FRAME_SAMPLES && alive() && !muted) {
                val n = rec.read(pcm, got, FRAME_SAMPLES - got)
                if (n < 0) {
                    // ERROR_DEAD_OBJECT (-6): recorder hamesha ke liye mar gaya; baaki error bhi baar baar = mara hua
                    if (n == AudioRecord.ERROR_DEAD_OBJECT) return REBUILD_ERROR
                    bad = true
                    break
                }
                if (n == 0) { empties++; break }
                got += n
            }
            if (bad) {
                if (++errors >= 8) return REBUILD_ERROR
                try { Thread.sleep(20) } catch (_: InterruptedException) { return REBUILD_NONE }
                continue
            }
            errors = 0
            if (got < FRAME_SAMPLES) {
                if (empties >= 60) return REBUILD_ERROR // ~1 sec+ tak kuch nahi aaya
                try { Thread.sleep(10) } catch (_: InterruptedException) { return REBUILD_NONE }
                continue
            }
            empties = 0

            // Android 10+: doosri app (call / WhatsApp / recorder) ne mic le liya to hamein sirf khamoshi milti hai
            // ("client silenced"). 1.5 sec se zyada aisa rahe to naya recorder — mic wapis milte hi awaz chal parti hai.
            val now = SystemClock.elapsedRealtime()
            if (Build.VERSION.SDK_INT >= 29 && now - lastSilenceCheck > 500L) {
                lastSilenceCheck = now
                val silenced = try { rec.activeRecordingConfiguration?.isClientSilenced == true } catch (_: Throwable) { false }
                if (silenced) {
                    if (silencedSince == 0L) silencedSince = now
                    else if (now - silencedSince > 1500L) return REBUILD_SILENCED
                } else silencedSince = 0L
            }

            // awaz ka level: bol rahe hon to apni profile par green ring
            var sum = 0L
            var peak = 0
            for (v in pcm) { val a = abs(v.toInt()); sum += a; if (a > peak) peak = a }
            if (sum / FRAME_SAMPLES > 450) selfLevelUntil = System.currentTimeMillis() + 350L
            // Bilkul 0 (digital khamoshi) 4 sec tak = kuch phones mic band kar ke zero dete hain (asli mic mein halki si
            // awaz hamesha hoti hai). 10 sec mein ek baar se zyada nahi.
            if (peak == 0) {
                if (++zeroFrames >= 200 && now - lastZeroRebuild > 10_000L) return REBUILD_ZERO
            } else zeroFrames = 0

            // music chal raha ho to mic ki awaz ke sath mix (music thora dabaya hua, taake bolna saaf rahe)
            if (musicOn) {
                val m = musicQueue.poll()
                if (m != null) {
                    for (i in 0 until FRAME_SAMPLES) {
                        val v = pcm[i] + (m[i] * 0.8f).toInt()
                        pcm[i] = (if (v > 32767) 32767 else if (v < -32768) -32768 else v).toShort()
                    }
                }
            }
            enc.encode(pcm)?.let { sendOut(it) }   // DTX (khamoshi) par null — kuch nahi bhejna
        }
        return REBUILD_NONE
    }

    // ------------------------------------------------------------------
    // Playback (LISTEN socket -> speaker)
    // ------------------------------------------------------------------
    // Mic ka ek Opus frame voice server ko (SPEAK socket; party mein seat par ho to, game mein hamesha).
    private fun sendOut(frame: ByteString) {
        try { BackendClient.sendVoiceFrame(frame.toByteArray()) } catch (e: Throwable) {
            Log.w(TAG, "send failed: ${e.message}")
        }
    }

    // Server se aane wala voice frame [1 byte slot][2 byte seq][opus] — LISTEN socket (VoiceSockets), party aur game dono.
    fun onIncoming(data: ByteArray) = onListenFrame(data)

    // LISTEN socket ka frame: [1 byte slot][2 byte seq][opus].
    private fun onListenFrame(data: ByteArray) {
        try {
            if (!running || roomMuted) return
            if (data.size < LISTEN_HEADER + 1 || data.size > LISTEN_HEADER + MAX_RX_OPUS) return
            val slot = data[0].toInt() and 0xFF
            if (slot > 14) return
            // Maine is slot ko mute kiya hai (doosre player ko mute) — us ki awaz bilkul nahi sunni.
            if (mutedSlots.contains(slot)) return
            val seq = ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
            val pkt = data.copyOfRange(LISTEN_HEADER, data.size)
            lastHeard[slot] = System.currentTimeMillis()
            val p = synchronized(players) {
                players[slot] ?: Player().also { players[slot] = it }
            }
            p.offer(seq, pkt)
        } catch (e: Throwable) {
            // OkHttp ke thread par exception se app crash na ho
            Log.w(TAG, "listen frame error: ${e.message}")
        }
    }

    private fun releaseAllPlayers() {
        val victims = ArrayList<Player>()
        synchronized(players) {
            for (i in players.indices) {
                players[i]?.let { victims.add(it) }
                players[i] = null
            }
        }
        if (victims.isEmpty()) return
        // join() main thread par na ho (ANR se bachao)
        Thread({ victims.forEach { it.release() } }, "voice-release").start()
    }

    // Jo seat 30 second se chup hai, uska AudioTrack + thread chhod do (10 seats = 10 thread hamesha zinda na rahein).
    private fun reapIdlePlayers(now: Long) {
        val victims = ArrayList<Player>()
        synchronized(players) {
            for (i in players.indices) {
                val p = players[i] ?: continue
                if (now - (lastHeard[i] ?: 0L) > IDLE_RELEASE_MS) {
                    players[i] = null
                    victims.add(p)
                }
            }
        }
        if (victims.isEmpty()) return
        Thread({ victims.forEach { it.release() } }, "voice-reap").start()
    }

    // Jitter buffer (20 ms ke frames mein). Net achha ho to kam delay; awaaz atakne lage to khud badhta hai, phir shaant hone par ghatta hai.
    // Awaaz kat-kat kar aa rahi thi: mobile net par packet atak kar ek saath aate hain, 200 ms ka buffer unhe sambhal nahi pata tha
    // (bahut jama hone par purane frame phenk diye jate the = awaaz mein kaat). Ab buffer bada: thora delay, lekin kaat kam.
    private const val JITTER_MIN = 4        // 80 ms
    private const val JITTER_START = 6      // 120 ms
    private const val JITTER_MAX = 20       // 400 ms — isse zyada kabhi jama nahi hota (purane frame hata diye jate hain)
    private const val MAX_PLC = 3           // itne frame tak gum ho to PLC/FEC; isse bade gap par seedha aage barh jao
    private const val PLC_FILL_MS = 40L     // packet late ho to itni der PLC se bharo, phir chup (track khud khali hota hai)
    private const val IDLE_PAUSE_MS = 250L  // itni der packet na aaye to track pause (naye bolne par dobara prebuffer)
    private const val RESYNC_MS = 600L      // itni khamoshi ke baad seq naye sire se (DTX / sender restart)
    private const val LATE_RESET = 50L      // itna peeche ka seq = sender restart, late packet nahi
    private const val IDLE_RELEASE_MS = 30_000L

    private const val K_NORMAL = 0
    private const val K_FEC = 1
    private const val K_PLC = 2
    private const val K_EMPTY = 3
    private const val K_RESTART = 4

    // Ek seat: apna Opus decoder + jitter buffer + AudioTrack + play thread.
    // Network thread sirf offer() karta hai (lock ke andar chhota kaam). Decoder sirf play thread chhoota hai.
    private class Player {
        private val lock = ReentrantLock()
        private val cond = lock.newCondition()
        private val buf = TreeMap<Long, ByteArray>()     // unwrapped seq -> opus packet (sorted)
        private var hasHighest = false
        private var highest = 0L
        private var expected = 0L                        // agla seq jo bajna hai
        private var hasPlayed = false
        private var restart = false
        private var lastArrival = 0L
        private var outPkt: ByteArray? = null            // sirf play thread padhta/likhta hai

        // Play shuru karne se pehle itne frame jama hon (atakne par badhta hai)
        @Volatile private var target = JITTER_START
        @Volatile private var alive = true
        private var track: AudioTrack? = null
        private val thread: Thread

        init {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            // LOUD mode: MEDIA stream (phone ka speaker, poora media volume). CALL mode: purana call stream.
            val attrs = AudioAttributes.Builder()
                .setUsage(if (callMode) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            // Doosron ki awaz "music share" (screen audio capture) mein wapis na jaye (echo)
            if (Build.VERSION.SDK_INT >= 29) attrs.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs.build())
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, FRAME_SAMPLES * 2 * 8)) // 160 ms: sasti phones par device-level underrun kam
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            setPreferred(if (!callMode) currentOut else currentOut?.takeIf { !isBluetooth(it.type) || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO })
            thread = Thread({ loop() }, "voice-play")
            thread.start()
        }

        fun setPreferred(dev: AudioDeviceInfo?) {
            try { track?.setPreferredDevice(dev) } catch (_: Exception) {}
        }

        // 16-bit seq ko lamba (wrap-free) number banao.
        private fun unwrapLocked(seq: Int): Long {
            if (!hasHighest) { hasHighest = true; highest = seq.toLong(); return highest }
            val delta = ((seq - (highest and 0xFFFFL).toInt() + 0x8000) and 0xFFFF) - 0x8000
            val u = highest + delta
            if (u > highest) highest = u
            return u
        }

        private fun resetLocked() {
            buf.clear()
            hasHighest = false
            hasPlayed = false
            restart = true
        }

        fun offer(seq: Int, pkt: ByteArray) {
            if (!alive) return
            val now = SystemClock.elapsedRealtime()
            lock.lock()
            try {
                // lambi khamoshi (DTX) ke baad ya sender restart par naya sire se shuru
                if (hasHighest && now - lastArrival > RESYNC_MS) resetLocked()
                lastArrival = now
                var u = unwrapLocked(seq)
                if (hasPlayed && u < expected) {
                    if (expected - u <= LATE_RESET) return          // late packet — jis ka waqt guzar gaya
                    resetLocked(); u = unwrapLocked(seq)            // bohat peeche = sender ne seq dobara 0 se shuru kiya
                }
                if (buf.containsKey(u)) return                      // duplicate
                buf[u] = pkt
                // Delay 200 ms se na badhe: bahut jama ho jaye to sab se PURANE frame hatao, aur wahin se aage barho
                var dropped = false
                while (buf.size > JITTER_MAX) { buf.pollFirstEntry(); dropped = true }
                if (dropped && hasPlayed) expected = buf.firstKey()
                cond.signal()
            } finally {
                lock.unlock()
            }
        }

        // Naya bolna: pehla packet aane tak ruko, phir target frame jama hone tak (zyada se zyada target*20 ms + 60 ms).
        private fun waitForStart(): Boolean {
            lock.lock()
            try {
                while (alive && buf.isEmpty()) cond.await(200, TimeUnit.MILLISECONDS)
                if (!alive) return false
                var left = TimeUnit.MILLISECONDS.toNanos(target * FRAME_MS + 60L)
                while (alive && buf.size < target && left > 0L) left = cond.awaitNanos(left)
                if (!alive || buf.isEmpty()) return false
                expected = buf.firstKey()
                hasPlayed = true
                restart = false
                return true
            } finally {
                lock.unlock()
            }
        }

        // Agla frame kaise bajana hai: normal / FEC (agla packet pichla gum frame bachata hai) / PLC / kuch nahi.
        private fun takeNext(): Int {
            lock.lock()
            try {
                var waited = false
                while (alive) {
                    if (restart) return K_RESTART
                    val first = buf.firstEntry()
                    if (first == null) {
                        if (waited) return K_EMPTY
                        waited = true
                        cond.await(FRAME_MS, TimeUnit.MILLISECONDS)   // ek frame tak packet ka intezaar
                        continue
                    }
                    val key = first.key
                    if (key < expected) { buf.pollFirstEntry(); continue }
                    if (key == expected) {
                        buf.pollFirstEntry(); expected++
                        outPkt = first.value
                        return K_NORMAL
                    }
                    val gap = key - expected
                    if (gap > MAX_PLC) { expected = key; continue }   // bada gap: PLC se shor banane ke bajaye seedha aage
                    if (gap == 1L) {
                        expected++
                        outPkt = first.value                          // packet buf mein rehta hai, agle round mein normal bajega
                        return K_FEC
                    }
                    expected++
                    return K_PLC
                }
                return K_EMPTY
            } finally {
                lock.unlock()
            }
        }

        private fun underruns(t: AudioTrack): Int =
            if (Build.VERSION.SDK_INT < 24) 0 else try { t.underrunCount } catch (_: Exception) { 0 }

        private fun idle(t: AudioTrack) {
            try { t.pause(); t.flush() } catch (_: Exception) {}
        }

        private fun loop() {
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (_: Exception) { }
            val t = track ?: return
            val dec = try {
                OpusFrameDecoder()
            } catch (e: Throwable) {
                Log.w(TAG, "opus decoder init failed: ${e.message}")
                return
            }
            val pcm = ShortArray(FRAME_SAMPLES)
            var started = false
            var lastUnder = 0
            var calmSince = SystemClock.elapsedRealtime()
            var emptyMs = 0L
            try {
                while (alive) {
                    if (!started && !waitForStart()) continue
                    var kind = takeNext()
                    if (kind == K_RESTART) { idle(t); started = false; emptyMs = 0L; continue }
                    if (kind == K_EMPTY) {
                        if (!started) continue
                        emptyMs += FRAME_MS
                        if (emptyMs <= PLC_FILL_MS) {
                            kind = K_PLC                              // chhota atkaav: PLC se bharo (expected aage nahi barhta)
                        } else {
                            if (emptyMs >= IDLE_PAUSE_MS) { idle(t); started = false; emptyMs = 0L }
                            continue                                  // track khud khamoshi bajata hai
                        }
                    } else {
                        emptyMs = 0L
                    }
                    val p = outPkt
                    val ok = when (kind) {
                        K_NORMAL -> p != null && dec.decode(p, pcm)
                        K_FEC -> p != null && dec.decodeFec(p, pcm)
                        else -> dec.conceal(pcm)
                    }
                    if (!ok) continue
                    t.write(pcm, 0, FRAME_SAMPLES)
                    val now = SystemClock.elapsedRealtime()
                    if (!started) {
                        t.play()
                        started = true
                        lastUnder = underruns(t)
                        calmSince = now
                    } else {
                        val u = underruns(t)
                        if (u > lastUnder) {
                            // Frame late aaye (net atka) — buffer bada karo aur kuch frame jama kar ke dobara chalo
                            lastUnder = u
                            target = (target + 2).coerceAtMost(JITTER_MAX)
                            calmSince = now
                            try { t.pause() } catch (_: Exception) {}
                            started = false
                        } else if (now - calmSince > 20_000L && target > JITTER_MIN) {
                            // 20 second se koi atkan nahi — delay thora kam karo
                            target--
                            calmSince = now
                        }
                    }
                }
            } catch (_: InterruptedException) {
            } catch (e: Exception) {
                Log.w(TAG, "playback error: ${e.message}")
            }
        }

        fun release() {
            alive = false
            thread.interrupt()
            try { thread.join(300) } catch (_: InterruptedException) {}
            try { track?.stop() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
            track = null
        }
    }

    // ------------------------------------------------------------------
    // "Kaun bol raha hai" — profile par green ring ke liye
    // ------------------------------------------------------------------
    @Volatile private var lastCaptureRevive = 0L
    private val sweeper = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            val s = HashSet<Int>()
            for ((slot, t) in lastHeard) if (now - t < 450) s.add(slot)
            if (now < selfLevelUntil && !muted) s.add(SELF_SLOT)
            if (s != speaking) speaking = s
            reapIdlePlayers(now)
            // Mic ka thread kisi wajah se ruk gaya ho (crash / library error) to dobara chalao — warna mic ON dikhta, awaz nahi jati
            if (hasPermission && !capturing && now - lastCaptureRevive > 3000L) {
                lastCaptureRevive = now
                startCapture()
            }
            main.postDelayed(this, 150)
        }
    }
}
