package com.voiceludo.app.ui.voiceparty

import com.voiceludo.app.ui.common.OfficialLogo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.cfgOverride
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// Room ke DP par tap -> 2 screens (backend party.go "party_info" / "party_admin" / "party_member" / "party_moment"):
//   1) RoomPanelOverlay    : Profile | Members | Moments (dark blue)
//   2) RoomSettingsOverlay : Settings (mint) — Mic permission, Messaging restrictions, Keyword blocking,
//                            Admin permission, Membership fee, Auto remove, Remove members, Blocked list, Operation records
// Dono PartyRoomScreen ke upar overlay ki tarah khulti hain (room, mic aur voice chalte rehte hain).
// ============================================================================

// ---- Panel colors ----
private val PnBg: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_bg", Color(0xFF101F26))
private val PnBar: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_bar", Color(0xFF111F2A))
private val PnCard: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_card", Color(0xFF112232))
private val PnBlue: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_blue", Color(0xFF2F86D6))
private val PnHint: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_hint", Color(0xFF8FA3B8))
private val PnGold: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_gold", Color(0xFFFFC21A))
private val PnGreen: Color get() = com.voiceludo.app.ui.common.cfgColor("pn_green", Color(0xFF2E9B52))

// ---- Settings colors ----
private val StTop: Color get() = com.voiceludo.app.ui.common.cfgColor("st_top", Color(0xFF0F5446))
private val StBottom: Color get() = com.voiceludo.app.ui.common.cfgColor("st_bottom", Color(0xFF1F8A6A))
private val StCard: Color get() = com.voiceludo.app.ui.common.cfgColor("st_card", Color(0xFFE3FBF3))
private val StText: Color get() = com.voiceludo.app.ui.common.cfgColor("st_text", Color(0xFF2F7A62))
private val StHint: Color get() = com.voiceludo.app.ui.common.cfgColor("st_hint", Color(0xFF8CC4B0))
private val StAccent: Color get() = com.voiceludo.app.ui.common.cfgColor("st_accent", Color(0xFF4CC9A0))
private val StHeadText: Color get() = com.voiceludo.app.ui.common.cfgColor("st_headText", Color(0xFF7CF0CD))
private val StHeadBar: Color get() = com.voiceludo.app.ui.common.cfgColor("st_headBar", Color(0x33000000))
private val StCardBorder: Color get() = com.voiceludo.app.ui.common.cfgColor("st_cardBorder", Color(0xFFBFE9DA))
private val StDivider: Color get() = com.voiceludo.app.ui.common.cfgColor("st_divider", Color(0x884CC9A0))
private val StDanger: Color get() = com.voiceludo.app.ui.common.cfgColor("st_danger", Color(0xFFE05A5A))
private val StSmallBtnText: Color get() = com.voiceludo.app.ui.common.cfgColor("st_btnText", Color.White)

private fun rsToast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

// ============================================================================
// Upgrade Room — Standard se Villa tak. Tier chuno, capacity dekho, owner diamonds se upgrade kare.
// Tiers ka data server se aata hai (party_tier.go), yahan sirf dikhaya jata hai.
// Apni tasveerein lagani hon to drawable mein room_tier_0 ... room_tier_5 naam se daal do; warna emoji dikhte hain.
// ============================================================================
private val TierEmoji = listOf("\uD83D\uDC8D", "\uD83D\uDCFF", "\uD83D\uDD2E", "\uD83D\uDECB", "\uD83C\uDFF0", "\uD83D\uDC51")
private val TierColors = listOf(
    Color(0xFFBDEFCB) to Color(0xFF7ED69A), Color(0xFFB9ECFA) to Color(0xFF5CC8E8), Color(0xFF8EEBDD) to Color(0xFF2FC1B0),
    Color(0xFFD9C8FA) to Color(0xFF9C84E8), Color(0xFFFFE680) to Color(0xFFF5B82E), Color(0xFFFFB38A) to Color(0xFFE5533D)
)

// Fayde ki ek line: rang-birangi gol tikiya mein emoji (kata hua icon nahi) + mota title + chhota matan
@Composable
private fun TierInfoRow(emoji: String, tint: Color, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 22.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFF16473A), fontSize = 16.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(2.dp))
            Text(text, color = Color(0xFF4F7D6E), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
        }
    }
}

// Tier ki tasveer: saaf gol kono wala card (tasveer poori bhar kar, koi safed kata hua kinaara nahi)
@Composable
private fun TierArt(i: Int, size: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val (c1, c2) = TierColors[i.coerceIn(0, TierColors.size - 1)]
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(Brush.verticalGradient(listOf(c1, c2))),
        contentAlignment = Alignment.Center
    ) {
        val resId = remember(i) { context.resources.getIdentifier("room_tier_$i", "drawable", context.packageName) }
        if (resId != 0) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(resId), contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Text(TierEmoji[i.coerceIn(0, TierEmoji.size - 1)], fontSize = (size.value * 0.42f).sp)
        }
    }
}

