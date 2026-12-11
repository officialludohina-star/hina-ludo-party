package com.voiceludo.app.ui.ludo
import com.voiceludo.app.ui.common.safePop

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.input.ImeAction
import com.voiceludo.app.R
import com.voiceludo.app.audio.VoiceEngine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import androidx.navigation.NavController
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.cfgElementStatic
import com.voiceludo.app.ui.common.FitNameText
import com.voiceludo.app.ui.common.keepInsideRoot
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import coil.request.repeatCount
import kotlinx.coroutines.launch

// Asal HTML ke #ludoGameScreen jaisa hi — sab kuch (top icons, settings panel, board,
// har player ka profile+dice) HTML ke % left/top/right values ke mutabiq bilkul
// wahi jagah absolute-position hota hai, taake layout hoobahoo match kare.

private enum class CornerPos { POS_TL, POS_TR, POS_BL, POS_BR }

@Composable
fun LudoGameScreen(navController: NavController, mode: String, players: Int, magic: Boolean = false, betIndex: Int = 0) {
    val ludoMode = LudoMode.valueOf(mode)
    // Admin panel (Screens > Game board) ke elements ka prefix: "g2" (2 Player) ya "g4" (4 Player)
    val gp = "g$players"

    // Chat likhne ke liye keyboard khule to game (board / profile / dice) apni jagah rahe, upar na khisake.
    // Sirf chat ki likhne wali bar keyboard ke upar aati hai (neeche imePadding). Game se bahar aate hi purani setting wapis.
    // (Android 11+ par; purane Android par system ka apna tareeka chalta hai.)
    val gameActivity = LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) {
        val win = gameActivity?.window
        val oldMode = win?.attributes?.softInputMode
        if (win != null) {
            // ADJUST_NOTHING kai phones (Tecno / Infinix / Xiaomi waghera) par keyboard ki unchai app ko batata hi nahi tha —
            // likhne wali patti keyboard ke peeche chali jati thi. ADJUST_RESIZE: edge-to-edge mein screen khud nahi khisakti,
            // bas keyboard ki unchai (ime inset) har phone par milti hai aur patti keyboard ke upar aati hai.
            win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        onDispose { if (win != null && oldMode != null) win.setSoftInputMode(oldMode) }
    }

    // Asal match-info (mera color, real room, initial server state) — Matching
    // screen ne yeh BackendClient mein rakha tha jab "matched" message aaya tha.
    // Agar kisi wajah se yeh missing ho (jaisay process restart), wapis mode-select
    // par chale jate hain — game bina real room ke shuru nahi ho sakta.
    val matched = remember { BackendClient.consumeLastMatch() ?: BackendClient.currentMatch }
    if (matched == null) {
        LaunchedEffect(Unit) { navController.safePop() }
        return
    }

    val colorList = remember(matched) { matched.players.map { LudoColor.valueOf(it) } }
    val myColor = remember(matched) { LudoColor.valueOf(matched.color) }
    val state = remember(matched) {
        // magic: hamesha SERVER ki state se (route ka argument nahi) — warna ek phone par rocket/dice nazar nahi aate
        LudoGameState(ludoMode, colorList, matched.state.magicOn, myColor, matched.spectator).apply {
            applyInitialSnapshot(matched.state)
            applyInitialProfiles(matched.profiles)
        }
    }
    val totalPool = matched.bet * players

    // Safety: game screen par lobby music kabhi nahi bajni chahiye.
    LaunchedEffect(Unit) { SoundManager.stopLobbyMusic() }

    // last_sec.mp3 — turn timer ke aakhri 3 second mein, 1-1 second ki dori se
    // 3 baar "tick" — sirf us player ke apne device par jiski bari/timer hai
    // (opponent ke liye nahi, taake unnecessary shor na ho).
    LaunchedEffect(state.turnTimerKey.value) {
        val total = state.turnTimerSeconds.value
        if (matched.spectator || state.turnTimerColor.value != myColor) return@LaunchedEffect
        val waitBefore = (total - 3).coerceAtLeast(0)
        delay(waitBefore * 1000L)
        repeat(3) {
            if (state.turnTimerColor.value != myColor) return@LaunchedEffect
            SoundManager.playLastSecondTick()
            delay(1000)
        }
    }

    // Naye listener ke attach hone se PEHLE hi agar opponent ka naam/DP aa
    // chuka ho (race condition — "matched" ke turant baad "opponentProfile"
    // event, is screen ke apna listener lagane se pehle hi aa jaye), to woh
    // yahan cache se foran uthaya jata hai — isi wajah se pehle kabhi-kabhi
    // DP/naam poori game mein kabhi load hi nahi hota tha.
    LaunchedEffect(matched) {
        BackendClient.consumeCachedOpponentProfiles().forEach { p ->
            state.onOpponentProfile(p.color, p.name, p.avatar, p.frame, p.royal, p.vip)
        }
    }

    // Server se aane wale "events"/"opponentLeft" is room ke liye yahan process hote
    // hain, aur screen se nikalte hi room chhod diya jata hai (koi fake bot ab
    // takeover nahi karta jaisa pehle local sim mein hota tha).
    var opponentLeftMsg by remember { mutableStateOf<String?>(null) }

    // ==== Voice chat (mic) + in-game text chat ====
    // chatBubbles — har player ke message ka chhota bubble (4-5 second ke liye profile ke neeche).
    // micStates — doosre players ka mic on/off (server "mic" event se); pata na ho to "on" maan lete hain.
    val chatBubbles = remember { mutableStateMapOf<LudoColor, ChatBubble>() }
    val micStates = remember { mutableStateMapOf<LudoColor, Boolean>() }
    // Maine mute kiye hue opponents (un ki awaz VoiceEngine mein slot-mute hoti hai)
    val mutedPlayers = remember { mutableStateOf<Set<LudoColor>>(emptySet()) }
    val bubbleSeq = remember { intArrayOf(0) }
    var showChatInput by remember { mutableStateOf(false) }
    // Game ki saari chat (game khatam hone tak yaad) — chat kholne par likhne wali bar ke OOPAR dikhti hai, dobara parh sakte ho
    val chatLog = remember { mutableStateListOf<GameChatLine>() }
    var chatUnread by remember { mutableStateOf(0) }
    val addChat: (LudoColor?, String, String) -> Unit = { c, who, text ->
        chatLog.add(GameChatLine(c, who, text))
        if (chatLog.size > 200) chatLog.removeAt(0)
    }
    // Neeche wale face button par tap -> tayyar messages ka panel (Hello, Good luck ...). Khula ho to button "X" ban jata hai.
    var showQuick by remember { mutableStateOf(false) }
    val appCtx = LocalContext.current
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        VoiceEngine.onPermissionResult(appCtx, granted)
        BackendClient.sendMicState(VoiceEngine.micEffective)
    }
    DisposableEffect(matched) {
        // Dost ki game dekhne wale ko mic / permission nahi chahiye
        if (!matched.spectator) {
            VoiceEngine.start(appCtx)
            if (!VoiceEngine.hasPermission) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        onDispose { if (!matched.spectator) VoiceEngine.stop() }
    }
    // Game shuru hote hi apna mic status doosron ko bata do (thori der baad, taake un ka screen ready ho)
    LaunchedEffect(matched) {
        if (matched.spectator) return@LaunchedEffect
        delay(1500)
        BackendClient.sendMicState(VoiceEngine.micEffective)
    }
    // "wallet" event ka message (jeetne par "pot credit ho gaya", extra-roll
    // khareedne ki confirmation, waghera) — kuch second ke liye ek banner dikhata hai.
    var walletMsg by remember { mutableStateOf<String?>(null) }
    // DP par tap: kis player ka card khula hai (server color, jaise "red") aur uska data.
    var cardColor by remember { mutableStateOf<String?>(null) }
    var cardData by remember { mutableStateOf<com.voiceludo.app.net.PlayerCardData?>(null) }
    // Mera seat auto par hai (server khud khel raha hai) — screen tap karne par khud control wapis.
    var autoOn by remember { mutableStateOf(false) }
    // Diamond extra-roll: apne dice ka nateeja aane ke baad window (backend se, default 2.5 second) ki ring (1 -> 0)
    val rerollShownAt by state.rerollShownAt
    var rerollLeft by remember { mutableStateOf(0f) }
    LaunchedEffect(rerollShownAt) {
        if (rerollShownAt == 0L) {
            rerollLeft = 0f
        } else {
            while (true) {
                val win = state.rerollWindowMs.value.takeIf { it > 0L } ?: GameTuning.rerollWindowMs
                val left = win - (android.os.SystemClock.elapsedRealtime() - rerollShownAt)
                if (left <= 0L) { rerollLeft = 0f; break }
                rerollLeft = left / win.toFloat()
                kotlinx.coroutines.delay(30)
            }
        }
    }
    DisposableEffect(matched) {
        val listener: (ServerMessage) -> Unit = { msg ->
            when (msg) {
                is ServerMessage.Events -> { state.onConnectionRestored(); state.onServerEvents(msg.events, msg.state) }
                // Doosra player game chhod jaye to bhi koi alag notice nahi — sirf game ka natija (win/lose) aata hai.
                is ServerMessage.OpponentLeft -> {}
                is ServerMessage.OpponentProfile -> state.onOpponentProfile(msg.color, msg.name, msg.avatar, msg.frame, msg.royal, msg.vip)
                is ServerMessage.TurnTimer -> state.onTurnTimer(msg.color, msg.seconds)
                is ServerMessage.Wallet -> msg.message?.let { walletMsg = it }
                is ServerMessage.PlayerCardMsg -> if (msg.color.equals(cardColor, ignoreCase = true)) cardData = msg.card
                // Roll reject ho (jaise turn already badal chuka) to dice button
                // hamesha ke liye disabled na reh jaye — flag wapis khol dete hain.
                is ServerMessage.Err -> state.onActionError()
                // Apna khud ka connection toota — "Reconnecting…" overlay + 30s countdown
                // shuru; BackendClient khud reconnect hote hi "resume" bhej dega.
                is ServerMessage.ConnectionClosed -> {
                    // Dekhne wale ka socket toota to server ne dekhna band kar diya — seedha wapis
                    if (matched.spectator) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post { navController.safePop() }
                    } else state.onConnectionLost()
                }
                // Dost ki game khatam / sab player chale gaye (sirf dekhne walon ko aata hai)
                is ServerMessage.WatchEnd -> if (matched.spectator) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(appCtx, msg.message.ifBlank { "This game has ended." }, android.widget.Toast.LENGTH_SHORT).show()
                        navController.safePop()
                    }
                }
                // Bekend ne poora room/game state wapis de diya — seedha usi se sync
                // kar lete hain, koi dobara navigate/re-match nahi karna.
                is ServerMessage.Resumed -> {
                    state.applyInitialSnapshot(msg.state)
                    state.applyInitialProfiles(msg.profiles)
                    state.onConnectionRestored()
                    BackendClient.sendMicState(VoiceEngine.micEffective)
                }
                is ServerMessage.Chat -> {
                    val c = runCatching { LudoColor.valueOf(msg.color) }.getOrNull()
                    if (c != null && c != myColor) {
                        chatBubbles[c] = ChatBubble(++bubbleSeq[0], msg.text)
                        addChat(c, msg.name.ifBlank { c.name.lowercase().replaceFirstChar { it.uppercase() } }, msg.text)
                        if (!showChatInput) chatUnread++
                    }
                }
                is ServerMessage.Mic -> {
                    val c = runCatching { LudoColor.valueOf(msg.color) }.getOrNull()
                    if (c != null) micStates[c] = msg.on
                }
                is ServerMessage.AutoMode -> {
                    // Sirf apni seat ka auto flag. Doosre player ka net / auto / wapas aana
                    // ki koi tafseel kisi ko nahi dikhate.
                    if (msg.color == matched.color) autoOn = msg.on
                }
                is ServerMessage.OpponentDisconnected -> {}
                is ServerMessage.OpponentReconnected -> {}
                else -> {}
            }
        }
        BackendClient.addListener(listener)
        onDispose {
            BackendClient.removeListener(listener)
            // Activity ko system ne band/dobara banaya (background, rotation, waghera) to game CHHODNI NAHI —
            // server auto-play karta hai. Sirf user ke jaan-boojh kar nikalne (Exit/back) par leave.
            val act = appCtx as? android.app.Activity
            val systemTeardown = act != null && (act.isChangingConfigurations || act.isFinishing || act.isDestroyed)
            if (!systemTeardown) { if (matched.spectator) BackendClient.watchLeave() else BackendClient.leaveRoom() }
        }
    }

    // Apna "Exit" tap karne par game jaan-boojh kar chhod ke wapis mode-select par
    val requestExit by state.requestExit
    LaunchedEffect(requestExit) {
        if (requestExit) {
            navController.safePop()
        }
    }
    // walletMsg kuch der dikha kar khud gayab ho jata hai (naya message aaye ya na aaye)
    LaunchedEffect(walletMsg) {
        if (walletMsg != null) {
            kotlinx.coroutines.delay(3000)
            walletMsg = null
        }
    }

    var showSettings by remember { mutableStateOf(false) }
    var showBetInfo by remember { mutableStateOf(false) }
    var soundOn by remember { mutableStateOf(true) }

    // BUG FIX: pehle board hamesha fixed rehta tha (GREEN=TL, YELLOW=TR, BLUE=BR,
    // RED=BL) chahe "mera" color kuch bhi ho — isi wajah se ek phone par apna ghar
    // neeche dikhta tha aur dusre phone par (jahan color alag tha) upar dikhta tha.
    // Ab poora board + har player ka profile/dice-box itna rotate kar dete hain ke
    // MERA color hamesha bottom-left (RED ki jagah) par aaye — jaisay asal Ludo apps
    // mein hota hai (har player apna ghar hamesha neeche hi dekhta hai). Colors ka
    // aapas ka clockwise order (Green->Yellow->Blue->Red->Green) bilkul wahi rehta
    // hai, bas poora set ghoom jata hai.
    val colorClockwise = listOf(LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE, LudoColor.RED)
    val cornerClockwise = listOf(CornerPos.POS_TL, CornerPos.POS_TR, CornerPos.POS_BR, CornerPos.POS_BL)
    val rotationSteps = remember(matched) {
        val myIdx = colorClockwise.indexOf(myColor)
        val redIdx = colorClockwise.indexOf(LudoColor.RED) // RED ki native jagah hi "bottom" hai
        ((redIdx - myIdx) % 4 + 4) % 4
    }
    fun visualCornerFor(color: LudoColor): CornerPos {
        val nativeIdx = colorClockwise.indexOf(color)
        return cornerClockwise[(nativeIdx + rotationSteps) % 4]
    }

    // Kisi bhi color ke profile-box ki (BoxWithConstraints ke top-left se)
    // asal absolute jagah — Golden Dice ki "udaan" animation ka target point
    // nikalne ke liye, forEach ke bahar bhi reusable.
    fun profileAbsoluteOffset(color: LudoColor, screenW: Dp, screenH: Dp): Pair<Dp, Dp> {
        val pos = visualCornerFor(color)
        val spec = when (pos) {
            CornerPos.POS_BL -> PosSpec(1f, 79f, -8f, -10f, false)
            CornerPos.POS_TL -> PosSpec(1f, 10f, -6f, 12f, false)
            CornerPos.POS_TR -> PosSpec(1f, 10f, 2f, 16f, true)
            CornerPos.POS_BR -> PosSpec(1f, 79f, 6f, -14f, true)
        }
        val xOffset = screenW * (spec.baseX / 100f) + spec.translateX.dp
        val yOffset = profileRowY(pos, screenW, screenH)
        val absoluteX = if (spec.alignEnd) screenW - xOffset else xOffset
        val pe = AppConfigStore.element(gp + "Prof" + when (pos) {
            CornerPos.POS_BL -> "BL"; CornerPos.POS_TL -> "TL"; CornerPos.POS_TR -> "TR"; CornerPos.POS_BR -> "BR"
        })
        return (absoluteX + pe.x.dp) to (yOffset + pe.y.dp)
    }

    // #ludoGameScreen: position:fixed; inset:0; background game-bg.webp cover
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val scope = rememberCoroutineScope()

        // Yalla game background (teal gradient, full-screen) — game-bg.webp unki hi hai
        Image(
            painter = painterResource(R.drawable.yalla_game_bg_full),
            contentDescription = "background",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Admin panel (Screens > Game board) ka background aur decor — board ke PEECHE rehta hai
        // 4 Player ka alag wallpaper panel mein na bana ho to 2 Player wali game screen hi chalti hai
        val gameScreenId = if (players == 4 && AppConfigStore.screen("game4") != null) "game4" else "game"
        // (panel background hata diya — sirf app ka apna background)
        ConfigScreenElements(gameScreenId, navController, "back")

        // .game-board-wrap: position:absolute; top:50%; left:50%; translate(-50%,-50%);
        // width:100vw; height:auto (square board image)
        // rotationZ: poora board itna ghumaya jata hai ke MERA color hamesha bottom-left
        // (neeche) par nazar aaye — chahe asal (server-truth) color kuch bhi ho.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .aspectRatio(1f)
                // Board par panel ki animation kabhi nahi (stable board) — sirf jagah/size
                .cfgElementStatic(gp + "Board")
                .graphicsLayer(rotationZ = rotationSteps * 90f)
        ) {
            LudoBoardCanvas(state, uprightDeg = rotationSteps * 90f) { _, idx ->
                if (state.currentColor == state.myColor && !state.isMoving.value) {
                    state.tapToken(idx)
                }
            }
        }

        // Golden Dice "udaan": jab koi color Golden Dice uthaye, uska icon
        // board ke beech se uth kar seedha us player ki profile tak udh kar
        // jata hai — pohanchte hi profile ke pass hamesha ke liye chhota badge
        // reh jata hai (upar PlayerProfileBox mein).
        val goldenFlight = remember { Animatable(0f) }
        var goldenFlightColor by remember { mutableStateOf<LudoColor?>(null) }
        LaunchedEffect(state.goldenDiceFlightTrigger.value) {
            if (state.goldenDiceFlightTrigger.value > 0) {
                goldenFlightColor = state.goldenDiceFlightColor.value
                goldenFlight.snapTo(0f)
                goldenFlight.animateTo(1f, animationSpec = tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                goldenFlightColor = null
            }
        }
        goldenFlightColor?.let { flyColor ->
            val (targetX, targetY) = profileAbsoluteOffset(flyColor, screenW, screenH)
            val startX = screenW / 2
            val startY = screenH / 2
            val t = goldenFlight.value
            val curX = startX + (targetX - startX) * t
            // Halka arc-lift beech mein (jaise waqai udh raha ho, seedhi line mein nahi)
            val arcLift = 50.dp * (4f * t * (1f - t))
            val curY = startY + (targetY - startY) * t - arcLift
            AsyncImage(
                model = MAGIC_DICE_ICON,
                contentDescription = "golden dice flying",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = curX - 20.dp, y = curY - 20.dp)
                    .size(40.dp)
            )
        }

        // .game-top-icons-wrap: position:absolute; top:8px; left:0; width:100%; height:44px
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(y = 8.dp)
                .fillMaxWidth()
                .height(44.dp)
        ) {
            AsyncImage(
                model = AppConfigStore.element(gp + "TopBar").image.ifBlank { TOP_BAR_BG_IMG },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().cfgElement(gp + "TopBar").clip(RoundedCornerShape(topStart = 0.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 0.dp))
            )
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = AppConfigStore.element(gp + "TopSettings").image.ifBlank { SETTINGS_ICON }, contentDescription = "settings",
                    modifier = Modifier.size(40.dp).cfgElement(gp + "TopSettings")
                        .clickable(enabled = AppConfigStore.element(gp + "TopSettings").visible) { SoundManager.playClick(); showSettings = !showSettings }
                )
                AsyncImage(
                    model = AppConfigStore.element(gp + "TopBet").image.ifBlank { BET_INFO_ICON }, contentDescription = "bet info",
                    modifier = Modifier.size(44.dp).cfgElement(gp + "TopBet")
                        .clickable(enabled = AppConfigStore.element(gp + "TopBet").visible) { SoundManager.playClick(); showBetInfo = true }
                )
            }
        }

        // Team A / Team B top bar (Yalla-style): sirf team mode mein dikhta hai.
        // Upar Team A (neela icon) aur Team B (laal icon), beech mein VS, aur har team ke players ke naam.
        // Yalla ke room_icon_blue_team / room_icon_red_team icons use kiye hain.
        if (state.teams.isNotEmpty()) {
            val teamA = state.players.filter { state.teams[it] == "A" }
            val teamB = state.players.filter { state.teams[it] == "B" }
            Row(
                modifier = Modifier.align(Alignment.TopCenter).offset(y = 56.dp)
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(painterResource(R.drawable.yalla_team_blue), "Team A", Modifier.size(28.dp), contentScale = ContentScale.Fit)
                    Column {
                        Text("TEAM A", color = Color(0xFF7FB8FF), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text(
                            teamA.joinToString(" & ") { c -> state.profiles[c]?.name?.takeIf { it.isNotBlank() } ?: if (c == state.myColor) "You" else "Player" },
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                }
                Text("VS", color = Color(0xFFFFD93B), fontSize = 16.sp, fontWeight = FontWeight.Black)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("TEAM B", color = Color(0xFFFF8A8A), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text(
                            teamB.joinToString(" & ") { c -> state.profiles[c]?.name?.takeIf { it.isNotBlank() } ?: if (c == state.myColor) "You" else "Player" },
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                    Image(painterResource(R.drawable.yalla_team_red), "Team B", Modifier.size(28.dp), contentScale = ContentScale.Fit)
                }
            }
        }

        // Team game start SVGA (Yalla-style): team mode mein game shuru hote hi team_start_game SVGA
        // peeche se theme ki tarah aata hai, phir khud gayab ho jata hai.
        var showTeamIntro by remember { mutableStateOf(state.teams.isNotEmpty()) }
        if (showTeamIntro && state.teams.isNotEmpty()) {
            LaunchedEffect(Unit) {
                delay(3200)
                showTeamIntro = false
            }
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                com.voiceludo.app.ui.voiceparty.SvgaAssetFill(
                    "svga/yalla_team_start.svga",
                    Modifier.fillMaxWidth(0.85f).aspectRatio(1f)
                )
            }
        }

        // .game-settings-panel: position:absolute; top:56px; left:10px (asal jagah), lekin
        // ab user isay drag kar ke jahan marzi le ja sakta hai (panelDragOffset yaad rakhta
        // hai) — kyunke ye panel board ke oopar kaafi jagah gher leta tha aur fixed jagah
        // par disturb karta tha.
        var panelDragOffset by remember { mutableStateOf(Offset.Zero) }
        val density = LocalDensity.current
        if (showSettings) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (with(density) { 10.dp.toPx() } + panelDragOffset.x).roundToInt(),
                            (with(density) { 56.dp.toPx() } + panelDragOffset.y).roundToInt()
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            panelDragOffset += dragAmount
                        }
                    }
                    .background(Color(0xF20F1E37), RoundedCornerShape(12.dp))
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsOption(
                    icon = if (soundOn) SOUND_ICON else SOUND_OFF_ICON,
                    label = if (soundOn) "On" else "Off",
                    onClick = {
                        // BUG FIX: pehle yeh sirf ek local UI toggle tha — icon
                        // "Off" dikhata tha lekin SoundManager ko kabhi pata hi
                        // nahi chalta tha, is liye sound asal mein kabhi mute
                        // nahi hoti thi. Ab SoundManager.muted bhi sath mein
                        // set hota hai. Order jaan-boojh kar aisa hai: mute
                        // karte hi turant khamosh (khud is click ki awaz bhi
                        // nahi), aur wapis on karte hi turant ek click sunayi
                        // deta hai (confirm karne ke liye ke sound wapis chalu
                        // ho gayi).
                        soundOn = !soundOn
                        SoundManager.muted = !soundOn
                        SoundManager.playClick()
                    }
                )
                SettingsOption(
                    icon = EXIT_ICON,
                    label = "Exit",
                    onClick = { SoundManager.playClick(); navController.safePop() }
                )
            }
        }

        // .game-players-wrap: position:absolute; inset:0 — har player ka apna
        // profile + dice box, ab bhi rotation-aware corner par (dekho upar
        // visualCornerFor) — taake "mera" box board ke rotated ghar ke sath hi
        // match kare, sirf 2 corners tak mehdood nahi (2P mein bhi rotation
        // lagta hai taake dono phone consistent nazar aayein).
        val positions: List<CornerPos> = colorList.map { visualCornerFor(it) }

        colorList.forEachIndexed { i, color ->
            val pos = positions[i]
            val isSelf = color == state.myColor && !state.spectator // dekhne wale ke liye koi seat "self" nahi
            // Server se aaya asal naam/DP (matched.profiles / opponentProfile) —
            // agar kisi wajah se abhi tak na aaya ho (naya opponent, race condition)
            // to fallback "Aap"/"Player N" dikhata hai jaisa pehle tha.
            val serverProfile = state.profiles[color]
            val baseName = serverProfile?.name?.takeIf { it.isNotBlank() }
                ?: if (isSelf) "You" else "Player ${i + 1}"
            // Team mode: naam ke sath team ka harf (A / B)
            val name = state.teams[color]?.let { "[$it] $baseName" } ?: baseName
            val avatarUrl = serverProfile?.avatar?.takeIf { it.isNotBlank() }

            // Bubble 4.5 second baad khud gayab
            val bubbleNow = chatBubbles[color]
            LaunchedEffect(bubbleNow?.id) {
                if (bubbleNow != null) {
                    delay(4500)
                    if (chatBubbles[color]?.id == bubbleNow.id) chatBubbles.remove(color)
                }
            }

            val spec = when (pos) {
                CornerPos.POS_BL -> PosSpec(1f, 79f, -8f, -10f, false)
                CornerPos.POS_TL -> PosSpec(1f, 10f, -6f, 12f, false)
                CornerPos.POS_TR -> PosSpec(1f, 10f, 2f, 16f, true)
                CornerPos.POS_BR -> PosSpec(1f, 79f, 6f, -14f, true)
            }

            val xOffset = screenW * (spec.baseX / 100f) + spec.translateX.dp
            val yOffset = profileRowY(pos, screenW, screenH)
            val cornerKey = when (pos) {
                CornerPos.POS_BL -> "BL"; CornerPos.POS_TL -> "TL"; CornerPos.POS_TR -> "TR"; CornerPos.POS_BR -> "BR"
            }
            val cornerAlign = if (spec.alignEnd) Alignment.TopEnd else Alignment.TopStart
            val xForOffset = if (spec.alignEnd) -xOffset else xOffset

            Row(
                modifier = Modifier
                    .align(cornerAlign)
                    .offset(x = xForOffset, y = yOffset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // Top: dice DP ke SEEDH mein (DP ke bagal mein) aata hai — pehle poore profile (DP + naam)
                // ke beech mein tha isliye dice DP se neeche khisak jata tha.
                verticalAlignment = Alignment.Top
            ) {
                val profileInner = @Composable {
                    PlayerProfileBox(
                        name = name,
                        avatarUrl = avatarUrl,
                        frameId = serverProfile?.frame.orEmpty(),
                        royal = serverProfile?.royal ?: 0,
                        vip = serverProfile?.vip.orEmpty(),
                        color = color,
                        rank = state.rankBadge[color],
                        // Yeh player ki abhi 12-second turn timer chal rahi hai to
                        // ring dikhao — game khatam hote hi (ya kisi aur ki timer
                        // start hote hi) yeh apne aap gayab ho jati hai.
                        showTimerRing = !state.gameOver.value && state.turnTimerColor.value == color,
                        timerSeconds = state.turnTimerSeconds.value,
                        timerKey = state.turnTimerKey.value,
                        hasGoldenDice = color in state.goldenDiceHolders,
                        // Mic icon: apni profile par button (on/off); doosron ki par tap karke MUTE/unmute (Yalla-style).
                        // Muted opponent ki awaz VoiceEngine mein us ke slot (color.ordinal) par band hoti hai.
                        micOn = if (isSelf) VoiceEngine.micEffective else (if (mutedPlayers.value.contains(color)) false else (micStates[color] ?: true)),
                        mutedByMe = !isSelf && mutedPlayers.value.contains(color),
                        onMicClick = if (isSelf) ({
                            SoundManager.playClick()
                            if (!VoiceEngine.hasPermission) {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                BackendClient.sendMicState(VoiceEngine.toggleMic())
                            }
                        }) else ({
                            // Opponent ko mute/unmute karo
                            SoundManager.playClick()
                            val now = mutedPlayers.value.contains(color)
                            VoiceEngine.setSlotMuted(color.ordinal, !now)
                            mutedPlayers.value = if (now) mutedPlayers.value - color else mutedPlayers.value + color
                        }),
                        speaking = if (isSelf) VoiceEngine.SELF_SLOT in VoiceEngine.speaking
                                   else color.ordinal in VoiceEngine.speaking,
                        onChatClick = null,
                        chatBubble = chatBubbles[color]?.text,
                        bubbleShift = if (spec.alignEnd) (-30).dp else 30.dp,
                        // Neeche wale players ka message UPAR (board ki taraf), upar walon ka NEECHE — reference jaisa
                        bubbleUp = pos == CornerPos.POS_BL || pos == CornerPos.POS_BR,
                        showMic = !isSelf && (GameTuning.showOppMic && !(GameTuning.turnHideMic && color == state.currentColor && !state.gameOver.value)),
                        micKey = gp + "Mic" + cornerKey,
                        nameKey = gp + "Name" + cornerKey,
                        chatKey = gp + "Chat",
                        alignEnd = spec.alignEnd,
                        // DP par tap -> us player ka card (bio, male/female, wins/lose, win rate).
                        // Card foran naam/DP ke sath khulta hai; baaki data server se aate hi bhar jata hai.
                        onAvatarClick = {
                            SoundManager.playClick()
                            val key = color.name.lowercase()
                            cardColor = key
                            cardData = com.voiceludo.app.net.PlayerCardData(
                                name = name, avatar = avatarUrl.orEmpty(), frame = serverProfile?.frame.orEmpty(), loaded = false
                            )
                            BackendClient.getProfile(key)
                        }
                    )
                }
                // Panel (Screens > Game board) se profile / dice ki jagah, size, animation
                val profile = @Composable {
                    Box(Modifier.cfgElement(gp + "Prof" + cornerKey)) {
                        profileInner()
                        // Jis ki bari ho uske jama hue dice-numbers profile ke neeche (sab ko nazar aate hain)
                        SavedRollsRow(
                            state, color, spec.alignEnd,
                            Modifier.align(if (spec.alignEnd) Alignment.BottomEnd else Alignment.BottomStart)
                                .cfgElement(gp + "Saved" + cornerKey)
                        )
                    }
                }
                // Diamond (extra roll) badge — sirf apni profile ke liye, aur HAMESHA nazar aata hai: apni bari mein poora,
                // doosre ki bari mein halka (dim) — gayab nahi hota. Tap sirf apni bari mein, 2.5 sec window ke andar (ring ghoomti rehti hai).
                val diamondBadge: @Composable BoxScope.() -> Unit = {
                            val extraCost = if (isSelf) state.extraRollNextCost[color] ?: 0L else 0L
                            val rerollActive = color == state.currentColor && extraCost > 0 && rerollLeft > 0f && !state.isRolling.value && !state.isMoving.value
                            // Server (bekend) khud batata hai ke extra roll bacha hai ya nahi: cost 0 aaye to
                            // is turn / is game ka limit khatam ho chuka ("Lack"). Sirf tab jab server ne
                            // is color ki cost bheji ho — pehle snapshot se pehle "Lack" na dikhe.
                            val rerollLocked = isSelf && state.extraRollNextCost.containsKey(color) && extraCost <= 0L
                            if (isSelf && !state.gameOver.value) {
                                val ringSize = GameTuning.rerollSizeDp.dp
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        // Dice ke bagal mein (board ki taraf), dice ke seedh mein — dusre screenshot jaisa.
                                        // Left wale corner par dice ke DAAYEN, right wale corner par dice ke BAAYEN.
                                        .align(if (spec.alignEnd) Alignment.CenterStart else Alignment.CenterEnd)
                                        .offset(x = if (spec.alignEnd) -(ringSize + 6.dp) else (ringSize + 6.dp))
                                        .cfgElement(gp + "Diamond" + cornerKey) // panel se hilane layak
                                        .size(ringSize)
                                        .graphicsLayer { alpha = if (rerollActive) 1f else if (rerollLocked) 0.7f else 0.5f }
                                        .clip(CircleShape)
                                        .clickable(enabled = rerollActive) { scope.launch { state.buyExtraRoll() } }
                                ) {
                                    // Gol "reload" arrow ring (panel mein g_rerollRing se badal sakte hain)
                                    // Window chalne tak (2.5 sec) ring lagatar ghoomti hai; khatam hote hi ruk jati hai.
                                    RemoteArt(
                                        GameTuning.rerollRingImage(),
                                        Modifier.fillMaxSize(), // video mein arrow wali white ring ghoomti nahi, jami rehti hai
                                        ContentScale.Fit,
                                        "reroll ring"
                                    )
                                    // Dice aane ke baad ka waqt (window) ring ke upar neeli line se ghat'ta hai
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        // Video jaisa: ring ke andar green pie, 12 baje se shuru hoke window ke
                                        // waqt mein ghat'ti jati hai (bacha hua waqt = bacha hua green).
                                        if (rerollLeft > 0f) {
                                            val inset = size.minDimension * 0.13f
                                            drawArc(
                                                color = Color(0xE65CDE62),
                                                startAngle = -90f + 360f * (1f - rerollLeft),
                                                sweepAngle = 360f * rerollLeft,
                                                useCenter = true,
                                                topLeft = Offset(inset, inset),
                                                size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                                                style = androidx.compose.ui.graphics.drawscope.Fill
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        // Upar: extra roll ki cost, ya (limit khatam) "Lack"
                                        Text(
                                            if (rerollLocked) GameTuning.rerollLockText else if (extraCost > 0) "$extraCost" else "",
                                            color = Color.White,
                                            fontSize = if (rerollLocked) 8.sp else 9.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = androidx.compose.ui.text.TextStyle(
                                                shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f), 3f)
                                            )
                                        )
                                        AsyncImage(
                                            model = "file:///android_asset/img/diamond_game.png",
                                            contentDescription = "extra roll",
                                            modifier = Modifier.size(ringSize * 0.34f)
                                        )
                                    }
                                }
                            }
                }
                val diceInner = @Composable {
                    // Sirf jis player ki abhi bari hai uska hi dice-box dikhta hai —
                    // baaki sab players ka dice box gayab rehta hai jab tak unki apni
                    // bari na aa jaye (tab woh khud-b-khud reveal ho jata hai). Isi
                    // wajah se doosron ka koi dice/arrow bhi dikhne ka sawal nahi rehta.
                    if (color != state.currentColor) {
                        Box(modifier = Modifier.size(50.dp)) { diamondBadge() }
                    } else {
                        // DICE FIX: dice ka number aate hi gayab ho jata tha — "dice" event
                        // ke baad "awaitMove" aate hi movable bhar jata tha aur purana hideDice
                        // movable.isNotEmpty() par true ho kar dice ko alpha 0 kar deta tha,
                        // is liye player 5/6 parh hi nahi pata tha. Ab dice SIRF tab chhupta
                        // hai jab token waqai chal raha ho (isMoving) — token chunne ke waqt
                        // (movable bhara ho) aur no-move / holdPass window mein (extra roll
                        // sochne ke waqt) dice apna number dikhata rehta hai. Turn agle
                        // player ko jate hi yeh branch khud band ho jati hai (color !=
                        // currentColor), is liye us ke liye alag hide ki zaroorat nahi.
                        // Green arrow bhi dice ke saath hi nazar aata hai.
                        // NOTE: GameTuning.diceAfterMs ko nahi badhaya — woh "dice" ke baad
                        // awaitMove ko delay karta hai, is liye usay badhane se token chunna
                        // late ho jata; dice ka dikhna ab hideDice se hi pakka hai.
                        val hideDice = !state.isRolling.value && !state.gameOver.value &&
                            state.isMoving.value
                        Box {
                            // Jis player ki abhi bari hai uske dice-box ke oopar ek green
                            // arrow bounce karta hai (HTML jaisa) — taake turn kiski hai
                            // yeh turant, saaf saaf nazar aaye. User ne kaha: yeh sirf
                            // usi banday ko dikhe jiski asal mein baari hai — baaki
                            // players (jo abhi sirf dekh rahe hain) ko yeh arrow nazar
                            // NA aaye, chahe unhe pata ho ke kiski baari hai (dice-box
                            // aur token-glow se to sabko pata chal hi jata hai).
                            if (!state.gameOver.value && isSelf && !hideDice) {
                                // Panel se hilane layak (Screens > Game board > "Turn ka arrow")
                                Box(Modifier.align(Alignment.TopCenter).cfgElement(gp + "Arrow" + cornerKey)) {
                                    TurnArrow()
                                }
                            }
                            Box(Modifier.graphicsLayer { alpha = if (hideDice) 0f else 1f }) {
                            PlayerDiceBox(
                                // Har player apna alag stored dice-value dikhata hai (HTML jaisa) —
                                // rolling-gif sirf usi color ke box mein chalti hai jiski abhi turn hai.
                                diceValue = state.diceByColor[color] ?: 1,
                                // Apni bari mein tap karte hi dice ghoomna shuru (server ke jawab ka intezar nahi)
                                rolling = state.isRolling.value || (isSelf && color == state.currentColor && state.rollRequested.value),
                                golden = state.goldenRollColor.value == color,
                                resultSeq = state.diceSeq[color] ?: 0,
                                // Is player ka apna (khula) dice skin — na ho to Classic
                                skin = DiceSkins.effective(state.profiles[color]?.dice),
                                // Dabbe ka teer DP ki taraf: left wale players (DP pehle) ◀, right wale (dice pehle) ▶
                                pointLeft = !spec.alignEnd,
                                isClickable = isSelf,
                                // BUG FIX: pehle yahan ek galat extra check tha
                                // "state.currentIdx.value == 0" — jiski wajah se dice
                                // SIRF us player ke liye clickable hota tha jiska
                                // turn-order mein index 0 ho. Baaki colors (jaise
                                // yellow, agar woh index 0 par na ho) ka dice hamesha
                                // disabled reh jata tha — na tap hota tha, na token
                                // move hoti thi. Yahan hum already color==currentColor
                                // wale branch ke andar hain, to bas isSelf + normal
                                // game-state checks hi kaafi hain.
                                enabled = isSelf && !state.gameOver.value &&
                                    state.movable.isEmpty() && !state.isRolling.value && !state.isMoving.value &&
                                    !state.rollRequested.value && !state.holdPass.value,
                                onClick = { scope.launch { state.rollDice() } }
                            )
                            }
                            // Jama hue numbers ab profile ke neeche dice ki tasveer ke taur par dikhte hain
                            // (SavedRollsRow) — sab players ko, taake opponent ko pata chale kitne number aaye.
                            // Diamond extra-roll: icon apni bari mein HAMESHA nazar aata hai (gayab nahi hota).
                            // Dice ka nateeja aane ke baad window (3 sec) tak uske gird ring ghoomti hai aur tap
                            // karne par dice dobara ghoomta hai (diamond kat'te hain); window khatam hone par icon
                            // wahin rehta hai magar halka (dim) aur tap nahi hota. Ek turn mein max 3 baar
                            // (server tay karta hai — cost 0 aaye to icon dim rehta hai).
                            diamondBadge()
                        }
                    }
                }
                val dice = @Composable {
                    Box(
                        Modifier.cfgElement(gp + "Dice" + cornerKey).graphicsLayer(
                            scaleX = GameTuning.diceScalePct / 100f,
                            scaleY = GameTuning.diceScalePct / 100f
                        )
                    ) { diceInner() }
                }
                // Player 3 (pos-tr) aur Player 4 (pos-br) ke liye dice pehle, profile baad me
                if (pos == CornerPos.POS_TR || pos == CornerPos.POS_BR) {
                    dice(); profile()
                } else {
                    profile(); dice()
                }
            }
        }

        // Token ghar pahuncha — upar ek baar chhoti si animation, phir khatam
        TokenHomeBanner(
            tick = state.homeWinTick.value,
            color = state.homeWinColor.value,
            who = state.homeWinColor.value?.let { c -> if (c == myColor) "You" else state.profiles[c]?.name.orEmpty() }.orEmpty()
        )

        // Panel ke "Icons ke AAGE" wale items — board aur players ke upar
        ConfigScreenElements(gameScreenId, navController, "front")

        // DP par tap karne se khulne wala player card (admin panel: Screens > Player card).
        cardData?.let { PlayerCardDialog(it, onDismiss = { cardData = null; cardColor = null }) }

        // Neeche wala status/hint bar hata diya gaya hai (user ki request par) — ab board
        // par "Apki baari hai — dice roll karein" jaisa koi message nahi dikhta. Turn ka
        // pata ab sirf active player ke dice-box ke oopar wale green arrow (neeche) aur
        // token ke glow se chalta hai.

        // "wallet" event ka message (jeetna/pot-credit/extra-roll confirmation) aur
        // "opponent left" — dono ek chhota banner top-center par, kuch second ke liye.
        if (!state.gameOver.value) {
            (walletMsg ?: opponentLeftMsg)?.let { msg ->
                Text(
                    msg,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF2143c64))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Number chunne ka popup ab LudoBoardCanvas ke andar, tap kiye hue token ke upar khulta hai.

        if (state.gameOver.value) {
            // Admin panel ("Game over screen") ka background aur icons — result card ke neeche
            // (panel background hata diya)
            ConfigScreenElements("result", navController)
            val winnerC = state.winnerColor.value
            val winnerName = winnerC?.let { state.profiles[it]?.name?.takeIf(String::isNotBlank) ?: it.name } ?: "?"
            val winTeam = winnerC?.let { state.teams[it] }
            val teamWin = winTeam != null
            val winNames = state.players.filter { teamWin && state.teams[it] == winTeam }
                .map { state.profiles[it]?.name?.takeIf(String::isNotBlank) ?: it.name }
            val loserNames = state.players.filter { if (teamWin) state.teams[it] != winTeam else it != winnerC }
                .map { state.profiles[it]?.name?.takeIf(String::isNotBlank) ?: it.name }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xF20A1423), RoundedCornerShape(16.dp))
                    .border(1.5.dp, Color(0xFFFFCC33), RoundedCornerShape(16.dp))
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (teamWin) "\uD83C\uDFC6 Team $winTeam WINS!" else "\uD83C\uDFC6 $winnerName WINS!",
                    color = Color(0xFFFFD400),
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center
                )
                if (teamWin) {
                    Spacer(Modifier.height(4.dp))
                    Text(winNames.joinToString(" & "), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                if (winnerC != null && !matched.spectator) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (teamWin) "+${formatCoins(totalPool / 2)} coins each" else "+${matched.poolText.ifBlank { formatCoins(totalPool) }} coins won",
                        color = Color(0xFF6EE86E),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                if (loserNames.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Lost: ${loserNames.joinToString(", ")}",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(16.dp))
                Button(onClick = { SoundManager.playClick(); navController.safePop() }) { Text(if (matched.spectator) "Close" else "Back to Mode Select") }
            }
        }

        // Trophy/bet-info icon tap par yeh dikhata hai — kitne coins laga kar yeh
        // game shuru hua tha aur total pool kitna hai.
        if (showBetInfo) {
            AlertDialog(
                onDismissRequest = { showBetInfo = false },
                title = { Text("Bet Info", fontWeight = FontWeight.Black) },
                text = {
                    Column {
                        Text(
                            "You played this game with a bet of ${matched.betText.ifBlank { formatCoins(matched.bet) }} coins.",
                            fontWeight = FontWeight.Bold, fontSize = 14.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Entry Coins: ${matched.betText.ifBlank { formatCoins(matched.bet) }}",
                            color = Color(0xFF0a7a42), fontWeight = FontWeight.Black, fontSize = 14.sp
                        )
                        Text(
                            "Total Pool ($players players): ${matched.poolText.ifBlank { formatCoins(totalPool) }}",
                            color = Color(0xFF0a7a42), fontWeight = FontWeight.Black, fontSize = 14.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { SoundManager.playClick(); showBetInfo = false }) { Text("Close") }
                }
            )
        }

        // ---- AUTO mode: net gaya / app background gayi — server aapki taraf se khel raha hai.
        // Screen par kahin bhi tap karo to khud control wapis mil jata hai. ----
        if (autoOn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable { SoundManager.playClick(); autoOn = false; BackendClient.sendAutoOff() },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(Color(0xFF1B1B1B).copy(alpha = 0.92f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 22.dp, vertical = 16.dp)
                ) {
                    Text("Auto Play is ON", color = Color(0xFFFFD400), fontWeight = FontWeight.Black, fontSize = 22.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap anywhere to resume playing.",
                        color = Color.White, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        // ---- Net drop overlay: "Reconnecting… Ns" (game peeche dikhti rehti hai,
        // isi bar-jaise banner ke sath). Server apni taraf se pending player ki
        // turn khud auto-play karta rehta hai isi dauran. ----
        val connectionLost by state.connectionLost
        val reconnectSeconds by state.reconnectSecondsLeft
        if (connectionLost) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .background(Color(0xFF222222).copy(alpha = 0.92f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = NO_CONNECTION_ICON,
                        contentDescription = "no connection",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Reconnecting… ${reconnectSeconds}s",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                }
            }
        }

        // Grace window guzar gayi aur wapis connect nahi hua — Exit/Connect popup
        val showReconnectChoice by state.showReconnectChoice
        if (showReconnectChoice) {
            AlertDialog(
                onDismissRequest = { /* deliberately no-op — user ko choose karna hai */ },
                icon = {
                    AsyncImage(model = NO_CONNECTION_ICON, contentDescription = "no connection", modifier = Modifier.size(36.dp))
                },
                title = { Text("Connection lost", fontWeight = FontWeight.Black) },
                text = { Text("Could not reconnect within $RECONNECT_GRACE_SECONDS seconds. Try again or leave the game?") },
                confirmButton = {
                    TextButton(onClick = { SoundManager.playClick(); state.retryConnect() }) { Text("Connect") }
                },
                dismissButton = {
                    TextButton(onClick = { SoundManager.playClick(); state.exitGame() }) { Text("Exit") }
                }
            )
        }

        // ==== Neeche ki bar: mic / face (tayyar messages) / chat — screenshot jaisi, dice ke neeche ====
        // Reference screenshot 720px chaudai par bani hai, isliye har size `u` (= screenW/720) se scale hota hai.
        if (colorList.contains(myColor) && !state.gameOver.value && !matched.spectator) {
            val u = screenW / 720f
            val btnW = 107 * u
            val btnH = 56 * u
            val gap = 22 * u
            val sideX = 14 * u
            // Mic / emoji / chat buttons thore NEECHE (user): pehle neeche se 6.44% (104px / 1616px), ab 4.2% —
            // naam aur dice ke neeche zyada jagah, sab kuch saaf alag dikhe.
            val bottomPad = screenH * 0.042f
            val quickMsgs = listOf(
                "Hello", "Hehehe", "Oops",
                "Good luck", "Nice move", "Play fast",
                "Bravo", "I will eat you", "Welcome",
                "Good game", "Sorry mate!", "Thanks"
            )
            val sendQuick: (String) -> Unit = { t ->
                BackendClient.sendChat(t)
                chatBubbles[myColor] = ChatBubble(++bubbleSeq[0], t)
                addChat(myColor, "You", t)
                showQuick = false
            }


            // Tayyar messages ka panel (stickers baad mein add honge) — bar ke bilkul oopar, neeche se face/X ki taraf ishara
            if (showQuick) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12 * u, bottom = bottomPad + btnH + 2 * u)
                        .width(648 * u)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18 * u))
                            .background(Color(0xFF8F95DB))
                            .border(2.dp, Color(0xFFB9BDEE), RoundedCornerShape(18 * u))
                            .padding(14 * u),
                        verticalArrangement = Arrangement.spacedBy(14 * u)
                    ) {
                        quickMsgs.chunked(3).forEach { rowMsgs ->
                            Row(horizontalArrangement = Arrangement.spacedBy(22 * u)) {
                                rowMsgs.forEach { m ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(62 * u)
                                            .clip(RoundedCornerShape(12 * u))
                                            .background(Color(0xFF6C73BE))
                                            .border(1.dp, Color(0xFF565CA3), RoundedCornerShape(12 * u))
                                            .clickable { SoundManager.playClick(); sendQuick(m) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            m, color = Color.White, fontWeight = FontWeight.Black,
                                            fontSize = (21 * u.value).sp, maxLines = 1, textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Neeche ki taraf chhota teer — face/X button ki taraf
                    Canvas(
                        modifier = Modifier
                            .padding(start = (sideX + btnW + gap + btnW / 2) - 12 * u - 12 * u)
                            .size(width = 24 * u, height = 14 * u)
                    ) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close()
                        }
                        drawPath(path, Color(0xFF8F95DB))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = sideX, bottom = bottomPad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1) Mic: on = peela mic, off = bhoora kata hua mic. Tap par on/off.
                Image(
                    painter = painterResource(if (VoiceEngine.micEffective) R.drawable.ludo_btn_mic else R.drawable.ludo_btn_mute),
                    contentDescription = if (VoiceEngine.micEffective) "mic on" else "mic off",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.size(width = btnW, height = btnH).clickable {
                        SoundManager.playClick()
                        if (!VoiceEngine.hasPermission) {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            BackendClient.sendMicState(VoiceEngine.toggleMic())
                        }
                    }
                )
                // 2) Face: tayyar messages ka panel kholta hai; khula ho to X (band karo)
                Image(
                    painter = painterResource(if (showQuick) R.drawable.ludo_btn_close else R.drawable.ludo_btn_face),
                    contentDescription = if (showQuick) "close" else "quick messages",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.size(width = btnW, height = btnH).clickable {
                        SoundManager.playClick()
                        showQuick = !showQuick
                        if (showQuick) showChatInput = false
                    }
                )
                // 3) Chat: apna message likhne ki bar kholta hai
                Box {
                    Image(
                        painter = painterResource(R.drawable.ludo_btn_chat),
                        contentDescription = "chat",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.size(width = btnW, height = btnH).clickable {
                            SoundManager.playClick()
                            showChatInput = true
                            showQuick = false
                            chatUnread = 0
                        }
                    )
                    // Naye (na parhe) messages ki ginti
                    if (chatUnread > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(20.dp).clip(CircleShape)
                                .background(Color(0xFFFF3D57)).border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(if (chatUnread > 9) "9+" else "$chatUnread", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    }
                }
            }
        }

        // ==== In-game chat input ====
        // Likhte hi Send karo — server foran room ke doosre players ko bhej deta hai aur un ki
        // screen par aap ki profile ke neeche bubble aa jata hai.
        if (showChatInput) {
            var chatText by remember { mutableStateOf("") }
            val focusRequester = remember { FocusRequester() }
            val sendIt: () -> Unit = {
                val t = chatText.trim()
                if (t.isNotEmpty()) {
                    BackendClient.sendChat(t)
                    chatBubbles[myColor] = ChatBubble(++bubbleSeq[0], t.take(120))
                    addChat(myColor, "You", t.take(120))
                    chatText = ""
                    // Bar khuli rehti hai (purani baatein upar dikhti rahein); X se band
                }
            }
            LaunchedEffect(Unit) { focusRequester.requestFocus(); chatUnread = 0 }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding()
            ) {
            // ---- Purani chat (game khatam hone tak) ----
            if (chatLog.isNotEmpty()) {
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(chatLog.size) { listState.animateScrollToItem((chatLog.size - 1).coerceAtLeast(0)) }
                androidx.compose.foundation.lazy.LazyColumn(
                    state = listState,
                    modifier = Modifier.padding(horizontal = 10.dp).fillMaxWidth().heightIn(max = 190.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Color(0xB3000000))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(chatLog.size) { i ->
                        val line = chatLog[i]
                        val mine = line.who == "You"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Column(
                                Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (mine) Color(0xFF2E7D5B) else Color(0xFF2A2A2E))
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                if (!mine) Text(line.who, color = gameChatColor(line.color), fontSize = 10.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                Text(line.text, color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            // Likhne ki patti: PAKKI unchai (54dp) — mic on / off, keyboard khula / band, kuch bhi ho, size wahi rehta hai.
            // (Pehle Material TextField tha jis ki unchai halat ke saath chhoti-badi ho jati thi.)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(27.dp))
                    .background(Color(0xEE111111))
                    .padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ludo_btn_close),
                    contentDescription = "close",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.size(width = 54.dp, height = 29.dp).clickable {
                        SoundManager.playClick()
                        showChatInput = false
                    }
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (chatText.isEmpty()) {
                        Text("Type a message…", color = Color(0xFF9AA0A6), fontSize = 16.sp, maxLines = 1)
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = chatText,
                        onValueChange = { chatText = it.take(120) }, // lamba paste radd nahi, 120 tak kat kar
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendIt() })
                    )
                }
                TextButton(onClick = { sendIt() }) {
                    Text("Send", color = Color(0xFFFFB84D), fontWeight = FontWeight.Black)
                }
            }
            }
        }
    }
}

private data class ChatBubble(val id: Int, val text: String)

// Game ki chat ki ek line (kaun, kis rang ka, kya likha)
private data class GameChatLine(val color: LudoColor?, val who: String, val text: String)

private fun gameChatColor(c: LudoColor?): Color = when (c) {
    LudoColor.RED -> Color(0xFFFF6B6B)
    LudoColor.GREEN -> Color(0xFF6BE38B)
    LudoColor.YELLOW -> Color(0xFFFFD54A)
    LudoColor.BLUE -> Color(0xFF6FB8FF)
    null -> Color(0xFFCCCCCC)
}

// Profile row ki oonchai ab BOARD se naapi jati hai (screen ke % se nahi) — reference video (720x1616) jaisa:
// DP ka beech board ke kinare se board ki chaudai ka ~18.5% door (upar wale) / ~18% (neeche wale). Pehle upar wale
// players screen ke 10% par the — board se bahut door / bahut upar lagte the, aur har phone (lamba / chhota) par alag.
// Row ke top se DP ka beech = 25dp (50dp ka timer-ring dabba). Chhoti screen par top bar se neeche (min 54dp).
private fun profileRowY(pos: CornerPos, screenW: Dp, screenH: Dp): Dp {
    val boardTop = (screenH - screenW) / 2f
    return when (pos) {
        CornerPos.POS_TL, CornerPos.POS_TR -> maxOf(boardTop - screenW * 0.185f - 25.dp, 54.dp)
        CornerPos.POS_BL, CornerPos.POS_BR -> boardTop + screenW + screenW * 0.18f - 25.dp
    }
}

private data class PosSpec(val baseX: Float, val baseY: Float, val translateX: Float, val translateY: Float, val alignEnd: Boolean)

@Composable
private fun SettingsOption(icon: String, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(model = icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    }
}

// .game-info-box: width:66px — profile pic (44dp circle) + name label. Naam/DP ab
// server se aaye asal profile se aate hain (BackendClient ke "matched"/"opponentProfile"
// se) — avatarUrl null ho to DEFAULT_AVATAR_IMG fallback hoti hai.
@Composable
private fun PlayerProfileBox(
    name: String,
    avatarUrl: String?,
    color: LudoColor,
    rank: Int?,
    showTimerRing: Boolean,
    timerSeconds: Int,
    timerKey: Int,
    hasGoldenDice: Boolean = false,
    micOn: Boolean = true,
    mutedByMe: Boolean = false,
    onMicClick: (() -> Unit)? = null,
    speaking: Boolean = false,
    onChatClick: (() -> Unit)? = null,
    chatBubble: String? = null,
    bubbleShift: Dp = 0.dp,
    bubbleUp: Boolean = false,
    showMic: Boolean = true,
    micKey: String = "",
    nameKey: String = "",
    chatKey: String = "",
    alignEnd: Boolean = false,
    onAvatarClick: (() -> Unit)? = null,
    frameId: String = "",
    royal: Int = 0,
    vip: String = ""
) {
    Column(
        modifier = Modifier.width(66.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (chatBubble != null && bubbleUp) {
            Box(Modifier.width(66.dp).height(0.dp), contentAlignment = if (alignEnd) Alignment.BottomEnd else Alignment.BottomStart) {
                GameChatBubble(chatBubble, color, up = true, alignEnd = alignEnd)
            }
        }
        Box {
            // 12-second countdown ring — bekend ke "turnTimer" event se shuru hoti
            // hai; ring poori tarah khaali (0%) hone tak progress karti hai, taake
            // player ko saaf pata chale ke kitna waqt bacha hai roll/move karne ke
            // liye. timerKey badalte hi (naya turn/naya timer) animation fresh se
            // shuru ho jati hai (key() wrapper isi ke liye hai).
            if (showTimerRing) {
                key(timerKey) {
                    val progress = remember { Animatable(1f) }
                    LaunchedEffect(timerKey) {
                        progress.snapTo(1f)
                        progress.animateTo(0f, animationSpec = tween(timerSeconds * 1000, easing = LinearEasing))
                    }
                    Canvas(modifier = Modifier.size(50.dp)) {
                        val stroke = 3.dp.toPx()
                        drawArc(
                            color = Color(0xFF2ECC40),
                            startAngle = -90f,
                            sweepAngle = 360f * progress.value,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
            AsyncImage(
                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(avatarUrl ?: DEFAULT_AVATAR_IMG)
                    .crossfade(250)
                    .build(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .then(if (speaking && GameTuning.speakFx) Modifier.speakingRipple() else Modifier)
                    .clip(CircleShape)
                    .border(if (speaking) 3.dp else 2.dp, if (speaking) Color(0xFF2ECC40) else Color.White, CircleShape)
                    .background(ludoColorOf(color))
                    .then(if (onAvatarClick != null) Modifier.clickable { onAvatarClick() } else Modifier)
            )
            // Laga hua profile frame (server se) — DP ke upar; tap DP wale hisse par hi chalta hai
            if (frameId.isNotBlank()) {
                com.voiceludo.app.ui.voiceparty.FrameOverlay(frameId, 44.dp, Modifier.align(Alignment.Center))
                if (onAvatarClick != null) {
                    Box(
                        Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape)
                            .clickable { onAvatarClick() }
                    )
                }
            }
            // VIP (Knight/Baron) aur Royal badge — har player ke DP ke bilkul UPAR-CENTRE mein
            // (apna bhi, opponent ka bhi). Pehle TopStart + x=-14dp tha: 56dp chaudi row (VIP 20 +
            // gap 12 + Royal 24) DP se 14dp left khisak jati thi, is liye left-side wale
            // players (TL/BL, jinki column screen ke left kinare par hoti hai) ki VIP tag
            // screen se bahar kat jati thi aur Royal bhi centre se hata hua lagta tha.
            // Ab TopCenter hai — row DP ke centre par rehti hai aur 66dp column ke andar
            // (har taraf ~5dp jagah) fit hoti hai, left ho ya right player.
            // Size room wale jaisa (VIP 20dp, Royal 24dp) aur DP se 21dp upar taake
            // DP ka chehra na dhake.
            // VIP / Royal ab DP ke upar nahi — naam ke AAGE (naam wali line mein, neeche dekho)
            // Bolte waqt awaaz ke signal ki bars avatar ke side par (deewar ki taraf nahi, board ki taraf)
            if (speaking && GameTuning.speakFx) {
                SpeakingBars(
                    Modifier.align(if (alignEnd) Alignment.CenterStart else Alignment.CenterEnd)
                        .offset(x = if (alignEnd) (-13).dp else 13.dp)
                )
            }
            if (rank != null) {
                AsyncImage(
                    model = RANK_BADGE_IMG[rank],
                    contentDescription = "rank $rank",
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-6).dp)
                )
            }
            // Is player ne is match mein Golden Dice uthaya hai — chhota badge
            // ID/profile ke gird, taake sabko pata chale kisne "golden dice"
            // liya hai. Udaan wali animation khatam hone ke theek baad yeh
            // yahan namudar hota hai aur poori match ke dauran laga rehta hai.
            if (hasGoldenDice) {
                AsyncImage(
                    model = MAGIC_DICE_ICON,
                    contentDescription = "golden dice",
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomStart)
                        .offset(x = (-2).dp, y = 2.dp)
                        .clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .padding(1.dp)
                )
            }
        }
        // Naam: stylish / unicode naam bhi poora nazar aaye (…) se na kate. Chhota naam pehle jaisi 66dp
        // patti mein; lamba ho to patti deewar se door (andar ki taraf) 100dp tak badhti hai, phir bhi
        // jagah kam ho to font apne aap chhota ho jata hai. Patti hamesha screen ke andar rehti hai.
        Box(
            modifier = Modifier
                .then(if (nameKey.isNotEmpty()) Modifier.cfgElement(nameKey) else Modifier)
                // Naam thora NEECHE (pehle 5dp): bagal wale dice ke dabbe mein ghusta tha
                .padding(top = 12.dp)
                .width(66.dp)
                // Naam ki patti par tap karne se bhi player card khule (pehle sirf chhoti 44dp DP par khulta tha)
                .then(if (onAvatarClick != null) Modifier.clickable { onAvatarClick() } else Modifier),
            contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            // Naam ki patti chhoti aur sada: text jitni hi chaudi (min nahi), zyada se zyada nameMaxDp (panel se),
            // lamba naam ho to patti badi nahi hoti balke font apne aap chhota ho jata hai.
            // Naam ke AAGE VIP (Knight/Baron) aur Royal crown — chhote, naam ke saath ek hi line mein
            Row(
                modifier = Modifier
                    .wrapContentWidth(if (alignEnd) Alignment.End else Alignment.Start, unbounded = true)
                    .keepInsideRoot(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tarteeb (user): pehle NAAM (left), phir VIP / Royal (right)
                FitNameText(
                    text = com.voiceludo.app.ui.common.gameShortName(name),
                    color = Color.White,
                    baseSp = GameTuning.nameSp.toFloat(),
                    minSp = 5f,
                    modifier = Modifier
                        .widthIn(max = GameTuning.nameMaxDp.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
                if (royal in 1..5 || vip.isNotEmpty()) {
                    Spacer(Modifier.width(2.dp))
                    com.voiceludo.app.ui.voiceparty.DpBadgeRow(
                        royal = royal, vip = vip, vipSize = 18.dp, royalSize = 20.dp, gap = 1.dp
                    )
                }
            }
        }
        // Chat aur mic icons ab DP par nahi, naam ke NEECHE ek line mein (pehle se bade). Chat sirf apni profile par.
        if (showMic || onChatClick != null) {
            Row(
                modifier = Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onChatClick != null) {
                    Box(
                        modifier = Modifier
                            .then(if (chatKey.isNotEmpty()) Modifier.cfgElement(chatKey) else Modifier)
                            .size(32.dp)
                            .clickable(enabled = chatKey.isEmpty() || AppConfigStore.element(chatKey).visible) { onChatClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        val chatImg = GameTuning.chatImage()
                        if (chatImg.isNotBlank()) {
                            RemoteArt(chatImg, Modifier.size(28.dp), ContentScale.Fit)
                        } else {
                            Image(
                                painter = painterResource(R.drawable.ic_voice_chat),
                                contentDescription = "chat",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
                if (showMic) {
                    // Mic icon (on/off) — Apni par tap karne se on/off.
                    Box(
                        modifier = Modifier
                            .then(if (micKey.isNotEmpty()) Modifier.cfgElement(micKey) else Modifier)
                            .size(32.dp)
                            .then(
                                if (onMicClick != null) Modifier.clickable(
                                    enabled = micKey.isEmpty() || AppConfigStore.element(micKey).visible
                                ) { onMicClick() } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (mutedByMe) {
                            // Maine is player ko mute kiya hai — Yalla wala "mute other" icon
                            Image(
                                painter = painterResource(R.drawable.yalla_mute_other),
                                contentDescription = "muted by me",
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            // Panel (Game tab) se mic ki apni image lagi ho to wohi, warna app ki
                            val micImg = GameTuning.micImage(micOn)
                            if (micImg.isNotBlank()) {
                                RemoteArt(micImg, Modifier.size(28.dp), ContentScale.Fit)
                            } else {
                                Image(
                                    painter = painterResource(if (micOn) R.drawable.ic_voice_mic_on else R.drawable.ic_voice_mic_off),
                                    contentDescription = if (micOn) "mic on" else "mic off",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        // Chat bubble — reference game jaisa BADA aur saaf: kreem rang, player ke rang ka mota kinara, bara bold text.
        // Upar wale players ka neeche (board par), neeche walon ka UPAR (board par) — taake bhejne wale ko bhi aur
        // doosron ko bhi saaf nazar aaye (pehle chhota 12sp tha, neeche wala buttons ke peeche chhup jata tha).
        // Zero-height box: layout nahi hilta. Screen ki deewar se bahar nahi jata (keepInsideRoot).
        if (chatBubble != null && !bubbleUp) {
            Box(Modifier.width(66.dp).height(0.dp), contentAlignment = if (alignEnd) Alignment.TopEnd else Alignment.TopStart) {
                GameChatBubble(chatBubble, color, up = false, alignEnd = alignEnd)
            }
        }
    }
}

@Composable
private fun GameChatBubble(text: String, color: LudoColor, up: Boolean, alignEnd: Boolean) {
    val edge = ludoColorOf(color)
    val tailX = 26.dp
    Column(
        modifier = Modifier
            .wrapContentSize(
                if (up) (if (alignEnd) Alignment.BottomEnd else Alignment.BottomStart)
                else (if (alignEnd) Alignment.TopEnd else Alignment.TopStart),
                unbounded = true
            )
            .offset(y = if (up) (-6).dp else 6.dp)
            .keepInsideRoot(6.dp),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        val tail = @Composable {
            Canvas(Modifier.padding(start = if (alignEnd) 0.dp else tailX, end = if (alignEnd) tailX else 0.dp).size(16.dp, 9.dp)) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    if (up) { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height) }
                    else { moveTo(0f, size.height); lineTo(size.width, size.height); lineTo(size.width / 2f, 0f) }
                    close()
                }
                drawPath(p, edge)
            }
        }
        if (!up) tail()
        Box(
            Modifier
                .widthIn(min = 64.dp, max = 190.dp)
                .shadow(4.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFFBEA), Color(0xFFFFEFC2))))
                .border(3.dp, edge, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text,
                color = Color(0xFF3A2A10),
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Black,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (up) tail()
    }
}

// Current-turn indicator — dice-box ke bilkul oopar ek green arrow (neeche ki taraf ishara karta hua).
// Arrow ki GIF (assets/img/turn-arrow.gif) khud upar-neeche hilti hai; panel (Game tab > "Turn ka arrow")
// se uska size, dice se faasla, extra upar-neeche harkat aur image badli ja sakti hai. Har corner ka arrow
// alag se panel (Screens > Game board) mein hilaya bhi ja sakta hai.
// BoxScope receiver zaroori hai kyunke Modifier.align() sirf Box ke andar hi milta hai.
@Composable
private fun BoxScope.TurnArrow() {
    if (!GameTuning.turnArrowVisible()) return
    val infiniteTransition = rememberInfiniteTransition(label = "turnArrow")
    val bounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(GameTuning.turnArrowBobMs), RepeatMode.Reverse),
        label = "turnArrowBounce"
    )
    val w = GameTuning.turnArrowSizeDp.dp
    val h = w * (130f / 80f)   // GIF 80x130 hai
    // GIF ke andar arrow ki nok neeche ~68% par hoti hai, isliye utna hi upar utha ke nok ko dice ke kinare par rakhte hain
    RemoteArt(
        GameTuning.turnArrowImage(),
        Modifier
            .align(Alignment.TopCenter)
            .offset(y = -(h * 0.68f) - GameTuning.turnArrowGapDp.dp - GameTuning.turnArrowBobDp.dp * bounce)
            .size(w, h),
        ContentScale.Fit,
        "turn arrow"
    )
}

// .game-dice-box: 50x50. Dice ka size, kone, background (rang / image), ghoomne ka zoom, speed aur
// face/roll images ab sab admin panel (Game tab) se aate hain — yeh ek hi composable chaaron
// players ke dice ke liye chalta hai, isliye panel mein ek dice badlo to sab ke badal jate hain.
@Composable
private fun PlayerDiceBox(diceValue: Int, rolling: Boolean, isClickable: Boolean, enabled: Boolean, golden: Boolean = false, resultSeq: Int = 0, skin: String = "", pointLeft: Boolean = true, onClick: () -> Unit) {
    val radius = GameTuning.diceRadiusDp.dp
    val shape = RoundedCornerShape(radius)
    val bgImg = GameTuning.diceBgImage()
    val showBg = GameTuning.diceBgVisible()
    // Rolling ka size aur number aane (result) ka size/animation alag alag — panel Game tab se
    val diceDensity = LocalDensity.current.density
    val extra = remember { Animatable(1f) }
    val rot = remember { Animatable(0f) }
    var wasRolling by remember { mutableStateOf(false) }
    // Lava Dice: 6 aate hi "phatne" wali animation (lava_six.webp) — us dauran asli face chhupa rehta hai
    var sixFx by remember { mutableStateOf(false) }
    // Sirf NAYA nateeja aane par (server ka dice event, resultSeq badla) — dobara roll mana hone par purane 6 par dobara nahi
    val firstSeq = remember { resultSeq }
    LaunchedEffect(resultSeq) {
        if (resultSeq != firstSeq && diceValue == 6 && GameTuning.lavaAnim) {
            sixFx = true
            kotlinx.coroutines.delay(GameTuning.LAVA_SIX_MS)
            sixFx = false
        }
    }
    LaunchedEffect(rolling) { if (rolling) sixFx = false }
    // Dice skin (Pyramid, Ice, Lion ...): ghoomte waqt skin ki .svga thori si, 6 par us ki poori 6 wali animation ek dafa
    val pyramid = DiceSkins.isSkin(skin)
    val pyCtx = LocalContext.current
    LaunchedEffect(skin) { if (pyramid) com.voiceludo.app.ui.voiceparty.SvgaMem.load(pyCtx, DiceSkins.fx(skin)) {} } // pehle se tayyar
    var pySix by remember { mutableStateOf(false) }
    LaunchedEffect(resultSeq) {
        if (pyramid && resultSeq != firstSeq && diceValue == 6) pySix = true
    }
    LaunchedEffect(rolling, diceValue) { if (rolling || diceValue != 6) pySix = false }
    // Hifazat: SVGA load na ho / onFinished na aaye to bhi 3 sec baad dice wapas dabbe mein 6 dikhaye
    LaunchedEffect(pySix) { if (pySix) { kotlinx.coroutines.delay(3000); pySix = false } }
    // Asli phenkna: ghoomte waqt dice box ke andar uchhalta hai (upar-neeche, halka jhukaav), neeche saya chhota-bada.
    // Rukte hi zameen par aa kar halka sa dabta (squash) hai.
    val throwY = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(rolling) {
        if (rolling && GameTuning.lavaDice) {
            var up = 11f
            while (true) {
                val dir = if (kotlin.random.Random.nextBoolean()) 1f else -1f
                kotlinx.coroutines.coroutineScope {
                    launch { tilt.animateTo(dir * (6f + kotlin.random.Random.nextFloat() * 8f), tween(150)) }
                    launch { throwY.animateTo(-up, tween(150, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                }
                throwY.animateTo(0f, tween(130, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                up = (up * 0.8f).coerceAtLeast(6f)
            }
        } else {
            val wasThrown = tilt.value != 0f || throwY.value != 0f
            kotlinx.coroutines.coroutineScope {
                launch { tilt.animateTo(0f, tween(120)) }
                launch { throwY.animateTo(0f, tween(90)) }
            }
            if (wasThrown && GameTuning.lavaDice && GameTuning.diceResultAnim == "none") {
                extra.snapTo(0.9f)
                extra.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
            }
        }
    }
    LaunchedEffect(rolling) {
        if (wasRolling && !rolling) {
            val ms = GameTuning.diceResultMs
            when (GameTuning.diceResultAnim) {
                "pop" -> { extra.snapTo(1.4f); extra.animateTo(1f, tween(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                "bounce" -> { extra.snapTo(0.5f); extra.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 300f)) }
                "shake" -> {
                    repeat(3) { rot.animateTo(14f, tween(maxOf(ms / 8, 16))); rot.animateTo(-14f, tween(maxOf(ms / 8, 16))) }
                    rot.animateTo(0f, tween(maxOf(ms / 8, 16)))
                }
            }
        }
        wasRolling = rolling
    }
    // DABBA: dice hamesha apne dabbe ke andar — ghoomte waqt bhi, number aate waqt bhi kabhi bada ho kar bahar nahi
    // nikalta (pehle rolling par 150% zoom hota tha). Panel ki zoom ab sirf chhota kar sakti hai, 100% se bada nahi.
    val zoom = ((if (rolling) GameTuning.diceRollZoomPct / 100f else GameTuning.diceResultZoomPct / 100f).coerceAtMost(1f) *
        extra.value).coerceAtMost(1f)
    Box(
        modifier = Modifier
            .size(50.dp)
            .then(if (isClickable) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (showBg && bgImg.isNotBlank()) {
            RemoteArt(bgImg, Modifier.fillMaxSize().clip(shape), ContentScale.FillBounds)
        } else {
            DiceTray(shape, highlight = enabled, pointLeft = pointLeft)
        }
        // 6 ki animation chal rahi hai (dabbe ke bahar) — tab dabbe wala chehra chhupa
        val pyFx = pyramid && pySix && !rolling
        // Dabbe ke andar ki jagah (kinare se 4dp andar) — dice isi mein ghoomta / rukta hai, bahar kat jata hai
        Box(Modifier.padding(4.dp).fillMaxSize().clip(RoundedCornerShape(maxOf(GameTuning.diceRadiusDp - 3, 2).dp)), contentAlignment = Alignment.Center) {
        val face = if (rolling) GameTuning.diceRollImage(DICE_ROLL_GIF)
                   else if (pyramid) DiceSkins.face(skin, diceValue)
                   else GameTuning.diceFace(diceValue, DICE_FACE_IMG[diceValue] ?: "")
        // Saya (sirf Lava Dice): dice jitna upar, saya utna chhota/halka
        if (GameTuning.lavaDice) {
            Canvas(Modifier.fillMaxSize()) {
                val h = (-throwY.value / 11f).coerceIn(0f, 1f)
                val w = size.width * 0.62f * zoom * (1f - 0.3f * h)
                val sh = w * 0.22f
                val cy = size.height * (0.5f + 0.40f * zoom)
                drawOval(
                    Color.Black.copy(alpha = 0.32f * (1f - 0.5f * h)),
                    topLeft = Offset(size.width / 2f - w / 2f, cy - sh / 2f),
                    size = androidx.compose.ui.geometry.Size(w, sh)
                )
            }
        }
        val imgMod = Modifier
            .fillMaxSize()
            .graphicsLayer(scaleX = zoom, scaleY = zoom, rotationZ = rot.value + tilt.value, translationY = throwY.value * diceDensity)
            // Golden Dice ka 6: dice yellow se bhara dikhta hai (safed -> peela, kale nuqte wahi rehte hain)
            .then(
                if (golden && !rolling && !GameTuning.lavaDice && !pyramid) Modifier
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Color(0xFFFFC400), blendMode = androidx.compose.ui.graphics.BlendMode.Modulate)
                    }
                else Modifier
            )
        val faceMod = if (sixFx || pyFx) imgMod.graphicsLayer { alpha = 0f } else imgMod
        if (pyramid && rolling) {
            // Ghoom raha hai = SVGA frame 0-3 baar baar — dabbe ke andar hi (kinare par kat jata hai, bahar nahi)
            SkinDiceFx(
                skinId = skin,
                six = false,
                modifier = Modifier.graphicsLayer(rotationZ = rot.value),
                boxDp = 42f
            )
        } else if (face.startsWith("file:///android_asset")) {
            AsyncImage(model = face, contentDescription = "dice", contentScale = ContentScale.Fit, modifier = faceMod)
        } else {
            RemoteArt(face, faceMod, ContentScale.Fit, "dice")
        }
        }
        if (pyFx) {
            // 6 ki talwaarein wali animation EK DAFA chalti hai, khatam hote hi dice wapas dabbe ke andar 6 par
            // (pehle aakhri bara frame agle roll tak ruka rehta tha — dice dabbe se bada dikhta tha).
            SkinDiceFx(skinId = skin, six = true, boxDp = 42f, onDone = { pySix = false })
        }
        if (sixFx) {
            // 6 ki animation dice se dugni jagah mein (lava, chingariyan, aag ka chhalla box se bahar tak) — ek baar chalti hai
            val ctx = LocalContext.current
            val req = remember {
                coil.request.ImageRequest.Builder(ctx).data(GameTuning.LAVA_SIX)
                    .repeatCount(0)
                    .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                    .build()
            }
            AsyncImage(
                model = req, contentDescription = "six", contentScale = ContentScale.Fit,
                modifier = Modifier.wrapContentSize(unbounded = true).requiredSize(100.dp)
                    .graphicsLayer(scaleX = zoom, scaleY = zoom)
            )
        }
    }
}


// Dice ka dabba — reference game jaisa: halka safed sheesha (peeche ka background jhalakta hai), aur DP ki taraf ek
// chhota teer (◀ / ▶). Apni bari (tap ho sakta ho) par kinara halka chamakta hai.
@Composable
private fun DiceTray(shape: androidx.compose.ui.graphics.Shape, highlight: Boolean, pointLeft: Boolean) {
    val glow = if (highlight) {
        val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "tray")
        tr.animateFloat(
            0.45f, 0.95f,
            androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "g"
        )
    } else null
    val fill = Color.White.copy(alpha = 0.26f)
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                // DP ki taraf teer (dabbe ke bahar, beech mein)
                val w = 8.dp.toPx(); val h = 14.dp.toPx(); val cy = size.height / 2f
                val p = androidx.compose.ui.graphics.Path().apply {
                    if (pointLeft) { moveTo(0f, cy - h / 2f); lineTo(-w, cy); lineTo(0f, cy + h / 2f) }
                    else { moveTo(size.width, cy - h / 2f); lineTo(size.width + w, cy); lineTo(size.width, cy + h / 2f) }
                    close()
                }
                drawPath(p, fill)
            }
            .clip(shape)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.20f))
                )
            )
            .drawWithContent {
                drawContent()
                val r = androidx.compose.ui.geometry.CornerRadius(size.minDimension * 0.2f)
                val a = glow?.value ?: 0.18f
                val sw = (if (glow != null) 2.dp else 1.dp).toPx()
                drawRoundRect(
                    Color.White.copy(alpha = a),
                    topLeft = Offset(sw / 2, sw / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(sw)
                )
            }
    )
}

// Jis player ki bari hai uske ab tak jama hue dice numbers, dice ki tasveer ke taur par (profile ke neeche).
// Sab players ko nazar aate hain. Line by line lagte hain (ek line mein panel ke "t_saved_per_row" dice, phir
// agli line) aur hamesha screen ke andar rehte hain — left wale players ke liye profile ke left kinare se
// shuru, right wale ke liye right kinare par khatam — taake kabhi screen se bahar ja kar chhup na jayein.
// Jagah/size panel (Screens > Game board > "Jama hue dice") + Game tab ("Jama hue dice") se.
@Composable
private fun SavedRollsRow(state: LudoGameState, color: LudoColor, alignEnd: Boolean, modifier: Modifier) {
    if (state.gameOver.value || color != state.currentColor || state.savedRolls.isEmpty()) return
    val skin = DiceSkins.effective(state.profiles[color]?.dice)
    val perRow = GameTuning.savedPerRow
    val shape = RoundedCornerShape(10.dp)
    // 0-height box profile ke bilkul neeche (bottom) par — andar ka content neeche ki taraf badhta jata hai
    Box(modifier = modifier.width(66.dp).height(0.dp)) {
        Column(
            modifier = Modifier
                .wrapContentSize(if (alignEnd) Alignment.TopEnd else Alignment.TopStart, unbounded = true)
                .offset(y = 4.dp)
                // Deewar (screen ka kinara) se kabhi bahar na jaye: left wale players ke dice left kinare se
                // andar, right wale ke right kinare se andar; zyada dice hon to andar ki taraf aage barhte hain.
                .keepInsideRoot(2.dp)
                .then(
                    if (GameTuning.savedBgOn) Modifier
                        .background(Color(0x59000000), shape)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                    else Modifier
                ),
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val all = state.savedRolls.toList()
            all.chunked(perRow).forEachIndexed { rowIdx, rowVals ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    rowVals.forEachIndexed { k, v ->
                        key(rowIdx * perRow + k, v) { SavedDie(v, skin) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedDie(value: Int, skin: String = "") {
    val s = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { s.animateTo(1f, tween(180)) }
    AsyncImage(
        model = if (DiceSkins.isSkin(skin)) DiceSkins.face(skin, value) else GameTuning.diceFace(value, DICE_FACE_IMG[value] ?: ""),
        contentDescription = "saved $value",
        modifier = Modifier
            .size(GameTuning.savedSizeDp.dp)
            .graphicsLayer { scaleX = s.value; scaleY = s.value }
    )
}

// ---- Bolte waqt (speaking) design ----
// Avatar ke gird hari ripple rings phailti hain (jaise awaaz ka signal), saath mein side par 3 bars uchhalti hain.
@Composable
private fun Modifier.speakingRipple(): Modifier {
    val t = rememberInfiniteTransition(label = "speakRipple")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "speakRippleP"
    )
    return this.drawBehind {
        val base = size.minDimension / 2f
        drawCircle(Color(0xFF2ECC40).copy(alpha = 0.18f), radius = base + 3.dp.toPx())
        for (ph in listOf(0f, 0.5f)) {
            val f = (p + ph) % 1f
            drawCircle(
                Color(0xFF2ECC40).copy(alpha = (1f - f) * 0.8f),
                radius = base + 2.dp.toPx() + f * 8.dp.toPx(),
                style = Stroke(2.dp.toPx())
            )
        }
    }
}

@Composable
private fun SpeakingBars(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "speakBars")
    val a by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse), label = "bar1")
    val b by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "bar2")
    val c by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(300, easing = LinearEasing), RepeatMode.Reverse), label = "bar3")
    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (v in listOf(a, b, c)) {
            Box(
                Modifier.width(3.dp).height((4f + 14f * v).dp)
                    .background(Color(0xFF2ECC40), RoundedCornerShape(2.dp))
            )
        }
    }
}

// ---- Token ghar pahuncha: upar se sunehri patti utarti hai (chingariyan), ~1.7 sec baad oopar ja kar gayab ----
@Composable
private fun TokenHomeBanner(tick: Int, color: LudoColor?, who: String) {
    if (tick == 0 || color == null) return
    val prog = remember { Animatable(0f) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        show = true
        prog.snapTo(0f)
        prog.animateTo(1f, tween(1700, easing = LinearEasing))
        show = false
    }
    if (!show) return
    val p = prog.value
    val inP = (p / 0.14f).coerceIn(0f, 1f)
    val outP = ((p - 0.82f) / 0.18f).coerceIn(0f, 1f)
    val scale = when {
        p < 0.14f -> 0.55f + 0.6f * inP
        p < 0.24f -> 1.15f - 0.15f * ((p - 0.14f) / 0.10f)
        else -> 1f
    }
    val tokenCol = ludoColorOf(color)
    Box(Modifier.fillMaxSize().padding(top = 92.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.graphicsLayer {
                scaleX = scale; scaleY = scale
                alpha = inP * (1f - outP)
                translationY = -40.dp.toPx() * outP
            },
            contentAlignment = Alignment.Center
        ) {
            // chingariyan (patti ke peeche se bahar phailti hain)
            Canvas(Modifier.size(300.dp, 130.dp)) {
                val sp = ((p - 0.08f) / 0.55f).coerceIn(0f, 1f)
                if (sp > 0f && sp < 1f) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    for (i in 0 until 16) {
                        val a = (i / 16f) * 2f * Math.PI.toFloat() + 0.2f
                        val r1 = 40.dp.toPx() + sp * 70.dp.toPx()
                        val r2 = r1 + 14.dp.toPx() * (1f - sp)
                        val col = if (i % 2 == 0) Color(0xFFFFE27A) else tokenCol
                        drawLine(
                            col.copy(alpha = 1f - sp),
                            Offset(cx + kotlin.math.cos(a) * r1 * 1.6f, cy + kotlin.math.sin(a) * r1 * 0.75f),
                            Offset(cx + kotlin.math.cos(a) * r2 * 1.6f, cy + kotlin.math.sin(a) * r2 * 0.75f),
                            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
                        )
                    }
                }
            }
            Row(
                Modifier.clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFE08A00))))
                    .border(2.dp, Color(0xFFFFF6D0), RoundedCornerShape(24.dp))
                    .padding(start = 8.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(tokenCol).border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("\uD83C\uDFE0", fontSize = 16.sp) }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("TOKEN HOME!", color = Color(0xFF6A3500), fontSize = 18.sp, fontWeight = FontWeight.Black)
                    if (who.isNotBlank()) Text(who, color = Color(0xFF8A5200), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
