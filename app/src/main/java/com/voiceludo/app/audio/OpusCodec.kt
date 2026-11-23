package com.voiceludo.app.audio

import android.util.Log
import okio.ByteString
import okio.ByteString.Companion.toByteString
import io.github.jaredmdobson.concentus.OpusApplication
import io.github.jaredmdobson.concentus.OpusDecoder
import io.github.jaredmdobson.concentus.OpusEncoder
import io.github.jaredmdobson.concentus.OpusSignal

// ============================================================================
// Opus wrappers (Concentus — pure Java/Kotlin, koi NDK / native library nahi).
//   Format : 16 kHz mono, 20 ms frame (320 sample), ~22 kbps VBR, in-band FEC + DTX.
//   Packet : SPEAK  -> [2 byte seq BE][opus]   (ek WebSocket message = ek packet)
//
// Gradle:  implementation("io.github.jaredmdobson:concentus:1.0.2")   // version Maven Central par ek dafa check kar lein
// ============================================================================

private const val TAG = "OpusCodec"
internal const val OPUS_FRAME_SAMPLES = 320          // 20 ms @ 16 kHz
private const val OPUS_BITRATE = 22_000              // 20–24 kbps ke beech
private const val OPUS_COMPLEXITY = 5                // pure-Java encoder ke liye halka rakha (CPU/battery)
// FEC tabhi encode hota hai jab encoder ko "expected loss" > 0 bataya ho (warna setUseInbandFEC bekaar).
private const val OPUS_EXPECTED_LOSS_PCT = 10
private const val OPUS_MAX_PACKET = 160              // 22 kbps par ek packet ~55 byte; yeh bohat khula hai
private const val DTX_MAX_BYTES = 2                  // DTX khamoshi ke packet 1–2 byte ke hote hain: bheje nahi jate

internal class OpusFrameEncoder {
    private val enc = OpusEncoder(VoiceEngine.SAMPLE_RATE, 1, OpusApplication.OPUS_APPLICATION_VOIP).also {
        it.setBitrate(OPUS_BITRATE)
        it.setComplexity(OPUS_COMPLEXITY)
        it.setUseVBR(true)                        // DTX ke liye VBR zaroori
        it.setSignalType(OpusSignal.OPUS_SIGNAL_VOICE)
        it.setUseInbandFEC(true)
        it.setPacketLossPercent(OPUS_EXPECTED_LOSS_PCT)
        it.setUseDTX(true)
    }
    private val out = ByteArray(2 + OPUS_MAX_PACKET)
    private var seq = 0

    // [2 byte seq][opus] wapis deta hai; DTX (khamoshi) ya error par null — us frame ka seq phir bhi guzar jata hai,
    // isliye receiver ko khamoshi ka gap nazar aata hai aur woh naya "bolna" pehchan leta hai.
    fun encode(pcm: ShortArray): ByteString? {
        val s = seq
        seq = (seq + 1) and 0xFFFF
        val n = try {
            enc.encode(pcm, 0, OPUS_FRAME_SAMPLES, out, 2, OPUS_MAX_PACKET)
        } catch (e: Exception) {
            Log.w(TAG, "encode failed: ${e.message}")
            return null
        }
        if (n <= DTX_MAX_BYTES) return null
        out[0] = (s shr 8).toByte()
        out[1] = s.toByte()
        return out.toByteString(0, 2 + n)       // copy hota hai, isliye `out` dobara istemal karna safe hai
    }
}

// Har seat ka apna decoder (Opus decoder stateful hota hai — seats ke beech share nahi karna).
// Sirf us seat ka play-thread isse chhoota hai, isliye lock nahi chahiye.
internal class OpusFrameDecoder {
    private val dec = OpusDecoder(VoiceEngine.SAMPLE_RATE, 1)

    fun decode(pkt: ByteArray, out: ShortArray): Boolean = run(pkt, out, false)

    // "pkt" agla packet hai: us mein pichle (gum) frame ka FEC data hota hai.
    fun decodeFec(pkt: ByteArray, out: ShortArray): Boolean = run(pkt, out, true)

    // Packet gum / late: decoder khud awaz ka andaza lagata hai (PLC).
    fun conceal(out: ShortArray): Boolean = run(null, out, false)

    private fun run(pkt: ByteArray?, out: ShortArray, fec: Boolean): Boolean = try {
        val n = dec.decode(pkt, 0, pkt?.size ?: 0, out, 0, OPUS_FRAME_SAMPLES, fec)
        n == OPUS_FRAME_SAMPLES
    } catch (e: Exception) {
        Log.w(TAG, "decode failed: ${e.message}")
        false
    }
}
