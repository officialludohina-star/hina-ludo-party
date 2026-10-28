package com.voiceludo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voiceludo.app.net.BackendClient
import java.nio.ByteOrder

// ============================================================================
// In-app music player (screen capture ki zaroorat nahi):
//  1. Gaane ki file MediaExtractor + MediaCodec se PCM mein decode hoti hai
//  2. Wohi PCM user ke apne phone par AudioTrack se bajti hai (pura quality)
//  3. Saath hi 16 kHz mono 20 ms ke frames bana kar VoiceEngine.pushMusicFrame() ko jate hain,
//     jahan se woh mic ke sath mix hokar room mein jate hain (sirf mic seat par baithe user ke liye).
// AudioTrack ka blocking write hi real-time pace deta hai.
// ============================================================================
object MusicPlayer {
    private const val TAG = "MusicPlayer"
    private const val ROOM_RATE = 16000.0
    private const val ROOM_FRAME = 320 // VoiceEngine ke FRAME_SAMPLES (20 ms @ 16 kHz)

    var current by mutableStateOf<MusicSong?>(null)
        private set
    var paused by mutableStateOf(false)
        private set

    // ---- player panel ke liye ----
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var volume by mutableStateOf(0.8f)
        private set
    /** 0 = list loop, 1 = single loop, 2 = shuffle */
    var repeatMode by mutableStateOf(0)
        private set
    /** true = gaana room ko bhi sunai deta hai; false = sirf apne phone par */
    var shareToRoom by mutableStateOf(true)
        private set

    @Volatile private var generation = 0
    @Volatile private var pausedFlag = false
    @Volatile private var seekToMs = -1L
    @Volatile private var vol = 0.8f
    @Volatile private var share = true
    private var appCtx: Context? = null
    private var queue: List<MusicSong> = emptyList()
    private val main = Handler(Looper.getMainLooper())

    /** UI ke liye error / info message (official English). */
    var onMessage: ((String) -> Unit)? = null

    fun isPlaying(song: MusicSong): Boolean = current?.uri == song.uri && !paused

    fun play(ctx: Context, song: MusicSong, list: List<MusicSong>) {
        val gen = ++generation
        queue = list
        current = song
        paused = false
        pausedFlag = false
        seekToMs = -1L
        positionMs = 0L
        durationMs = song.durationMs
        VoiceEngine.startMusic()
        BackendClient.partyMusic(share)
        val app = ctx.applicationContext
        appCtx = app
        Thread({ decodeLoop(app, song, gen) }, "music-player").also { it.isDaemon = true; it.start() }
    }

    fun togglePause() {
        if (current == null) return
        paused = !paused
        pausedFlag = paused
    }

    fun seekTo(ms: Long) {
        if (current == null) return
        val m = ms.coerceIn(0L, maxOf(0L, durationMs - 500L))
        positionMs = m
        seekToMs = m
    }

    fun updateVolume(v: Float) {
        val f = v.coerceIn(0f, 1f)
        volume = f
        vol = f
    }

    fun cycleRepeat(): String {
        repeatMode = (repeatMode + 1) % 3
        return when (repeatMode) { 0 -> "List loop"; 1 -> "Single loop"; else -> "Shuffle" }
    }

    fun setShare(on: Boolean) {
        shareToRoom = on
        share = on
        if (current != null) BackendClient.partyMusic(on)
    }