@Composable
private fun RoomUpgradeDialog(info: ServerMessage.PartyInfo, onClose: () -> Unit) {
    val context = LocalContext.current
    val tiers = info.tiers
    var sel by remember { mutableStateOf(info.tier.coerceIn(0, (tiers.size - 1).coerceAtLeast(0))) }
    var confirm by remember { mutableStateOf(false) }
    val gold = Color(0xFFFFC83D)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF175E4C), Color(0xFF0B3B31))))) {
            // ---- title + gol close button ----
            Box(Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 6.dp, start = 14.dp, end = 14.dp)) {
                Text("\uD83D\uDC51 Upgrade Room", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
                Box(
                    Modifier.align(Alignment.CenterEnd).size(38.dp).clip(CircleShape).background(Color(0x26FFFFFF)).clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { Text("\u2715", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black) }
            }
            if (tiers.isEmpty()) {
                Text(
                    "Room types are not available yet. Please update the app and try again.", color = Color.White,
                    fontSize = 14.sp, modifier = Modifier.padding(20.dp)
                )
                return@Column
            }
            val cur = tiers[info.tier.coerceIn(0, tiers.size - 1)]
            Text(
                "Your room: ${cur.name}", color = Color(0xFFBDEFD8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp))
                    .background(Color(0x22FFFFFF)).padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(12.dp))
            // ---- tiers ki patti ----
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(tiers.size) { i ->
                    val on = i == sel
                    Column(
                        Modifier.width(88.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) Color(0x33FFC83D) else Color(0x14FFFFFF))
                            .then(
                                if (on) Modifier.border(2.dp, gold, RoundedCornerShape(16.dp))
                                else Modifier.border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                            )
                            .clickable { sel = i }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box {
                            TierArt(i, 76.dp, 12.dp)
                            if (i == info.tier) {
                                Text(
                                    "MY ROOM", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black,
                                    modifier = Modifier.align(Alignment.TopStart)
                                        .background(Color(0xFF2F7DE8), RoundedCornerShape(topStart = 12.dp, bottomEnd = 10.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (on) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(gold),
                                    contentAlignment = Alignment.Center
                                ) { Text("\u2713", color = Color(0xFF5A3A00), fontSize = 13.sp, fontWeight = FontWeight.Black) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(tiers[i].name, color = if (on) gold else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        Text(
                            when {
                                i == info.tier -> "Current"
                                i < info.tier -> "Unlocked"
                                else -> "\uD83D\uDC8E ${tiers[i].price}"
                            },
                            color = Color(0xFFA9D8C6), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // ---- chuni hui tier ki tafseel ----
            val t = tiers[sel.coerceIn(0, tiers.size - 1)]
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFFF2FBF6)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TierArt(sel, 58.dp, 14.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, color = Color(0xFF0F3D31), fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text(
                            if (sel == info.tier) "This is your room now" else if (sel < info.tier) "Already unlocked" else "\uD83D\uDC8E ${t.price} diamonds",
                            color = Color(0xFF3DAA7B), fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(Color(0x1F0F3D31)))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    TierInfoRow("\uD83D\uDC65", Color(0xFF2F9E6E), "Room Capacity", "Up to ${t.liveMax} users in the room at the same time (owner not counted)")
                    TierInfoRow(
                        "\uD83D\uDEE1\uFE0F", Color(0xFF2F7DE8), "Room Admin",
                        "Up to ${t.adminMax} admins" + if (t.deputyMax > 0) " (including ${t.deputyMax} deputy owner)" else ""
                    )
                    TierInfoRow("\uD83C\uDF96\uFE0F", Color(0xFF9C6ADE), "Room Member", "Up to ${t.memberMax} room members")
                    TierInfoRow("\uD83D\uDCC8", Color(0xFFF08A24), "Room Rank", "Popularity grows ${t.pop}x faster, so the room ranks higher in the room lists.")
                    if (t.welcome) TierInfoRow("\uD83D\uDC4B", Color(0xFFE5A50A), "Welcome Message", "Users see a welcome message when they enter the room")
                    if (t.autoClean) TierInfoRow("\uD83E\uDDF9", Color(0xFF0FA3B1), "Auto Remove Inactive Members", "The owner can turn on automatic removal of inactive members.")
                }
                // ---- neeche: Upgrade button ya sirf likha hua ----
                Spacer(Modifier.height(10.dp))
                if (sel > info.tier && info.isOwner) {
                    Box(
                        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFFFE15A), Color(0xFFFFAE00))))
                            .clickable { confirm = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Upgrade", color = Color(0xFF5A3500), fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(10.dp))
                            Row(
                                Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 10.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.tier_gem), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${t.price}", color = Color(0xFF5A3500), fontSize = 17.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                } else {
                    Text(
                        if (sel > info.tier) "Only the room owner can upgrade the room"
                        else "Your room type is ${cur.name}",
                        color = Color(0xFF7FA597), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
    if (confirm) {
        val t = tiers[sel.coerceIn(0, tiers.size - 1)]
        RsConfirmDialog("Upgrade to ${t.name}?", "\uD83D\uDC8E ${t.price} diamonds will be used.", "Upgrade", { confirm = false }) {
            confirm = false
            if (BackendClient.diamonds < t.price) rsToast(context, "Not enough diamonds") else BackendClient.partyUpgrade(sel)
        }
    }
}

// Room screen se seedha Upgrade Room kholne ke liye (crown icon / "..." menu). Taaza info mangwa kar dikhata hai.
@Composable
fun RoomUpgradeOverlay(onClose: () -> Unit) {
    val info = PartyStore.info
    LaunchedEffect(Unit) { BackendClient.partyInfo() }
    if (info != null && info.tiers.isNotEmpty()) {
        androidx.compose.runtime.key(info.tier) { RoomUpgradeDialog(info, onClose) }
    }
}

private fun rsAgo(at: Long): String {
    val d = (System.currentTimeMillis() - at) / 1000
    return when {
        d < 60 -> "just now"
        d < 3600 -> "${d / 60}m ago"
        d < 86400 -> "${d / 3600}h ago"
        else -> "${d / 86400}d ago"
    }
}

private fun rsDate(at: Long): String = SimpleDateFormat("dd MMM  HH:mm", Locale.getDefault()).format(Date(at))

private fun rsPermLabel(v: String): String = when (v) {
    "members" -> "Members"
    "admins" -> "Admins"
    "none" -> "Muted"
    else -> "All"
}

@Composable
private fun RsDivider(modifier: Modifier = Modifier, color: Color = Color(0x55FFFFFF)) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
        )
    }
}

@Composable
private fun RsField(
    value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    textColor: Color, hintColor: Color, bg: Color, borderColor: Color,
    singleLine: Boolean = true, numeric: Boolean = false
) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(hint, color = hintColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        BasicTextField(
            value = value, onValueChange = onValue, singleLine = singleLine,
            textStyle = TextStyle(color = textColor, fontSize = 15.sp),
            cursorBrush = SolidColor(textColor),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RsInputDialog(
    title: String, initial: String, hint: String, maxLen: Int,
    multi: Boolean = false, numeric: Boolean = false,
    onDismiss: () -> Unit, onOk: (String) -> Unit
) {
    // Room name / Announcement / Fee — sab ek jaisa game-theme dabba (RoomDialogs.kt)
    RoomInputDialog(
        title = title, initial = initial, hint = hint, maxLen = maxLen,
        multi = !numeric, numeric = numeric, allowEmpty = multi && title == "Announcement",
        onDismiss = onDismiss, onOk = onOk
    )
}

@Composable
private fun RsChoiceDialog(
    title: String, options: List<Pair<String, String>>, selected: String,
    onPick: (String) -> Unit, onDismiss: () -> Unit
) = RoomChoiceDialog(title, options, selected, onPick, onDismiss)

@Composable
private fun RsConfirmDialog(title: String, text: String, okLabel: String, onDismiss: () -> Unit, onOk: () -> Unit) =
    RoomConfirmDialog(title, text, okLabel, onDismiss, onOk)

@Composable
private fun RsButton(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .background(if (filled) PnGold else Color.Transparent)
            .border(2.dp, PnGold, RoundedCornerShape(18.dp))
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        IconText(label, color = if (filled) Color(0xFF3A2600) else PnGold, fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

// Panel/Settings khulte hi aur room ki settings/members badalne par (kisi aur ke badlaav se bhi) taaza info mangwao.
@Composable
private fun RsRefreshOnRoomChange() {
    val st = PartyStore.state
    LaunchedEffect(st?.members, st?.announcement, st?.micPerm, st?.msgPerm, st?.isAdmin, st?.isMember, st?.name) {
        BackendClient.partyInfo()
    }
}

// ============================================================================
// 1) PANEL — Profile | Members | Moments
// ============================================================================
@Composable
fun RoomPanelOverlay(navController: androidx.navigation.NavController, modifier: Modifier = Modifier, onClose: () -> Unit, onOpenSettings: () -> Unit, onEditPhoto: () -> Unit = {}) {
    val info = PartyStore.info
    var tab by remember { mutableStateOf("Profile") }
    RsRefreshOnRoomChange()
    BackHandler { onClose() }

    Box(
        modifier.fillMaxSize().background(Color(0xD9020D13))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(74.dp)) // upar room ka top bar (DP/naam) nazar aata rahe
            Box(Modifier.weight(1f).fillMaxWidth()) {
            // Admin panel ka wallpaper (Screens > Room: Profile / Members / Moments) — lagao to default rang hat jata hai
            val pnCfg = com.voiceludo.app.net.AppConfigStore.screen("roomPanel")
            val pnWall = pnCfg != null && (pnCfg.bgImage.isNotBlank() || pnCfg.bgColor.isNotBlank())
            if (pnWall) com.voiceludo.app.ui.common.ConfigScreenBackground("roomPanel")
            Column(Modifier.fillMaxSize().then(if (pnWall) Modifier else Modifier.background(PnBg))) {
                Row(Modifier.fillMaxWidth().height(44.dp).background(PnBar), verticalAlignment = Alignment.CenterVertically) {
                    listOf("Profile", "Members", "Moments").forEach { t ->
                        val sel = tab == t
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .clickable { SoundManager.playClick(); tab = t },
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(if (sel) com.voiceludo.app.R.drawable.pn_tab_sel else com.voiceludo.app.R.drawable.pn_tab_idle),
                                contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds
                            )
                            Text(t, color = if (sel) Color.White else PnBlue, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Box(
                        Modifier.size(44.dp).clickable { SoundManager.playClick(); onClose() },
                        contentAlignment = Alignment.Center
                    ) {
                        com.voiceludo.app.ui.common.CfgIcon("rmPanelClose", 44.dp, 44.dp) {
                            androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_close_x), contentDescription = "Close", modifier = Modifier.size(34.dp))
                        }
                    }
                }
                if (info == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Loading...", color = PnHint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    when (tab) {
                        "Members" -> RsMembersTab(info, onOpenSettings, navController)
                        "Moments" -> RsMomentsTab(info)
                        else -> RsProfileTab(info, onEditPhoto)
                    }
                }
            }
            com.voiceludo.app.ui.common.ConfigScreenElements("roomPanel", navController)
            }
        }
    }
}

@Composable
private fun RsProfileTab(info: ServerMessage.PartyInfo, onEditPhoto: () -> Unit) {
    val context = LocalContext.current
    var dlg by remember { mutableStateOf("") } // name | ann | leave | join
    var showUpgrade by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ---- ID + DP + name ----
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard).padding(10.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameIdLabel(info.ownerGameId, 15.sp, PnHint, FontWeight.Black, prefix = "ID: ")
                    Spacer(Modifier.width(6.dp))
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_copy_id),
                        contentDescription = "Copy ID",
                        modifier = Modifier.size(18.dp).clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("room id", info.ownerGameId.toString()))
                            rsToast(context, "ID copied")
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Room DP (gol kone wali square) + pencil: room ki photo / profile update
                Box(Modifier.size(80.dp).clickable { SoundManager.playClick(); onEditPhoto() }) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        RoomDpImage(info.avatar, 80.dp, 12.dp)
                    }
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_pencil_badge),
                        contentDescription = "Edit",
                        modifier = Modifier.align(Alignment.BottomEnd).size(28.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (info.isOwner) dlg = "name" else rsToast(context, "Only the room owner can rename the room")
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        info.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (info.isOwner) Text("\u25B6", color = PnBlue, fontSize = 12.sp)
                }
                RsDivider(Modifier.padding(vertical = 8.dp))
                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF2F7FC9)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    IconText(
                        if (info.fee > 0) "\uD83D\uDC8E ${info.fee} to join" else "Free to join",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // ---- Room level ----
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard)
                .clickable { rsToast(context, "Chat in the room to earn room exp") }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Room Level", color = PnHint, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            LevelBadge(info.level.toLong(), 30.dp)
            Spacer(Modifier.width(6.dp))
            val frac = if (info.expMax > 0) (info.exp.toFloat() / info.expMax.toFloat()).coerceIn(0f, 1f) else 0f
            Box(Modifier.width(130.dp).height(18.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF0A1622))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(PnGreen))
                Text(
                    "${info.exp}/${info.expMax}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        // ---- Room Type + Upgrade ----
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard)
                .clickable { showUpgrade = true }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Room Type", color = PnHint, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(info.tiers.getOrNull(info.tier)?.name ?: "Standard", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(8.dp))
            Text(if (info.isOwner) "Upgrade \u25B6" else "View \u25B6", color = PnBlue, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }

        // ---- Announcement ----
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard)
                .clickable {
                    if (info.isAdmin) dlg = "ann" else rsToast(context, "Only admins can edit the announcement")
                }
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Announcement", color = PnHint, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                if (info.isAdmin) Text("\u25B6", color = PnBlue, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    info.announcement.isNotBlank() -> info.announcement
                    info.isAdmin -> "Add your room announcement here."
                    else -> "No announcement yet."
                },
                color = if (info.announcement.isBlank()) PnHint else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }

        // ---- Member club ----
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard).padding(10.dp)) {
            Text("Member Club", color = PnHint, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Member" to "${info.memberCount}",
                    "Club Name" to info.name,
                    "Club Tier" to (if (info.level > 0) "Lv ${info.level}" else "No Data")
                ).forEach { (label, value) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp))) {
                    androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_tile), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(label, color = PnHint, fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                        )
                    }
                    }
                }
            }
        }

        // ---- Join / Leave club ----
        if (!info.isMember) {
            RsButton(
                if (info.fee > 0) "Join Club  \uD83D\uDC8E ${info.fee}" else "Join Club (Free)", filled = true,
                modifier = Modifier.fillMaxWidth()
            ) { if (info.fee > 0) dlg = "join" else BackendClient.partyMember("join") }
        } else if (!info.isOwner) {
            RsButton("Leave Club", filled = false, modifier = Modifier.fillMaxWidth()) { dlg = "leave" }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showUpgrade) RoomUpgradeDialog(info) { showUpgrade = false }

    when (dlg) {
        "name" -> RsInputDialog("Room Name", info.name, "Room name", 30, onDismiss = { dlg = "" }) {
            if (it.isNotBlank()) BackendClient.partyAdminStr("name", it)
            dlg = ""
        }
        "ann" -> RsInputDialog("Room Announcement", info.announcement, "Add your room announcement here.", 200, multi = true, onDismiss = { dlg = "" }) {
            BackendClient.partyAdminStr("announcement", it)
            dlg = ""
        }
        "join" -> RsConfirmDialog("Join club?", "\uD83D\uDC8E ${info.fee} diamonds will be paid to the room owner.", "Join", { dlg = "" }) {
            BackendClient.partyMember("join")
            dlg = ""
        }
        "leave" -> RsConfirmDialog("Leave club?", "You will no longer be a member of this room.", "Leave", { dlg = "" }) {
            BackendClient.partyMember("leave")
            dlg = ""
        }
    }
}

