package com.voiceludo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.voiceludo.app.R

// ==== SoundManager ====
// Poore game ke saare sound-effects + lobby background music ka ek hi
// markazi (central) control point. Short SFX (kill, click, dice, waghera)
// SoundPool se — kam latency, overlap-friendly (ek sath kai awazein baj
// sakti hain). Lobby ka background music alag se ek looping MediaPlayer se
// (SoundPool lambi/looping cheezon ke liye theek nahi).
object SoundManager {
    // Do pool: gamePool (alag "game" stream) aur callPool (voice-call wali stream). Voice call chalu
    // ho (VoiceEngine MODE_IN_COMMUNICATION) to game ki awazein bhi usi call stream par chalti hain,
    // taake call ki awaz ke sath ek hi volume/route mein mix hon aur game ki awaz akeli upar se na chade.
    private var gamePool: SoundPool? = null
    private var callPool: SoundPool? = null
    private val gameIds = mutableMapOf<Int, Int>()
    private val callIds = mutableMapOf<Int, Int>()
    private val gameLoaded = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private val callLoaded = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private var lobbyPlayer: MediaPlayer? = null

    // Voice call chal rahi ho to true (VoiceEngine set karta hai).
    @Volatile var callActive = false
        private set
    // Call ke sath game ki SFX / lobby music ka volume (0..1) — call mein awaz dabi rahe, bolne walon ki
    // awaz saaf sunai de. Zyada/kam karna ho to yahan badlo.
    private const val CALL_SFX_GAIN = 0.55f
    private const val CALL_MUSIC_GAIN = 0.25f

    // User setting se control hota hai (agar app mein "mute sounds" jaisa
    // koi toggle ho) — abhi default false (sound ON) rakha hai.
    var muted = false

    // Settings ke do toggle (phone mein yaad rehte hain): Sound = tap ki tick-tick + saari game awazein, Music = lobby music
    var soundEnabled = true
        private set
    var musicEnabled = true
        private set
    private var lobbyWanted = false          // abhi koi lobby screen music maang rahi hai
    private var lobbyCtx: Context? = null
    private const val PREFS = "audio_prefs"

    private fun loadPrefs(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        soundEnabled = p.getBoolean("sound_on", true)
        musicEnabled = p.getBoolean("music_on", true)
    }

    fun setSoundEnabled(ctx: Context, on: Boolean) {
        soundEnabled = on
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("sound_on", on).apply()
    }

    fun setMusicEnabled(ctx: Context, on: Boolean) {
        musicEnabled = on
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("music_on", on).apply()
        if (!on) {
            lobbyPlayer?.let { runCatching { it.stop() }; runCatching { it.release() } }
            lobbyPlayer = null
        } else if (lobbyWanted) {
            startLobbyMusic(lobbyCtx ?: ctx)
        }
    }

    private val allSfx = intArrayOf(
        R.raw.sfx_kill, R.raw.sfx_click, R.raw.sfx_win, R.raw.sfx_dice_roll,
        R.raw.sfx_extra_dice, R.raw.sfx_opp_left, R.raw.sfx_last_sec,
        R.raw.sfx_lose, R.raw.sfx_magic_dice, R.raw.sfx_my_turn,
        R.raw.sfx_opp_turn, R.raw.sfx_rocket, R.raw.sfx_three_six,
        R.raw.sfx_token_move, R.raw.sfx_firework
    )

    // App/Activity shuru hote hi ek hi baar call karna hai (MainActivity
    // onCreate mein). Dobara call karne se kuch nahi hota (soundPool != null
    // guard).
    fun init(context: Context) {
        if (gamePool != null) return
        val appCtx = context.applicationContext
        loadPrefs(appCtx)
        gamePool = buildPool(appCtx, AudioAttributes.USAGE_GAME, gameIds, gameLoaded)
        callPool = buildPool(appCtx, AudioAttributes.USAGE_VOICE_COMMUNICATION, callIds, callLoaded)
    }

