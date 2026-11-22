package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.EvState
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.CfgIcon
import com.voiceludo.app.ui.common.CfgItem
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.cfgColor
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.ludo.gemIconUrl
import kotlinx.coroutines.delay

// Events screen (Yalla Ludo jaisi): Gold Chest, VIP, Daily Tasks, Daily Reward, Level Reward.
// Admin panel se: Screens > Events (wallpaper + extra icons / buttons) aur har card ki image / naam (evBg*, evLbl*).
// Rewards ka hisaab server (events.go) karta hai.

private val EvTop = Color(0xFF0F6B52)
private val EvBottom = Color(0xFF082F27)
internal val EvGold = Color(0xFFFFC83D)
internal val EvGoldDark = Color(0xFFE29A00)
internal val EvGreenBtn = Color(0xFF22C55E)

internal const val EV_GEM = "\uD83D\uDC8E" // ab istemal nahi hota — har jagah EvGem() (game ka apna diamond icon)

// Naye card PNG (assets/img): naam + icon image mein hi bana hua hai. Upar-neeche ka safed hissa cut kiya hua.
// Upar ka "Events" banner (naya PNG, kinaron se cut kiya hua, peeche transparent)
private const val EV_IMG_BANNER = "file:///android_asset/img/ev_banner.webp"
private const val EV_BANNER_ASPECT = 3.2258f
private const val EV_IMG_CHEST = "file:///android_asset/img/ev_card_chest.webp"
private const val EV_IMG_VIP = "file:///android_asset/img/ev_card_vip.webp"
private const val EV_IMG_TASKS = "file:///android_asset/img/ev_card_tasks.webp"
private const val EV_IMG_DAILY = "file:///android_asset/img/ev_card_daily.webp"
private const val EV_IMG_LEVEL = "file:///android_asset/img/ev_card_level.webp"

// Admin panel (Screens > Events > "Card ka size"): unchai / gap / kone / side ki jagah. Khali = pehle jaisa.
private fun evSetInt(key: String, def: Int, lo: Int, hi: Int): Int =
    (AppConfigStore.setting(key, "").trim().toIntOrNull() ?: def).coerceIn(lo, hi)

internal fun evNum(n: Long): String = java.text.NumberFormat.getIntegerInstance().format(n)

