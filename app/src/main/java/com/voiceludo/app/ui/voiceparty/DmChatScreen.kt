package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safePop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import android.widget.Toast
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
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.R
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

private val DmBody = Color(0xFF185847)  // body solid green (screenshot se)
private val DmScrollBg = Color(0xFFE3D08F)
private val DmScrollEdge = Color(0xFF0F5A2E)
private val DmMineBg = Color(0xFFFFF1D0)
private val DmMineEdge = Color(0xFFE04A2F)
private const val DM_MAX_CHARS = 500

@Composable
fun DmChatScreen(navController: NavController, gameIdArg: String, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val gid = gameIdArg.toLongOrNull() ?: 0L
    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    var showGifts by remember { mutableStateOf(false) }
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
    // Naya message (ya history load) aate hi sach-much aakhri item tak neeche jao. Limit (MAX_LINES) par size nahi badalta, isliye aakhri line bhi key hai.
    LaunchedEffect(lines.size, lines.lastOrNull()) {
        if (lines.isNotEmpty()) listState.scrollToChatBottom()
    }
    // Keyboard khulne/band hone se list ki height badle to bhi neeche hi tiki rahe
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }.distinctUntilChanged().drop(1)
            .collect { if (FriendsStore.thread(gid).isNotEmpty()) listState.scrollToChatBottom() }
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

    val myAvatar = remember { ProfileStore.get(context).avatarUri.takeIf { it.startsWith("http") } ?: "" }

    Box(Modifier.fillMaxSize().background(DmBody)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(dmInsets)) {
            // ---- Top bar: DP + naam | 3 dots | X ----
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF1F674F), Color(0xFF237358), Color(0xFF1C825B), Color(0xFF239363))))
                    .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).clickable {
                        SoundManager.playClick()
                        if (gid != 0L) navController.openUserProfile(gid, peer?.name ?: "", peer?.avatar ?: "", peer?.royal ?: 0, peer?.vip ?: "")
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(peer?.avatar ?: "", 52.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        peer?.name?.ifBlank { null } ?: "ID:$gid", color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                // 3 dots (profile kholta hai)
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        SoundManager.playClick()
                        if (gid != 0L) navController.openUserProfile(gid, peer?.name ?: "", peer?.avatar ?: "", peer?.royal ?: 0, peer?.vip ?: "")
                    }.padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) { repeat(3) { Box(Modifier.size(11.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF9FF0C4), Color(0xFF5DCB92))))) } }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.width(1.dp).height(46.dp).background(Color(0x3347B07F)))
                Spacer(Modifier.width(8.dp))
                // X (band) - screenshot se cut kiya hua icon
                Image(
                    painterResource(R.drawable.dm_ic_x), "Close",
                    Modifier.size(46.dp).clickable { SoundManager.playClick(); if (onBack != null) onBack() else navController.safePop() },
                    contentScale = ContentScale.Fit
                )
            }
            // header ki neeche wali roshan line + halka saya
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF2CA16C)))
            Box(Modifier.fillMaxWidth().height(4.dp).background(Brush.verticalGradient(listOf(Color(0xFF0D563B), DmBody))))

            // ---- Messages ----
            if (lines.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Say hi \uD83D\uDC4B", color = Color(0xFFBFF3E1), fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item { Spacer(Modifier.height(6.dp)) }
                    itemsIndexed(lines) { i, line ->
                        // Time sirf pehle message par ya 5 minute se zyada gap ke baad, beech mein
                        val prev = lines.getOrNull(i - 1)
                        if (prev == null || line.at - prev.at > 5 * 60 * 1000L) {
                            Text(
                                dmTime(line.at), color = Color(0xFFBFE0D0), fontSize = 15.sp,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), textAlign = TextAlign.Center
                            )
                        }
                        val stk = DmSticker.parse(line.text)?.takeIf { it.kind == "gif" }
                        if (stk != null) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = if (line.fromMe) Arrangement.End else Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!line.fromMe) { AvatarImage(peer?.avatar ?: "", 54.dp); Spacer(Modifier.width(10.dp)) }
                                coil.compose.AsyncImage(
                                    model = stk.url, contentDescription = "Sticker", contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(if (stk.kind == "gif") 110.dp else 64.dp)
                                )
                                if (line.fromMe) { Spacer(Modifier.width(10.dp)); AvatarImage(myAvatar, 54.dp) }
                            }
                            return@itemsIndexed
                        }
                        val giftId = DmGift.parse(line.text)
                        if (giftId != null) {
                            // Gift: tasveer + naam, bubble ke andar
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = if (line.fromMe) Arrangement.End else Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!line.fromMe) { AvatarImage(peer?.avatar ?: "", 54.dp); Spacer(Modifier.width(10.dp)) }
                                Column(
                                    Modifier.clip(RoundedCornerShape(12.dp)).background(if (line.fromMe) DmMineBg else DmScrollBg)
                                        .border(2.dp, if (line.fromMe) DmMineEdge else DmScrollEdge, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    coil.compose.AsyncImage(model = stickerUrl(giftId), contentDescription = "Gift", contentScale = ContentScale.Fit, modifier = Modifier.size(76.dp))
                                    Text((if (line.fromMe) "You sent " else "Sent you ") + DmGift.name(giftId), color = Color(0xFF4A3F2A), fontSize = 14.sp, fontWeight = FontWeight.Black)
                                }
                                if (line.fromMe) { Spacer(Modifier.width(10.dp)); AvatarImage(myAvatar, 54.dp) }
                            }
                            return@itemsIndexed
                        }
                        val roomCard = RoomCard.parse(line.text)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (line.fromMe) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!line.fromMe) {
                                AvatarImage(peer?.avatar ?: "", 54.dp)
                                Spacer(Modifier.width(10.dp))
                            }
                            if (line.fromMe) {
                                // Meri taraf: cream bubble + laal border
                                Box(
                                    Modifier.weight(1f, fill = false).widthIn(max = 260.dp).clip(RoundedCornerShape(10.dp))
                                        .background(DmMineBg).border(2.dp, DmMineEdge, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    if (roomCard != null) RoomCardBubble(roomCard, false)
                                    else DmMessageText(line.text, Color(0xFF4A3F2A), 15.sp)
                                }
                                Spacer(Modifier.width(10.dp))
                                AvatarImage(myAvatar, 54.dp)
                            } else {
                                // Samne wale ki taraf: parchment (scroll) bubble, daayen kinare par hari roll
                                Row(
                                    Modifier.weight(1f, fill = false).widthIn(max = 280.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                                ) {
                                    Box(
                                        Modifier.weight(1f, fill = false)
                                            .background(DmScrollBg).border(2.dp, DmScrollEdge)
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        if (roomCard != null) RoomCardBubble(roomCard, false)
                                        else DmMessageText(line.text, Color(0xFF4A3F2A), 15.sp)
                                    }
                                    Box(
                                        Modifier.width(12.dp).fillMaxHeight().padding(vertical = 0.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Brush.horizontalGradient(listOf(Color(0xFF0F5A2E), Color(0xFF2E8B3A), Color(0xFF0F5A2E))))
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
                }
            }

            // ---- Neeche: Say something (safed box + sticker) | game | gift ----
            // Message likhte waqt (draft khali nahi): game + gift hat jate hain, input bar poori chaudai leti hai
            // aur aakhir mein naya send icon (room_ic_message_send, room wala) aata hai. Khali ho to game + gift wapis.
            // Sab size chhote kiye (bar 50->42dp, icons 54->40dp, emoji 38->28dp, placeholder 20->15sp).
            val typing = draft.isNotBlank()
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF35A773)))
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF1F885F), Color(0xFF167C57), Color(0xFF174B3F))))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color.White).border(1.5.dp, Color(0xFFBFD8CC), RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                        if (draft.isEmpty()) Text("Say something", color = Color(0xFFB4B4B4), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        BasicTextField(
                            value = draft, onValueChange = { if (it.length <= DM_MAX_CHARS) draft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color(0xFF333333), fontSize = 15.sp),
                            visualTransformation = FaceDraftTransformation(),
                            cursorBrush = SolidColor(Color(0xFF333333)),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    // Sticker/emoji button (box ke andar, daayen kinare)
                    Box(
                        Modifier.width(46.dp).fillMaxHeight().background(Color(0xFFB9D0C6))
                            .clickable { SoundManager.playClick(); showStickers = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(painterResource(R.drawable.dm_ic_emoji), "Sticker", Modifier.size(28.dp), contentScale = ContentScale.Fit)
                    }
                }
                if (typing) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).clickable { SoundManager.playClick(); send() },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(painterResource(R.drawable.room_ic_message_send), "Send", Modifier.size(34.dp), contentScale = ContentScale.Fit)
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                    Image(
                        painterResource(R.drawable.dm_ic_game), "Game",
                        Modifier.size(40.dp)
                            .clickable { SoundManager.playClick(); Toast.makeText(context, "Game invite jald aa raha hai", Toast.LENGTH_SHORT).show() },
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.width(6.dp))
                    Image(
                        painterResource(R.drawable.dm_ic_gift), "Gift",
                        Modifier.size(40.dp)
                            .clickable { SoundManager.playClick(); showGifts = true },
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
        if (showStickers) DmStickerSheet(
            onPick = { token ->
                if (DmSticker.parse(token)?.kind == "face") {
                    // Face: message box mein jud jata hai (text ke beech emoji ki tarah), sheet khula rehta hai
                    if (draft.length + token.length <= DM_MAX_CHARS) draft += token
                } else {
                    if (gid != 0L) FriendsStore.sendDm(gid, token)
                    showStickers = false
                }
            },
            onDismiss = { showStickers = false }
        )
        if (showGifts) DmGiftSheet(
            peerName = peer?.name?.ifBlank { null } ?: "ID:$gid",
            onSend = { giftId -> BackendClient.sendDmGift(gid, giftId); showGifts = false },
            onDismiss = { showGifts = false }
        )
    }
}

private fun dmTime(at: Long): String =
    if (at <= 0L) "" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))

