package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// Room ke bots (server ke nakli users) ki game ID hamesha is se upar hoti hai (backend: isPartyBotID).
internal fun isRoomBotId(gameId: Long): Boolean = gameId > 9_000_000_000L

// Room ki upar wali DP patti: sirf asal log, sab se pehle meri apni ID, phir baaki (server ki tarteeb: owner, phir join ki tarteeb).
internal fun roomTopUsers(users: List<ServerMessage.PartyUser>, max: Int = 4): List<ServerMessage.PartyUser> {
    val me = BackendClient.gameId
    return users.filter { !isRoomBotId(it.gameId) }.sortedBy { if (it.gameId == me) 0 else 1 }.take(max)
}

// Users ki poori list (user-count icon par tap): meri ID sab se upar, phir baaki sab (asal log pehle, bots aakhir mein).
internal fun roomAllUsers(users: List<ServerMessage.PartyUser>): List<ServerMessage.PartyUser> {
    val me = BackendClient.gameId
    return users.sortedBy { if (it.gameId == me) 0 else 1 }
}

private fun roleText(role: String): String = when (role) {
    "owner" -> "Owner"
    "admin" -> "Admin"
    "member" -> "Member"
    else -> ""
}

@Composable
internal fun RoomUsersSheet(
    users: List<ServerMessage.PartyUser>,
    totalCount: Int,
    onPick: (ServerMessage.PartyUser) -> Unit,
    onDismiss: () -> Unit
) {
    val list = remember(users) { roomAllUsers(users) }
    val me = BackendClient.gameId
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
    Box(
        Modifier.fillMaxSize().background(Color(0xB0000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxH).background(Color(0xFF14143A), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Users ($totalCount)", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text(
                    "\u2715", color = Color(0xFFB9BCE8), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { SoundManager.playClick(); onDismiss() }.padding(6.dp)
                )
            }
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(list, key = { it.gameId }) { u ->
                    Row(
                        Modifier.fillMaxWidth().clickable { SoundManager.playClick(); onPick(u) }.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(46.dp).clip(CircleShape), contentAlignment = Alignment.Center) { AvatarImage(u.avatar, 46.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (u.gameId == me) "${u.name} (You)" else u.name,
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (!isRoomBotId(u.gameId)) Text("ID:${u.gameId}", color = Color(0xFFB9BCE8), fontSize = 12.sp)
                        }
                        val rt = roleText(u.role)
                        if (rt.isNotEmpty()) {
                            Text(
                                rt, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (u.role == "owner") Color(0xFFE0A030) else Color(0xFF3B6FD8))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
