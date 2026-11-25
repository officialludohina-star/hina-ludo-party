package com.voiceludo.app.ui.ludo
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.voiceludo.app.audio.SoundManager
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.ConfigScreenElements
import coil.compose.SubcomposeAsyncImage
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.ServerMessage

// User ne diya hua torn-paper/ribbon style blue banner — player naam tag ke
// peeche background ke taur par (game start hote hi dikhta hai).
private const val PLAYER_NAME_BANNER = "https://i.postimg.cc/T3C5ckRd/file-000000000da882088a81c4962bde4afa.png"

// Asal HTML ke #ludoMatchingScreen jaisa hi — bet confirm hone ke baad "opponents
// dhoonda ja raha hai" wala screen. Ab yeh REAL bekend se real matchmaking karta
// hai — koi fixed 2.5-second fake delay ya fake bot player nahi. Jab tak bekend
// se dusra REAL player (usi bet/mode/players par) na mile, yahin "waiting" dikhata
// rehta hai; "matched" message aane par hi asal game screen khulta hai.
// Close (X) ki wohi purani tasveer jo Player Card mein lagti hai (server ka /admin/img/close.webp, APK mein bundled bhi hai).
private val DEFAULT_CLOSE_ICON get() = "$HTTP_BASE/admin/img/close.webp"

