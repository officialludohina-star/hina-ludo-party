package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.OfficialLogo
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.CfgBgArt
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.cfgColor
import com.voiceludo.app.ui.common.cfgLabel

// ============================================================================
// Social screen (bottom nav ka "Social" button) — friends / messages.
//
//   Tabs: Facebook Friends | Game Friends | Messages | Recent
//
// Game Friends: dosto ki list (naam + DP + ID), tap par DM chat (DmChatScreen).
// Messages: System / Activity / Friend Requests (aayi hui requests: naam + DP + Accept/Reject)
// aur jin dosto se baat hui unki rows. Data FriendsStore se aata hai (backend friends.go).
// Upar wala search box aur "+" button Search screen (numeric ID se user/room dhoondna) kholte hain.
// ============================================================================

// Saare rang admin panel se badalte hain: Screens > Social > Colors (key: ui_so_*)
private val SoBgTop: Color get() = cfgColor("so_bgTop", Color(0xFF206852))
private val SoBody: Color get() = cfgColor("so_bgBottom", Color(0xFF1F6A4B))
private val SoTabTextOn: Color get() = cfgColor("so_tabTextOn", Color.White)
private val SoTabTextOff: Color get() = cfgColor("so_tabTextOff", Color(0xFF6CC7A6))
private val SoEmptyText: Color get() = cfgColor("so_emptyText", Color(0xFF166B53))
private val SoSearchBg: Color get() = cfgColor("so_searchBg", Color(0xFF1F6952))
private val SoSearchBorder: Color get() = cfgColor("so_searchBorder", Color(0xFF2FA383))
private val SoSearchText: Color get() = cfgColor("so_searchText", Color(0xFF3CC9A2))
private val SoPlusBg: Color get() = cfgColor("so_plusBg", Color(0xFF1D7E5F))
private val SoPlusBorder: Color get() = cfgColor("so_plusBorder", Color(0xFF2FA383))
private val SoPlusIcon: Color get() = cfgColor("so_plusIcon", Color(0xFF7CF0CD))
private val SoContentBg: Color get() = cfgColor("so_contentBg", Color(0xFF208968))
private val SoRowTop: Color get() = cfgColor("so_rowTop", Color(0xFF3FAD88))
private val SoRowBottom: Color get() = cfgColor("so_rowBottom", Color(0xFF3FAD88))
private val SoRowBorder: Color get() = cfgColor("so_rowBorder", Color(0xFF4FBB96))
private val SoRowName: Color get() = cfgColor("so_rowName", Color.White)
private val SoRowSub: Color get() = cfgColor("so_rowSub", Color(0xFFD3F7E9))
private val SoDot: Color get() = cfgColor("so_dot", Color(0xFF3DFF8F))
private val SoBadgeBg: Color get() = cfgColor("so_badge", Color(0xFFE53935))
private val SoAcceptBg: Color get() = cfgColor("so_acceptBg", Color(0xFFFFC000))
private val SoAcceptFg: Color get() = cfgColor("so_acceptFg", Color(0xFF7A4A00))
private val SoRejectBg: Color get() = cfgColor("so_rejectBg", Color(0xFF1A6E58))
private val SoRejectFg: Color get() = cfgColor("so_rejectFg", Color(0xFFBFF3E1))
private val SoTabOn = Color(0xFF1D8B68)
private val SoTabOff = Color(0xFF19694C)
private val SoMsgTop = Color(0xFF22906D)
private val SoMsgBottom = Color(0xFF33C795)
private val SoHdrBg = Color(0xFF2BA87E)
private val SoHdrText = Color(0xFF5CF0B4)
private val SoReqTitle: Color get() = cfgColor("so_reqTitle", Color.White)

@Composable
private fun SoPeopleIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        // peechhe wala (chhota)
        drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.66f, w * 0.36f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.44f, w * 0.52f), size = androidx.compose.ui.geometry.Size(w * 0.46f, w * 0.5f)
        )
        // aage wala (bada)
        drawCircle(color, radius = w * 0.18f, center = Offset(w * 0.34f, w * 0.34f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.06f, w * 0.52f), size = androidx.compose.ui.geometry.Size(w * 0.56f, w * 0.62f)
        )
    }
}