@Composable
private fun RsMembersTab(info: ServerMessage.PartyInfo, onOpenSettings: () -> Unit, navController: androidx.navigation.NavController) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var help by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<ServerMessage.PartyMember?>(null) }
    val q = query.trim()
    val shown = if (q.isEmpty()) info.members else info.members.filter { it.gameId.toString().contains(q) }

    // Har member ka gender + ID level (server "party_user_card" se; aane tak icon chhupe rehte hain)
    val cards = remember { androidx.compose.runtime.mutableStateMapOf<Long, ServerMessage.PartyUserCard>() }
    androidx.compose.runtime.DisposableEffect(info.members.size) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.PartyUserCard) main.post { cards[m.gameId] = m }
        }
        BackendClient.addListener(l)
        info.members.take(40).forEach { BackendClient.partyUserCard(it.gameId) }
        onDispose { BackendClient.removeListener(l) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Members: ${info.memberCount}/${info.memberMax}", color = PnHint, fontSize = 17.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_help),
                contentDescription = "Help", modifier = Modifier.size(22.dp).clickable { help = true }
            )
            Spacer(Modifier.weight(1f))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_gear_btn),
                contentDescription = "Settings",
                modifier = Modifier.size(width = 62.dp, height = 32.dp).clickable {
                    SoundManager.playClick()
                    if (info.isAdmin) onOpenSettings() else rsToast(context, "Only admins can manage the room")
                }
            )
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(40.dp)) {
                androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_search_pill), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                RsField(
                    query, { if (it.length <= 16) query = it }, "Search by ID", Modifier.fillMaxSize(),
                    textColor = Color.White, hintColor = Color(0xFF2E7DBB), bg = Color.Transparent,
                    borderColor = Color.Transparent, numeric = true
                )
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_search_btn),
                contentDescription = "Search",
                modifier = Modifier.size(40.dp).clickable { SoundManager.playClick(); query = "" }
            )
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
                Text(if (q.isEmpty()) "No members yet" else "No member with this ID", color = PnHint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(shown) { m ->
                val canManage = info.isAdmin && m.role != "owner" && m.gameId != BackendClient.gameId &&
                    (info.isOwner || m.role == "member")
                val card = cards[m.gameId]
                Column(Modifier.fillMaxWidth().clickable(enabled = canManage) { SoundManager.playClick(); pick = m }) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        // DP par tap -> is member ki poori profile
                        Box(Modifier.clip(CircleShape).clickable {
                            SoundManager.playClick()
                            navController.openUserProfile(m.gameId, m.name, m.avatar, card?.royal ?: 0, card?.vip ?: "")
                        }) { AvatarImage(m.avatar, 48.dp) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text("Joined for ${m.joinedDays} day(s)", color = Color(0xFF5D6F82), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                        // Order: Gender | ID level | Royal | VIP | role icon (owner / admin)
                        if (card != null) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(
                                    if (card.gender == "female") com.voiceludo.app.R.drawable.uc_ic_gender_f else com.voiceludo.app.R.drawable.uc_ic_gender_m
                                ),
                                contentDescription = null, modifier = Modifier.height(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            LevelBadge(card.level.toLong(), 22.dp)
                            Spacer(Modifier.width(6.dp))
                            if (card.royal in 1..5) {
                                RoyalCrown(card.royal, 26.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            if (card.vip.isNotBlank()) {
                                VipTag(card.vip, 24.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            if (card.officialUser) {
                                OfficialLogo(height = 24.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                        }
                        // Role icon: owner (purple) / admin (peela) / member (hara) — har role ka apna icon
                        val roleIcon = if (m.role == "admin" && m.deputy) com.voiceludo.app.R.drawable.uc_role_deputy else when (m.role) {
                            "owner" -> com.voiceludo.app.R.drawable.pn_member_star
                            "admin" -> com.voiceludo.app.R.drawable.uc_role_admin
                            "member" -> com.voiceludo.app.R.drawable.uc_role_member
                            else -> 0
                        }
                        if (roleIcon != 0) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(roleIcon),
                                contentDescription = m.role, modifier = Modifier.height(24.dp)
                            )
                        }
                        if (m.role == "admin" && m.deputy) {
                            // Deputy Owner ka saaf nishan (sirf "admin" icon nahi)
                            Spacer(Modifier.width(4.dp))
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.uc_chip_deputy),
                                contentDescription = "Deputy Owner", modifier = Modifier.height(20.dp)
                            )
                        }
                        if (canManage) {
                            Spacer(Modifier.width(6.dp))
                            Text("\u22EE", color = PnBlue, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    RsDivider(color = Color(0x33FFFFFF))
                }
            }
        }
    }

    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            title = { Text("Members", fontWeight = FontWeight.Black) },
            text = {
                Text(
                    "Members are the people who joined this room's club. Anyone can join from the Profile tab " +
                        "(a membership fee may apply). Owner \uD83D\uDC51 and admins \u2B50 manage the room from Settings."
                )
            },
            confirmButton = { TextButton(onClick = { help = false }) { Text("OK") } }
        )
    }
    pick?.let { m ->
        AlertDialog(
            onDismissRequest = { pick = null },
            title = { Text("${m.name}  (ID:${m.gameId})", fontWeight = FontWeight.Black) },
            text = {
                Column {
                    if (info.isOwner && m.role != "owner") {
                        TextButton(onClick = {
                            BackendClient.partyAdminGame(if (m.role == "admin") "admin_remove" else "admin_add", m.gameId)
                            pick = null
                        }) { Text(if (m.role == "admin") "Remove admin" else "Make admin") }
                        // Deputy Owner: YouTube chala sakta hai (aam admin nahi) — party_deputy.go
                        TextButton(onClick = {
                            BackendClient.partyAdminGame(if (m.deputy) "deputy_remove" else "deputy_add", m.gameId)
                            pick = null
                        }) { Text(if (m.deputy) "Remove deputy owner" else "Make deputy owner") }
                    }
                    TextButton(onClick = { BackendClient.partyAdminGame("remove_member", m.gameId); pick = null }) { Text("Remove from club") }
                    TextButton(onClick = { BackendClient.partyAdminGame("block_member", m.gameId); pick = null }) { Text("Block from room") }
                }
            },
            confirmButton = { TextButton(onClick = { pick = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun RsMomentsTab(info: ServerMessage.PartyInfo) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        if (info.isMember) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RsField(
                    draft, { if (it.length <= 200) draft = it }, "Share a moment...", Modifier.weight(1f),
                    textColor = Color.White, hintColor = Color(0xFF3F7DB8), bg = Color(0xFF10263B), borderColor = Color(0xFF1D5E9A)
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(PnGold)
                        .clickable {
                            val t = draft.trim()
                            if (t.isNotEmpty()) { SoundManager.playClick(); BackendClient.partyMoment("post", t); draft = "" }
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Post", color = Color(0xFF3A2600), fontSize = 16.sp, fontWeight = FontWeight.Black) }
            }
        } else {
            Text(
                "Join the club (Profile tab) to post moments.", color = PnHint, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        }
        if (info.moments.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
                Text("No moments yet", color = PnHint, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(info.moments) { m ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PnCard).padding(12.dp)) {
                    AvatarImage(m.avatar, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                m.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(rsAgo(m.at), color = PnHint, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(m.text, color = Color(0xFFD8E6F5), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    if (m.canDelete) {
                        Text(
                            "\uD83D\uDDD1\uFE0F", fontSize = 22.sp,
                            modifier = Modifier.clickable { SoundManager.playClick(); BackendClient.partyMoment("delete", m.id) }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2) SETTINGS
// ============================================================================
@Composable
private fun StCard(content: @Composable () -> Unit) {
    // Asli card: halka gradient (upar roshan), saaya, patli kinari, upar sheeshe ki chamak
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x66000000))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.98f), StCard)))
            .border(1.5.dp, Brush.verticalGradient(listOf(Color.White, StCardBorder)), shape)
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color(0x22FFFFFF), Color.Transparent), endY = 30.dp.toPx()))
            }
    ) { content() }
}

// Section ka chhota sa sar-naama (PERMISSIONS / MANAGEMENT ...) + patli lakeer
@Composable
private fun StSection(title: String) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFFD54A)))
        Spacer(Modifier.width(6.dp))
        Text(title, color = Color(0xFFE9FFF7), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), Offset(0f, 1f), 3f)))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color(0x88FFFFFF), Color.Transparent))))
    }
}

