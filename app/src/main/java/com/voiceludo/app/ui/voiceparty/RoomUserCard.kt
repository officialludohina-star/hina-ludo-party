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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room mein kisi ki DP par tap -> neeche card (koi frame / wings nahi, bas saaf card):
//   DP (ban ho to uske upar 🚫), naam, ID (copy), role chip
//   Sab ko (apne ilawa)   : dost hai to "Message", warna "Add Friend"
//   Owner/Admin ko (upar) : Set Role (sirf owner), Ban / Unban, Remove from Room
// Owner par tap karne wale user ko bhi yehi card milta hai (sirf Message / Add Friend).
// Kick / Ban ka asal kaam backend (party.go "kick" / "ban" / "unban" / "admin_add" / "admin_remove") karta hai:
//   Remove from Room : banda room se bahar, 2 ghante ya 1 saal tak wapas nahi aa sakta
//   Ban              : room mein rehta hai lekin mic par nahi aa sakta aur friend add nahi kar/ho sakta
// ============================================================================
private val UcTop = Color(0xFF1B1F4D)
private val UcBottom = Color(0xFF10112E)
private val UcLine = Color(0x33FFFFFF)
private val UcTile = Color(0xFF173A5E)
private val UcTileLine = Color(0xFF2C6AA3)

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

// DP ke upar chhota 🚫 (ban lagne par) — card, upar ki DP list, sab jagah wahi.
@Composable
internal fun BanBadge(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(0xE6000000)),
        contentAlignment = Alignment.Center
    ) { Text("\uD83D\uDEAB", fontSize = (size.value * 0.62f).sp) }
}