// ---- Face (emoji) tokens: bubble mein chhote emoji ki tarah text ke beech mein ----
private val FaceTokenRe = Regex("\\[\\[VPSTK\\|face\\|(face\\d{1,3})\\]\\]")
private const val FACE_GLYPH = "\u263A" // message box mein face ki jagah ek chhota nishan (bubble mein asli face dikhta hai)

@Composable
private fun DmMessageText(text: String, color: Color, fontSize: TextUnit) {
    val matches = FaceTokenRe.findAll(text).toList()
    if (matches.isEmpty()) {
        Text(text, color = color, fontSize = fontSize, fontWeight = FontWeight.Black)
        return
    }
    val inline = HashMap<String, InlineTextContent>()
    val ann = buildAnnotatedString {
        var last = 0
        matches.forEachIndexed { i, m ->
            append(text.substring(last, m.range.first))
            val id = "dmface$i"
            appendInlineContent(id, FACE_GLYPH)
            val url = DmSticker.Ref("face", m.groupValues[1]).url
            inline[id] = InlineTextContent(Placeholder(22.sp, 22.sp, PlaceholderVerticalAlign.TextCenter)) {
                coil.compose.AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp))
            }
            last = m.range.last + 1
        }
        append(text.substring(last))
    }
    Text(ann, color = color, fontSize = fontSize, fontWeight = FontWeight.Black, inlineContent = inline)
}

// Message box mein face token ko ek chhota nishan dikhata hai (raw text wahi rehta hai, sirf dikhawa badalta hai)
private class FaceDraftTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val ms = FaceTokenRe.findAll(raw).toList()
        if (ms.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val starts = IntArray(ms.size) { ms[it].range.first }
        val ends = IntArray(ms.size) { ms[it].range.last + 1 }
        val outStarts = IntArray(ms.size)
        val out = StringBuilder()
        var last = 0
        for (i in ms.indices) {
            out.append(raw, last, starts[i])
            outStarts[i] = out.length
            out.append(FACE_GLYPH)
            last = ends[i]
        }
        out.append(raw, last, raw.length)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var shift = 0
                for (i in ms.indices) {
                    if (offset <= starts[i]) break
                    if (offset < ends[i]) return outStarts[i] + 1
                    shift += 1 - (ends[i] - starts[i])
                }
                return offset + shift
            }
            override fun transformedToOriginal(offset: Int): Int {
                var shift = 0
                for (i in ms.indices) {
                    if (offset <= outStarts[i]) break
                    shift += (ends[i] - starts[i]) - 1
                }
                return offset + shift
            }
        }
        return TransformedText(AnnotatedString(out.toString()), mapping)
    }
}
