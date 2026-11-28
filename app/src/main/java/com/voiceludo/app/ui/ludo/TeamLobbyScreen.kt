package com.voiceludo.app.ui.ludo

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.PlayerCardData
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.FitNameText
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop
import com.voiceludo.app.ui.voiceparty.FriendsStore

// Team poori hone ke kitne second baad matching khud shuru ho (leader ki taraf se)
private const val TEAM_AUTO_START_SECONDS = 4

private const val TEAM_NAME_BANNER = "https://i.postimg.cc/T3C5ckRd/file-000000000da882088a81c4962bde4afa.png"

// ============================================================================
// Team Lobby — team code + share, 2 slots (main + dost), Invite (friends list) aur Start (sirf leader).
// Jab leader Start kare to dono players team_matching screen par chale jate hain.
// ============================================================================
@Composable
fun TeamLobbyScreen(navController: NavController) {
    val context = LocalContext.current
    var showFriends by remember { mutableStateOf(false) }
    val lobby = TeamStore.lobby

    // Player (DP) par tap -> uska card (bio, male/female, wins/lose, win rate) isi screen par popup mein.
    // Screen chhod kar profile page par nahi jate, taake Start / matching ka signal miss na ho.
    var card by remember { mutableStateOf<PlayerCardData?>(null) }
    var cardGid by remember { mutableStateOf(0L) }
    val openCard = { name: String, avatar: String?, gid: Long ->
        if (gid > 0L) {
            cardGid = gid
            card = PlayerCardData(name = name, avatar = avatar.orEmpty(), gameId = gid, loaded = false)
            BackendClient.userProfile(gid)
        }
    }
    DisposableEffect(Unit) {
        val listener: (ServerMessage) -> Unit = { msg ->
            if (msg is ServerMessage.UserProfileMsg && msg.gameId == cardGid && card != null) {
                card = PlayerCardData(
                    name = msg.name.ifBlank { card?.name.orEmpty() }, avatar = msg.avatar.ifBlank { card?.avatar.orEmpty() },
                    bio = msg.bio, gender = msg.gender, flagIcon = msg.flagIcon, gameId = msg.gameId,
                    wins = msg.wins, losses = (msg.games - msg.wins).coerceAtLeast(0L), games = msg.games,
                    winRate = (msg.winRateX10 / 10).toInt(), frame = msg.frame, loaded = true
                )
            }
        }
        BackendClient.addListener(listener)
        onDispose { BackendClient.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
        TeamStore.ensure(context)
        FriendsStore.ensure(context)
    }

    fun leave() {
        BackendClient.teamLeave()
        TeamStore.reset()
        navController.safePop()
    }
    BackHandler { leave() }

    // Lobby band ho gayi (leader gaya / net gaya) ya server se aayi hi nahi — wapis
    val closedTick = TeamStore.closedTick
    var firstTick by remember { mutableStateOf(closedTick) }
    LaunchedEffect(closedTick) {
        if (closedTick != firstTick) { firstTick = closedTick; navController.safePop() }
    }
    LaunchedEffect(lobby == null) {
        if (lobby == null) { kotlinx.coroutines.delay(3000); if (TeamStore.lobby == null) navController.safePop() }
    }

    // Leader ne Start dabaya (ya search shuru) — dono matching screen par
    LaunchedEffect(lobby?.queued) {
        val l = lobby ?: return@LaunchedEffect
        if (l.queued && !l.single) {
            val idx = betOptions(4).indexOf(l.bet).coerceAtLeast(0)
            navController.safeNavigate("team_matching/${l.mode.uppercase()}/${l.magic}/$idx") {
                popUpTo("team_lobby") { inclusive = true }
            }
        }
    }

    // AUTO START: dost ke invite accept karte hi (team poori: 2 member) ~4 second baad leader ki taraf se
    // team_start khud chala jata hai — matching shuru ho jati hai aur baaki 2 players aate hi game start.
    // Dost beech mein chala jaye / search shuru ho jaye to countdown khud ruk jata hai (key badalte hi effect cancel).
    // Start button pehle jaisa kaam karta hai (turant shuru karne ke liye).
    val autoStartReady = lobby != null && lobby.members.size >= 2 && !lobby.queued && !lobby.single
    var autoStartLeft by remember { mutableStateOf(0) }
    LaunchedEffect(autoStartReady) {
        if (!autoStartReady) { autoStartLeft = 0; return@LaunchedEffect }
        autoStartLeft = TEAM_AUTO_START_SECONDS
        while (autoStartLeft > 0) {
            kotlinx.coroutines.delay(1000)
            autoStartLeft--
        }
        val cur = TeamStore.lobby
        if (cur != null && cur.youHost && cur.members.size >= 2 && !cur.queued && !cur.single) {
            BackendClient.teamStart()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0a1a2a))) {
        AsyncImage(model = MODE_SCREEN_BG_IMG, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())

        if (lobby == null) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else {
            val me = lobby.members.firstOrNull { it.me }
            val mate = lobby.members.firstOrNull { !it.me }
            val full = lobby.members.size >= 2
            val canStart = lobby.youHost && full && !lobby.queued

            Column(
                modifier = Modifier.fillMaxSize().padding(top = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(model = TEAM_HERO_IMG, contentDescription = "Team", contentScale = ContentScale.Fit, modifier = Modifier.padding(top = 30.dp).size(110.dp))
                Spacer(Modifier.height(10.dp))

                // RANK 1 prize strip (jeetne wali team ke har player ko 2 x bet)
                Row(
                    modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x661a6aa8), Color.Transparent))),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    RemoteArt(url = TEAM_PODIUM_IMG, contentDescription = null, modifier = Modifier.size(width = 120.dp, height = 90.dp))
                    Spacer(Modifier.width(18.dp))
                    Text("RANK 1", color = Color(0xFFffd93b), fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Spacer(Modifier.width(18.dp))
                    Text(formatCoins(lobby.bet * 2), color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                }
                Text(
                    teamModeLabel(lobby.mode) + (if (lobby.magic) " \u2022 Magic" else "") + " \u2022 ${lobby.betText} coins",
                    color = Color(0xFFcce6ff), fontWeight = FontWeight.Bold, fontSize = 13.sp
                )

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Team Code:", color = Color(0xFFffd93b), fontWeight = FontWeight.Black, fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(lobby.code, color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    RemoteArt(
                        url = TEAM_SHARE_IMG, contentDescription = "Share",
                        modifier = Modifier.size(40.dp).clickable {
                            SoundManager.playClick()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Join my Team in Voice Party! Team code: ${lobby.code}")
                            }
                            context.startActivity(Intent.createChooser(send, "Share team code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    )
                }

                Spacer(Modifier.height(40.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.Top) {
                    // Slot 1 — main (ya leader)
                    TeamSlot(
                        name = me?.name ?: BackendClient.myName.ifBlank { "You" }, avatar = me?.avatar ?: BackendClient.myAvatar, leader = me?.host == true,
                        onClick = { openCard(me?.name ?: BackendClient.myName.ifBlank { "You" }, me?.avatar ?: BackendClient.myAvatar, me?.gameId?.takeIf { it > 0L } ?: BackendClient.gameId) }
                    )
                    // Slot 2 — dost / Invite
                    if (mate != null) {
                        TeamSlot(name = mate.name, avatar = mate.avatar, leader = mate.host, onClick = { openCard(mate.name, mate.avatar, mate.gameId) })
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            RemoteArt(
                                url = TEAM_PLUS_IMG, contentDescription = "Invite",
                                modifier = Modifier.size(84.dp).clickable { SoundManager.playClick(); showFriends = true }
                            )
                            Spacer(Modifier.height(6.dp))
                            NameBanner("Invite")
                        }
                    }
                }

                Spacer(Modifier.weight(1f))
                if (autoStartReady) {
                    Text(
                        if (autoStartLeft > 0) "Match starts in $autoStartLeft..." else "Starting...",
                        color = Color(0xFFffd93b), fontWeight = FontWeight.Black, fontSize = 15.sp
                    )
                    Spacer(Modifier.height(8.dp))
                } else if (!lobby.youHost) {
                    Text("Waiting for the leader to start...", color = Color(0xFFcce6ff), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                }
                RemoteArt(
                    url = START_BUTTON_IMG, contentDescription = "Start", contentScale = ContentScale.Fit,
                    modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 260.dp).fillMaxWidth().aspectRatio(2172f / 724f)
                        .alpha(if (canStart) 1f else 0.45f)
                        .clickable(enabled = canStart) { SoundManager.playClick(); BackendClient.teamStart() }
                )
                Spacer(Modifier.height(60.dp))
            }
        }

        // CLOSE
        Box(
            modifier = Modifier.align(Alignment.TopEnd).size(width = 72.dp, height = 64.dp).clickable { SoundManager.playClick(); leave() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(width = 44.dp, height = 36.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFff7a2a), Color(0xFFc93a0a)))),
                contentAlignment = Alignment.Center
            ) { Text("\u2715", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp) }
        }
    }

    if (showFriends) FriendsInviteDialog(onDismiss = { showFriends = false })
    card?.let { PlayerCardDialog(it, onDismiss = { card = null; cardGid = 0L }) }
}

