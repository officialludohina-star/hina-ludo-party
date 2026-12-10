package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import com.voiceludo.app.ui.common.OfficialLogo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room mein kisi ki DP par tap -> neeche saaf dark card, DP card ke upar ke kinare par aadhi bahar (banner nahi):
//   DP (ban ho to uske upar 🚫), naam, ID (copy), [role chip] [ID level] [gender]
//   Apni DP par tap   : sirf "Magic Card"  (role asli: Owner / Admin / Member / Guest)
//   Dusre ki DP par   : "Send Gifts" + "Magic Card" + (dost hai to "Message", warna "Add Friend")
//   Owner/Admin ko (upar) : Set Role (member banne ki invitation), Invite to Mic, Ban / Unban, Remove from Room
// Kick / Ban ka asal kaam backend (party.go "kick" / "ban" / "unban" / "admin_add" / "admin_remove") karta hai:
//   Remove from Room : banda room se bahar, 2 ghante ya 1 saal tak wapas nahi aa sakta
//   Ban              : room mein rehta hai lekin mic par nahi aa sakta aur friend add nahi kar/ho sakta
// Gender + level server se aate hain (party_user_card), jab tak na aayein gender/level chhupe rehte hain.
// ============================================================================
// DP + moon frame ka dabba (card ke upar ke kinare par aadhi bahar)
private val UcDpBox = 96.dp
private val UcTop = Color(0xFF101D23)
private val UcBottom = Color(0xFF192844)
private val UcEdge = listOf(Color(0xFF1D2B37), Color(0xFF172A40), Color(0xFF152739), Color(0xFF101D23))
private val UcLine = Color(0x33FFFFFF)
private val UcTile = Color(0xFF173A5E)
private val UcTileLine = Color(0xFF2C6AA3)

@Composable
private fun UcPill(text: String, modifier: Modifier = Modifier, gold: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(19.dp))
            .background(if (gold) Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF2A922))) else Brush.horizontalGradient(listOf(UcTile, UcTile)))
            .border(1.dp, if (gold) Color(0x00000000) else UcTileLine, RoundedCornerShape(19.dp))
            .clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (gold) Color(0xFF3A2400) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1) }
}

private fun roleLabel(role: String): String = when (role) {
    "owner" -> "Owner"
    "deputy" -> "Deputy Owner"
    "admin" -> "Admin"
    "member" -> "Member"
    else -> "Guest"
}

private fun roleChipRes(role: String): Int = when (role) {
    "owner" -> R.drawable.uc_chip_owner
    "deputy" -> R.drawable.uc_chip_deputy
    "admin" -> R.drawable.uc_chip_admin
    "member" -> R.drawable.uc_chip_member
    else -> R.drawable.uc_chip_guest
}

private fun roleIconRes(role: String): Int = when (role) {
    "owner" -> R.drawable.uc_role_owner
    "deputy" -> R.drawable.uc_role_deputy
    "admin" -> R.drawable.uc_role_admin
    "member" -> R.drawable.uc_role_member
    else -> R.drawable.uc_role_guest
}

private fun roleColor(role: String): Color = when (role) {
    "owner" -> Color(0xFFFFC21A)
    "deputy" -> Color(0xFF4FB8FF)
    "admin" -> Color(0xFF3FD3FF)
    "member" -> Color(0xFF3FE0B0)
    else -> Color(0xFFB8B8D8)
}

// DP ke upar chhota 🚫 (ban lagne par) — card, upar ki DP list, sab jagah wahi.
@Composable
internal fun BanBadge(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    // Banned user ki DP par naya ban icon (room_ic_ban.webp, user ka bheja hua) - pehle text emoji kale gole par tha
    Image(painterResource(R.drawable.room_ic_ban), "Banned", modifier.size(size), contentScale = ContentScale.Fit)
}

