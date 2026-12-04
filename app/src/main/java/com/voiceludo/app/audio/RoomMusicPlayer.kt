package com.voiceludo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voiceludo.app.net.BackendClient
import java.nio.ByteOrder
import kotlin.math.floor

enum class LoopMode { ALL, ONE }

// Plays a song file from the phone: the user hears it locally (AudioTrack) and the same audio is
// sent to the room as 16 kHz mono frames through VoiceEngine.pushMusicFrame — no screen capture needed.
object RoomMusicPlayer {
    private const val TAG = "RoomMusicPlayer"
    private const val FRAME_SAMPLES = 320 // 20 ms at 16 kHz, same as VoiceEngine

    var current by mutableStateOf<MusicSong?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var volume by mutableStateOf(0.7f)
    var loopMode by mutableStateOf(LoopMode.ALL)

    // Set by the room screen so messages show as toasts.
    @Volatile var onError: ((String) -> Unit)? = null
    @Volatile var onStarted: (() -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private var queue: List<MusicSong> = emptyList()
    private var appCtx: Context? = null

    @Volatile private var gen = 0
    @Volatile private var paused = false
    @Volatile private var seekToMs = -1L

    fun play(ctx: Context, song: MusicSong, list: List<MusicSong>) {
        appCtx = ctx.applicationContext
        queue = list
        val first = !VoiceEngine.musicOn
        gen += 1
        val myGen = gen
        paused = false
        seekToMs = -1L
        current = song
        positionMs = 0L
        durationMs = song.durationMs
        playing = true
        if (first) {
            VoiceEngine.startMusic()
            BackendClient.partyMusic(true)
            onStarted?.invoke()
        }
        val c = appCtx ?: return
        Thread({ decodeLoop(c, song, myGen) }, "room-music").start()
    }

    fun togglePause() {
        if (current == null) return
        paused = !paused
        playing = !paused
        // Pause = room mein sab ko music-notes band; dobara chalao = phir shuru
        if (VoiceEngine.musicOn) BackendClient.partyMusic(!paused)
    }

    fun seekTo(ms: Long) {
        if (current == null) return
        seekToMs = ms.coerceIn(0L, maxOf(durationMs, 0L))
        positionMs = seekToMs
    }

    fun skip(delta: Int) {
        val cur = current ?: return
        val c = appCtx ?: return
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.id == cur.id }
        val n = queue.size
        val next = queue[((if (idx < 0) 0 else idx) + delta + n) % n]
        play(c, next, queue)
    }

    fun toggleLoop() {
        loopMode = if (loopMode == LoopMode.ALL) LoopMode.ONE else LoopMode.ALL
    }

    // Stops the song and tells the room the music is off.
    fun stop() {
        gen += 1
        paused = false
        current = null
        playing = false
        positionMs = 0L
        durationMs = 0L
        if (VoiceEngine.musicOn) {
            VoiceEngine.stopMusic()
            BackendClient.partyMusic(false)
        }
    }

    private fun onEnded(myGen: Int) {
        if (myGen != gen) return
        val cur = current ?: return
        val c = appCtx ?: return
        if (loopMode == LoopMode.ONE || queue.size <= 1) play(c, cur, queue) else skip(1)
    }