@Composable
private fun NameBanner(text: String) {
    Box(contentAlignment = Alignment.Center) {
        AsyncImage(model = TEAM_NAME_BANNER, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.width(110.dp).height(36.dp))
        FitNameText(text = text, color = Color.White, baseSp = 12f, minSp = 7f, modifier = Modifier.width(110.dp).padding(horizontal = 8.dp))
    }
}

@Composable
private fun TeamSlot(name: String, avatar: String?, leader: Boolean, onClick: () -> Unit = {}) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(
            model = avatar?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR_IMG,
            contentDescription = name, contentScale = ContentScale.Crop,
            modifier = Modifier.size(84.dp).clip(CircleShape).border(4.dp, Color(0xFF3de0a0), CircleShape)
                .clickable { SoundManager.playClick(); onClick() }
        )
        Spacer(Modifier.height(6.dp))
        NameBanner(name)
        if (leader) Text("Leader", color = Color(0xFFffd93b), fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

// Screenshot wala "Friends" popup — dost ki list (online/offline) aur har ke samne Invite.
@Composable
private fun FriendsInviteDialog(onDismiss: () -> Unit) {
    val friends = FriendsStore.friends
    Dialog(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFFe0faf3))) {
            Box(modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF45d6ad), Color(0xFF2fb58e)))).padding(vertical = 14.dp)) {
                Text("Friends", color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp, modifier = Modifier.align(Alignment.Center))
                Box(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(34.dp).clickable { SoundManager.playClick(); onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Text("\u2715", color = Color(0xFF1f7a5e), fontWeight = FontWeight.Black, fontSize = 24.sp) }
            }
            if (friends.isEmpty()) {
                Text(
                    if (FriendsStore.loaded) "No friends yet. Add friends from Social." else "Loading...",
                    color = Color(0xFF3a5a50), fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(40.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(friends, key = { it.gameId }) { f ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFd3ebe4)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = f.avatar.ifBlank { DEFAULT_AVATAR_IMG }, contentDescription = f.name, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, color = Color(0xFF14403a), fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(if (f.online) Color(0xFF2ecc71) else Color(0xFF8a9a96)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (f.online) "Online" else "Offline", color = Color(0xFF4a5a56), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                            RemoteArt(
                                url = TEAM_BTN_INVITE_IMG, contentDescription = "Invite",
                                modifier = Modifier.size(width = 92.dp, height = 36.dp).clickable { SoundManager.playClick(); BackendClient.teamInvite(f.gameId) }
                            )
                        }
                    }
                }
            }
        }
    }
}
