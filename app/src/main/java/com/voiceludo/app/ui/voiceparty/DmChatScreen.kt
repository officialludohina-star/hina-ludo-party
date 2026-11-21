package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safePop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// DM chat — do dosto (friends) ke beech private messages. Route: "vp_dm/{gameId}".
// Social > Game Friends mein dost par tap, ya Messages tab ki row, ya profile ka
// "Message" button yahan late hain. Data FriendsStore se (backend friends.go).
// ============================================================================

private val DmTop = Color(0xFF14574C)
private val DmBody = Color(0xFF1F8A6A)
private const val DM_MAX_CHARS = 500

@Composable
fun DmChatScreen(navController: NavController, gameIdArg: String, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val gid = gameIdArg.toLongOrNull() ?: 0L
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    FriendsStore.ensure(context)
    val peer = FriendsStore.peer(gid)
    val lines = FriendsStore.thread(gid)

    // Chat khuli hai to is dost ke naye message "unread" nahi gine jate.
    DisposableEffect(gid) {
        FriendsStore.openChat(gid)
        onDispose { FriendsStore.closeChat(gid) }
    }
    LaunchedEffect(gid) {
        if (gid != 0L) BackendClient.requestDmHistory(gid)
        // Friend list abhi load nahi hui (seedha notification/profile se aaye) to naam/DP ke liye mangwao.
        if (FriendsStore.peer(gid) == null) BackendClient.requestFriendList()
    }
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    val send = {
        val t = draft.trim()
        if (t.isNotEmpty() && gid != 0L) {
            FriendsStore.sendDm(gid, t)
            draft = ""
        }
    }

    // Keyboard khule to poori screen upar na khisake (room jaisa): window ko pan/resize na karo,
    // sirf neeche ki input bar keyboard ke upar aaye (ime inset se). Chat se bahar aate hi purani setting wapis.
    val dmInsets = WindowInsets.displayCutout.union(WindowInsets.ime)
    val dmActivity = LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) {
        val win = dmActivity?.window
        val oldMode = win?.attributes?.softInputMode
        if (win != null && android.os.Build.VERSION.SDK_INT >= 30) {
            win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        onDispose { if (win != null && oldMode != null) win.setSoftInputMode(oldMode) }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DmTop, DmBody)))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(dmInsets)) {
            // ---- Top bar ----
            Row(
                Modifier.fillMaxWidth().background(Color(0x33000000)).padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { SoundManager.playClick(); if (onBack != null) onBack() else navController.safePop() },
                    contentAlignment = Alignment.Center
                ) { Text("\u2039", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black) }
                // DP ya naam par tap -> dost ki profile khule
                Row(
                    Modifier.weight(1f).clickable {
                        SoundManager.playClick()
                        if (gid != 0L) navController.openUserProfile(gid, peer?.name ?: "", peer?.avatar ?: "", peer?.royal ?: 0, peer?.vip ?: "")
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(peer?.avatar ?: "", 42.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            peer?.name?.ifBlank { null } ?: "ID:$gid", color = Color.White, fontSize = 19.sp,
                            fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text("ID:$gid", color = Color(0xFFBFF3E1), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ---- Messages ----
            if (lines.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Say hi \uD83D\uDC4B", color = Color(0xFFBFF3E1), fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item { Spacer(Modifier.height(6.dp)) }
                    itemsIndexed(lines) { _, line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromMe) Arrangement.End else Arrangement.Start) {
                            Column(
                                Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(14.dp))
                                    .background(if (line.fromMe) Color(0xFF22B488) else Color(0xFFDDF3EA))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                val roomCard = RoomCard.parse(line.text)
                                if (roomCard != null) {
                                    RoomCardBubble(roomCard, line.fromMe)
                                } else {
                                    Text(
                                        line.text, color = if (line.fromMe) Color.White else Color(0xFF14574C),
                                        fontSize = 16.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    dmTime(line.at), color = if (line.fromMe) Color(0xFFD3F7E9) else Color(0xFF6FAF9B),
                                    fontSize = 11.sp, modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
                }
            }

            // ---- Input bar ----
            Row(
                Modifier.fillMaxWidth().background(Color(0x33000000)).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp))
                        .background(Color(0xFF1B6E58)).border(1.dp, Color(0xFF2FA383), RoundedCornerShape(23.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (draft.isEmpty()) Text("Message...", color = Color(0xFF7CF0CD), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        BasicTextField(
                            value = draft, onValueChange = { if (it.length <= DM_MAX_CHARS) draft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Color(0xFFFFC21A))
                        .clickable { SoundManager.playClick(); send() },
                    contentAlignment = Alignment.Center
                ) { Text("\u27A4", color = Color(0xFF7A4A00), fontSize = 22.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

private fun dmTime(at: Long): String =
    if (at <= 0L) "" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