    private fun buildTrack(sr: Int, localCh: Int): AudioTrack {
        val mask = if (localCh >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val min = AudioTrack.getMinBufferSize(sr, mask, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(mask)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(min, sr * localCh * 2 / 5)) // about 200 ms
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    // result: 0 = replaced / stopped, 1 = song finished, 2 = room audio went off, 3 = error
    private fun decodeLoop(ctx: Context, song: MusicSong, myGen: Int) {
        var ex: MediaExtractor? = null
        var codec: MediaCodec? = null
        var track: AudioTrack? = null
        var result = 0
        try {
            ex = MediaExtractor()
            ex.setDataSource(ctx, song.uri, null)
            var idx = -1
            for (i in 0 until ex.trackCount) {
                val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("audio/")) { idx = i; break }
            }
            if (idx < 0) throw IllegalStateException("no audio track")
            ex.selectTrack(idx)
            val inFmt = ex.getTrackFormat(idx)
            val mime = inFmt.getString(MediaFormat.KEY_MIME) ?: throw IllegalStateException("no mime")
            if (inFmt.containsKey(MediaFormat.KEY_DURATION)) {
                val d = inFmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                if (d > 0) durationMs = d
            }
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inFmt, null, null, 0)
            codec.start()

            var sr = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            var localCh = if (ch >= 2) 2 else 1
            track = buildTrack(sr, localCh)
            track.play()
            var trackPlaying = true

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val frame = ShortArray(FRAME_SAMPLES)
            var fill = 0
            var phase = 0.0
            var lastSample = 0f

            while (true) {
                if (myGen != gen) { result = 0; break }
                if (!VoiceEngine.musicOn) { result = 2; break }

                if (paused) {
                    if (trackPlaying) { try { track?.pause() } catch (_: Exception) {}; trackPlaying = false }
                    if (seekToMs < 0) { try { Thread.sleep(40) } catch (_: InterruptedException) { break }; continue }
                } else if (!trackPlaying) {
                    try { track?.play() } catch (_: Exception) {}
                    trackPlaying = true
                }

                val sk = seekToMs
                if (sk >= 0) {
                    seekToMs = -1L
                    ex.seekTo(sk * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()
                    try { track?.pause(); track?.flush() } catch (_: Exception) {}
                    if (!paused) { try { track?.play() } catch (_: Exception) {} }
                    inputDone = false
                    phase = 0.0
                    fill = 0
                }

                if (!inputDone) {
                    val ii = codec.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val buf = codec.getInputBuffer(ii)
                        val sz = if (buf != null) ex.readSampleData(buf, 0) else -1
                        if (sz < 0) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(ii, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }

                val oi = codec.dequeueOutputBuffer(info, 10_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    val nsr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val nch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = of.containsKey("pcm-encoding") && of.getInteger("pcm-encoding") == 4
                    val nLocal = if (nch >= 2) 2 else 1
                    if (nsr != sr || nLocal != localCh) {
                        try { track?.stop(); track?.release() } catch (_: Exception) {}
                        track = buildTrack(nsr, nLocal)
                        if (!paused) track.play()
                    }
                    sr = nsr; ch = nch; localCh = nLocal
                } else if (oi >= 0) {
                    val ob = codec.getOutputBuffer(oi)
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        ob.order(ByteOrder.LITTLE_ENDIAN)
                        val pcm: ShortArray
                        if (floatPcm) {
                            val fb = ob.asFloatBuffer()
                            val n = fb.remaining()
                            pcm = ShortArray(n)
                            for (k in 0 until n) {
                                val v = (fb.get() * 32767f).toInt()
                                pcm[k] = (if (v > 32767) 32767 else if (v < -32768) -32768 else v).toShort()
                            }
                        } else {
                            val sb = ob.asShortBuffer()
                            pcm = ShortArray(sb.remaining())
                            sb.get(pcm)
                        }
                        val frames = pcm.size / ch
                        val vol = volume.coerceIn(0f, 1f)

                        // local playback (stereo or mono)
                        val local = ShortArray(frames * localCh)
                        val mono = FloatArray(frames)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until ch) sum += pcm[f * ch + c]
                            mono[f] = sum / ch
                            for (c in 0 until localCh) local[f * localCh + c] = pcm[f * ch + c]
                        }
                        try { track?.setVolume(vol) } catch (_: Exception) {}
                        track?.write(local, 0, local.size)

                        // room: mono -> 16 kHz with linear resampling
                        val step = sr / 16000.0
                        var pos = phase
                        while (pos < frames - 1) {
                            val i0 = floor(pos).toInt()
                            val fr = (pos - i0).toFloat()
                            val a = if (i0 < 0) lastSample else mono[i0]
                            val b = mono[i0 + 1]
                            val v = ((a + (b - a) * fr) * vol).toInt()
                            frame[fill++] = (if (v > 32767) 32767 else if (v < -32768) -32768 else v).toShort()
                            if (fill == FRAME_SAMPLES) {
                                if (myGen == gen) VoiceEngine.pushMusicFrame(frame.copyOf())
                                fill = 0
                            }
                            pos += step
                        }
                        phase = pos - frames
                        if (frames > 0) lastSample = mono[frames - 1]
                        positionMs = info.presentationTimeUs / 1000L
                    }
                    val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    codec.releaseOutputBuffer(oi, false)
                    if (eos) { result = 1; break }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "playback error: ${e.message}")
            result = 3
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { ex?.release() } catch (_: Exception) {}
            try { track?.stop() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
        }
        main.post {
            if (myGen == gen) {
                when (result) {
                    1 -> onEnded(myGen)
                    2 -> stop()
                    3 -> {
                        stop()
                        onError?.invoke("This song can't be played. Please choose another one.")
                    }
                }
            }
        }
    }
}
