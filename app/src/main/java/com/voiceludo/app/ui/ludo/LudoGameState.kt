package com.voiceludo.app.ui.ludo

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.GameEvent
import com.voiceludo.app.net.GameSnapshot
import com.voiceludo.app.net.Profile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// pos: -1 = yard, 0..50 = ring (color ke apne start se relative), 51..55 = home-stretch,
// 56 = finish (ghar pahunch gaya)
//
// ============================================================================
// Yeh ab poori tarah BEKEND-DRIVEN hai — koi local bot/RNG/fake-player logic
// nahi bacha. Dice roll, token move, capture — sab kuch asal WebSocket bekend
// (BackendClient) par chalta hai; yeh class sirf us server-truth ko Compose UI
// ke liye animate/display karti hai (LudoGameScreen/LudoBoardCanvas isi ko
// dekh kar render karte hain, pehle jaisa hi).
// ============================================================================

// Ek saved-roll ke chip-popup mein dikhne wala option: savedRolls array ke andar ka
// index (jise apply karte waqt splice karna hai) + wo dice value jo user ko dikhti hai.
data class RollOption(val rollIndex: Int, val value: Int)

// Jab kisi movable token par tap ho aur us token ke liye ek se zyada ALAG numbers
// (jaisay saved 6 aur saved 5 dono) legally chal saktay hon, tab yeh popup dikhta hai
// taake player khud chuney ke kaunsa number is token par apply karna hai.
data class RollChoice(val tokenIdx: Int, val options: List<RollOption>)