@Composable
private fun SoPlusIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.14f
        drawLine(color, Offset(w * 0.2f, w * 0.5f), Offset(w * 0.8f, w * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, w * 0.2f), Offset(w * 0.5f, w * 0.8f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SoSearchIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.28f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(w * 0.1f))
        drawLine(color, Offset(w * 0.63f, w * 0.63f), Offset(w * 0.88f, w * 0.88f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

// Room ke Messages icon se aaye to Social seedha Messages (chat) tab par khule.
object SocialLaunch {
    var messagesFirst = false
    fun consumeMessagesFirst(): Boolean { val v = messagesFirst; messagesFirst = false; return v }
}

@Composable
fun SocialScreen(navController: NavController) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(if (SocialLaunch.consumeMessagesFirst()) "Messages" else "Game Friends") }
    var showRequests by remember { mutableStateOf(false) }

    // Screen khulte hi dost + requests taza karo (naye push FriendsStore khud pakadta hai).
    LaunchedEffect(Unit) {
        FriendsStore.ensure(context)
        BackendClient.requestFriendList(force = true) // In Room / Watch status khulte hi taaza
    }
    // Game Friends tab khula ho to dost ka "In Room" / "Watch" status har ~15 sec taza hota rahe (screen band = polling band)
    LaunchedEffect(tab) {
        while (tab == "Game Friends") {
            kotlinx.coroutines.delay(15_000)
            BackendClient.requestFriendList(force = true)
        }
    }
    // "In Room" dabane par dost ke room mein seedha (Search ke "Joining room" wale helper se)
    val roomJoiner = rememberRoomJoiner(navController)
    // "Watch" dabane par: server dost ki game ka "watching" bheje to game screen (sirf dekhne ke liye) khulti hai;
    // error aaye (dost game khatam kar chuka, dost nahi, waghera) to toast. 8 sec mein jawab na aaye to intezaar band.
    var watchWaiting by remember { mutableStateOf(false) }
    LaunchedEffect(watchWaiting) {
        if (watchWaiting) {
            kotlinx.coroutines.delay(8_000)
            watchWaiting = false
        }
    }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val watchListener: (ServerMessage) -> Unit = { m ->
            main.post {
                if (m is ServerMessage.Matched && m.spectator) {
                    watchWaiting = false
                    navController.safeNavigate("ludo_game/${m.mode.uppercase()}/${m.players.size}/${m.state.magicOn}/0") { launchSingleTop = true }
                } else if (m is ServerMessage.Err && watchWaiting) {
                    watchWaiting = false
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        BackendClient.addListener(watchListener)
        onDispose { BackendClient.removeListener(watchListener) }
    }
    androidx.activity.compose.BackHandler(enabled = showRequests) { showRequests = false }
    val openChat: (Long) -> Unit = { gid ->
        navController.safeNavigate("vp_dm/$gid") { launchSingleTop = true }
    }

    val openProfile: (ServerMessage.FriendItem) -> Unit = { f ->
        SoundManager.playClick()
        navController.openUserProfile(f.gameId, f.name, f.avatar, f.royal, f.vip)
    }

    val openSearch = {
        SoundManager.playClick()
        navController.safeNavigate("vp_search") { launchSingleTop = true }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SoBgTop, SoBody)))) {
        // Admin: Screens > "Social" — wallpaper / rang (khali = purana hara gradient)
        com.voiceludo.app.ui.common.ConfigScreenBackground("social")
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // ---- Search box + "+" ----
            // Admin: "socSearchBar" — poori search bar + "+" ko upar-neeche / idhar-udhar karo
            Row(
                Modifier.fillMaxWidth().cfgElement("socSearchBar").padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(10.dp))
                        .background(SoSearchBg).border(1.dp, SoSearchBorder, RoundedCornerShape(10.dp))
                        .clickable { openSearch() }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.voiceludo.app.ui.common.CfgIcon("socSearchIcon", 18.dp, 18.dp) { SoSearchIcon(18.dp, SoSearchText) }
                    Spacer(Modifier.width(8.dp))
                    com.voiceludo.app.ui.common.CfgItem("socSearchText", Modifier.weight(1f)) {
                        Text(com.voiceludo.app.ui.common.cfgLabel("socSearchText", "Search friends or group chats"), color = SoSearchText, fontSize = com.voiceludo.app.ui.common.cfgFont("socSearchText", 14).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(width = 48.dp, height = 32.dp).clip(RoundedCornerShape(10.dp))
                        .background(SoPlusBg).border(1.dp, SoPlusBorder, RoundedCornerShape(10.dp))
                        .clickable { openSearch() },
                    contentAlignment = Alignment.Center
                ) { com.voiceludo.app.ui.common.CfgIcon("socPlus", 22.dp, 22.dp) { SoPlusIcon(22.dp, SoPlusIcon) } }
            }

            // ---- Tabs ----
            // Admin: "socTabsRow" — chaaron tabs ki patti upar-neeche / idhar-udhar
            // Tabs ka apna background nahi hota; chuna hua tab daurti roshni (ring) se dikhta hai (Lobby ke Recently/Joined jaisa)
            Row(Modifier.fillMaxWidth().cfgElement("socTabsRow").padding(start = 4.dp, end = 4.dp, top = 4.dp).height(37.dp), verticalAlignment = Alignment.Bottom) {
                listOf("Facebook Friends", "Game Friends", "Messages", "Recent").forEach { t ->
                    val sel = tab == t
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { SoundManager.playClick(); showRequests = false; tab = t },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(if (sel) R.drawable.so_tab_on else R.drawable.so_tab_off), null,
                            Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds
                        )
                        val tabKey = when (t) { "Facebook Friends" -> "socTabFacebook"; "Game Friends" -> "socTabGame"; "Messages" -> "socTabMessages"; else -> "socTabRecent" }
                        com.voiceludo.app.ui.common.CfgItem(tabKey) {
                        Text(
                            com.voiceludo.app.ui.common.cfgLabel(tabKey, t).replace(" ", "\n"),
                            color = if (sel) SoTabTextOn else SoTabTextOff,
                            fontSize = com.voiceludo.app.ui.common.cfgFont(tabKey, 12).sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                            lineHeight = 14.sp
                        )
                        }
                        // Messages tab par lal badge (naye DM ki ginti)
                        if (t == "Messages") {
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) { SoBadge(FriendsStore.totalUnread()) }
                        }
                    }
                }
            }

            // ---- Content ----
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                    .background(if (com.voiceludo.app.ui.common.cfgImage("socContentBg").isBlank()) SoContentBg else Color.Transparent)
            ) {
                // Admin: "socContentBg" — "No friends" wale bade dabbe ke peeche ki image
                CfgBgArt("socContentBg")
                when {
                    showRequests -> SoRequests(onBack = { showRequests = false }, onOpenProfile = openProfile)
                    tab == "Messages" -> SoMessages(
                        onToast = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                        onOpenRequests = { showRequests = true },
                        onOpenChat = openChat,
                        onOpenProfile = openProfile
                    )
                    tab == "Recent" -> SoEmpty(cfgLabel("socEmptyRecent", "No records"), "socEmptyRecent")
                    tab == "Game Friends" -> SoFriends(
                        onOpenChat = openChat, onOpenProfile = openProfile,
                        onEnterRoom = { rid -> SoundManager.playClick(); roomJoiner.join(rid) },
                        onWatch = { f -> SoundManager.playClick(); if (!watchWaiting) { watchWaiting = true; BackendClient.watchFriendGame(f.gameId, f.watchId) } }
                    )
                    else -> SoEmpty(com.voiceludo.app.ui.common.cfgLabel("socEmptyFriends", "No friends"), "socEmptyFriends")
                }
            }

            // ---- Bottom nav (Social active) ----
            LobbyBottomNav(active = "navSocial", onSelect = { key ->
                when (key) {
                    "navChat" -> {
                        if (!navController.popBackStack("vp_party", false)) {
                            navController.safeNavigate("vp_party") {
                                popUpTo("vp_social") { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                    "navEvents" -> navController.safeNavigate("vp_events") { popUpTo("vp_home"); launchSingleTop = true }
                    else -> {
                        // Battle -> home par wapas
                        if (!navController.popBackStack("vp_home", false)) {
                            navController.safePop()
                        }
                    }
                }
            })
        }
        // Admin ke extra icon / image / text / button (Screens > Social)
        com.voiceludo.app.ui.common.ConfigScreenElements("social", navController)
        if (roomJoiner.joining) com.voiceludo.app.ui.common.LoadingOverlay("Joining room...")
    }
}

@Composable
private fun SoEmpty(text: String, key: String) {
    Column(
        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        com.voiceludo.app.ui.common.CfgIcon("socEmptyIcon", 120.dp, 120.dp) { SoPeopleIcon(120.dp, SoEmptyText) }
        Spacer(Modifier.height(10.dp))
        com.voiceludo.app.ui.common.CfgItem(key) { Text(text, color = SoEmptyText, fontSize = com.voiceludo.app.ui.common.cfgFont(key, 30).sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun SoFriends(
    onOpenChat: (Long) -> Unit, onOpenProfile: (ServerMessage.FriendItem) -> Unit,
    onEnterRoom: (String) -> Unit, onWatch: (ServerMessage.FriendItem) -> Unit
) {
    val list = FriendsStore.friends
    if (list.isEmpty()) {
        SoEmpty(if (FriendsStore.loaded) cfgLabel("socEmptyGame", "No friends") else cfgLabel("socLoading", "Loading..."), if (FriendsStore.loaded) "socEmptyGame" else "socLoading")
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().background(SoHdrBg).padding(horizontal = 10.dp, vertical = 12.dp)) {
                Text("Number of friends:${list.size}/300", color = SoHdrText, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(list, key = { it.gameId }) { f ->
                    SoPersonRow(f, "", showDot = true, onClick = { onOpenChat(f.gameId) }, onAvatarClick = { onOpenProfile(f) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SoBadge(FriendsStore.unreadOf(f.gameId))
                            Spacer(Modifier.width(6.dp))
                            // Dost kisi room ke andar ho to hi "In Room" (tap = seedha usi room mein) — room mein nahi to kuch nahi
                            if (f.roomId.isNotBlank()) {
                                SoImgBtn(R.drawable.so_btn_inroom, 120, 76, "In Room") { onEnterRoom(f.roomId) }
                                Spacer(Modifier.width(6.dp))
                            }
                            // Dost Ludo game khel raha ho to hi "Watch" (tap = uska game dekhne)
                            if (f.inGame && f.watchId.isNotBlank()) {
                                SoImgBtn(R.drawable.so_btn_watch, 120, 76, "Watch") { onWatch(f) }
                                Spacer(Modifier.width(6.dp))
                            }
                            SoImgBtn(R.drawable.so_btn_message, 122, 78, "Message") { onOpenChat(f.gameId) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoRequests(onBack: () -> Unit, onOpenProfile: (ServerMessage.FriendItem) -> Unit) {
    val reqs = FriendsStore.requests
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().clickable { SoundManager.playClick(); onBack() }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("\u2039", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            com.voiceludo.app.ui.common.CfgItem("socTitleRequests") { Text(cfgLabel("socTitleRequests", "Friend Requests"), color = SoReqTitle, fontSize = com.voiceludo.app.ui.common.cfgFont("socTitleRequests", 20).sp, fontWeight = FontWeight.Black) }
        }
        if (reqs.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { SoEmpty(cfgLabel("socEmptyRequests", "No requests"), "socEmptyRequests") }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(reqs, key = { it.gameId }) { r ->
                    SoPersonRow(r, "ID:${r.gameId}", showDot = false, onClick = null, onAvatarClick = { onOpenProfile(r) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.voiceludo.app.ui.common.CfgItem("socBtnReject") { SoSmallBtn(cfgLabel("socBtnReject", "Reject"), SoRejectBg, SoRejectFg) { FriendsStore.reject(r.gameId) } }
                            Spacer(Modifier.width(6.dp))
                            com.voiceludo.app.ui.common.CfgItem("socBtnAccept") { SoSmallBtn(cfgLabel("socBtnAccept", "Accept"), SoAcceptBg, SoAcceptFg) { FriendsStore.accept(r.gameId) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoSmallBtn(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(bg)
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1) }
}

// Screenshot se kata hua button (Message peela / In Room, Watch hara) — image mein hi likha hua hai, size px/2.2 dp
@Composable
private fun SoImgBtn(res: Int, wPx: Int, hPx: Int, desc: String, onClick: () -> Unit) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(res),
        contentDescription = desc,
        modifier = Modifier.size((wPx / 2.2f).dp, (hPx / 2.2f).dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { SoundManager.playClick(); onClick() }
    )
}

@Composable
private fun SoBadge(count: Int) {
    if (count > 0) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(SoBadgeBg), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun SoMessages(onToast: (String) -> Unit, onOpenRequests: () -> Unit, onOpenChat: (Long) -> Unit, onOpenProfile: (ServerMessage.FriendItem) -> Unit) {
    val reqCount = FriendsStore.requests.size
    val chats = FriendsStore.chatPeers()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { SoMessageRow("socMsgIconSystem", "socMsgSystem", R.drawable.so_system, cfgLabel("socMsgSystem", "System"), PARTY_WELCOME_TEXT) { onToast("No new system messages.") } }
        item { SoMessageRow("socMsgIconActivity", "socMsgActivity", R.drawable.so_activity, cfgLabel("socMsgActivity", "Activity"), "No new activity.") { onToast("No new activity.") } }
        item {
            SoMessageRow(
                "socMsgIconRequests", "socMsgRequests", R.drawable.so_requests, cfgLabel("socMsgRequests", "Friend Requests"),
                if (reqCount > 0) "$reqCount new request" + (if (reqCount > 1) "s" else "") else "",
                badge = reqCount
            ) { if (reqCount > 0) onOpenRequests() else onToast("No new friend requests.") }
        }
        items(chats, key = { it.gameId }) { p ->
            SoPersonRow(p, FriendsStore.lastText(p.gameId), showDot = false, msgStyle = true, time = soTime(p.at), onClick = { onOpenChat(p.gameId) }, onAvatarClick = { onOpenProfile(p) }) {
                SoBadge(FriendsStore.unreadOf(p.gameId))
            }
        }
    }
}

// Ek dost / request ki row: DP + naam + niche chhota text (ID ya aakhri message) + right side par kuch bhi (badge/buttons).
// Admin: rang (Social > Colors) aur row ki peeche wali image (socRowBg).
@Composable
private fun SoPersonRow(
    item: ServerMessage.FriendItem, subtitle: String, showDot: Boolean, onClick: (() -> Unit)?,
    msgStyle: Boolean = false, time: String = "",
    onAvatarClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (msgStyle) Brush.verticalGradient(listOf(SoMsgTop, SoMsgBottom)) else Brush.verticalGradient(listOf(SoRowTop, SoRowBottom)))
            .border(1.dp, SoRowBorder, RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable { SoundManager.playClick(); onClick() } else Modifier)
    ) {
        CfgBgArt("socRowBg")
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                // Sirf DP gol clip + tap (Royal crown / VIP tag bahar nikle hue hain, unhe clip nahi karna)
                Box(if (onAvatarClick != null) Modifier.clip(CircleShape).clickable { SoundManager.playClick(); onAvatarClick() } else Modifier) {
                    AvatarImage(item.avatar, 44.dp)
                }
                if (showDot && item.online) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape)
                            .background(SoDot).border(1.5.dp, Color.White, CircleShape)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Naam ke aage: pehle Royal crown, phir VIP tag (jis ke paas hai usi ko). DP par ab kuch nahi.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name, color = SoRowName, fontSize = 15.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.royal in 1..5) {
                        Spacer(Modifier.width(6.dp))
                        RoyalCrown(item.royal, 20.dp)
                    }
                    if (item.vip.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        VipTag(item.vip, 18.dp)
                    }
                    if (item.officialUser) {
                        Spacer(Modifier.width(4.dp))
                        OfficialLogo(height = 18.dp)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = SoRowSub, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (time.isNotBlank()) Text(time, color = SoRowSub, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Top))
            trailing()
        }
    }
}

@Composable
private fun SoMessageRow(iconKey: String, titleKey: String, iconRes: Int, title: String, subtitle: String, badge: Int = 0, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(SoMsgTop, SoMsgBottom)))
            .border(1.dp, SoRowBorder, RoundedCornerShape(8.dp))
            .clickable { SoundManager.playClick(); onClick() }
    ) {
        CfgBgArt("socRowBg")
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            com.voiceludo.app.ui.common.CfgIcon(iconKey, 38.dp, 38.dp) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(iconRes), null, Modifier.size(38.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                com.voiceludo.app.ui.common.CfgItem(titleKey) { Text(title, color = SoRowName, fontSize = com.voiceludo.app.ui.common.cfgFont(titleKey, 17).sp, fontWeight = FontWeight.Black) }
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = SoRowSub, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            SoBadge(badge)
        }
    }
}

private fun soTime(at: Long): String =
    if (at <= 0L) "" else java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(if (at < 100000000000L) at * 1000 else at))