// Row ke shuru mein game ka icon, gol roshan tile par
@Composable
private fun StIconTile(res: Int) {
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFF0FFF9), Color(0xFFCDEFE3))))
            .border(1.dp, Color(0xFFBFE9DA), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null, Modifier.size(28.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}

// Saaf teer (Canvas) — "▶" akshar ki jagah
@Composable
private fun StChevron() {
    // Bhara hua hara teer (screenshot jaisa), kone halke gol
    Canvas(Modifier.size(13.dp, 17.dp)) {
        val p = androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close() }
        drawPath(p, StAccent)
        drawPath(p, StAccent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

// Apna toggle (asli switch jaisa): hari patti + safed gola jo phisal kar jata hai
@Composable
private fun StToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val x by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f), label = "tg")
    Box(
        Modifier.size(52.dp, 30.dp).clip(RoundedCornerShape(15.dp))
            .background(Brush.horizontalGradient(if (on) listOf(Color(0xFF36D39A), Color(0xFF1FA977)) else listOf(Color(0xFFC9D6D1), Color(0xFFB3C2BC))))
            .clickable { SoundManager.playClick(); onChange(!on) }
            .padding(3.dp)
    ) {
        Box(
            Modifier.offset(x = (22 * x).dp).size(24.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF2EF))))
        )
    }
}