class LudoGameState(
    val mode: LudoMode,
    val players: List<LudoColor>,
    val magicOn: Boolean,
    // Is device par jo actual insaan khel raha hai uska color — bekend ke "matched"
    // message se milta hai. Sirf isi color ke tokens/dice is device se control hote hain.
    val myColor: LudoColor,
    // true = dost ki game sirf dekh rahe hain (Social > Watch): roll / move / extra-roll kuch nahi chalta
    val spectator: Boolean = false
) {
    private val scope = CoroutineScope(Dispatchers.Main)

    val tokens = mutableStateMapOf<LudoColor, MutableList<Int>>().apply {
        players.forEach { c -> put(c, mutableStateListOf(-1, -1, -1, -1)) }
    }

    var currentIdx = mutableStateOf(0)
    val diceByColor = mutableStateMapOf<LudoColor, Int>().apply { players.forEach { put(it, 1) } }
    // Har naye dice nateeje par +1 (6 wali animation sirf naye nateeje par chale)
    val diceSeq = mutableStateMapOf<LudoColor, Int>()
    var diceRolled = mutableStateOf(false)
    var isRolling = mutableStateOf(false)
    // Apna dice ka nateeja screen par aane ka waqt (SystemClock.elapsedRealtime) — diamond extra-roll ki
    // 3-second ring isi se chalti hai. 0 = koi window nahi.
    var rerollShownAt = mutableStateOf(0L)
    // Backend ne bataya hua reroll window (ms) — ring ghoomna/countdown isi se chalta hai (0 = abhi nahi aaya)
    var rerollWindowMs = mutableStateOf(0L)
    // Tap se lekar server ke "dice" (ya "error") jawab tak — is dauran button
    // ko turant dobara-tap se bachata hai. Pehle sirf isRolling par bharosa
    // tha, jo server ka jawab aane tak false hi rehta tha — is beech tez tez
    // tap karne se ek se zyada "roll" request chali jati thi, jisse kabhi
    // kabhi dice ghalat/jaldi roll hone jaisa lagta tha.
    var rollRequested = mutableStateOf(false)
    // Diamond se dobara roll dabaya: server ke jawab tak dice FORAN ghoomta hai (intezar mehsoos na ho).
    // Server mana kare (error) ya 3 sec mein jawab na aaye to ghoomna khud band — kabhi atak kar ghoomta na rahe.
    var rerollPending = mutableStateOf(false)
    // Koi token chal nahi sakta (jaise koi token abhi bahar nahi): server turn ko diamond-reroll ki window
    // (3 sec) tak rok leta hai taake "number galat aaya" par dobara roll mil sake. Is dauran dice band rehta hai.
    var holdPass = mutableStateOf(false)
    var isMoving = mutableStateOf(false)
    // Jab koi token yard (ghar) se seedha path ki cell 0 par nikalta hai, is
    // "$color_$idx" key ko thori der ke liye set karte hain taake
    // LudoBoardCanvas usi token par ek pop-in (fade+scale) animation dikha
    // sake — pehle token yard se path mein "achanak" (bina kisi animation ke)
    // nazar aata tha, ab wo saaf tarah se "nikalta hua" dikhta hai.
    var poppingToken = mutableStateOf<String?>(null)
    // Jab token arrow ki wajah se "shortcut" leta hai, is "$color_$idx" key ko
    // set karte hain taake LudoBoardCanvas us waqt sirf isi token ke liye ek
    // lamba, mukammal continuous glide-tween use kare (chhote-chhote alag
    // steps ke bajaye) — taake beech mein kahin bhi token "gayab" (flicker/
    // disappear) na ho, seedha ek hi silsile mein A se B tak nazar aaye.
    var arrowGlidingToken = mutableStateOf<String?>(null)
    // Arrow jump mein token arrow ki pichli cell par (chhota hoke) gayab hota hai — is key ke liye
    // LudoBoardCanvas token ko scale/alpha 0 kar deta hai; phir aage wali cell par achanak pop-in hota hai.
    var arrowVanishToken = mutableStateOf<String?>(null)
    // Arrow jump ki LANDING ka pop — sirf destination cell par (arrowPopToken).
    // Pehle yahan poppingToken use hota tha, jo yard-exit wala pop hai: canvas
    // us par token ko yard slot se destination tak glide karata hai, is liye
    // path par khada token (jaise cell 4 / arrow tail) bhi "ghar se nikla" lagta
    // tha. Yeh alag key sirf scale/alpha pop karti hai (0.6 -> 1, 0 alpha -> 1),
    // position ko haath nahi lagati — token kabhi yard slot par nazar nahi aata.
    var arrowPopToken = mutableStateOf<String?>(null)
    // Jab token Magic Rocket cell trigger kare, is "$color_$idx" key ko set
    // karte hain. Token usi waqt se apni final jagah tak smooth glide karta
    // hai (udta/gayab nahi hota) aur uske gird aag ki ring (FireRing) jalti
    // hai — final jagah par ruk jane ke baad key null hoti hai aur ring bujh jati hai.
    var rocketFireToken = mutableStateOf<String?>(null)
    // Rocket ke dauran token ke ek step ka waqt (ms) — har step ke sath kam hota hai (token
    // tez hota jata hai). LudoBoardCanvas isi se position-tween chalata hai, taake
    // token ki harkat aur step ka delay hamesha sync rahein.
    var rocketStepMs = mutableStateOf(RocketTuning.flyStepMs.value)
    // Jin colors ne is match mein kabhi Golden Dice uthaya hai, unki list —
    // profile ke pass hamesha ke liye ek chhota badge dikhane ke liye.
    val goldenDiceHolders = mutableStateListOf<LudoColor>()
    // Jin colors ka Golden-Dice wala pakka 6 aa chuka hai (ab sirf unki baari poori hone ka intezar) —
    // baari badalte hi in ka badge (goldenDiceHolders) bhi hat jata hai.
    private val goldenRolled = mutableStateListOf<LudoColor>()
    // Jis color ke dice par abhi Golden-Dice ka 6 dikh raha hai (dice yellow bhara dikhta hai); agla roll shuru hote hi hat jata hai.
    var goldenRollColor = mutableStateOf<LudoColor?>(null)
    // Har dafa Golden Dice uthein, yeh color set hota hai taake LudoGameScreen
    // ek "udaan" (board se profile tak udh kar jane wali) animation chalaye.
    // Counter isliye hai taake SAME color dobara uthaye to bhi dobara trigger ho.
    var goldenDiceFlightColor = mutableStateOf<LudoColor?>(null)
    var goldenDiceFlightTrigger = mutableStateOf(0)
    // Token ghar pahuncha: screen ke upar ek baar "TOKEN HOME!" animation (LudoGameScreen TokenHomeBanner)
    val homeWinTick = mutableStateOf(0)
    val homeWinColor = mutableStateOf<LudoColor?>(null)
    var movable = mutableStateListOf<Int>()
    var killerFlashPos = mutableStateOf<Int?>(null)
    var killedFlashPos = mutableStateOf<Int?>(null)
    // Token animation (panel "Token animation") ke liye: jo token abhi chal raha hai ("RED_2"), jo abhi ruka
    // (landedTick har dafa badhta hai taake same token dobara ruke to bhi animation chale), aur kill par jin
    // colors ke token us cell se ja rahe hain.
    var movingTokenKey = mutableStateOf<String?>(null)
    var landedTokenKey = mutableStateOf<String?>(null)
    var landedTick = mutableStateOf(0)
    var killedColors = mutableStateOf<Set<String>>(emptySet())
    // Jin colors ne is game mein koi token KILL kar liya — Quick/Master mein inka BLOCK ka nishan board se hat jata hai.
    val killedOnce = mutableStateListOf<LudoColor>()

    var gameOver = mutableStateOf(false)
    var winnerText = mutableStateOf("")
    // Raw winner color (winnerText jaisa formatted string nahi) — LudoGameScreen
    // isay profiles + matched.bet ke sath mila kar poora winner/loser result
    // screen banata hai (naam + jeeti hui bet amount ke sath).
    var winnerColor = mutableStateOf<LudoColor?>(null)

    var savedRolls = mutableStateListOf<Int>()
    var rollChoice = mutableStateOf<RollChoice?>(null)

    val finishOrder = mutableStateListOf<LudoColor>()
    val rankBadge = mutableStateMapOf<LudoColor, Int>() // color -> rank (1,2,3)

    val currentColor: LudoColor get() = players[currentIdx.value]

    // Team mode (2v2): teams = color -> "A"/"B". moveColor = is roll ke number jis color ke token chalayenge
    // (roll karne wale ke saare token ghar pohanch gaye ho to teammate ka); null = roll karne wale ke apne.
    val teams = mutableStateMapOf<LudoColor, String>()
    val moveColor = mutableStateOf<LudoColor?>(null)
    val tokenOwner: LudoColor get() = moveColor.value ?: currentColor
    private fun isMyTeam(c: LudoColor?): Boolean =
        c != null && (c == myColor || (teams.isNotEmpty() && teams[c] != null && teams[c] == teams[myColor]))
    val dice: Int get() = diceByColor.getValue(currentColor)

    val magicDiceCells = mutableStateListOf<Int>()
    val magicRocketCells = mutableStateListOf<Int>()

    // Har color ke liye agli extra-roll ki diamond-cost — snapshot se sync hoti
    // rehti hai (0 = us player ke liye is game mein lock ho chuka).
    val extraRollNextCost = mutableStateMapOf<LudoColor, Long>()

    // ---- Net/connection drop UI: "Reconnecting…" overlay RECONNECT_GRACE_SECONDS
    // (bekend ke ReconnectGraceSeconds se match) countdown se shuru hoti hai.
    // Agar itne second guzar jayen aur wapis connect na ho, to "Exit / Connect"
    // popup dikhta hai — Exit game chhod deta hai (forfeit), Connect dobara try
    // karta hai (naya window). Asal enforcement (kab tak reconnect allowed hai)
    // hamesha bekend par hoti hai — yeh sirf display/local retry-trigger hai.
    // (Pehle yahan hardcoded 30 tha jabke bekend ka asal window 60 second hai —
    // is se "time khatam" popup waqt se pehle dikh jata tha aur user ghalti se
    // Exit dabakar bet haar sakta tha jabke server abhi bhi wapis aane ka
    // intezaar kar raha hota.) ----
    var connectionLost = mutableStateOf(false)
    var reconnectSecondsLeft = mutableStateOf(RECONNECT_GRACE_SECONDS)
    var showReconnectChoice = mutableStateOf(false)
    private var reconnectJob: kotlinx.coroutines.Job? = null

    fun onConnectionLost() {
        if (gameOver.value) return
        connectionLost.value = true
        showReconnectChoice.value = false
        startReconnectCountdown()
    }

    private fun startReconnectCountdown() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            for (s in RECONNECT_GRACE_SECONDS downTo 1) {
                reconnectSecondsLeft.value = s
                // Har ~4 second mein khud hi reconnect try karte rehte hain (sirf
                // countdown dikhana kaafi nahi, asal koshish bhi honi chahiye) —
                // net wapis aate hi yeh apne aap successful ho jayegi.
                if (s % 4 == 0) BackendClient.reconnect()
                delay(1000)
                if (!connectionLost.value) return@launch
            }
            if (connectionLost.value) showReconnectChoice.value = true
        }
    }

    // Server se "resumed" ya koi bhi naya "events" mil jana khud connection theek
    // hone ka saboot hai.
    fun onConnectionRestored() {
        if (!connectionLost.value) return
        reconnectJob?.cancel()
        connectionLost.value = false
        showReconnectChoice.value = false
        reconnectSecondsLeft.value = RECONNECT_GRACE_SECONDS
    }

    // "Connect" button — network dobara check karke ek aur poora window try karo
    fun retryConnect() {
        showReconnectChoice.value = false
        BackendClient.reconnect()
        startReconnectCountdown()
    }

    // "Exit" button — game jaan-boojh kar chhod dena (forfeit) — asal "leave" call
    // aur navigation LudoGameScreen khud sambhalta hai is flag ko dekh kar.
    var requestExit = mutableStateOf(false)
    fun exitGame() {
        showReconnectChoice.value = false
        requestExit.value = true
    }

    // ---- Har player ka naam + DP — "matched" message ke profiles map se shuru hoti
    // hai, aur "opponentProfile" event se real-time update hoti rehti hai (jab koi
    // player mid-game apna naam/photo badle). ----
    val profiles = mutableStateMapOf<LudoColor, Profile>()

    fun applyInitialProfiles(map: Map<String, Profile>) {
        map.forEach { (colorName, p) ->
            runCatching { LudoColor.valueOf(colorName) }.getOrNull()?.let { profiles[it] = p }
        }
    }

    fun onOpponentProfile(colorName: String, name: String, avatar: String, frame: String = "", royal: Int = 0, vip: String = "") {
        runCatching { LudoColor.valueOf(colorName) }.getOrNull()?.let { c ->
            // Message mein Royal/VIP na aaye to pehle wale badge rehne do (game ke beech koi badge nahi khota)
            val old = profiles[c]
            profiles[c] = Profile(
                name, avatar, frame,
                royal = if (royal > 0) royal else old?.royal ?: 0,
                vip = vip.ifEmpty { old?.vip.orEmpty() },
                dice = old?.dice.orEmpty() // dice skin game shuru (matched) par aata hai — beech mein nahi badalta
            )
        }
    }

    // ---- Turn timer — bekend har turn (roll ya pending-move) shuru hote hi 12-second
    // duration bhejta hai; yahan sirf us duration ko store karte hain, PlayerProfileBox
    // isi se apna khud ka countdown-ring animation chalata hai (turnTimerKey badalte
    // hi animation restart ho jati hai, taake har naye turn/timer par ring fresh se
    // shuru ho). Agar 12 second tak player roll/move na kare, bekend khud uski taraf
    // se action le leta hai — yahan sirf visual countdown hai, asal enforcement server
    // par hai. ----
    var turnTimerColor = mutableStateOf<LudoColor?>(null)
    var turnTimerSeconds = mutableStateOf(12)
    var turnTimerKey = mutableStateOf(0)

    fun onTurnTimer(colorName: String, seconds: Int) {
        val c = runCatching { LudoColor.valueOf(colorName) }.getOrNull() ?: return
        turnTimerColor.value = c
        turnTimerSeconds.value = seconds
        turnTimerKey.value += 1
    }

    // ---- Server se aane wale "events"/"matched" messages yahan process hote hain ----

    // Naya match milte hi (koi dice roll hone se pehle) initial state seedha, bina
    // animation ke, apply karta hai.
    fun applyInitialSnapshot(snap: GameSnapshot) {
        syncFromSnapshot(snap)
    }

    // Server ke "events" message par LudoGameScreen isay call karta hai — events ko
    // ek ek karke animate karte hue play karta hai, phir final snapshot se sync kar
    // ke pakka karta hai ke state hoobahoo server jaisi hi hai.
    // Events ek-ek karke, ISI TARTEEB mein chalte hain. Pehle har batch apni alag coroutine mein
    // ek saath chal jata tha — do batch qareeb aate to dono ek hi waqt tokens ko animate karte aur
    // purane batch ka aakhri snapshot naye wale ke BAAD lag jata, jis se ek phone par board dusre se
    // alag (rocket / tokens galat jagah) ho jata tha. Agar kai batch jama ho jayen (app background se
    // wapis aayi) to beech wale bina animation ke seedha final state par aa jate hain.
    private val eventQueue = kotlinx.coroutines.channels.Channel<Pair<List<GameEvent>, GameSnapshot>>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val pendingBatches = java.util.concurrent.atomic.AtomicInteger(0)
    private var queueWorker: kotlinx.coroutines.Job? = null

    fun onServerEvents(events: List<GameEvent>, finalSnapshot: GameSnapshot) {
        if (queueWorker == null) {
            queueWorker = scope.launch {
                for ((evs, snap) in eventQueue) {
                    try {
                        if (pendingBatches.get() > 1) {
                            isRolling.value = false
                            isMoving.value = false
                            movingTokenKey.value = null
                            syncFromSnapshot(snap)
                        } else {
                            playEvents(evs, snap)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // Kisi event mein galti se poori queue mar jati thi -> dice hamesha ghoomta reh jata tha / game atak jati thi.
                        // Ab sirf server ki asli halat par wapas aa jate hain aur agle events chalte rehte hain.
                        android.util.Log.e("LudoGameState", "event play failed", e)
                        runCatching {
                            isRolling.value = false
                            isMoving.value = false
                            movingTokenKey.value = null
                            syncFromSnapshot(snap)
                        }
                    } finally {
                        pendingBatches.decrementAndGet()
                    }
                }
            }
        }
        pendingBatches.incrementAndGet()
        eventQueue.trySend(events to finalSnapshot)
    }

    private suspend fun playEvents(events: List<GameEvent>, finalSnapshot: GameSnapshot) {
        for (e in events) {
            when (e.type) {
                "dice" -> {
                    val c = e.color?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() } ?: continue
                    rollRequested.value = false
                    rerollPending.value = false
                    holdPass.value = false
                    isRolling.value = true
                    if (goldenRollColor.value == c) goldenRollColor.value = null
                    // Apni tap wali roll ki awaz tap par hi baj chuki hoti hai (rollDice()/buyExtraRoll()),
                    // taake server round-trip ka intezar na karna pade. Lekin DUSRE player ki roll (ya
                    // meri auto/timeout roll, jisme tap hua hi nahi) par koi awaz nahi aati thi — yahan bajti hai.
                    val sinceTap = android.os.SystemClock.elapsedRealtime() - lastLocalRollSoundAt
                    if (c != myColor || sinceTap > 3000L) {
                        SoundManager.playDiceRoll()
                    }
                    // Apni roll: dice tap karte hi ghoomna shuru ho jata hai (LudoGameScreen rollRequested) — server ke
                    // jawab tak jitna waqt guzra utna kam ghoomta hai (kul waqt barabar, intezar mehsoos nahi hota).
                    val rollMs = GameTuning.diceRollMs.toLong()
                    delay(if (c == myColor && sinceTap in 0L..3000L) (rollMs - sinceTap).coerceAtLeast(160L) else rollMs)
                    isRolling.value = false
                    diceByColor[c] = e.value
                    diceSeq[c] = (diceSeq[c] ?: 0) + 1
                    if (e.golden) {
                        goldenRollColor.value = c
                        if (c !in goldenRolled) goldenRolled.add(c)
                    }
                    diceRolled.value = true
                    if (e.rerollMs > 0) rerollWindowMs.value = e.rerollMs.toLong()
                    if (c == myColor) rerollShownAt.value = android.os.SystemClock.elapsedRealtime()
                    delay(GameTuning.diceAfterMs.toLong())
                }
                "rollAgain" -> {
                    // Informational — savedRolls chain snapshot se hi sync ho jayegi
                }
                "threeSix" -> {
                    // threeSix.mp3 — 3 lagatar six aane par turn zabardasti khatam
                    SoundManager.playThreeSix()
                }
                "awaitMove" -> {
                    moveColor.value = e.onColor?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() }
                    movable.clear()
                    movable.addAll(e.movable)
                }
                "noMove" -> {
                    // Koi token nahi chal sakta — turn window (3 sec) ke baad khud agay jayegi
                    holdPass.value = true
                }
                "passWait" -> {
                    // Turn poori ho gayi — dice agle player ko 2.5 sec baad (server) jayega. Tab tak
                    // is player ka dice band rehta hai; "turn" event aate hi holdPass khud hat jata hai.
                    holdPass.value = true
                    movable.clear()
                    turnTimerColor.value = null   // purane player ki countdown ring band
                }
                "move" -> {
                    val c = e.color?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() } ?: continue
                    // kill/rocket/magic-dice/firework sounds ab yahan turant
                    // nahi bajti — pehle yeh "move" event aate hi baj jati
                    // thin, jabke token abhi chalna/walk karna shuru bhi nahi
                    // hua hota tha (isliye "awaz pehle aati hai" wala masla
                    // hota tha). Ab animateMove() ke andar, asal visual moment
                    // par (jab token waqai us cell tak pohanchta hai) bajti hain.
                    animateMove(c, e)
                }
                "turn" -> {
                    val c = e.color?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() }
                    if (c != null) {
                        rollRequested.value = false
                        holdPass.value = false
                        currentIdx.value = players.indexOf(c).coerceAtLeast(0)
                        // Golden-Dice wala player apni baari chal chuka: yellow dice aur profile ka badge dono hat jayen
                        goldenRolled.filter { it != c }.forEach { gc ->
                            goldenRolled.remove(gc)
                            goldenDiceHolders.remove(gc)
                            if (goldenRollColor.value == gc) goldenRollColor.value = null
                        }
                        moveColor.value = null
                        movable.clear()
                        rollChoice.value = null
                        // my_turn.mp3 / opp_turn.mp3 — private, sirf apne
                        // device par (jaisa color yeh device hai us hisaab se).
                        if (c == myColor) SoundManager.playMyTurn() else SoundManager.playOppTurn()
                    }
                }
                "gameOver" -> {
                    gameOver.value = true
                    turnTimerColor.value = null
                    val winnerC = e.winner?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() }
                    winnerColor.value = winnerC
                    winnerText.value = if (winnerC != null) "$winnerC WINS! \uD83C\uDFC6" else "Game over"
                    // cheer.mp3 sirf jeetne wale ki taraf, ludo_fail.mp3 baaqi sab
                    // (jo jeete nahi) ki taraf — har device apna hi sunta hai.
                    if (isMyTeam(winnerC)) SoundManager.playWin() else SoundManager.playLose()
                }
            }
        }
        // Safety sync — chahe koi field upar miss ho gayi ho, yahan hamesha
        // server ki asal truth se poori tarah match ho jati hai.
        syncFromSnapshot(finalSnapshot)
    }

    // Arrow jump: token arrow ki pichli (tail) cell par poora pohanch kar wahin se gayab ho jata hai, aur
    // jis cell par jana hai wahan achanak nikal padta hai (beech mein glide nahi hota).
    // ARROW FIX: landing ka pop ab poppingToken se NAHI hota — woh yard-exit wala
    // pop hai aur canvas us par token ko yard slot se glide karata hai, is liye
    // path par khada token (jaise cell 4) bhi "ghar se nikla" lagta tha. Ab
    // arrowPopToken set hota hai: canvas sirf destination cell par scale/alpha
    // pop karta hai, token ki position ko haath nahi lagata.
    private suspend fun arrowTeleport(key: String, to: Int, setPos: (Int) -> Unit) {
        // NAYA: token TAIL par poora pohanch kar thori der rukta hai (saaf nazar aaye ke arrow par aaya),
        // phir wahin chhota ho kar gayab, aur arrow ke aage (head / ghar ki line) par nikal aata hai.
        delay(GameTuning.arrowTailPauseMs.toLong())
        arrowGlidingToken.value = key          // position tween band: token seedha (snap) apni nayi jagah par jata hai
        try {
            delay(30)
            SoundManager.playFirework()         // firework.mp3 — jump shuru hone par
            arrowVanishToken.value = key        // tail cell par chhota hoke gayab
            delay(GameTuning.arrowVanishMs.toLong() + 20)
            setPos(to)                          // gayab hone ke dauran nayi cell par (nazar nahi aata)
            delay(60)
            arrowPopToken.value = key           // destination cell par pop-in (sirf scale/alpha, yard-glide nahi)
            delay(40)                           // vanish hatne se pehle canvas ko pop snap karne ka waqt (token abhi bhi gayab hai)
            arrowVanishToken.value = null
            delay(GameTuning.tokenPopMs.toLong() + 120)
        } finally {
            arrowVanishToken.value = null
            arrowPopToken.value = null
            arrowGlidingToken.value = null
        }
    }

    // Magic Rocket ki harkat (3 hisse):
    //  1) token `from` se rocket cell tak normal step-by-step chalta hai (aag nahi),
    //  2) rocket cell par POORA pohanchne ke baad hi aag ki ring jalti hai (+ rocket ki awaz),
    //  3) phir wahan se `to` tak step-by-step, barabar (na bohot tez na bohot dheema) speed se.
    // Rocket cell kaun si hai: dice ki value se (from + dice), warna raste mein pehli rocket cell.
    private fun rocketCellPos(color: LudoColor, from: Int, to: Int, useDice: Boolean): Int {
        val lo = from + 1
        if (to < lo) return from
        val dice = diceByColor[color] ?: 0
        val byDice = from + dice
        fun isRocket(p: Int) = p in 0..50 && globalCellOf(color, p) in magicRocketCells
        if (useDice && dice in 1..6 && byDice in lo..to && isRocket(byDice)) return byDice
        for (p in lo..to) if (isRocket(p)) return p
        return from
    }

    private suspend fun rocketRun(key: String, color: LudoColor, from: Int, to: Int, fromYard: Boolean, setPos: (Int) -> Unit) {
        try {
            val rocketAt = rocketCellPos(color, from, to, useDice = !fromYard)
            val walkMs = GameTuning.tokenStepMs.toLong()
            val flyMs = RocketTuning.flyStepMs.value
            delay(RocketTuning.preGapMs.value.toLong())
            // 1) rocket tak normal chalna
            var pos = from
            while (pos < rocketAt) {
                pos += 1
                rocketStepMs.value = walkMs.toInt()
                setPos(pos)
                SoundManager.playTokenMove()
                delay(walkMs)
            }
            // 2) token rocket par poora baith jaye (tween khatam), phir aag + awaz
            delay(RocketTuning.settleMs.value.toLong())
            rocketFireToken.value = key
            SoundManager.playRocket()
            delay(RocketTuning.fireLeadMs.value.toLong())
            // 3) rocket se aage step-by-step, barabar speed
            while (pos < to) {
                pos += 1
                rocketStepMs.value = flyMs
                setPos(pos)
                delay(flyMs.toLong())
            }
        } finally {
            rocketFireToken.value = null
        }
    }

    private suspend fun animateMove(color: LudoColor, e: GameEvent) {
        val t = tokens.getValue(color)
        if (e.tokenIndex !in t.indices) return
        // DOUBLE-EXIT GUARD (video wala bug): agar yeh "ghar se nikalna"
        // (from == -1) wala event us token ke liye aaya hai jo pehle se hi
        // board par hai (local pos >= 0), to yeh event dobara play ho raha
        // hai (duplicate delivery / replay) — asal exit pehle hi ho chuka
        // hai. Dobara poppingToken set karne se token "ek dafa nikal kar
        // phir se ghar se nikalta" dikhta hai. Is liye aise event ko seedha
        // ignore karte hain; batch ke aakhir mein syncFromSnapshot waise bhi
        // position ko server jaisa kar deta hai. (Sahi exit mein token
        // hamesha yard mein hota hai, pos == -1, is liye yeh guard usay
        // kabhi nahi rokta.)
        if (e.from == -1 && t[e.tokenIndex] != -1) return
        // Master mode: agar yeh ek "joint pair" ka move hai to partner token
        // hamesha sath (usi cell par) hota hai — usay bhi primary token ke
        // sath sath, har step par, move karwaya jayega taake dono ek sath
        // chalte dikhein, na ke sirf tapped token move ho aur partner baad
        // mein achanak (bina animation) snap ho jaye.
        val partnerIdx = e.jointTokenIndex?.takeIf { it in t.indices }
        fun setPos(pos: Int) {
            t[e.tokenIndex] = pos
            partnerIdx?.let { t[it] = pos }
        }
        isMoving.value = true
        movingTokenKey.value = "${color}_${e.tokenIndex}"

        if (e.from == -1) {
            // Ghar/yard se nikalna: yard aur path do alag render-trees hain
            // (alag coordinate system), isliye beech ka "chalna" khud
            // animate nahi ho sakta — iski jagah token ko path ki cell 0
            // par pop-in (fade+scale) ke sath "namudar" hote dikhate hain,
            // taake yeh achanak/teleport jaisa na lage.
            val key = "${color}_${e.tokenIndex}"
            poppingToken.value = key
            setPos(0)
            // Ab pop-in animation khud bohot fast (parallel, ~100ms) hai, is liye
            // yahan bhi utna hi kam wait karte hain (thora buffer ke sath) — user
            // ne kaha token yard se nikalte hi foran nazar aana chahiye.
            delay(GameTuning.tokenOutMs.toLong())
            poppingToken.value = null
            // BUG FIX: agar exit wali cell (0) khud arrow-mode mein ek arrow
            // nikli (yani e.to != 0), to pehle yahan seedha e.to par "jump"
            // ho jata tha — koi animation hi nahi hoti thi. Ab pop-in ke
            // baad bhi wahi normal step-by-step (ya arrow ho to glide)
            // harkat hoti hai, taake yard se nikalte hi token kabhi bhi
            // achanak "jump" na kare.
            if (e.to > 0) {
                if (e.arrowJumped) {
                    // User ne kaha: pehle arrow-cell tak bhi normal step-step
                    // chalna chahiye (na ke seedha final position par glide) —
                    // sirf arrow-cell se aage wale hisse mein "magic" jump ho.
                    var pos = 0
                    while (pos < e.arrowAt) {
                        pos += 1
                        setPos(pos)
                        SoundManager.playTokenMove()
                        delay(GameTuning.tokenStepMs.toLong())
                    }
                    arrowTeleport(key, e.to, ::setPos)
                } else if (e.rocketBonus) {
                    // Magic Rocket: token ke gird aag ki ring jalti hai, token cell-by-cell
                    // chalta hai aur har step ke sath tez hota jata hai; final jagah par ruk jata hai.
                    rocketRun(key, color, 0, e.to, true, ::setPos)
                } else {
                    var pos = 0
                    while (pos < e.to) {
                        pos += 1
                        setPos(pos)
                        SoundManager.playTokenMove()
                        delay(GameTuning.tokenStepMs.toLong())
                    }
                }
            }
        } else if (e.arrowJumped) {
            // Arrow-jump: pehle poora move (from -> to) ek hi lambi glide
            // hoti thi. User ne kaha token yahan bhi step-step chalta dikhe
            // — isliye ab pehle normal step-step se arrow-cell (arrowAt) tak
            // jate hain, aur sirf arrow-cell se aage (asal "magic" wala
            // hissa, arrowAt -> to) ek chhota glide/pop effect hota hai —
            // taake saaf lage ke "yahan arrow lagi, isliye aage nikal gaya",
            // na ke poora rasta hi gayab ho kar tay ho jaye.
            val key = "${color}_${e.tokenIndex}"
            var pos = e.from
            while (pos < e.arrowAt) {
                pos += 1
                setPos(pos)
                SoundManager.playTokenMove()
                delay(GameTuning.tokenStepMs.toLong())
            }
            arrowTeleport(key, e.to, ::setPos)
        } else if (e.rocketBonus) {
            // Magic Rocket: token ke gird aag ki ring (LudoBoardCanvas mein
            // rocketFireToken dekh kar) jalti hai, token cell-by-cell chalta hai aur har
            // step ke sath tez hota jata hai. Token na gayab hota hai, na hawa mein uthta hai.
            val key = "${color}_${e.tokenIndex}"
            rocketRun(key, color, e.from, e.to, false, ::setPos)
        } else {
            // Normal move: har cell ek-ek karke, saaf step-step chal ke.
            var pos = e.from
            while (pos < e.to) {
                pos += 1
                setPos(pos)
                SoundManager.playTokenMove()
                delay(GameTuning.tokenStepMs.toLong())
            }
        }
        setPos(e.to)
        isMoving.value = false
        movingTokenKey.value = null
        landedTokenKey.value = "${color}_${e.tokenIndex}"
        landedTick.value += 1

        // Golden-Dice magic effect — walk poora hone ke exact waqt par.
        // (Rocket ka sound ab launch ke theek waqt par upar hi bajta hai,
        // taake "pehle awaz baad mein udaan" wala masla na ho.)
        if (e.magicBonus) {
            SoundManager.playMagicDice()
            if (color !in goldenDiceHolders) goldenDiceHolders.add(color)
            goldenDiceFlightColor.value = color
            goldenDiceFlightTrigger.value += 1
        }
        // Token ghar (home) pohanch gaya — firework.
        if (e.reachedHome) {
            SoundManager.playFirework()
            homeWinColor.value = color
            homeWinTick.value += 1
        }

        if (e.captured.isNotEmpty()) {
            if (color !in killedOnce) killedOnce.add(color)
            val g = globalCellOf(color, e.to)
            killerFlashPos.value = g
            killedFlashPos.value = g
            killedColors.value = e.captured.toSet()
            // kill sound bhi ab exact isi waqt (jab flash/visual kill hoti
            // hai), "move" event ke turant baad nahi.
            SoundManager.playKill()
            delay(GameTuning.killMs.toLong())
            killerFlashPos.value = null
            killedFlashPos.value = null
            killedColors.value = emptySet()
        } else if (e.arrowJumped) {
            delay(GameTuning.arrowAfterMs.toLong())
        }
    }

    // Server ki Snapshot se poori local state (tokens/dice/turn/movable/saved-rolls/
    // gameOver/finish-order/rank) ko sach maan kar update karta hai.
    private fun syncFromSnapshot(snap: GameSnapshot) {
        players.forEach { c ->
            val serverPos = snap.tokens[c.name] ?: return@forEach
            val local = tokens.getValue(c)
            for (i in local.indices) {
                val newVal = serverPos.getOrElse(i) { local[i] }
                if (local[i] != newVal) local[i] = newVal
            }
        }
        players.forEach { c ->
            snap.diceByColor[c.name]?.let { diceByColor[c] = it }
        }
        val newIdx = players.indexOf(
            runCatching { LudoColor.valueOf(snap.currentColor) }.getOrNull() ?: currentColor
        )
        if (newIdx >= 0) currentIdx.value = newIdx

        // Team mode
        if (snap.team) {
            snap.teams.forEach { (k, v) -> runCatching { LudoColor.valueOf(k) }.getOrNull()?.let { teams[it] = v } }
            moveColor.value = snap.moveColor
                ?.let { runCatching { LudoColor.valueOf(it) }.getOrNull() }
                ?.takeIf { it != currentColor }
        }

        // Quick/Master: server ke hisaab se jin colors ne kill kar liya unka BLOCK hatao (reconnect par bhi sahi).
        // Chalte token ke dauran skip: us move ka kill event animation ke waqt khud jod deta hai.
        if (!isMoving.value) {
            snap.hasKilled.forEach { k ->
                runCatching { LudoColor.valueOf(k) }.getOrNull()?.let { if (it !in killedOnce) killedOnce.add(it) }
            }
        }

        savedRolls.clear()
        savedRolls.addAll(snap.savedRolls)
        movable.clear()
        movable.addAll(snap.movable)
        holdPass.value = snap.heldPass && !snap.gameOver

        gameOver.value = snap.gameOver
        if (snap.gameOver && snap.winner != null && winnerText.value.isEmpty()) {
            val winnerC = runCatching { LudoColor.valueOf(snap.winner) }.getOrNull()
            winnerColor.value = winnerC
            winnerText.value = "${snap.winner} WINS! \uD83C\uDFC6"
        }

        finishOrder.clear()
        finishOrder.addAll(snap.finishOrder.mapNotNull { runCatching { LudoColor.valueOf(it) }.getOrNull() })
        rankBadge.clear()
        snap.rankBadge.forEach { (k, v) ->
            runCatching { LudoColor.valueOf(k) }.getOrNull()?.let { rankBadge[it] = v }
        }

        magicDiceCells.clear(); magicDiceCells.addAll(snap.magicDiceCells)
        magicRocketCells.clear(); magicRocketCells.addAll(snap.magicRocketCells)

        extraRollNextCost.clear()
        snap.extraRollNextCost.forEach { (k, v) ->
            runCatching { LudoColor.valueOf(k) }.getOrNull()?.let { extraRollNextCost[it] = v }
        }
    }

    // ---- UI se call hota hai jab self diamonds se ek extra dice-roll khareedna
    // chahe (sirf current-turn player hi bhej sakta hai, cost server khud nikalta hai) ----
    private var lastLocalRollSoundAt = 0L

    fun buyExtraRoll() {
        if (spectator || gameOver.value || currentColor != myColor) return
        // Turant (server ke jawab ka intezar kiye bagair) — tap karte hi awaz.
        lastLocalRollSoundAt = android.os.SystemClock.elapsedRealtime()
        SoundManager.playExtraDice()
        rerollShownAt.value = 0L
        rerollPending.value = true
        isRolling.value = true
        BackendClient.buyExtraRoll()
        scope.launch {
            delay(3000)
            if (rerollPending.value) {
                rerollPending.value = false
                isRolling.value = false
            }
        }
    }

    // Server ne koi action mana kar diya (jaise dobara roll ka waqt nikal gaya): button khulein, ghoomna band
    fun onActionError() {
        rollRequested.value = false
        if (rerollPending.value) {
            rerollPending.value = false
            isRolling.value = false
        }
    }

    // ---- UI se call hone wale actions — sab kuch seedha bekend ko bhej dete hain ----

    fun rollDice() {
        if (spectator || gameOver.value || movable.isNotEmpty() || currentColor != myColor || rollRequested.value || holdPass.value) return
        rollRequested.value = true
        // Turant (server ke jawab ka intezar kiye bagair) — tap karte hi awaz,
        // pehle yeh "dice" event ke server se wapis aane tak ruk jati thi jo
        // der se/lagged mehsoos hoti thi.
        lastLocalRollSoundAt = android.os.SystemClock.elapsedRealtime()
        SoundManager.playDiceRoll()
        BackendClient.roll()
        // Dice tap par hi ghoomne lagta hai; server ka jawab 5 sec tak na aaye (net gaya) to ghoomna band, button wapis
        scope.launch {
            delay(5000)
            if (rollRequested.value) rollRequested.value = false
        }
    }

    // ---- UI se call hota hai jab self kisi movable token par tap kare ----
    fun tapToken(tokenIdx: Int) {
        if (spectator || currentColor != myColor || tokenIdx !in movable || isMoving.value) return
        rollChoice.value = null // pichle token ka adha-khula number popup band
        val legalIdxs = legalRollsForToken(tokenOwner, tokenIdx)
        if (legalIdxs.isEmpty()) return
        val distinctValues = legalIdxs.map { savedRolls[it] }.distinct()
        if (distinctValues.size == 1) {
            BackendClient.move(tokenIdx, distinctValues[0])
        } else {
            val options = distinctValues.map { v -> RollOption(legalIdxs.first { savedRolls[it] == v }, v) }
            rollChoice.value = RollChoice(tokenIdx, options)
        }
    }

    // ---- UI se call hota hai jab self popup mein se koi ek number chune ----
    fun chooseRoll(option: RollOption) {
        val choice = rollChoice.value ?: return
        rollChoice.value = null
        BackendClient.move(choice.tokenIdx, option.value)
    }

    private fun legalRollsForToken(color: LudoColor, tokenIdx: Int): List<Int> {
        val pos = tokens.getValue(color)[tokenIdx]
        val legal = mutableListOf<Int>()
        savedRolls.forEachIndexed { i, dv ->
            if (pos == -1) {
                if (dv == 6) legal.add(i)
            } else if (pos + dv <= 56) {
                legal.add(i)
            }
        }
        return legal
    }

    fun globalCellOf(color: LudoColor, pos: Int): Int =
        (COLOR_META.getValue(color).start + pos) % 52
}