private fun evClock(sec: Long): String {
    val s = if (sec < 0) 0 else sec
    return String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

// Pichli baar ka Events state — screen khulte hi foran dikhe (server ka jawab aane tak "..." na dikhe)
private object EvCache { var last: EvState? = null }

@Composable
fun EventsScreen(navController: NavController) {
    val context = LocalContext.current
    var st by remember { mutableStateOf<EvState?>(EvCache.last) }
    var coins by remember { mutableStateOf(BackendClient.coins) }
    var diamonds by remember { mutableStateOf(BackendClient.diamonds) }
    var sheet by remember { mutableStateOf("") } // "", daily, tasks, level
    var popup by remember { mutableStateOf<Triple<String, Long, Long>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var chestLeft by remember { mutableStateOf(0L) }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.EvStateMsg -> main.post {
                    st = m.s
                    EvCache.last = m.s
                    busy = false
                    if (m.s.claimKind.isNotEmpty() && (m.s.claimC > 0L || m.s.claimD > 0L)) {
                        popup = Triple(m.s.claimKind, m.s.claimC, m.s.claimD)
                    }
                }
                is ServerMessage.VipActivated -> main.post { BackendClient.eventsGet() }
                is ServerMessage.EvError -> main.post {
                    busy = false
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                }
                is ServerMessage.Wallet -> main.post {
                    m.coins?.let { coins = it }
                    m.diamonds?.let { diamonds = it }
                }
                is ServerMessage.Auth -> main.post { coins = m.coins; diamonds = m.diamonds }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.eventsGet()
        onDispose { BackendClient.removeListener(l) }
    }

    // Gold Chest ka countdown
    LaunchedEffect(st) {
        chestLeft = st?.chestWaitSec ?: 0L
        while (chestLeft > 0L) {
            delay(1000L)
            chestLeft -= 1L
        }
    }
    // Server ka jawab na aaye to button hamesha ke liye na atke
    LaunchedEffect(busy) {
        if (busy) {
            delay(8000L)
            busy = false
        }
    }
    LaunchedEffect(popup) {
        if (popup != null) {
            delay(2400L)
            popup = null
        }
    }
    BackHandler(enabled = sheet.isNotEmpty() || popup != null) {
        if (popup != null) popup = null else sheet = ""
    }

    val claim: (String) -> Unit = { a ->
        if (!busy) {
            busy = true
            BackendClient.eventsClaim(a)
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(EvTop, EvBottom)))) {
        // Admin panel (Screens > Events): wallpaper + peeche wale items
        ConfigScreenBackground("events")
        ConfigScreenElements("events", navController, "back")

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- upar ki patti: back, profile photo, coins, diamonds (Home jaisi) ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CfgIcon("evBack", 40.dp, 40.dp, onTap = { navController.safePop() }) {
                    Text("\u2039", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(4.dp))
                HomeAvatar(onClick = { navController.safeNavigate("vp_profile_edit") { launchSingleTop = true } })
                Spacer(Modifier.width(6.dp))
                HomeWalletPills(
                    coins = coins, diamonds = diamonds,
                    onCoinClick = { ShopStore.tab = 0; navController.safeNavigate("vp_shop") { launchSingleTop = true } },
                    onGemClick = { ShopStore.tab = 1; navController.safeNavigate("vp_shop") { launchSingleTop = true } }
                )
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(evSetInt("ev_gap", 12, 0, 60).dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = evSetInt("ev_padx", 14, 0, 90).dp, end = evSetInt("ev_padx", 14, 0, 90).dp, top = 4.dp, bottom = 24.dp)
            ) {
                item { EvBanner() }

                // 1. Gold Chest
                item {
                    val s = st
                    EvCard(
                        bgKey = "evBgChest", lblKey = "evLblChest", defLabel = "Golds Chest", icon = "\uD83D\uDCB0",
                        defImage = EV_IMG_CHEST, aspect = 2.91f,
                        grad = listOf(Color(0xFF5B3FD0), Color(0xFF2E7DB8)), onClick = { if (s != null && chestLeft <= 0L) claim("chest") }
                    ) {
                        if (s == null) {
                            Text("...", color = Color.White, fontSize = 14.sp)
                        } else if (chestLeft <= 0L) {
                            EvButton("Collect", EvGold, Color(0xFF5A3A00)) { claim("chest") }
                        } else {
                            Text("\u23F1 " + evClock(chestLeft), color = Color(0xFFFFE9A8), fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                // 2. VIP
                item {
                    val s = st
                    EvCard(
                        bgKey = "evBgVip", lblKey = "evLblVip", defLabel = "VIP Subscription", icon = "\uD83D\uDC51",
                        defImage = EV_IMG_VIP, aspect = 3.667f,
                        grad = listOf(Color(0xFFE7A421), Color(0xFFB66A0A)),
                        showDot = s != null && s.vipActive && s.vipBonusReady,
                        onClick = {
                            // Seedha store ka Subscriptions tab (Knight / Baron) — beech ka "Renew / Upgrade" page nahi
                            ShopStore.tab = 2
                            navController.safeNavigate("vp_shop") { launchSingleTop = true }
                        }
                    ) { }
                }
                // 3. Daily Tasks
                item {
                    val s = st
                    val ready = s?.tasks?.count { !it.claimed && it.prog >= it.target } ?: 0
                    EvCard(
                        bgKey = "evBgTasks", lblKey = "evLblTasks", defLabel = "Daily Tasks", icon = "\uD83D\uDCCB",
                        defImage = EV_IMG_TASKS, aspect = 4.348f,
                        grad = listOf(Color(0xFF14B8A6), Color(0xFF0E7C86)),
                        showDot = s != null && ready > 0, onClick = { sheet = "tasks" }
                    ) { }
                }
                // 4. Daily Reward
                item {
                    val s = st
                    EvCard(
                        bgKey = "evBgDaily", lblKey = "evLblDaily", defLabel = "Daily Reward", icon = "\uD83D\uDCC5",
                        defImage = EV_IMG_DAILY, aspect = 3.716f,
                        grad = listOf(Color(0xFF1FBF8F), Color(0xFF1B8E6A)),
                        showDot = s != null && !s.dailyClaimedToday, onClick = { sheet = "daily" }
                    ) {
                        if (s != null) {
                            EvBar(s.dailyDone / 7f, "Day " + s.dailyDone + "/7")
                        }
                    }
                }
                // 5. Level Reward
                item {
                    val s = st
                    EvCard(
                        bgKey = "evBgLevel", lblKey = "evLblLevel", defLabel = "Level Reward", icon = "\uD83C\uDFC5",
                        defImage = EV_IMG_LEVEL, aspect = 4.089f,
                        grad = listOf(Color(0xFFD99A1E), Color(0xFF8D5A0B)),
                        showDot = s != null && s.lvPending > 0, onClick = { sheet = "level" }
                    ) {
                        if (s != null) {
                            Text("Level " + s.level, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // ---- neeche ke 4 buttons (Events / Battle / Chat / Social) — Home jaise ----
            LobbyBottomNav(active = "navEvents", onSelect = { key ->
                when (key) {
                    "navChat" -> navController.safeNavigate("vp_party") { popUpTo("vp_home"); launchSingleTop = true }
                    "navSocial" -> navController.safeNavigate("vp_social") { popUpTo("vp_home"); launchSingleTop = true }
                    "navBattle" -> {
                        val e = AppConfigStore.element("navBattle")
                        if (e.action.isNotBlank()) {
                            com.voiceludo.app.ui.common.runConfigAction(e.action, navController, context)
                        } else if (!navController.popBackStack("vp_home", false)) {
                            navController.safeNavigate("vp_home") { launchSingleTop = true }
                        }
                    }
                    else -> {}
                }
            })
        }

        // ---- neeche se khulne wale sheets ----
        val s = st
        if (s != null) {
            when (sheet) {
                "daily" -> EvSheet("Daily Reward", onClose = { sheet = "" }) { EvDailySheet(s, busy) { claim("daily") } }
                "tasks" -> EvSheet("Daily Tasks", onClose = { sheet = "" }) { EvTasksSheet(s, busy) { id -> claim("task:$id") } }
                "level" -> EvSheet("Level Reward", onClose = { sheet = "" }) { EvLevelSheet(s, busy) { claim("level") } }
            }
        }

        // ---- reward mila: popup ----
        val pp = popup
        if (pp != null) {
            EvRewardPopup("\uD83C\uDF89", "You got", "", pp.second, pp.third) { popup = null }
        }

        // Admin panel (Screens > Events) ke extra icons / buttons (sab se upar)
        ConfigScreenElements("events", navController, "front")
    }
}

// ---------------- chhote hisse ----------------

@Composable
internal fun EvCoin(size: Dp) {
    // Apna V coin (admin ki "coinPill" image, warna bundled coin-v.png) — har jagah wahi.
    com.voiceludo.app.ui.common.RemoteArt(com.voiceludo.app.ui.ludo.coinIconUrl(), Modifier.size(size), androidx.compose.ui.layout.ContentScale.Fit)
}

// Game ka apna diamond icon (admin "gemPill" image, warna bundled diamond.png) — home / shop jaisa hi.
@Composable
internal fun EvGem(size: Dp) {
    RemoteArt(gemIconUrl(), Modifier.size(size), ContentScale.Fit)
}

@Composable
internal fun EvPill(coinText: String, isCoin: Boolean) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).padding(start = 4.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCoin) CfgIcon("evCoinIcon", 24.dp, 24.dp) { EvCoin(24.dp) }
        else CfgIcon("evGemIcon", 24.dp, 24.dp) { EvGem(24.dp) }
        Spacer(Modifier.width(6.dp))
        Text(coinText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun EvLevelBadge(level: Long, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFB36BFF), Color(0xFF5B2BD0))))
            .border(2.dp, EvGold, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(level.toString(), color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun EvDot(modifier: Modifier = Modifier) {
    Box(modifier.size(11.dp).clip(CircleShape).background(Color(0xFFFF3B3B)).border(1.dp, Color.White, CircleShape))
}

@Composable
internal fun EvButton(text: String, bg: Color, fg: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(22.dp))
            .background(if (enabled) Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.82f))) else Brush.verticalGradient(listOf(Color(0xFF8A8A8A), Color(0xFF6E6E6E))))
            .border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(22.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 26.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) fg else Color(0xFFDDDDDD), fontSize = 15.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun EvBar(frac: Float, label: String) {
    val f = if (frac < 0f) 0f else if (frac > 1f) 1f else frac
    Box(
        Modifier.width(150.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B3B2E))
            .border(1.5.dp, Color(0x55FFFFFF), RoundedCornerShape(12.dp))
    ) {
        if (f > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Brush.horizontalGradient(listOf(Color(0xFF2EE05A), Color(0xFF14A83B)))))
        }
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
    }
}

// Upar ka bada banner. Default: naya "Events" PNG (app ke andar). Admin panel ki purani evBanner image tabhi chalti hai
// jab setting "ev_use_admin_img" = 1 ho. Purana jamuni "Events" button hata diya gaya.
@Composable
private fun EvBanner() {
    val cfg = AppConfigStore.element("evBanner")
    val useAdmin = cfg.image.isNotBlank() && AppConfigStore.setting("ev_use_admin_img", "").trim() == "1"
    if (!useAdmin) {
        RemoteArt(EV_IMG_BANNER, Modifier.fillMaxWidth().aspectRatio(EV_BANNER_ASPECT), ContentScale.FillBounds)
        return
    }
    Box(
        Modifier.fillMaxWidth().height(evSetInt("ev_bannerH", 110, 40, 260).dp).clip(RoundedCornerShape(evSetInt("ev_rad", 20, 0, 60).dp)),
        contentAlignment = Alignment.Center
    ) {
        RemoteArt(cfg.image, Modifier.fillMaxSize(), ContentScale.Crop)
    }
}

// Ek card. Default: app ke andar ki naye PNG (naam + icon image mein hi hai). Admin panel ki purani evBg* image tabhi chalti hai
// jab setting "ev_use_admin_img" = 1 ho. Naam / icon / info admin se ab bhi badal sakte ho.
@Composable
private fun EvCard(
    bgKey: String, lblKey: String, defLabel: String, icon: String, grad: List<Color>,
    defImage: String, aspect: Float,
    showDot: Boolean = false,
    onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    val lbl = AppConfigStore.element(lblKey)
    // Admin: "Card" band = poora card chhup jata hai; "naam" band = sirf naam; "Info" band = Collect / status / timer
    val suffix = bgKey.removePrefix("evBg")
    val infoKey = "evInfo" + suffix
    if (!AppConfigStore.element("evCard" + suffix).visible) return
    val bg = AppConfigStore.element(bgKey)
    val iconKey = "evIcon" + suffix
    val ic = AppConfigStore.element(iconKey)
    val title = lbl.label.ifBlank { defLabel }
    val fs = if (lbl.fontSize > 0) lbl.fontSize else 24
    val useAdminImg = bg.image.isNotBlank() && AppConfigStore.setting("ev_use_admin_img", "").trim() == "1"
    val img = if (useAdminImg) bg.image else defImage
    val bundled = !useAdminImg
    val customH = AppConfigStore.setting("ev_h_" + suffix.lowercase(), "").trim().toIntOrNull()
    // Admin: "Card ka rang / kinara hatao" — halki / transparent image par card ka rang na chadhe (image saaf dikhe)
    val plain = bundled || AppConfigStore.setting("ev_plain_" + suffix.lowercase(), "").trim() == "1"
    val shape = RoundedCornerShape(evSetInt("ev_rad", 20, 0, 60).dp)
    val naturalH = bundled && customH == null
    Box(
        Modifier.fillMaxWidth()
            .then(if (naturalH) Modifier.aspectRatio(aspect) else Modifier.height(evSetInt("ev_h_" + suffix.lowercase(), 112, 50, 300).dp))
            // Naye PNG ke kone pehle se gol / transparent hain — upar se clip nahi karte
            .then(if (bundled) Modifier else Modifier.clip(shape))
            .then(
                if (plain) Modifier else Modifier
                    .background(Brush.horizontalGradient(listOf(cfgColor("ev_" + suffix.lowercase() + "A", grad[0]), cfgColor("ev_" + suffix.lowercase() + "B", grad[1]))))
                    .border(2.dp, cfgColor("ev_border", Color(0x88FFE9A8)), shape)
            )
            .clickable { onClick() }
    ) {
        RemoteArt(img, Modifier.fillMaxSize(), if (naturalH) ContentScale.FillBounds else ContentScale.Crop)
        // Icon: image mein pehle se hai. Emoji icon sirf tab jab admin ne alag icon image lagayi ho.
        if (ic.image.isNotBlank()) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 18.dp)) {
                CfgIcon(iconKey, 64.dp, 64.dp) { Text(icon, fontSize = 54.sp) }
            }
        }
        // Naam image mein hai. Admin ne alag naam / image di ho to hi upar dikhao. Collect / timer / status neeche-right mein.
        if (lbl.label.isNotBlank() || lbl.image.isNotBlank()) {
            Box(Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 8.dp)) {
                CfgIcon(lblKey, 170.dp, 64.dp) {
                    Text(title, color = Color.White, fontSize = fs.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 10.dp)) {
            CfgItem(infoKey) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
            }
        }
        // Naya / claim karne layak: chhota laal nishan, card ke kone par (fixed size, admin ke Info size se nahi badhta)
        if (showDot) EvDot(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp))
    }
}