@Composable
private fun StRow(title: String, hint: String? = null, value: String? = null, arrow: Boolean = true, key: String? = null, iconRes: Int? = null, onClick: () -> Unit) {
    // key = admin panel ka element (Screens > Room: Settings): naam, icon, font size, chhupana
    if (key != null && !com.voiceludo.app.ui.common.cfgVisible(key)) return
    val label = if (key != null) com.voiceludo.app.ui.common.cfgLabel(key, title) else title
    val fs = if (key != null) com.voiceludo.app.ui.common.cfgFont(key, 15) else 15
    val icon = if (key != null) com.voiceludo.app.ui.common.cfgImage(key) else ""
    val rowBase = if (key != null) Modifier.cfgElement(key).fillMaxWidth() else Modifier.fillMaxWidth()
    // Dabate hi row halki si andar dabti hai (asli button jaisa)
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sc by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.97f else 1f, label = "stRow")
    Row(
        rowBase.graphicsLayer { scaleX = sc; scaleY = sc }
            .clickable(interactionSource = press, indication = androidx.compose.foundation.LocalIndication.current) { SoundManager.playClick(); onClick() }
            .let { m -> if (key != null) m.cfgOverride(key) else m }.padding(horizontal = 18.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon.isNotBlank()) {
            com.voiceludo.app.ui.common.RemoteArt(icon, Modifier.size(32.dp), androidx.compose.ui.layout.ContentScale.Fit)
            Spacer(Modifier.width(12.dp))
        } else if (iconRes != null) {
            StIconTile(iconRes)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = StText, fontSize = (fs + 1).sp, fontWeight = FontWeight.Black)
            if (hint != null) {
                Spacer(Modifier.height(6.dp))
                Text(hint, color = StHint, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp)
            }
        }
        if (value != null) {
            Text(value, color = StAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(14.dp))
        }
        if (arrow) StChevron()
    }
}

