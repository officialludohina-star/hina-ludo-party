package com.voiceludo.app.ui.ludo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

// Team screens ke asset (screenshots se crop kiye gaye — assets/img/team_*.png)
const val TEAM_BTN_SINGLE_IMG = "file:///android_asset/img/team_btn_single.png"
const val TEAM_BTN_CREATE_IMG = "file:///android_asset/img/team_btn_create.png"
const val TEAM_BTN_INVITE_IMG = "file:///android_asset/img/team_btn_invite.png"
const val TEAM_HELP_IMG = "file:///android_asset/img/team_help.png"
const val TEAM_SHARE_IMG = "file:///android_asset/img/team_share.png"
const val TEAM_PLUS_IMG = "file:///android_asset/img/team_plus.png"
const val TEAM_PODIUM_IMG = "file:///android_asset/img/team_podium.png"

// Upar wala hero "tag" — yahan APNA tag/logo ka link ya asset laga do (abhi game ka VS icon hai).
const val TEAM_HERO_IMG = VS_ICON_IMG

// ============================================================================
// Team mode — mode select screen (Home > Team card). Classic/Arrow/Quick/Master, Magic, coins (+/-),
// Single (akela, auto team) aur Create (team lobby + friend invite), neeche team code se Join.
// ============================================================================
@Composable
fun TeamModeSelectScreen(navController: NavController) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(LudoMode.CLASSIC) }
    var betIndex by remember { mutableStateOf(0) }
    var magicOn by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var showJoin by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val betList = betOptions(4)
    val safeBetIndex = betIndex.coerceIn(0, betList.lastIndex)
    val bet = betList[safeBetIndex]

    LaunchedEffect(Unit) {
        SoundManager.stopLobbyMusic()
        TeamStore.ensure(context)
    }

    // Create / Join ke baad server se lobby aate hi Team Lobby screen khulti hai
    LaunchedEffect(TeamStore.lobby, waiting) {
        val l = TeamStore.lobby
        if (waiting && l != null && !l.single && l.code.isNotBlank()) {
            waiting = false
            navController.safeNavigate("team_lobby") { launchSingleTop = true }
        }
    }
    LaunchedEffect(waiting) {
        if (waiting) { kotlinx.coroutines.delay(8000); waiting = false }
    }
    DisposableEffect(Unit) {
        val listener: (ServerMessage) -> Unit = { msg ->
            when (msg) {
                is ServerMessage.Err -> { waiting = false; errorText = msg.message }
                is ServerMessage.TeamResult -> if (!msg.ok) { waiting = false; errorText = msg.message }
                else -> {}
            }
        }
        BackendClient.addListener(listener)
        onDispose { BackendClient.removeListener(listener) }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0a1a2a))) {
        AsyncImage(
            model = MODE_SCREEN_BG_IMG, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 90.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // HERO — apna tag
            AsyncImage(
                model = TEAM_HERO_IMG, contentDescription = "Team",
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(top = 30.dp).size(110.dp)
            )
            Text("TEAM MATCH  \u2022  2 vs 2", color = Color(0xFFcce6ff), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)

            // SELECT MODE
            LudoCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    Text("Select Mode", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    HelpDot { showRules = true }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ModeButton("Classic", mode == LudoMode.CLASSIC, Modifier.weight(1f)) { mode = LudoMode.CLASSIC }
                    ModeButton("Arrow", mode == LudoMode.ARROW, Modifier.weight(1f), showHot = true) { mode = LudoMode.ARROW }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ModeButton("Quick", mode == LudoMode.QUICK, Modifier.weight(1f)) { mode = LudoMode.QUICK }
                    ModeButton("Master", mode == LudoMode.MASTER, Modifier.weight(1f)) { mode = LudoMode.MASTER }
                }
            }

            // MAGIC
            LudoCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.5f))
                            .clickable { SoundManager.playClick(); magicOn = !magicOn },
                        contentAlignment = Alignment.Center
                    ) { if (magicOn) Text("\u2713", color = Color(0xFF7fffbf), fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.weight(1f))
                    AsyncImage(model = GOLDEN_DICE_ICON, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Magic", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Spacer(Modifier.weight(1f))
                    HelpDot { showRules = true }
                }
            }

            // COINS (+/-)
            LudoCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    RemoteArt(
                        url = if (safeBetIndex <= 0) BET_MINUS_ICON_DISABLED else BET_MINUS_ICON,
                        contentDescription = "decrease bet",
                        modifier = Modifier.size(40.dp).clickable { SoundManager.playClick(); if (safeBetIndex > 0) betIndex = safeBetIndex - 1 }
                    )
                    Spacer(Modifier.width(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        AsyncImage(model = coinIconUrl(), contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(formatCoins(bet), color = Color(0xFFffe066), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    RemoteArt(
                        url = if (safeBetIndex >= betList.lastIndex) BET_PLUS_ICON_DISABLED else BET_PLUS_ICON,
                        contentDescription = "increase bet",
                        modifier = Modifier.size(40.dp).clickable { SoundManager.playClick(); if (safeBetIndex < betList.lastIndex) betIndex = safeBetIndex + 1 }
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Pot 4 x bet, jeetne wali team ke 2 players mein barabar
                Text(
                    "Winning team gets ${formatCoins(bet * 2)} each", color = Color(0xFF7fffbf), fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(34.dp))

            // SINGLE / CREATE
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp)
            ) {
                RemoteArt(
                    url = TEAM_BTN_SINGLE_IMG, contentDescription = "Single", contentScale = ContentScale.Fit,
                    modifier = Modifier.weight(1f).aspectRatio(3f).clickable(enabled = !waiting) {
                        SoundManager.playClick()
                        errorText = null
                        if (BackendClient.coins < bet) { errorText = "Not enough coins for this bet"; return@clickable }
                        // Single: server dusre Single (ya team) ke sath khud team bana deta hai
                        BackendClient.teamSingle(mode.name, bet, magicOn)
                        navController.safeNavigate("team_matching/${mode.name}/$magicOn/$safeBetIndex")
                    }
                )
                RemoteArt(
                    url = TEAM_BTN_CREATE_IMG, contentDescription = "Create", contentScale = ContentScale.Fit,
                    modifier = Modifier.weight(1f).aspectRatio(3f).clickable(enabled = !waiting) {
                        SoundManager.playClick()
                        errorText = null
                        if (BackendClient.coins < bet) { errorText = "Not enough coins for this bet"; return@clickable }
                        waiting = true
                        BackendClient.teamCreate(mode.name, bet, magicOn)
                    }
                )
            }
            errorText?.let { err ->
                Spacer(Modifier.height(16.dp))
                Text(
                    err, color = Color(0xFFff6b6b), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.4f)).padding(12.dp)
                )
            }
        }

        // Neeche: "Have a team code?  [Join]"
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Have a team code?", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF45e8bd), Color(0xFF1fb88e))))
                    .clickable(enabled = !waiting) { SoundManager.playClick(); errorText = null; showJoin = true }
                    .padding(horizontal = 34.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) { Text("Join", color = Color(0xFF1b7a5e), fontWeight = FontWeight.Black, fontSize = 18.sp) }
        }

        // Help (rules) — upar left
        RemoteArt(
            url = TEAM_HELP_IMG, contentDescription = "Rules",
            modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 14.dp).size(46.dp)
                .clickable { SoundManager.playClick(); showRules = true }
        )

        // CLOSE (mode select jaisa hi)
        Box(
            modifier = Modifier.align(Alignment.TopEnd).size(width = 72.dp, height = 64.dp)
                .clickable { SoundManager.playClick(); navController.safePop() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(width = 44.dp, height = 36.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFff7a2a), Color(0xFFc93a0a)))),
                contentAlignment = Alignment.Center
            ) { Text("\u2715", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp) }
        }
    }

    if (showRules) TeamRulesDialog(onDismiss = { showRules = false })
    if (showJoin) {
        TeamCodeDialog(
            onDismiss = { showJoin = false },
            onJoin = { code ->
                showJoin = false
                waiting = true
                BackendClient.teamJoin(code)
            }
        )
    }
}