// Neeche se khulne wala sheet
@Composable
internal fun EvSheet(title: String, onClose: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.82f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF16705A), Color(0xFF0A3A2F))))
                .border(2.dp, Color(0x66FFE9A8), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                Text("\u2715", color = Color(0xFFD6F5EA), fontSize = 22.sp, modifier = Modifier.clickable { onClose() }.padding(6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { body() }
        }
    }
}

@Composable
private fun EvRewardText(c: Long, d: Long, small: Boolean = false) {
    val fs = if (small) 13.sp else 15.sp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (c > 0L) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvCoin(if (small) 14.dp else 18.dp)
                Spacer(Modifier.width(4.dp))
                Text(evNum(c), color = EvGold, fontSize = fs, fontWeight = FontWeight.Black)
            }
        }
        if (d > 0L) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvGem(if (small) 14.dp else 18.dp)
                Spacer(Modifier.width(4.dp))
                Text(evNum(d), color = Color(0xFF6FE3FF), fontSize = fs, fontWeight = FontWeight.Black)
            }
        }
    }
}

// ---------------- Daily Reward ----------------

@Composable
private fun EvDailySheet(s: EvState, busy: Boolean, onClaim: () -> Unit) {
    val next = if (s.dailyClaimedToday) -1 else s.dailyDone + 1
    Text(
        "Open the app every day to get your reward. If you miss a day, it starts again from Day 1.",
        color = Color(0xFFD6F5EA), fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp)
    )
    val rows = listOf(s.dailyDays.take(4), s.dailyDays.drop(4))
    for (row in rows) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in row) {
                val done = d.day <= s.dailyDone
                val today = d.day == next
                Column(
                    Modifier.weight(1f).height(116.dp).clip(RoundedCornerShape(16.dp))
                        .background(
                            if (today) Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFE8A21A)))
                            else Brush.verticalGradient(listOf(Color(0xFF1F8A70), Color(0xFF126352)))
                        )
                        .border(if (today) 3.dp else 1.5.dp, if (today) Color.White else Color(0x55FFFFFF), RoundedCornerShape(16.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Day " + d.day, color = if (today) Color(0xFF5A3A00) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    if (done) {
                        Text("\u2714", color = Color(0xFF7CFFA1), fontSize = 30.sp, fontWeight = FontWeight.Black)
                    } else {
                        if (d.d > 0L && d.c > 0L) Text("\uD83C\uDF81", fontSize = 28.sp)
                        else if (d.d > 0L) EvGem(30.dp)
                        else EvCoin(30.dp)
                    }
                    Box(Modifier.alpha(if (done) 0.5f else 1f)) { EvRewardText(d.c, d.d, small = true) }
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (s.dailyClaimedToday) EvButton("Come back tomorrow", EvGreenBtn, Color.White, enabled = false) {}
        else EvButton(if (busy) "..." else "Claim Day " + (s.dailyDone + 1), EvGold, Color(0xFF5A3A00), enabled = !busy) { onClaim() }
    }
}