@Composable
private fun StCaption(key: String, default: String) {
    if (!com.voiceludo.app.ui.common.cfgVisible(key)) return
    val icon = com.voiceludo.app.ui.common.cfgImage(key)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon.isNotBlank()) {
            com.voiceludo.app.ui.common.RemoteArt(icon, Modifier.size(20.dp), androidx.compose.ui.layout.ContentScale.Fit)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            com.voiceludo.app.ui.common.cfgLabel(key, default), color = StHint,
            fontSize = com.voiceludo.app.ui.common.cfgFont(key, 12).sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StSmallButton(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(16.dp)).background(if (danger) StDanger else StAccent)
            .clickable { SoundManager.playClick(); onClick() }.padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = StSmallBtnText, fontSize = 15.sp, fontWeight = FontWeight.Black) }
}

@Composable
fun RoomSettingsOverlay(navController: androidx.navigation.NavController, modifier: Modifier = Modifier, onClose: () -> Unit, onEditPhoto: () -> Unit) {
    val context = LocalContext.current
    val info = PartyStore.info
    var page by remember { mutableStateOf("main") } // main | keywords | admins | remove | blocked | ops
    var dlg by remember { mutableStateOf("") }      // name | ann | mic | seats | msg | fee
    var confirmRemove by remember { mutableStateOf<ServerMessage.PartyMember?>(null) }
    RsRefreshOnRoomChange()
    BackHandler { if (page != "main") page = "main" else onClose() }

    Box(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(StTop, StBottom)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        // Admin panel ka wallpaper (Screens > Room: Settings) — neeche ka default gradient uske peeche rehta hai
        com.voiceludo.app.ui.common.ConfigScreenBackground("roomSettings")
        // Asli feel: halki roshni + uthte chamakte zarre (sirf andaaz, admin ka wallpaper upar se bhi chalta hai)
        StageFx(
            remember { StageFxStyle(Color(0xFFB9FFE3), Color(0xFFFFFFFF), rays = false, pedestal = false, vignette = true, particles = 16, cx = 0.5f, cy = 0.1f, strength = 0.5f) },
            Modifier.fillMaxSize()
        )
        // Admin: Screens > "Room: Permission pages" ka wallpaper Admin / Remove / Blocked / Records pages par (khali = Settings wala)
        if (page != "main") com.voiceludo.app.ui.common.ConfigScreenBackground("roomPerm")
        Column(Modifier.fillMaxSize()) {
            // ---- Header ----
            Box(
                Modifier.fillMaxWidth().height(64.dp).background(StHeadBar)
                    .background(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF))))
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x88FFE27A), Color.Transparent)),
                            topLeft = Offset(0f, size.height - 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 1.5.dp.toPx()))
                    }
            ) {
                if (page != "main") {
                    Box(
                        Modifier.align(Alignment.CenterStart).size(64.dp).clickable { SoundManager.playClick(); page = "main" },
                        contentAlignment = Alignment.Center
                    ) {
                        com.voiceludo.app.ui.common.CfgIcon("rmSetBack", 64.dp, 64.dp) {
                            Text("\u2039", color = StHeadText, fontSize = 38.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                Text(
                    when (page) {
                        "admins" -> com.voiceludo.app.ui.common.cfgLabel("rmSetTitleAdmin", "Admin Permission")
                        "remove" -> com.voiceludo.app.ui.common.cfgLabel("rmSetTitleRemove", "Remove Members")
                        "blocked" -> com.voiceludo.app.ui.common.cfgLabel("rmSetTitleBlocked", "Room Entry Blocked List")
                        "ops" -> com.voiceludo.app.ui.common.cfgLabel("rmSetTitleOps", "Operation Records")
                        "keywords" -> "Keyword Blocking"
                        else -> com.voiceludo.app.ui.common.cfgLabel("rmSetTitle", "Settings")
                    },
                    color = StHeadText,
                    fontSize = (if (page == "main") com.voiceludo.app.ui.common.cfgFont("rmSetTitle", 26) else 26).sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center)
                )
                Box(
                    Modifier.align(Alignment.CenterEnd).size(64.dp).clickable { SoundManager.playClick(); onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    com.voiceludo.app.ui.common.CfgIcon("rmSetClose", 64.dp, 64.dp) {
                        androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.tier_close_x), contentDescription = "Close", modifier = Modifier.size(40.dp))
                    }
                }
            }

            if (info == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Loading...", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                val needOwner: (() -> Unit) -> Unit = { block ->
                    if (info.isOwner) block() else rsToast(context, "Only the room owner can change this")
                }
                val needAdmin: (() -> Unit) -> Unit = { block ->
                    if (info.isAdmin) block() else rsToast(context, "Only admins can change this")
                }

                when (page) {
                    "admins" -> StAdminsPage(info)
                    "remove" -> StRemovePage(info, onPick = { confirmRemove = it }, onKick = { gid, dur -> BackendClient.partyKick(gid, dur) })
                    "blocked" -> StBlockedPage(info)
                    "ops" -> StOpsPage(info)
                    "keywords" -> StKeywordsPage(info)
                    else -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        // ---- Room card (screenshot jaisa): baayen DP + pencil | khadi dash lakeer | naam ▶ / dash / announcement ▶ ----
                        StCard {
                            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 0.dp)) {
                                Box(
                                    Modifier.align(Alignment.CenterVertically).clickable { SoundManager.playClick(); onEditPhoto() }
                                ) {
                                    Box(Modifier.shadow(4.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) {
                                        RoomDpImage(info.avatar, 112.dp, 16.dp)
                                    }
                                    androidx.compose.foundation.Image(
                                        painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.pn_pencil_badge), contentDescription = "Edit",
                                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp).size(40.dp)
                                    )
                                }
                                Spacer(Modifier.width(22.dp))
                                // khadi dash wali lakeer
                                Canvas(Modifier.width(2.dp).fillMaxHeight()) {
                                    drawLine(
                                        StDivider, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 2f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        Modifier.fillMaxWidth().clickable { SoundManager.playClick(); needOwner { dlg = "name" } }
                                            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            info.name, color = StText, fontSize = 18.sp, fontWeight = FontWeight.Black,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        StChevron()
                                    }
                                    RsDivider(Modifier.padding(start = 18.dp, end = 18.dp), color = StDivider)
                                    Row(
                                        Modifier.fillMaxWidth().clickable { SoundManager.playClick(); needAdmin { dlg = "ann" } }
                                            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            info.announcement.ifBlank { "Add your room announcement here." },
                                            color = StHint, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp,
                                            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        StChevron()
                                    }
                                }
                            }
                        }

                        // ---- Mic Permission (+ Mic Settings: sirf un rooms mein jin ke liye 10 mic available hain) ----
                        StCard {
                            StRow("Mic Permission", value = rsPermLabel(info.micPerm), key = "rmSetRowMicPerm") { needAdmin { dlg = "mic" } }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            StRow("Messaging Restrictions", hint = "Set messaging restrictions for the room") { needAdmin { dlg = "msg" } }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            StRow("Keyword Blocking", hint = "Messages containing blocked keywords will be hidden in the room") { needAdmin { page = "keywords" } }
                        }

                        // ---- Admin / Fee ----
                        StCard {
                            StRow("Admin Permission", key = "rmSetRowAdmin") { needOwner { page = "admins" } }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            if (com.voiceludo.app.ui.common.cfgVisible("rmSetRowFee")) Row(
                                Modifier.fillMaxWidth().clickable { SoundManager.playClick(); needOwner { dlg = "fee" } }
                                    .padding(horizontal = 18.dp, vertical = 17.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                com.voiceludo.app.ui.common.cfgImage("rmSetRowFee").let { ic ->
                                    if (ic.isNotBlank()) {
                                        com.voiceludo.app.ui.common.RemoteArt(ic, Modifier.size(32.dp), androidx.compose.ui.layout.ContentScale.Fit)
                                        Spacer(Modifier.width(12.dp))
                                    }
                                }
                                Text(
                                    com.voiceludo.app.ui.common.cfgLabel("rmSetRowFee", "Membership Fee"), color = StText,
                                    fontSize = (com.voiceludo.app.ui.common.cfgFont("rmSetRowFee", 15) + 1).sp,
                                    fontWeight = FontWeight.Black, modifier = Modifier.weight(1f)
                                )
                                IconText("\uD83D\uDC8E ${info.fee}", color = Color(0xFF1CA7E8), fontSize = 17.sp, fontWeight = FontWeight.Black)
                                Spacer(Modifier.width(14.dp))
                                StChevron()
                            }
                        }

                        // ---- Members tools ----
                        StCard {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto Remove Inactive Members", color = StText, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                StToggle(info.autoRemove) { on -> needOwner { BackendClient.partyAdminFlag("auto_remove", on) } }
                            }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            StRow("Remove Members", key = "rmSetRowRemove") { needAdmin { page = "remove" } }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            StRow("Room Entry Blocked List", key = "rmSetRowBlocked") { needAdmin { page = "blocked" } }
                            RsDivider(Modifier.padding(horizontal = 18.dp), color = StDivider)
                            StRow("Operation Records", key = "rmSetRowOps") { needAdmin { page = "ops" } }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                // ---- Dialogs ----
                when (dlg) {
                    "name" -> RsInputDialog("Room Name", info.name, "Room name", 30, onDismiss = { dlg = "" }) {
                        if (it.isNotBlank()) BackendClient.partyAdminStr("name", it)
                        dlg = ""
                    }
                    "ann" -> RsInputDialog("Room Announcement", info.announcement, "Add your room announcement here.", 200, multi = true, onDismiss = { dlg = "" }) {
                        BackendClient.partyAdminStr("announcement", it)
                        dlg = ""
                    }
                    "fee" -> RsInputDialog("Membership fee (diamonds)", if (info.fee > 0) info.fee.toString() else "", "0 = free", 6, numeric = true, onDismiss = { dlg = "" }) {
                        BackendClient.partyAdminAmount("fee", (it.toLongOrNull() ?: 0L).coerceIn(0L, 100000L))
                        dlg = ""
                    }
                    "seats" -> RsChoiceDialog(
                        "Mic Settings",
                        listOf(
                            "5" to "5 Mic  (hide the locked mics)", "10" to "10 Mic",
                            "15" to (if (info.seats15Available) "15 Mic" else "15 Mic  (Room Level ${info.seats15Level} or Official room)")
                        ),
                        if (info.seatsShown >= 15) "15" else if (info.seatsShown >= 10) "10" else "5",
                        onPick = { BackendClient.partySetSeatMode(it.toInt()); dlg = "" }, onDismiss = { dlg = "" }
                    )
                    "msg" -> RsChoiceDialog(
                        "Messaging Restrictions",
                        listOf("all" to "Everyone can message", "members" to "Members only", "admins" to "Admins only", "none" to "Nobody (muted)"),
                        info.msgPerm, onPick = { BackendClient.partyAdminStr("msg_perm", it); dlg = "" }, onDismiss = { dlg = "" }
                    )
                    "mic" -> RsChoiceDialog(
                        "Mic Permission",
                        listOf("all" to "Everyone can take a mic", "members" to "Members only", "admins" to "Admins only"),
                        info.micPerm, onPick = { BackendClient.partyAdminStr("mic_perm", it); dlg = "" }, onDismiss = { dlg = "" }
                    )
                }
                confirmRemove?.let { m ->
                    RsConfirmDialog("Remove ${m.name}?", "They will be removed from the club (ID:${m.gameId}).", "Remove", { confirmRemove = null }) {
                        BackendClient.partyAdminGame("remove_member", m.gameId)
                        confirmRemove = null
                    }
                }
            }
        }
        com.voiceludo.app.ui.common.ConfigScreenElements("roomSettings", navController)
        if (page != "main") com.voiceludo.app.ui.common.ConfigScreenElements("roomPerm", navController)
    }
}