@Composable
fun LudoMatchingScreen(
    navController: NavController,
    mode: String,
    players: Int,
    magic: Boolean,
    betIndex: Int,
    // Team mode: queue mein server pehle hi dal chuka hai (team.go) — yahan "join" nahi bhejte
    team: Boolean = false
) {
    val betList = betOptions(players)
    val bet = betList.getOrElse(betIndex) { betList.first() }
    // 2 Player = "matching", 4 Player = "matching4" (panel mein alag edit hoti hain)
    val scrId = if (players == 4) "matching4" else "matching"
    val bgId = com.voiceludo.app.ui.common.matchingBgId(players)
    // Panel ke icons: 4 Player par agar chheda nahi (default) to 2 Player wali setting chalti hai
    val qk: (String) -> String = { name ->
        if (players == 4) {
            val e4 = com.voiceludo.app.net.AppConfigStore.element("q4$name")
            val untouched = e4.visible && e4.x == 0 && e4.y == 0 && e4.size == 100 && e4.animation == "none" && e4.image.isBlank()
            if (untouched) "q2$name" else "q4$name"
        } else "q2$name"
    }
    val totalPool = bet * players
    // Match mil jaane par turant navigate nahi karte — pehle 2 second ke liye
    // sabke asal naam/DP dikhate hain (neeche slots mein), phir game screen
    // khulti hai. Jab tak yeh null hai, opponent slots loading-spinner dikhate hain.
    var matchedMsg by remember { mutableStateOf<ServerMessage.Matched?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    // Server batata hai queue mein is key (mode + bet + players + magic) par abhi kitne log hain ("2/4 players ...")
    var foundCount by remember { mutableStateOf(1) }
    // Queue mein baithe baaki players (naam + DP) — match se pehle bhi slots mein dikhte hain
    var waiters by remember { mutableStateOf<List<com.voiceludo.app.net.Profile>>(emptyList()) }
    // Agar matchmaking ke doraan hi bekend se connection toot jaye (net drop)
    // to yeh true ho jata hai — NO_CONNECTION_ICON dikhane ke liye. Server khud
    // reconnect hote hi (BackendClient.reconnect()) join wapis nahi bhejta —
    // isliye connection wapis aate hi hum khud dobara "join" bhej dete hain
    // taake queue mein wapis shamil ho jayen.
    var connectionLost by remember { mutableStateOf(false) }

    // Lobby (matching/waiting) screen mein aate hi background music shuru,
    // yahan se nikalte hi (match mil jaye ya user wapis chala jaye) band.
    val context = LocalContext.current
    DisposableEffect(Unit) {
        SoundManager.startLobbyMusic(context)
        onDispose { SoundManager.stopLobbyMusic() }
    }

    // Phone ka back (button / gesture) bhi X jaisa: matchmaking queue se nikalo. Pehle yahan sirf screen band hoti thi
    // aur player server ki queue mein "bhoot" bana reh jata tha (4 player table mein jagah ghera + match par bet kat jati thi).
    // Match mil chuka ho (matchedMsg) to back ignore: game screen 2 sec mein khul rahi hai.
    BackHandler(enabled = matchedMsg == null) {
        if (team) {
            val single = TeamStore.lobby?.single != false
            BackendClient.teamUnqueue()
            if (single) { TeamStore.reset(); navController.safePop() }
        } else {
            BackendClient.leaveRoom()
            navController.safePop()
        }
    }

    LaunchedEffect(connectionLost) {
        if (connectionLost) {
            while (connectionLost) {
                BackendClient.reconnect()
                kotlinx.coroutines.delay(4000)
            }
        }
    }

    // Match milte hi (matchedMsg set hote hi) 2 second ruk kar phir game screen
    // par navigate karte hain — is dauran user sab players ke asal naam/DP
    // dekh sakta hai.
    LaunchedEffect(matchedMsg) {
        val m = matchedMsg ?: return@LaunchedEffect
        kotlinx.coroutines.delay(2000)
        navController.safeNavigate("ludo_game/$mode/$players/$magic/$betIndex") {
            popUpTo(if (team) "team_matching/$mode/$magic/$betIndex" else "ludo_matching/$mode/$players/$magic/$betIndex") { inclusive = true }
        }
    }

    DisposableEffect(mode, players, magic, betIndex) {
        val listener: (ServerMessage) -> Unit = { msg ->
            when (msg) {
                is ServerMessage.Waiting -> {
                    // Sirf ginti ("2/4") dikhate hain; poora raw message nahi.
                    Regex("(\\d+)/(\\d+)").find(msg.message)?.let { foundCount = it.groupValues[1].toIntOrNull() ?: foundCount }
                    waiters = msg.waiters
                }
                is ServerMessage.Matched -> {
                    matchedMsg = msg
                }
                is ServerMessage.Err -> {
                    errorText = msg.message
                }
                // Team mode: partner ne team chhodi / search band hui — wapis lobby (ya band to wapis)
                is ServerMessage.TeamState -> {
                    if (team && !msg.queued && !msg.single) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            navController.safeNavigate("team_lobby") {
                                popUpTo("team_matching/$mode/$magic/$betIndex") { inclusive = true }
                            }
                        }
                    }
                }
                is ServerMessage.TeamClosed -> { if (team) android.os.Handler(android.os.Looper.getMainLooper()).post { navController.safePop() } }
                is ServerMessage.ConnectionClosed -> {
                    connectionLost = true
                }
                is ServerMessage.ConnectionOpened -> {
                    if (connectionLost) {
                        // net wapis aa gaya — matchmaking queue mein dobara shamil ho jate hain
                        connectionLost = false
                        if (team) android.os.Handler(android.os.Looper.getMainLooper()).post { navController.safePop() } else BackendClient.join(mode, bet, players, magic)
                    }
                }
                else -> {}
            }
        }
        BackendClient.addListener(listener)
        if (!team) BackendClient.join(mode, bet, players, magic)
        onDispose { BackendClient.removeListener(listener) }
    }

    // Close (X): panel ki image ho to wohi (is screen ki, phir m2Close / m4Close, phir mode-select ka back item),
    // warna default close.webp (wohi jo Player Card mein lagti hai). Default dikhe to content thora neeche kar dete hain
    // taake X "Entry Coins" bar ke upar na aaye.
    val closeKey = qk("Close")
    val eClose = com.voiceludo.app.net.AppConfigStore.element(closeKey)
    // Admin panel wala close icon (jo Mode select / baaki game screens mein lagta hai) — yahan bhi wohi.
    // Is screen ki apni image na ho to m2Close / m4Close, phir mode-select screen ke back-item ki image.
    val adminCloseUrl = eClose.image
        .ifBlank { com.voiceludo.app.net.AppConfigStore.element("m2Close").image }
        .ifBlank { com.voiceludo.app.net.AppConfigStore.element("m4Close").image }
        .ifBlank {
            listOf("modeSelect", "modeSelect4").firstNotNullOfOrNull { id ->
                com.voiceludo.app.net.AppConfigStore.screen(id)?.elements
                    ?.firstOrNull { it.visible && it.action == "back" && it.src.isNotBlank() }?.src
            } ?: ""
        }
    val useDefaultClose = adminCloseUrl.isBlank() && !com.voiceludo.app.ui.common.screenHasBackItem(scrId)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0a1a2a))) {
        AsyncImage(
            model = MODE_SCREEN_BG_IMG,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Admin panel ("Game start screen") ka background — panel mein na bana ho to kuch nahi
        // (panel background hata diya — sirf app ka apna background)
        // Layers: "back" aur "front" players ki DP ke NEECHE rehte hain (DP hamesha upar dikhti hai);
        // sirf "top" (panel: "Sab se upar") DP ke bhi upar aata hai.
        ConfigScreenElements(scrId, navController, "back")
        ConfigScreenElements(scrId, navController, "front")
        // "top" bhi ab DP ke NEECHE hi rehta hai — gift/shield/frame kuch bhi lagao, players ki DP aur naam hamesha sab se aage dikhte hain.
        ConfigScreenElements(scrId, navController, "top")

        Column(
            modifier = Modifier.fillMaxSize().padding(top = if (useDefaultClose) 62.dp else 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Upar ab koi animated gif nahi chalti — searching-animation seedha
            // "Player" (opponent) slot ke andar dikhti hai (neeche MatchPlayerSlot
            // mein, ek chhota rotating ring), taake ek hi cheez do jagah repeat na
            // ho aur koi hosted gif load/lag na kare. Sirf connection-drop ek
            // alag/zaroori state hai isliye usay yahan top par dikhate hain.
            if (connectionLost) {
                Text(
                    "\uD83D\uDCF6",
                    fontSize = 34.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "No connection — trying to reconnect...",
                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(Modifier.height(20.dp))
            }
            Spacer(Modifier.height(10.dp))

            // Entry coins + total pool
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .cfgElement(qk("Bar"))
                    .padding(top = 0.dp, start = 24.dp, end = 24.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.3f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                AsyncImage(model = coinIconUrl(), contentDescription = null, modifier = Modifier.size(40.dp))
                Column {
                    Text("Entry Coins ${formatCoins(bet)}", color = Color(0xFFffd93b), fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text("Total Pool ${formatCoins(totalPool)}", color = Color(0xFFffd93b), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(30.dp))

            // Players — apna slot hamesha khud ki asal profile (naam+DP) dikhata
            // hai; baaki slots jab tak match nahi milta rotating-spinner dikhate
            // hain, match milte hi (matchedMsg) unki bhi asal naam+DP nazar aati
            // hai. (matchedMsg.players ki order mein "main" kahin bhi ho sakta
            // hoon, isliye apna color explicitly nikaal kar baaki sabko
            // "opponents" list banate hain — sirf index se maan lena galat hota.)
            val opponents = matchedMsg?.let { m -> m.players.filter { it != m.color }.mapNotNull(m.profiles::get) } ?: waiters
            if (players == 4) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.cfgElement(qk("Players"))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (i in 0 until 2) {
                            val opp = opponents.getOrNull(i - 1)
                            MatchPlayerSlot(
                                name = if (i == 0) BackendClient.myName.ifBlank { "You" } else (opp?.name ?: "Player"),
                                avatarUrl = if (i == 0) BackendClient.myAvatar else opp?.avatar,
                                isSearching = i != 0 && matchedMsg == null && opp == null
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (i in 2 until 4) {
                            val opp = opponents.getOrNull(i - 1)
                            MatchPlayerSlot(
                                name = opp?.name ?: "Player",
                                avatarUrl = opp?.avatar,
                                isSearching = matchedMsg == null && opp == null
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.cfgElement(qk("Players")).padding(horizontal = 14.dp)
                ) {
                    for (i in 0 until players) {
                        val opp = opponents.getOrNull(i - 1)
                        MatchPlayerSlot(
                            name = if (i == 0) BackendClient.myName.ifBlank { "You" } else (opp?.name ?: "Player"),
                            avatarUrl = if (i == 0) BackendClient.myAvatar else opp?.avatar,
                            isSearching = i != 0 && matchedMsg == null && opp == null
                        )
                        // "VS" sirf dono avatars ke theek beech mein (1v1 look) — waqfa
                        // (gap) horizontalArrangement.spacedBy se pehle hi mil jata hai.
                        if (players == 2 && i == 0) {
                            AsyncImage(model = VS_ICON_IMG, contentDescription = "VS", modifier = Modifier.cfgElement(qk("Vs")).size(40.dp))
                        }
                    }
                }
            }

            errorText?.let { err ->
                Spacer(Modifier.height(30.dp))
                Text(
                    err, color = Color(0xFFff6b6b), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.4f))
                        .padding(12.dp)
                )
            }
        }


        // Close button — matchmaking queue se nikal jao.
        // Dikhne mein pehle jaisa (44x36), par dabane ka area bada (72x64dp) taake tap aasan ho.
        // Panel mein Close "Dikhao" band ho, ya screen par "Peeche jao" (back) wala apna item ho,
        // to yeh asli X nahi dikhta.
        val closeImgUrl = adminCloseUrl.ifBlank { DEFAULT_CLOSE_ICON }
        // Match mil jaye (matchedMsg) to X nahi: game 2 second mein khul rahi hai (phone ka back bhi tab ignore hota hai).
        val hideClose = com.voiceludo.app.ui.common.screenHasBackItem(scrId) || matchedMsg != null
        if (!hideClose) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(if (eClose.visible) Modifier.cfgElement(closeKey) else Modifier)
                    .size(width = 72.dp, height = 64.dp)
                    .clickable {
                        SoundManager.playClick()
                        if (team) {
                            // Premade team ho to lobby wapis aa jati hai (server state bhejta hai), Single ho to seedha bahar
                            val single = TeamStore.lobby?.single != false
                            BackendClient.teamUnqueue()
                            if (single) { TeamStore.reset(); navController.safePop() }
                        } else {
                            BackendClient.leaveRoom()
                            navController.safePop()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(width = 44.dp, height = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.voiceludo.app.ui.common.RemoteArt(closeImgUrl, Modifier.fillMaxSize(), ContentScale.Fit)
                }
            }
        }
    }
}

@Composable
private fun MatchPlayerSlot(name: String, avatarUrl: String?, isSearching: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (isSearching) {
                // Yahi wo gif hai — ab sirf isi "Player" (opponent abhi tak nahi
                // mila) wali jagah chalti hai, screen ke top par nahi. Jaise hi
                // asal player mil jata hai (matchedMsg set hote hi), yeh gif
                // hatt kar uski asal DP nazar aane lagti hai.
                // Pehle postimg ki match.gif thi — ab APK wali match.svga (internet / loading ka intezar nahi)
                com.voiceludo.app.ui.voiceparty.SvgaAssetBadge("svga/match.svga", 76.dp)
            } else {
                AsyncImage(
                    model = avatarUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR_IMG,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // Naam blue banner (torn-ribbon) graphic ke upar dikhta hai, plain
        // solid-color box ki jagah — match milte hi player ke peeche yehi
        // banner nazar aata hai.
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = PLAYER_NAME_BANNER,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.width(96.dp).height(32.dp)
            )
            // Stylish naam poora dikhe — jagah kam ho to font apne aap chhota hota hai (… nahi lagta)
            com.voiceludo.app.ui.common.FitNameText(
                text = name,
                color = Color.White,
                baseSp = 11f,
                minSp = 6.5f,
                modifier = Modifier.width(96.dp).padding(horizontal = 8.dp)
            )
        }
    }
}