@Composable
internal fun RoomUserCardSheet(
    user: ServerMessage.PartyUser,
    st: ServerMessage.PartyState?,
    onDismiss: () -> Unit,
    onMessage: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val me = BackendClient.gameId
    val isSelf = user.gameId != 0L && user.gameId == me
    val iAmAdmin = st?.isAdmin == true
    val iAmOwner = st?.isOwner == true
    val canManage = iAmAdmin && !isSelf && user.role != "owner" && (user.role != "admin" || iAmOwner)
    var confirm by remember { mutableStateOf("") } // "" | kick2h | kick1y | ban | admin_add | admin_remove
    var showKickChoice by remember { mutableStateOf(false) }
    // Royal "Photo Enlarge": DP par tap se badi photo (Royal 1 se)
    var enlargeUrl by remember { mutableStateOf<String?>(null) }
    RoyalPhotoViewer(enlargeUrl) { enlargeUrl = null }

    FriendsStore.ensure(context)
    val isFriend = FriendsStore.friends.any { it.gameId == user.gameId }

    // Is user ko mile hue gifts (server se) — card ke neeche "Gifts" section mein
    var recvGifts by remember(user.gameId) { mutableStateOf<List<ServerMessage.ReceivedGift>>(emptyList()) }
    var recvTotal by remember(user.gameId) { mutableStateOf(0L) }
    var recvLoaded by remember(user.gameId) { mutableStateOf(false) }

    // Add Friend ka jawab (Friend request sent / already friends / banned ...) toast mein;
    // aur is user ke gifts (card kholte hi mangao, naya gift aane par dobara)
    DisposableEffect(user.gameId) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.FriendResult && m.action == "request" && m.gameId == user.gameId) {
                main.post { Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show() }
            } else if (m is ServerMessage.PartyUserGifts && m.gameId == user.gameId) {
                main.post { recvGifts = m.gifts; recvTotal = m.total; recvLoaded = true }
            } else if (m is ServerMessage.PartyGift && m.toGameId == user.gameId) {
                main.post { BackendClient.partyUserGifts(user.gameId) }
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyUserGifts(user.gameId)
        onDispose { BackendClient.removeListener(l) }
    }
    val maxCardH = (LocalConfiguration.current.screenHeightDp * 0.85f).dp

    Box(
        Modifier.fillMaxSize().background(Color(0x88000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(UcTop, UcBottom)))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding()
                .heightIn(max = maxCardH)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ---- DP (+ ban par 🚫), naam, ID, role ----
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.border(3.dp, roleColor(user.role), CircleShape)
                        .clickable { royalEnlargeTap(context, user.avatar) { enlargeUrl = it } }
                        .padding(3.dp)
                ) {
                    AvatarImage(user.avatar, 78.dp)
                }
                if (user.banned) BanBadge(30.dp, Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                user.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
            )
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    clipboard.setText(AnnotatedString(user.gameId.toString()))
                    Toast.makeText(context, "ID copied", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ID:${user.gameId}", color = Color(0xFFB9BCE8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text("\u2398", color = Color(0xFFB9BCE8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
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

            // ---- Message / Add Friend ----
            val canFriendAction = !isSelf && user.gameId != 0L
            if (canFriendAction && (isFriend || !user.banned)) {
                Spacer(Modifier.height(16.dp))
                if (isFriend) {
                    UcAction("\uD83D\uDCAC", "Message") { onDismiss(); onMessage(user.gameId) }
                } else {
                    UcAction("\uD83D\uDC64", "Add Friend") { BackendClient.sendFriendRequest(user.gameId); onDismiss() }
                }
            }

            // ---- Owner / Admin ke tools ----
            if (canManage) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(UcLine))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (iAmOwner) {
                        UcTileBtn(
                            "\uD83D\uDC51", if (user.role == "admin") "Remove Admin" else "Make Admin",
                            Modifier.weight(1f)
                        ) {
                            if (user.role == "guest") {
                                Toast.makeText(context, "Only room members can be made admin", Toast.LENGTH_SHORT).show()
                            } else {
                                confirm = if (user.role == "admin") "admin_remove" else "admin_add"
                            }
                        }
                    }
                    if (user.banned) {
                        UcTileBtn("\u2705", "Unban", Modifier.weight(1f)) { BackendClient.partyBan(user.gameId, false); onDismiss() }
                    } else {
                        UcTileBtn("\uD83D\uDEAB", "Ban", Modifier.weight(1f)) { confirm = "ban" }
                    }
                    UcTileBtn("\uD83D\uDEAA", "Remove from Room", Modifier.weight(1f)) { showKickChoice = true }
                }
            }

            // ---- Gifts: is user ko mile hue (neeche scroll karke) ----
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(UcLine))
            Spacer(Modifier.height(12.dp))
            Text(
                if (recvTotal > 0) "Gifts  ($recvTotal)" else "Gifts",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            if (recvGifts.isEmpty()) {
                Text(
                    if (recvLoaded) "No gifts yet" else "Loading...",
                    color = Color(0xFF8E9AB8), fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), textAlign = TextAlign.Center
                )
            } else {
                recvGifts.chunked(4).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        rowItems.forEach { g ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(62.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x1AFFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = stickerUrl(g.id), contentDescription = null,
                                        contentScale = ContentScale.Fit, modifier = Modifier.size(54.dp)
                                    )
                                }
                                Text(
                                    g.name, color = Color(0xFFBBC6E0), fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                                )
                                Text("x${g.count}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        // Aakhri adhoori row mein barabar jagah rakho
                        repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (showKickChoice) {
        RoomChoiceDialog(
            "Remove from Room",
            listOf("kick2h" to "Kick  \u2022  2 Hours", "kick1y" to "Kick  \u2022  1 Year"),
            null,
            onPick = { showKickChoice = false; confirm = it },
            onDismiss = { showKickChoice = false }
        )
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
        "admin_add" -> RoomConfirmDialog(
            "Make Admin", "Make ${user.name} an admin of this room?", "Yes",
            { confirm = "" }
        ) { BackendClient.partyAdminGame("admin_add", user.gameId); confirm = ""; onDismiss() }
        "admin_remove" -> RoomConfirmDialog(
            "Remove Admin", "Remove ${user.name} from admins?", "Remove",
            { confirm = "" }
        ) { BackendClient.partyAdminGame("admin_remove", user.gameId); confirm = ""; onDismiss() }
    }
}

// Upar wali row ka plain action (icon + label)
@Composable
private fun UcAction(icon: String, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 22.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 34.sp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

// Neeche wali management row ka tile (nila dabba, icon + label)
@Composable
private fun UcTileBtn(icon: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(76.dp).clip(RoundedCornerShape(12.dp)).background(UcTile)
            .border(1.dp, UcTileLine, RoundedCornerShape(12.dp))
            .clickable { SoundManager.playClick(); onClick() }.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(icon, fontSize = 24.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = Color(0xFF7FC4FF), fontSize = 12.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}