@Composable
internal fun RoomUserCardSheet(
    user: ServerMessage.PartyUser,
    st: ServerMessage.PartyState?,
    onDismiss: () -> Unit,
    onMessage: (Long) -> Unit = {},
    onSendGift: (Long) -> Unit = {},
    onOpenProfile: (ServerMessage.PartyUser) -> Unit = {},
    onMention: (ServerMessage.PartyUser) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val me = BackendClient.gameId
    val isSelf = user.gameId != 0L && user.gameId == me
    val iAmAdmin = st?.isAdmin == true
    val iAmOwner = st?.isOwner == true
    val iAmOfficial = st?.isOfficial == true // Official: kisi bhi room mein owner jaisa (admin par bhi tools)
    // Apni card par role hamesha asli (is room mein meri haisiyat): Owner > Admin > Member > Guest
    val baseRole = if (isSelf) when {
        iAmOwner -> "owner"
        iAmAdmin -> "admin"
        st?.isMember == true -> "member"
        else -> "guest"
    } else user.role
    // Deputy Owner (server: role "admin" + deputy) — card par "Deputy Owner" likha aata hai, "Admin" nahi
    val shownRole = if (baseRole == "admin" && user.deputy) "deputy" else baseRole
    val canManage = iAmAdmin && !isSelf && user.role != "owner" && (user.role != "admin" || iAmOwner || iAmOfficial)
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
    // Gender + ID level (server se; aane tak null)
    val cachedCard = com.voiceludo.app.net.UserCardCache.map[user.gameId]
    var cardGender by remember(user.gameId) { mutableStateOf<String?>(cachedCard?.gender) }
    var cardLevel by remember(user.gameId) { mutableStateOf<Long?>(cachedCard?.level) }
    // Royal crown (1..5) aur VIP tag — pehle room list se, phir server ke card jawab se
    var cardRoyal by remember(user.gameId) { mutableStateOf(if (user.royal > 0) user.royal else (cachedCard?.royal ?: 0)) }
    var cardVip by remember(user.gameId) { mutableStateOf(user.vip.ifBlank { cachedCard?.vip.orEmpty() }) }
    // Official ID: server ka flag (sirf us user ke card par logo)
    var cardOfficial by remember(user.gameId) { mutableStateOf(cachedCard?.official ?: false) }

    // Add Friend ka jawab (Friend request sent / already friends / banned ...) toast mein;
    // aur is user ke gifts (card kholte hi mangao, naya gift aane par dobara)
    DisposableEffect(user.gameId) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.FriendResult && m.action == "request" && m.gameId == user.gameId) {
                main.post { Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show() }
            } else if (m is ServerMessage.PartyUserCard && m.gameId == user.gameId) {
                main.post { cardGender = m.gender; cardLevel = m.level; cardRoyal = m.royal; cardVip = m.vip; cardOfficial = m.officialUser }
            } else if (m is ServerMessage.PartyUserGifts && m.gameId == user.gameId) {
                main.post { recvGifts = m.gifts; recvTotal = m.total; recvLoaded = true }
            } else if (m is ServerMessage.PartyGift && m.toGameId == user.gameId) {
                main.post { BackendClient.partyUserGifts(user.gameId) }
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyUserGifts(user.gameId)
        BackendClient.partyUserCard(user.gameId, force = true) // cache se pehle dikhta hai, phir server ka taaza (Official / Crown turant)
        onDispose { BackendClient.removeListener(l) }
    }
    val maxCardH = (LocalConfiguration.current.screenHeightDp * 0.85f).dp

    Box(
        Modifier.fillMaxSize().background(Color(0xB0000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Wrapper: DP card ke upar wale kinare par aadhi bahar baithti hai (room nazar aata hai),
        // isliye DP card ke clip se bahar, alag rakhi hai.
        Box(Modifier.fillMaxWidth()) {
        // Profile Card (diamonds se khareeda, soon_items.go): panel ke upar poori chaurai mein (2:1) animated card,
        // DP us ke aage. Card ka neeche wala hissa panel ke peeche chhupta hai; neeche halka andhera taake panel mein mil jaye.
        val pcFile = profileCardFileOf(com.voiceludo.app.net.SoonStore.cardOf(user.gameId))
        Column(
            Modifier.fillMaxWidth() // screenshot mein panel ka upar ka kinara seedha hai (gol kone nahi)
                // Panel ka background (screenshot se naapa): upar patli neeli kinari, beech mein ek jaisa dark teal,
                // neeche ~60dp ka gehra navy gradient
                .background(UcTop)
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val edgeH = 5.dp.toPx()
                    val botH = minOf(62.dp.toPx(), h)
                    drawRect(
                        Brush.verticalGradient(listOf(UcTop, UcBottom), startY = h - botH, endY = h),
                        topLeft = Offset(0f, h - botH), size = Size(w, botH)
                    )
                    drawRect(
                        Brush.verticalGradient(UcEdge, startY = 0f, endY = edgeH),
                        topLeft = Offset.Zero, size = Size(w, edgeH)
                    )
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding()
                .heightIn(max = maxCardH)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // DP ka neeche wala aadha hissa isi jagah par aata hai
            Spacer(Modifier.height(UcDpBox / 2 + 8.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // VIP tag: DP ke neeche, naam ke upar (original app jaisa); naam aur baaki sab neeche khisak jaate hain
            if (cardVip.isNotBlank() || cardRoyal in 1..5) {
                DpBadgeRow(cardRoyal, cardVip, vipSize = 36.dp, royalSize = 32.dp)
                Spacer(Modifier.height(4.dp))
            }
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
                GameIdLabel(user.gameId, 14.sp, Color(0xFFB9BCE8), FontWeight.Bold) // chhota ID = ID badge GIF
                Spacer(Modifier.width(6.dp))
                Text("\u2398", color = Color(0xFFB9BCE8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            // ---- Role chip, ID level, gender (screenshot jaisa ek line) ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Owner/Admin/Member chip ab LEFT side par; uski purani jagah (icon ke bagal) par Official logo
                Image(painterResource(roleChipRes(shownRole)), roleLabel(shownRole), Modifier.height(22.dp))
                Image(painterResource(roleIconRes(shownRole)), null, Modifier.height(24.dp))
                // Official logo: role icon ke bagal mein, level se pehle (sirf Official ID par)
                if (cardOfficial) OfficialLogo(height = 22.dp)
                cardLevel?.let { UcLevelBadge(it) }
                cardGender?.let { UcGenderBadge(it) }
                if (user.banned) {
                    Text(
                        "Banned", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFE05A5A)).padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            // ---- Neeche ki row ----
            //   apni card : sirf Magic Card
            //   dusre ki  : Send Gifts | Magic Card | Message (dost) ya Add Friend (dost nahi)
            val canFriendAction = !isSelf && user.gameId != 0L
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                if (!isSelf && user.gameId != 0L) {
                    UcAction(R.drawable.uc_ic_gift, "Send Gifts") { onDismiss(); onSendGift(user.gameId) }
                }
                UcAction(R.drawable.uc_ic_magic, "Magic Card") {
                    // Magic Card sirf mic par baithe user par lagta hai: mic par nahi to sheet kholne ke bajaye seedha bata do
                    // (warna card chun kar "Use" dabane ke baad server mana karta tha).
                    val onMic = st?.seats?.any { it.taken && it.gameId == user.gameId } == true
                    when {
                        user.gameId == 0L -> {}
                        !onMic -> Toast.makeText(
                            context,
                            if (isSelf) "Take a mic seat first to use a Magic Card" else "${user.name} is not on a mic. Magic Cards work only on mic seats.",
                            Toast.LENGTH_SHORT
                        ).show()
                        else -> { onDismiss(); MagicStore.open(user.gameId) }
                    }
                }
                if (canFriendAction && (isFriend || !user.banned)) {
                    if (isFriend) {
                        UcAction(R.drawable.uc_ic_message, "Message") { onDismiss(); onMessage(user.gameId) }
                    } else {
                        UcAction(R.drawable.uc_ic_addfriend, "Add Friend") { BackendClient.sendFriendRequest(user.gameId); onDismiss() }
                    }
                }
            }

            // ---- Owner / Admin ke tools ----
            // Official ID par kick / ban / remove ke tools nahi dikhte (server par bhi block hai)
            if (canManage && !cardOfficial) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(UcLine))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Set Role: us user ko room ka member banne ki invitation (bhejna free; join karna uski marzi)
                    UcTileBtn(R.drawable.uc_ic_setrole, "Set Role", Modifier.weight(1f)) {
                        if (user.role == "member" || user.role == "admin" || user.role == "owner") {
                            Toast.makeText(context, "${user.name} is already a member", Toast.LENGTH_SHORT).show()
                        } else {
                            BackendClient.partyMemberInvite(user.gameId)
                            Toast.makeText(context, "Invitation sent", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    }
                    // Invite to Mic: pehli khali (unlocked) mic par invitation; wo Accept kare to mic par baithta hai
                    UcTileBtn(R.drawable.uc_ic_invitemic, "Invite to Mic", Modifier.weight(1f)) {
                        val shown = st?.seatsShown ?: 10
                        val onMicAlready = st?.seats?.any { it.taken && it.gameId == user.gameId } == true
                        val freeSeat = st?.seats?.firstOrNull { !it.taken && !it.locked && it.seat < shown }?.seat
                        when {
                            onMicAlready -> Toast.makeText(context, "${user.name} is already on the mic", Toast.LENGTH_SHORT).show()
                            freeSeat == null -> Toast.makeText(context, "No free mic available", Toast.LENGTH_SHORT).show()
                            else -> {
                                BackendClient.partyInvite(freeSeat, user.gameId)
                                Toast.makeText(context, "Invitation sent", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        }
                    }
                    if (user.banned) {
                        UcTileBtn(R.drawable.uc_ic_ban, "Unban", Modifier.weight(1f)) { BackendClient.partyBan(user.gameId, false); onDismiss() }
                    } else {
                        UcTileBtn(R.drawable.uc_ic_ban, "Ban", Modifier.weight(1f)) { confirm = "ban" }
                    }
                    UcTileBtn(R.drawable.uc_ic_remove, "Remove from Room", Modifier.weight(1f)) { showKickChoice = true }
                }
                // Owner (aur Official): Admin / Deputy Owner banao. Deputy Owner hi (owner ke ilawa) YouTube chala sakta hai.
                if ((iAmOwner || iAmOfficial) && (user.role == "member" || user.role == "admin")) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UcPill(if (user.role == "admin") "Remove Admin" else "Make Admin", Modifier.weight(1f)) {
                            confirm = if (user.role == "admin") "admin_remove" else "admin_add"
                        }
                        UcPill(if (user.deputy) "Remove Deputy Owner" else "Make Deputy Owner", Modifier.weight(1f), gold = true) {
                            confirm = if (user.deputy) "deputy_remove" else "deputy_add"
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            }
        }
        // ---- DP + moon frame (screenshot se crop): card ke upar ke kinare par, aadhi bahar ----
        // Frame ki photo wali jagah khali (transparent) hai; DP (0.72 size) uske neeche, frame upar.
        // Profile Card ab DP + frame ke NEECHE tak aata hai (pehle panel ke kinare par, DP ke beech mein khatam ho jata tha):
        // card ka neeche wala kinara = frame ke neeche (UcDpBox / 2 + 8dp), aakhri hissa halka ho kar panel mein mil jata hai.
        // Panel ke baad, DP se pehle draw hota hai — DP aur frame card ke upar rehte hain.
        if (pcFile != null) {
            Box(
                // 2.4:1 — pehle 2:1 (bahut upar tak), 3:1 (bahut crop). Beech wala: sher / cheete ke sar + taj poore, upar kam.
                Modifier.align(Alignment.TopCenter).fillMaxWidth().aspectRatio(2.4f)
                    .graphicsLayer { translationY = -size.height + (UcDpBox / 2 + 8.dp).toPx() }
            ) {
                AssetSvgAnim("profilecard/$pcFile.svg", Modifier.fillMaxSize(), cover = true)
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(0.3f).align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color(0x00101D23), Color(0x99101D23), UcTop)))
                )
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-UcDpBox / 2)).size(UcDpBox)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    SoundManager.playClick(); onDismiss(); onOpenProfile(user.copy(royal = cardRoyal, vip = cardVip))
                },
            contentAlignment = Alignment.Center
        ) {
            // Laga hua profile frame (server se)
            val cardFrame = com.voiceludo.app.net.FrameStore.frameOf(user.gameId)
            val hasCardFrame = cardFrame.isNotBlank() && cardFrame != FrameCatalog.CLASSIC
            // Frame ho to frame ka poora size = UcDpBox (DP ke barabar), DP uske andar wali gol jagah mein
            if (hasCardFrame) AvatarImage(user.avatar, frameFitPhoto(cardFrame, UcDpBox, UcDpBox), user.gameId)
            else AvatarImage(user.avatar, UcDpBox * 0.9f, user.gameId)
            if (cardFrame.isNotBlank()) {
                FrameOverlay(cardFrame, frameFitPhoto(cardFrame, UcDpBox, UcDpBox))
                Box(
                    Modifier.size(UcDpBox * 0.9f).clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            SoundManager.playClick(); onDismiss(); onOpenProfile(user.copy(royal = cardRoyal, vip = cardVip))
                        }
                )
            }
            if (user.banned) BanBadge(28.dp, Modifier.align(Alignment.TopEnd))
        }
        // @ mention: profile (DP) ki left side par chhota symbol; tap karo to is user ka naam chat box mein @naam ban kar aa jata hai
        if (!isSelf && user.gameId != 0L) {
            Image(
                painterResource(R.drawable.uc_ic_mention), "Mention",
                Modifier.align(Alignment.TopStart).offset(x = 26.dp, y = (-18).dp).size(40.dp).clip(CircleShape)
                    .clickable { SoundManager.playClick(); onDismiss(); onMention(user) }
            )
        }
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
        "deputy_add" -> RoomConfirmDialog(
            "Deputy Owner", "Make ${user.name} the deputy owner? They will be an admin and can also play YouTube in this room.", "Yes",
            { confirm = "" }
        ) { BackendClient.partyAdminGame("deputy_add", user.gameId); confirm = ""; onDismiss() }
        "deputy_remove" -> RoomConfirmDialog(
            "Remove Deputy Owner", "${user.name} will stay an admin but can no longer play YouTube.", "Remove",
            { confirm = "" }
        ) { BackendClient.partyAdminGame("deputy_remove", user.gameId); confirm = ""; onDismiss() }
        "admin_remove" -> RoomConfirmDialog(
            "Remove Admin", "Remove ${user.name} from admins?", "Remove",
            { confirm = "" }
        ) { BackendClient.partyAdminGame("admin_remove", user.gameId); confirm = ""; onDismiss() }
    }
}