    private fun buildPool(
        ctx: Context, usage: Int,
        ids: MutableMap<Int, Int>, loaded: MutableSet<Int>
    ): SoundPool {
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder().setMaxStreams(10).setAudioAttributes(attrs).build()
        // Sample load hone se pehle play() chup chap 0 deta hai (awaz nahi aati) — isliye load-complete
        // track karte hain.
        pool.setOnLoadCompleteListener { _, sampleId, status -> if (status == 0) loaded.add(sampleId) }
        allSfx.forEach { resId -> ids[resId] = pool.load(ctx, resId, 1) }
        return pool
    }

    // VoiceEngine call shuru/khatam hone par bulata hai.
    fun setCallActive(active: Boolean) {
        callActive = active
        // Chalta hua lobby music ka volume foran call ke hisaab se.
        lobbyPlayer?.let { runCatching { val v = lobbyVolume(); it.setVolume(v, v) } }
    }

    private fun lobbyVolume() = if (callActive) CALL_MUSIC_GAIN else 0.5f

    private fun play(resId: Int) {
        if (muted || !soundEnabled) return
        val inCall = callActive
        val pool = (if (inCall) callPool else gamePool) ?: return
        val id = (if (inCall) callIds else gameIds)[resId] ?: return
        val ready = if (inCall) callLoaded.contains(id) else gameLoaded.contains(id)
        if (!ready) return
        val g = if (inCall) CALL_SFX_GAIN else 1f
        pool.play(id, g, g, 1, 0, 1f)
    }

    fun playKill() = play(R.raw.sfx_kill)
    fun playClick() = play(R.raw.sfx_click)
    fun playWin() = play(R.raw.sfx_win)
    fun playDiceRoll() = play(R.raw.sfx_dice_roll)
    fun playExtraDice() = play(R.raw.sfx_extra_dice)
    fun playOppLeft() = play(R.raw.sfx_opp_left)
    fun playLastSecondTick() = play(R.raw.sfx_last_sec)
    fun playLose() = play(R.raw.sfx_lose)
    fun playMagicDice() = play(R.raw.sfx_magic_dice)
    fun playMyTurn() = play(R.raw.sfx_my_turn)
    fun playOppTurn() = play(R.raw.sfx_opp_turn)
    fun playRocket() = play(R.raw.sfx_rocket)
    fun playThreeSix() = play(R.raw.sfx_three_six)
    fun playTokenMove() = play(R.raw.sfx_token_move)
    // firework.mp3 — token ghar (home) pohanchne par, aur arrow ki tail cell
    // trigger hone par.
    fun playFirework() = play(R.raw.sfx_firework)

    // Lobby (matching/waiting screen) background music — screen mein aate hi
    // shuru, wahan se nikalte hi (matched ho jaye ya wapis chale jayein) band.
    fun startLobbyMusic(context: Context) {
        stopLobbyMusic()
        lobbyWanted = true
        lobbyCtx = context.applicationContext
        if (muted || !musicEnabled) return
        val attrs = AudioAttributes.Builder()
            .setUsage(if (callActive) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        lobbyPlayer = MediaPlayer.create(
            context.applicationContext, R.raw.bg_lobby, attrs,
            android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
        )?.apply {
            isLooping = true
            val v = lobbyVolume()
            setVolume(v, v)
            start()
        }
    }

    fun stopLobbyMusic() {
        lobbyWanted = false
        lobbyPlayer?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        lobbyPlayer = null
    }

    // App background chali jaye (MainActivity onPause) to lobby music turant
    // ruk jaye — pehle yeh sirf screen-level (Compose DisposableEffect) se
    // control hoti thi, jo Activity paused hone par khud nahi rukti (Compose
    // tree background mein bhi zinda rehta hai). Ab pause() se position yaad
    // rehti hai, taake app wapis foreground mein aane par (onResume) wahin se
    // continue ho jaye, restart na ho.
    fun pauseLobbyMusic() {
        lobbyPlayer?.let { runCatching { if (it.isPlaying) it.pause() } }
    }

    fun resumeLobbyMusic() {
        if (muted || !musicEnabled) return
        lobbyPlayer?.let { runCatching { if (!it.isPlaying) it.start() } }
    }

    // App band hote waqt (MainActivity onDestroy) call karna — resources free.
    fun release() {
        gamePool?.release(); gamePool = null
        callPool?.release(); callPool = null
        gameIds.clear(); callIds.clear()
        gameLoaded.clear(); callLoaded.clear()
        stopLobbyMusic()
    }
}