    fun next() {
        val ctx = appCtx ?: return
        val cur = current ?: return
        val list = queue
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.uri == cur.uri }
        val n = if (repeatMode == 2 && list.size > 1) {
            var r = list.indices.random()
            while (r == i) r = list.indices.random()
            r
        } else (i + 1).mod(list.size)
        play(ctx, list[n], list)
    }

    fun previous() {
        val ctx = appCtx ?: return
        val cur = current ?: return
        if (positionMs > 3000L) { seekTo(0L); return }
        val list = queue
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.uri == cur.uri }
        play(ctx, list[(i - 1).mod(list.size)], list)
    }

    fun stop() {
        generation++
        val was = current != null
        current = null
        paused = false
        pausedFlag = false
        if (was || VoiceEngine.musicOn) {
            VoiceEngine.stopMusic()
            if (was) BackendClient.partyMusic(false)
        }
    }

    private fun say(msg: String) {
        main.post { onMessage?.invoke(msg) }
    }

    private fun playNext(ctx: Context, finished: MusicSong, gen: Int) {
        main.post {
            if (gen != generation) return@post
            val list = queue
            when {
                repeatMode == 1 -> play(ctx, finished, list)
                list.size > 1 -> next()
                else -> stop()
            }
        }
    }

    private fun buildTrack(sr: Int, ch: Int): AudioTrack {
        val mask = if (ch == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val outCh = if (ch == 1) 1 else 2
        val min = AudioTrack.getMinBufferSize(sr, mask, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(sr).setChannelMask(mask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            )
            .setBufferSizeInBytes(maxOf(min, sr * outCh * 2 / 5)) // ~200 ms
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun decodeLoop(ctx: Context, song: MusicSong, gen: Int) {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var track: AudioTrack? = null
        var natural = false
        try {
            extractor = MediaExtractor()
            extractor.setDataSource(ctx, Uri.parse(song.uri), null)
            var idx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; fmt = f; break }
            }
            if (idx < 0 || fmt == null) { say("This file could not be played."); return }
            extractor.selectTrack(idx)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
            }
            var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var cur: AudioTrack = buildTrack(sr, ch)
            track = cur
            cur.play()

            val info = MediaCodec.BufferInfo()
            val frame = ShortArray(ROOM_FRAME)
            var fi = 0
            // 16 kHz mono mein badalne ka seedha tareeqa: window ka average (halka anti-alias)
            var step = sr / ROOM_RATE
            var acc = 0.0
            var sum = 0.0
            var cnt = 0
            var inputDone = false
            var outputDone = false
            var trackPaused = false

            var lastPosUpdate = 0L
            while (!outputDone && gen == generation) {
                val sk = seekToMs
                if (sk >= 0L) {
                    seekToMs = -1L
                    extractor.seekTo(sk * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()
                    cur.pause(); cur.flush()
                    if (!trackPaused) cur.play()
                    inputDone = false
                    fi = 0; acc = 0.0; sum = 0.0; cnt = 0
                    continue
                }
                if (pausedFlag) {
                    if (!trackPaused) { cur.pause(); trackPaused = true }
                    Thread.sleep(60)
                    continue
                } else if (trackPaused) {
                    cur.play(); trackPaused = false
                }

                if (!inputDone) {
                    val ib = codec.dequeueInputBuffer(5000)
                    if (ib >= 0) {
                        val buf = codec.getInputBuffer(ib)
                        val n = if (buf != null) extractor.readSampleData(buf, 0) else -1
                        if (n < 0) {
                            codec.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(ib, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val ob = codec.dequeueOutputBuffer(info, 5000)
                if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    val nsr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val nch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    if (nsr != sr || nch != ch) {
                        cur.stop(); cur.release()
                        sr = nsr; ch = nch
                        cur = buildTrack(sr, ch)
                        track = cur
                        cur.play()
                        step = sr / ROOM_RATE
                        acc = 0.0; sum = 0.0; cnt = 0
                    }
                } else if (ob >= 0) {
                    val out = codec.getOutputBuffer(ob)
                    if (out != null && info.size > 0) {
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        val pcm = ShortArray(info.size / 2)
                        out.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm)

                        // ---- 1) apne phone par bajao (mono ya stereo) ----
                        val local: ShortArray = if (ch <= 2) pcm else {
                            val frames = pcm.size / ch
                            ShortArray(frames * 2) { k -> pcm[(k / 2) * ch + (k % 2)] }
                        }
                        val v = vol
                        cur.setVolume(v)
                        cur.write(local, 0, local.size)

                        // ---- 2) room ke liye 16 kHz mono frames ----
                        val frames = pcm.size / ch
                        for (f in 0 until frames) {
                            var m = 0
                            for (c in 0 until ch) m += pcm[f * ch + c].toInt()
                            sum += m.toDouble() / ch
                            cnt++
                            acc += 1.0
                            if (acc >= step) {
                                acc -= step
                                frame[fi++] = (sum / cnt * v).toInt().coerceIn(-32768, 32767).toShort()
                                sum = 0.0; cnt = 0
                                if (fi == ROOM_FRAME) {
                                    if (share && VoiceEngine.musicOn) VoiceEngine.pushMusicFrame(frame.copyOf())
                                    fi = 0
                                }
                            }
                        }
                    }
                    val posMs = info.presentationTimeUs / 1000L
                    if (kotlin.math.abs(posMs - lastPosUpdate) >= 250L && seekToMs < 0L) {
                        lastPosUpdate = posMs
                        positionMs = posMs
                    }
                    codec.releaseOutputBuffer(ob, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                        natural = true
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "playback failed: ${e.message}")
            if (gen == generation) {
                say("This song could not be played.")
                main.post { if (gen == generation) stop() }
            }
            return
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
            try {
                if (natural) track?.stop() else { track?.pause(); track?.flush() }
            } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
        }
        if (natural && gen == generation) playNext(ctx, song, gen)
    }
}