// ID level: level ke hisaab se shield (1-9 hara, 10-19 firozi, 20-29 neela, 30-39 jamni, 40-49 pankh, 50-59 laal, 60-69, 70-89, 90+),
// aur level ka number theek shield ke andar beech mein likha hota hai.
internal fun levelIconRes(level: Long): Int = when {
    level >= 90 -> R.drawable.icon_level_91_95_ic
    level >= 70 -> R.drawable.icon_level_70_89_ic
    level >= 60 -> R.drawable.icon_level_60_69_ic
    level >= 50 -> R.drawable.icon_level_50_59_ic
    level >= 40 -> R.drawable.icon_level_40_49_ic
    level >= 30 -> R.drawable.icon_level_30_39_ic
    level >= 20 -> R.drawable.icon_level_20_29_ic
    level >= 10 -> R.drawable.icon_level_10_19_ic
    else -> R.drawable.icon_level_1_9_ic
}

@Composable
internal fun LevelBadge(level: Long, height: androidx.compose.ui.unit.Dp = 26.dp) {
    val digits = level.toString().length
    // Number shield ke andar wali jagah mein hi rahe: height ke hisaab se size (3 digit mein thoda chhota)
    val textSize = with(androidx.compose.ui.platform.LocalDensity.current) { (height * (if (digits >= 3) 0.28f else 0.38f)).toSp() }
    Box(contentAlignment = Alignment.Center) {
        Image(painterResource(levelIconRes(level)), null, Modifier.height(height))
        Text(
            "$level", color = Color.White, fontSize = textSize, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(0f, 1f), 3f))
        )
    }
}

@Composable
private fun UcLevelBadge(level: Long) = LevelBadge(level, 26.dp)

// Gender: screenshot wale gol icon (female gulabi, male neela)
@Composable
private fun UcGenderBadge(gender: String) {
    Image(
        painterResource(if (gender == "female") R.drawable.uc_ic_gender_f else R.drawable.uc_ic_gender_m),
        gender, Modifier.height(24.dp)
    )
}

// Upar wali row ka plain action (icon + label)
@Composable
private fun UcAction(iconRes: Int, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(iconRes), label, Modifier.height(52.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

// Neeche wali management row ka tile (nila dabba, icon + label)
@Composable
private fun UcTileBtn(iconRes: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(76.dp).clip(RoundedCornerShape(12.dp)).background(UcTile)
            .border(1.dp, UcTileLine, RoundedCornerShape(12.dp))
            .clickable { SoundManager.playClick(); onClick() }.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(painterResource(iconRes), label, Modifier.height(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = Color(0xFF7FC4FF), fontSize = 12.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}