@Composable
private fun HelpDot(onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
            .clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) { Text("?", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun TeamCodeDialog(onDismiss: () -> Unit, onJoin: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3ad9ac), Color(0xFF1a9e7a)))).padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text("Team Code", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp) }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) },
                singleLine = true,
                placeholder = { Text("6-digit code") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            val ready = code.length == 6
            Box(
                modifier = Modifier.padding(bottom = 18.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (ready) Brush.verticalGradient(listOf(Color(0xFF45e8bd), Color(0xFF1fb88e))) else Brush.verticalGradient(listOf(Color(0xFFbdbdbd), Color(0xFF9e9e9e))))
                    .clickable(enabled = ready) { SoundManager.playClick(); onJoin(code) }
                    .padding(horizontal = 46.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("Join", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp) }
        }
    }
}

@Composable
private fun TeamRulesDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)) {
            Box(
                modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3ad9ac), Color(0xFF1a9e7a)))).padding(vertical = 18.dp)
            ) {
                Text("Team Rules", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center))
                Box(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(26.dp).clickable { SoundManager.playClick(); onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Text("\u2715", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp) }
            }
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                TeamRule("TEAMS", "2 vs 2. Team A = Red + Yellow, Team B = Green + Blue. Teammates sit opposite each other and turns go A, B, A, B.")
                TeamRule("SHARED DICE", "When all of your tokens reach home, your dice numbers move your teammate's tokens.")
                TeamRule("FRIENDLY TOKENS", "You cannot kill your teammate's tokens.")
                TeamRule("WINNING", "Your team wins when both teammates get their tokens home. The winning team shares the pot equally.")
                TeamRule("OTHER RULES", "Everything else follows the mode you selected (Classic, Arrow, Quick or Master) and Magic if it is on.")
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun TeamRule(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFe2f7ef)).padding(vertical = 10.dp, horizontal = 8.dp)) {
            Text(title, color = Color(0xFF14503f), fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(6.dp))
        Text(body, color = Color(0xFF3a4a4a), fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}