@Composable
private fun StListRow(avatar: String, title: String, sub: String?, gameId: Long = 0L, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarImage(avatar, 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = StText, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) TextWithGameId(sub, gameId, StHint, 14.sp) // chhota ID = ID badge GIF
            }
            content()
        }
        RsDivider(Modifier.padding(horizontal = 14.dp), color = StDivider)
    }
}

@Composable
private fun StPageBox(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).shadow(6.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.98f), StCard)))
                .border(1.5.dp, Brush.verticalGradient(listOf(Color.White, StCardBorder)), RoundedCornerShape(18.dp))
        ) { content() }
    }
}

@Composable
private fun StEmpty(text: String) {
    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, color = StHint, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StKeywordsPage(info: ServerMessage.PartyInfo) {
    var word by remember { mutableStateOf("") }
    StPageBox {
        Text(
            "Messages containing blocked keywords will be hidden in the room",
            color = StHint, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp)
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RsField(
                word, { if (it.length <= 20) word = it }, "Add a keyword", Modifier.weight(1f),
                textColor = StText, hintColor = StHint, bg = Color.White, borderColor = StDivider
            )
            Spacer(Modifier.width(8.dp))
            StSmallButton("Add") {
                val w = word.trim()
                if (w.isNotEmpty() && w !in info.keywords) BackendClient.partyAdminWords(info.keywords + w)
                word = ""
            }
        }
        if (info.keywords.isEmpty()) StEmpty("No blocked keywords")
        LazyColumn(Modifier.fillMaxSize()) {
            items(info.keywords) { k ->
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k, color = StText, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                        StSmallButton("Remove", danger = true) { BackendClient.partyAdminWords(info.keywords - k) }
                    }
                    RsDivider(Modifier.padding(horizontal = 14.dp), color = StDivider)
                }
            }
        }
    }
}

