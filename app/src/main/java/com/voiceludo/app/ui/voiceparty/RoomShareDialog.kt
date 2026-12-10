package com.voiceludo.app.ui.voiceparty

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.RoomLink
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room share — room ke "..." menu > Share: Game Friends ki list khulti hai, dost ke saamne "Send" dabane par
// us dost ko DM chat mein room ka card jata hai (room ki photo + naam + Room ID). Dost card par tap kare to usi room mein enter.
// Card ek khaas text ke roop mein jata hai: [[VPROOM|roomId|ownerGameId|name|avatar]]
// ============================================================================
data class RoomCardData(val roomId: String, val ownerGameId: Long, val name: String, val avatar: String)

object RoomCard {
    private const val P = "[[VPROOM|"

    fun encode(roomId: String, ownerGameId: Long, name: String, avatar: String): String {
        val n = name.replace("|", " ").replace("]", ")").trim()
        val a = if (avatar.length > 220 || avatar.contains("|")) "" else avatar
        return "$P$roomId|$ownerGameId|$n|$a]]"
    }

    fun parse(text: String): RoomCardData? {
        val t = text.trim()
        if (!t.startsWith(P) || !t.endsWith("]]")) return null
        val parts = t.removePrefix(P).removeSuffix("]]").split("|", limit = 4)
        if (parts.size < 3) return null
        val id = parts[0].trim()
        if (id.isEmpty()) return null
        return RoomCardData(id, parts[1].toLongOrNull() ?: 0L, parts[2], parts.getOrElse(3) { "" })
    }

    // Chat list / notification mein poora code nahi, chhota naam dikhao
    fun preview(text: String): String = parse(text)?.let { "[Room] " + it.name } ?: DmSticker.preview(text)
}

// DM chat ke andar room ka card: tap = us room mein enter (login/home ready hone par MainActivity join karwa deti hai)
@Composable
fun RoomCardBubble(card: RoomCardData, fromMe: Boolean) {
    val fg = if (fromMe) Color.White else Color(0xFF14574C)
    Row(
        Modifier.width(230.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22000000))
            .clickable { SoundManager.playClick(); RoomLink.pending = card.roomId }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoomDpImage(card.avatar, 56.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(card.name.ifBlank { "Voice Party room" }, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextWithGameId("Room ID: ${card.ownerGameId}", card.ownerGameId, fg, 13.sp) // chhota ID = ID badge GIF
            Text("Tap to join", color = fg, fontSize = 12.sp)
        }
    }
}

@Composable
fun RoomShareDialog(roomId: String, roomName: String, roomAvatar: String, ownerGameId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    FriendsStore.ensure(context)
    LaunchedEffect(Unit) { BackendClient.requestFriendList(force = true) } // online / offline taza
    // Tarteeb: 1) online + jin se baat hui  2) baaki online  3) jin se baat hui (offline)  4) baaki — har hisse mein naya pehle
    val friends = FriendsStore.friends.sortedWith(
        compareByDescending<ServerMessage.FriendItem> { f ->
            val chatted = FriendsStore.lastChatAt(f) > 0L
            when {
                f.online && chatted -> 3
                f.online -> 2
                chatted -> 1
                else -> 0
            }
        }.thenByDescending { FriendsStore.lastChatAt(it) }.thenBy { it.name.lowercase() }
    )
    val sent = remember { mutableStateListOf<Long>() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF14574C)).padding(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Share to friends", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                com.voiceludo.app.ui.voiceparty.GameCloseIcon(22.dp, Modifier.clickable { onDismiss() }.padding(6.dp))
            }
            Spacer(Modifier.height(8.dp))
            if (friends.isEmpty()) {
                Text("No friends yet. Add friends from Social first.", color = Color(0xFFBFF3E1), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 18.dp))
            } else {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    friends.forEach { f ->
                        val done = f.gameId in sent
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                AvatarImage(f.avatar, 42.dp)
                                if (f.online) Box( // hara nuqta = abhi online
                                    Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape)
                                        .background(Color(0xFF14574C)).padding(2.dp).clip(CircleShape).background(Color(0xFF3DFF8A))
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name.ifBlank { "ID:${f.gameId}" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    GameIdLabel(f.gameId, 12.sp, Color(0xFFBFF3E1), FontWeight.Bold)
                                    if (f.online) Text("  • Online", color = Color(0xFF3DFF8A), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (done) Color(0xFF2FA383) else Color(0xFFFFC21A))
                                    .clickable(enabled = !done) {
                                        SoundManager.playClick()
                                        FriendsStore.sendDm(f.gameId, RoomCard.encode(roomId, ownerGameId, roomName, roomAvatar))
                                        sent.add(f.gameId)
                                        Toast.makeText(context, "Room sent to " + f.name.ifBlank { "friend" }, Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (done) "Sent" else "Send", color = if (done) Color.White else Color(0xFF7A4A00), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
