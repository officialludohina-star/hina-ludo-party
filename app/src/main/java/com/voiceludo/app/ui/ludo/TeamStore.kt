package com.voiceludo.app.ui.ludo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.clickable
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.safeNavigate

// ============================================================================
// TeamStore — Team mode (2 vs 2) ki lobby / invite ki state. Backend: team.go.
// ensure() ek hi dafa listener lagata hai (FriendsStore jaisa), isliye dost ka invite kisi bhi screen par
// aaye yahan pahunchta hai aur TeamInviteHost popup dikha deta hai.
// ============================================================================
object TeamStore {
    // Meri abhi ki team lobby (ya Single search ki halat). null = kisi team mein nahi.
    var lobby by mutableStateOf<ServerMessage.TeamState?>(null)
        private set
    // Dost ka bheja hua invite (popup dikhane ke liye)
    var invite by mutableStateOf<ServerMessage.TeamInviteIn?>(null)
        private set
    // Host ne team band kar di / connection toot gaya — lobby screen yeh dekh kar wapis chali jati hai.
    var closedTick by mutableStateOf(0)
        private set

    private var appCtx: Context? = null
    private var registered = false
    private val main = Handler(Looper.getMainLooper())

    fun ensure(context: Context) {
        appCtx = context.applicationContext
        if (registered) return
        registered = true
        BackendClient.addListener { msg -> main.post { handle(msg) } }
    }

    fun reset() { lobby = null }
    fun dismissInvite() { invite = null }

    fun respondInvite(accept: Boolean) {
        val inv = invite ?: return
        invite = null
        BackendClient.teamInviteRespond(inv.code, accept)
    }

    private fun toast(text: String) {
        val c = appCtx ?: return
        if (text.isNotBlank()) Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
    }

    private fun handle(msg: ServerMessage) {
        when (msg) {
            is ServerMessage.TeamState -> lobby = msg
            is ServerMessage.TeamInviteIn -> {
                invite = msg
                // Invite ki mohlat khatam hote hi popup khud band
                main.postDelayed({ if (invite === msg) invite = null }, msg.seconds * 1000L)
            }
            is ServerMessage.TeamResult -> toast(msg.message)
            is ServerMessage.TeamClosed -> {
                lobby = null
                closedTick++
                toast(msg.message)
            }
            is ServerMessage.Matched -> lobby = null // game shuru — lobby ka kaam khatam
            is ServerMessage.ConnectionClosed -> {
                if (lobby != null) { lobby = null; closedTick++ }
            }
            else -> {}
        }
    }
}

// Mode ka naam (backend lowercase bhejta hai)
fun teamModeLabel(mode: String): String = when (mode.lowercase()) {
    "arrow" -> "Arrow"
    "quick" -> "Quick"
    "master" -> "Master"
    else -> "Classic"
}

// ============================================================================
// TeamInviteHost — dost ka Team invite popup (kisi bhi screen par). Game ke beech mein ya matching ke
// dauran popup nahi dikhta (invite mohlat khatam hone par khud chala jata hai).
// ============================================================================
@Composable
fun TeamInviteHost(navController: NavController) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TeamStore.ensure(context) }

    val route = navController.currentBackStackEntryAsState().value?.destination?.route.orEmpty()
    val busy = route.startsWith("ludo_game") || route.startsWith("team_matching") || route.startsWith("vp_main") ||
        route.startsWith("vp_splash") || route.contains("login")

    // Accept dabane ke baad lobby ki state aate hi Team Lobby screen kholte hain
    var pendingNav by remember { mutableStateOf(false) }
    LaunchedEffect(TeamStore.lobby, pendingNav) {
        val l = TeamStore.lobby
        if (pendingNav && l != null && !l.single && l.code.isNotBlank()) {
            pendingNav = false
            if (route != "team_lobby") navController.safeNavigate("team_lobby") { launchSingleTop = true }
        }
    }
    LaunchedEffect(pendingNav) {
        if (pendingNav) { kotlinx.coroutines.delay(8000); pendingNav = false }
    }

    val inv = TeamStore.invite
    if (inv != null && !busy) {
        Dialog(onDismissRequest = { TeamStore.dismissInvite() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1a4a7a), Color(0xFF0f3a5a))))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = inv.avatar.ifBlank { DEFAULT_AVATAR_IMG },
                    contentDescription = inv.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(CircleShape)
                )
                Spacer(Modifier.height(10.dp))
                Text(inv.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, textAlign = TextAlign.Center)
                Text("invited you to a Team match", color = Color(0xFFcce6ff), fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f)).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        teamModeLabel(inv.mode) + if (inv.magic) " \u2022 Magic" else "",
                        color = Color(0xFFfff042), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(model = coinIconUrl(), contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${inv.betText} coins", color = Color(0xFFffe066), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF4a5a6a))
                            .clickable { SoundManager.playClick(); TeamStore.respondInvite(false) }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Decline", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFffe34d), Color(0xFFffa500))))
                            .clickable { SoundManager.playClick(); pendingNav = true; TeamStore.respondInvite(true) }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Join", color = Color(0xFF7a4a00), fontWeight = FontWeight.Black, fontSize = 15.sp) }
                }
            }
        }
    }
}