@Composable
private fun StAdminsPage(info: ServerMessage.PartyInfo) {
    val list = info.members.filter { it.role != "owner" }
    StPageBox {
        Text(
            "Admins can edit the announcement, mic rules, and remove, kick or ban members. Deputy Owner \uD83D\uDC51 = admin who can also play YouTube.",
            color = StHint, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp)
        )
        if (list.isEmpty()) StEmpty("No members yet — members can join from the Profile tab")
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { m ->
                StListRow(m.avatar, m.name, if (m.deputy) "Deputy Owner \uD83D\uDC51  \u2022  ID:${m.gameId}" else if (m.role == "admin") "Admin \u2B50  \u2022  ID:${m.gameId}" else "ID:${m.gameId}", m.gameId) {
                    if (m.role == "admin") {
                        // Owner hi deputy bana sakta hai (YouTube ka haq)
                        if (info.isOwner || PartyStore.state?.isOfficial == true) {
                            if (m.deputy) StSmallButton("Remove deputy", danger = true) { BackendClient.partyAdminGame("deputy_remove", m.gameId) }
                            else StSmallButton("Deputy") { BackendClient.partyAdminGame("deputy_add", m.gameId) }
                            Spacer(Modifier.width(6.dp))
                        }
                        StSmallButton("Remove admin", danger = true) { BackendClient.partyAdminGame("admin_remove", m.gameId) }
                    }
                    else StSmallButton("Make admin") { BackendClient.partyAdminGame("admin_add", m.gameId) }
                }
            }
        }
    }
}

@Composable
private fun StRemovePage(
    info: ServerMessage.PartyInfo,
    onPick: (ServerMessage.PartyMember) -> Unit,
    onKick: (Long, String) -> Unit
) {
    var kickFor by remember { mutableStateOf<ServerMessage.PartyMember?>(null) }
    val list = info.members.filter { it.role != "owner" && (info.isOwner || it.role == "member") }
    StPageBox {
        if (list.isEmpty()) StEmpty("No members to remove")
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { m ->
                StListRow(
                    m.avatar, m.name,
                    "ID:${m.gameId}  \u2022  Joined ${m.joinedDays} day(s)  \u2022  Inactive ${m.inactiveDays} day(s)", m.gameId
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StSmallButton("Kick", danger = true) { kickFor = m }
                        StSmallButton("Remove", danger = true) { onPick(m) }
                    }
                }
            }
        }
    }
    kickFor?.let { m ->
        RoomChoiceDialog(
            "Kick ${m.name}", listOf("2h" to "Kick for 2 hours", "1y" to "Kick for 1 year"), null,
            onPick = { onKick(m.gameId, it); kickFor = null }, onDismiss = { kickFor = null }
        )
    }
}

private fun rsKickLeft(until: Long): String {
    if (until <= 0L) return "Kicked"
    val ms = until - System.currentTimeMillis()
    if (ms <= 0L) return "Kick ending"
    val h = ms / 3_600_000L
    return when {
        h >= 48 -> "Kicked  \u2022  ${h / 24} days left"
        h >= 1 -> "Kicked  \u2022  ${h}h left"
        else -> "Kicked  \u2022  ${maxOf(1L, ms / 60_000L)}m left"
    }
}

// Room Entry Blocked List — kick (2 ghante / 1 saal) aur ban wale users. Yahan se kick/ban hata bhi sakte ho, ID se kick bhi kar sakte ho.
@Composable
private fun StBlockedPage(info: ServerMessage.PartyInfo) {
    val context = LocalContext.current
    var idText by remember { mutableStateOf("") }
    var kickId by remember { mutableStateOf<Long?>(null) }
    StPageBox {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RsField(
                idText, { if (it.length <= 16) idText = it }, "Kick by user ID", Modifier.weight(1f),
                textColor = Color(0xFF14574C), hintColor = StHint, bg = Color.White, borderColor = Color(0xFFBFE9DA), numeric = true
            )
            Spacer(Modifier.width(10.dp))
            StSmallButton("Kick", danger = true) {
                val id = idText.trim().toLongOrNull()
                if (id == null) rsToast(context, "Enter a valid ID") else kickId = id
            }
        }
        if (info.blocked.isEmpty()) StEmpty("No kicked or banned users")
        LazyColumn(Modifier.fillMaxSize()) {
            items(info.blocked) { b ->
                val isBan = b.kind == "ban"
                StListRow(b.avatar, b.name, "ID:${b.gameId}  \u2022  " + (if (isBan) "Banned" else rsKickLeft(b.until)), b.gameId) {
                    StSmallButton(if (isBan) "Unban" else "Remove kick") {
                        BackendClient.partyAdminGame("unblock", b.gameId)
                    }
                }
            }
        }
    }
    kickId?.let { gid ->
        RoomChoiceDialog(
            "Kick ID:$gid", listOf("2h" to "Kick for 2 hours", "1y" to "Kick for 1 year"), null,
            onPick = { BackendClient.partyKick(gid, it); idText = ""; kickId = null }, onDismiss = { kickId = null }
        )
    }
}

@Composable
private fun StOpsPage(info: ServerMessage.PartyInfo) {
    StPageBox {
        if (info.ops.isEmpty()) StEmpty("No records yet")
        LazyColumn(Modifier.fillMaxSize()) {
            items(info.ops) { o ->
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(o.text, color = StText, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        Text(rsDate(o.at), color = StHint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    RsDivider(Modifier.padding(horizontal = 14.dp), color = StDivider)
                }
            }
        }
    }
}