// ---------------- Daily Tasks ----------------

@Composable
private fun EvTasksSheet(s: EvState, busy: Boolean, onClaim: (String) -> Unit) {
    Text("Tasks refresh every day.", color = Color(0xFFD6F5EA), fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
    for (t in s.tasks) {
        val ready = !t.claimed && t.prog >= t.target
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp))
                .background(Color(0x33000000)).border(1.5.dp, Color(0x44FFFFFF), RoundedCornerShape(16.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(t.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                EvBar(if (t.target > 0L) t.prog.toFloat() / t.target.toFloat() else 0f, "" + (if (t.prog > t.target) t.target else t.prog) + "/" + t.target)
            }
            Spacer(Modifier.width(10.dp))
            EvRewardText(t.c, t.d, small = true)
            Spacer(Modifier.width(10.dp))
            when {
                t.claimed -> Text("\u2714", color = Color(0xFF7CFFA1), fontSize = 26.sp, fontWeight = FontWeight.Black)
                ready -> EvButton(if (busy) "..." else "Claim", EvGold, Color(0xFF5A3A00), enabled = !busy) { onClaim(t.id) }
                else -> Text("Go", color = Color(0xFFB8D8CE), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------- Level Reward ----------------

@Composable
private fun EvLevelSheet(s: EvState, busy: Boolean, onClaim: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        EvLevelBadge(s.level, 54.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Level " + s.level, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            EvBar(if (s.xpNeed > 0L) s.xpCur.toFloat() / s.xpNeed.toFloat() else 0f, "XP " + s.xpCur + "/" + s.xpNeed)
        }
    }
    Text(
        "Win a game (50 XP), lose (20 XP), daily reward and tasks give XP. You get a reward when you level up.",
        color = Color(0xFFD6F5EA), fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
    )
    for (r in s.lvRows) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                .background(if (r.ready) Color(0x55FFC83D) else Color(0x33000000))
                .border(1.5.dp, if (r.ready) EvGold else Color(0x33FFFFFF), RoundedCornerShape(14.dp)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EvLevelBadge(r.level, 34.dp)
            Spacer(Modifier.width(12.dp))
            Text("Level " + r.level, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            EvRewardText(r.c, r.d, small = true)
            Spacer(Modifier.width(10.dp))
            Text(if (r.ready) "\u2714 Ready" else "\uD83D\uDD12", color = if (r.ready) Color(0xFF7CFFA1) else Color(0xFFB8D8CE), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(6.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (s.lvPending > 0) EvButton(if (busy) "..." else "Claim all (" + s.lvPending + ")", EvGold, Color(0xFF5A3A00), enabled = !busy) { onClaim() }
        else EvButton("No reward yet", EvGreenBtn, Color.White, enabled = false) {}
    }
}

// ---------------- reward popup (Events claim + VIP khareedna, dono ek hi) ----------------

@Composable
internal fun EvRewardPopup(emoji: String, heading: String, sub: String, c: Long, d: Long, onDismiss: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3B2A8A), Color(0xFF1A1250))))
                .border(2.dp, EvGold, RoundedCornerShape(24.dp))
                .padding(horizontal = 36.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(emoji, fontSize = 44.sp)
            Spacer(Modifier.height(6.dp))
            Text(heading, color = if (sub.isEmpty()) Color(0xFFD8D4FF) else EvGold, fontSize = if (sub.isEmpty()) 15.sp else 19.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            if (sub.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(sub, color = Color(0xFFD8D4FF), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            if (c > 0L) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvCoin(28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("+" + evNum(c), color = EvGold, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
            }
            if (d > 0L) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvGem(28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("+" + evNum(d), color = Color(0xFF6FE3FF), fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

// Poori app ke upar (MainActivity se): VIP approve hote hi, jis screen par bhi ho, bonus ka popup foran aata hai.
@Composable
fun VipActivatedPopup() {
    var data by remember { mutableStateOf<ServerMessage.VipActivated?>(null) }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m -> if (m is ServerMessage.VipActivated) main.post { data = m } }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    LaunchedEffect(data) {
        if (data != null) {
            delay(4500L)
            data = null
        }
    }
    val v = data ?: return
    val baron = v.tier == "baron"
    EvRewardPopup(
        if (baron) "\u2694\uFE0F" else "\uD83D\uDEE1\uFE0F",
        "VIP " + (if (baron) "Baron" else "Knight") + " activated!",
        v.days.toString() + " days" + (if (v.c > 0L || v.d > 0L) " \u2022 Today's bonus" else ""),
        v.c, v.d
    ) { data = null }
}
