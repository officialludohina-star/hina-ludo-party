package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room mein kisi ki DP par tap -> neeche card:
//   sab ko : DP, naam, ID, role (Owner / Admin / Member / Guest), "Add Friend"
//   owner/admin ko (baaki ke upar): Ban / Unban, Kick 2 Hours, Kick 1 Year
// Kick / Ban ka asal kaam backend server (party.go "kick" / "ban" / "unban") karta hai:
//   Kick : banda room se bahar, 2 ghante ya 1 saal tak wapas nahi aa sakta
//   Ban  : room mein rehta hai lekin mic par nahi aa sakta aur friend add nahi kar/ho sakta
// ============================================================================
private val UcTop = Color(0xFF1B1F4D)
private val UcBottom = Color(0xFF10112E)
private val UcLine = Color(0x33FFFFFF)

private fun roleLabel(role: String): String = when (role) {
    "owner" -> "Owner"
    "admin" -> "Admin"
    "member" -> "Member"
    else -> "Guest"
}

private fun roleColor(role: String): Color = when (role) {
    "owner" -> Color(0xFFFFC21A)
    "admin" -> Color(0xFF3FD3FF)
    "member" -> Color(0xFF3FE0B0)
    else -> Color(0xFFB8B8D8)
}

@Composable
internal fun RoomUserCardSheet(user: ServerMessage.PartyUser, st: ServerMessage.PartyState?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val me = BackendClient.gameId
    val isSelf = user.gameId != 0L && user.gameId == me
    val iAmAdmin = st?.isAdmin == true
    val iAmOwner = st?.isOwner == true
    val canManage = iAmAdmin && !isSelf && user.role != "owner" && (user.role != "admin" || iAmOwner)
    var confirm by remember { mutableStateOf("") } // "" | kick2h | kick1y | ban

    // Add Friend ka jawab (Friend request sent / already friends / banned ...) toast mein
    DisposableEffect(user.gameId) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.FriendResult && m.action == "request" && m.gameId == user.gameId) {
                main.post { Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show() }
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0x88000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(UcTop, UcBottom)))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding().padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.border(2.dp, roleColor(user.role), androidx.compose.foundation.shape.CircleShape).padding(2.dp)) {
                    AvatarImage(user.avatar, 64.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        user.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text("ID:${user.gameId}", color = Color(0xFFB9BCE8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            roleLabel(user.role), color = Color(0xFF10112E), fontSize = 12.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(roleColor(user.role)).padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                        if (user.banned) {
                            Text(
                                "Banned", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFE05A5A)).padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            val hasOptions = (!isSelf && !user.banned && user.gameId != 0L) || canManage
            if (hasOptions) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(UcLine))
                Spacer(Modifier.height(12.dp))
            }
            if (!isSelf && !user.banned && user.gameId != 0L) {
                UcOption("Add Friend", Color(0xFF2F86D6)) {
                    BackendClient.sendFriendRequest(user.gameId)
                    onDismiss()
                }
            }
            if (canManage) {
                Spacer(Modifier.height(8.dp))
                if (user.banned) {
                    UcOption("Unban", Color(0xFF2E9B52)) { BackendClient.partyBan(user.gameId, false); onDismiss() }
                } else {
                    UcOption("Ban", Color(0xFFE08A2A)) { confirm = "ban" }
                }
                Spacer(Modifier.height(8.dp))
                UcOption("Kick  \u2022  2 Hours", Color(0xFFE05A5A)) { confirm = "kick2h" }
                Spacer(Modifier.height(8.dp))
                UcOption("Kick  \u2022  1 Year", Color(0xFFB83A3A)) { confirm = "kick1y" }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    when (confirm) {
        "ban" -> RoomConfirmDialog(
            "Ban", "${user.name} will not be able to take a mic seat or add friends in this room.", "Ban",
            { confirm = "" }
        ) { BackendClient.partyBan(user.gameId, true); confirm = ""; onDismiss() }
        "kick2h" -> RoomConfirmDialog(
            "Kick", "Kick ${user.name} from the room for 2 hours?", "Kick",
            { confirm = "" }
        ) { BackendClient.partyKick(user.gameId, "2h"); confirm = ""; onDismiss() }
        "kick1y" -> RoomConfirmDialog(
            "Kick", "Kick ${user.name} from the room for 1 year?", "Kick",
            { confirm = "" }
        ) { BackendClient.partyKick(user.gameId, "1y"); confirm = ""; onDismiss() }
    }
}

@Composable
private fun UcOption(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(color)
            .clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    }
}
