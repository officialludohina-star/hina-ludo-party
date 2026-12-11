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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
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
import kotlinx.coroutines.launch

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
        val pp0 = popup
        if (pp0 != null) {
            // Dabba khulne ki poori animation (~4 sec) dikhe — us ke liye zyada waqt; baaki popup pehle jaise 2.4 sec
            val isBox = pp0.first == "chest" || pp0.first.startsWith("task:") || pp0.first.startsWith("level") ||
                (pp0.first == "daily" && pp0.second > 0L && pp0.third > 0L)
            delay(if (isBox) 7000L else 2400L)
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
                            // Chest tayyar: Collect button dhadakta hai (pata chale ke kholna hai)
                            val cp = androidx.compose.animation.core.rememberInfiniteTransition(label = "chestBtn")
                            val cs by cp.animateFloat(1f, 1.1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(650), androidx.compose.animation.core.RepeatMode.Reverse), label = "cs")
                            Box(Modifier.graphicsLayer { scaleX = cs; scaleY = cs }) { EvButton("Collect", EvGold, Color(0xFF5A3A00)) { claim("chest") } }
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
                "daily" -> EvDailyPopup(s, busy, onClose = { sheet = "" }) { claim("daily") }
                "tasks" -> EvSheet("Daily Tasks", onClose = { sheet = "" }) {
                    EvTasksSheet(s, busy, onClaim = { id -> claim("task:$id") }, onGo = { kind ->
                        sheet = ""
                        // Go: Ludo wale tasks -> mode chuno, room wale (share / mic / gift) -> voice rooms
                        if (kind == "win_c2" || kind == "gold" || kind == "play" || kind == "win")
                            navController.safeNavigate("ludo_mode_select") { launchSingleTop = true }
                        else navController.safeNavigate("vp_party") { launchSingleTop = true }
                    })
                }
                "level" -> EvSheet("Level Reward", onClose = { sheet = "" }, footer = { EvLevelFooter(s, busy) { action -> claim(action) } }) { EvLevelSheet(s, busy) { action -> claim(action) } }
            }
        }

        // ---- reward mila: popup ----
        val pp = popup
        if (pp != null) {
            val box = if (pp.first.startsWith("task:")) s?.tasks?.firstOrNull { it.id == pp.first.removePrefix("task:") }?.box ?: "medium" else ""
            if (box.isNotEmpty()) EvRewardPopup("", "Box opened!", "", pp.second, pp.third, art = evBoxImg(box), chest = true) { popup = null }
            else if (pp.first.startsWith("level")) {
                val lv = pp.first.removePrefix("level").removePrefix(":").toLongOrNull() ?: (s?.level ?: 0L)
                EvRewardPopup("", if (pp.first.contains(":")) "Level $lv reward!" else "Level rewards collected!", "", pp.second, pp.third, level = lv.coerceAtLeast(1L)) { popup = null }
            }
            // Naya asli dabba SIRF Daily Tasks ke dabbon mein (user) — Gold Chest / Day 7 pehle jaisi apni tasveer ke saath
            else if (pp.first == "chest") EvRewardPopup("", "Golds Chest opened!", "", pp.second, pp.third, art = EV_SHOP + "coin_6.webp") { popup = null }
            else if (pp.first == "daily" && pp.second > 0L && pp.third > 0L) EvRewardPopup("", "Day 7 chest opened!", "", pp.second, pp.third, art = EV_SHOP + "coin_6.webp") { popup = null }
            else EvRewardPopup("\uD83C\uDF89", "You got", "", pp.second, pp.third) { popup = null }
        }
        // Gold Chest se Ludo Skin ke tukde (coins wala popup band hone ke baad)
        if (pp == null) {
            val drops = com.voiceludo.app.net.SkinStore.lastDrops
            if (drops.isNotEmpty()) {
                SkinDropPopup(drops, onOpen = {
                    com.voiceludo.app.net.SkinStore.lastDrops = emptyList()
                    navController.safeNavigate("vp_ludo_skin") { launchSingleTop = true }
                }) { com.voiceludo.app.net.SkinStore.lastDrops = emptyList() }
            }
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
    LevelBadge(level.coerceAtLeast(1L), size) // game ki apni level tasveer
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
internal fun EvSheet(title: String, onClose: () -> Unit, footer: (@Composable () -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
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
                com.voiceludo.app.ui.voiceparty.GameCloseIcon(28.dp, Modifier.clickable { onClose() }.padding(6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { body() }
            if (footer != null) footer()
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
// Popup: upar "Daily Reward" sunehra title, hare frame ke andar Day 1-6 (3x2) aur neeche chaudi Day 7 (chest).
// Le liye = sleti card + hara tick, aaj = sunehri chamakti card ("TODAY"), aage wale = safed-hari card.
// Tasveerein game ki apni shop wali (assets/img/shop: coin / diamond / chest). Har din EK hi reward (x2 nahi).

private const val EV_SHOP = "file:///android_asset/img/shop/"

private fun evDayIcon(c: Long, d: Long, last: Boolean): String = EV_SHOP + when {
    last || (c > 0L && d > 0L) -> "coin_6.webp"
    d > 0L -> if (d < 20L) "diamond_2.webp" else "diamond_3.webp"
    c < 1000L -> "coin_2.webp"
    c < 2000L -> "coin_3.webp"
    else -> "coin_4.webp"
}

@Composable
private fun EvCheckRing(size: Dp) {
    SafeCanvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(Color.White, radius = w / 2f)
        drawCircle(Color(0xFF35D46A), radius = w / 2f - w * 0.04f, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.075f))
        drawCircle(Color(0x33FFFFFF), radius = w / 2f - w * 0.12f)
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.27f, w * 0.52f); lineTo(w * 0.44f, w * 0.68f); lineTo(w * 0.75f, w * 0.34f)
        }
        drawPath(
            p, Color(0xFF35D46A),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                w * 0.11f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun EvDayCard(modifier: Modifier, day: com.voiceludo.app.net.EvDay, done: Boolean, today: Boolean, last: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val bg = when {
        done -> listOf(Color(0xFFCFD8D4), Color(0xFFB9C6C0))
        today -> listOf(Color(0xFFFFE9A3), Color(0xFFF6C446))
        else -> listOf(Color(0xFFFFFFFF), Color(0xFFE4FBF1))
    }
    val edge = when { done -> Color(0xFF8EA39A); today -> Color(0xFFC98E14); else -> Color(0xFF5CBF98) }
    val strip = when {
        done -> listOf(Color(0xFF93ACA2), Color(0xFF7E988E))
        today -> listOf(Color(0xFFE7A624), Color(0xFFCF8A10))
        else -> listOf(Color(0xFF9FE8CB), Color(0xFF7FD9B7))
    }
    val disc = when { done -> Color(0xFFD6E0DB); today -> Color(0xFFFFF0BE); else -> Color(0xFFC9F2E1) }
    val titleCol = when { done -> Color(0xFF6D8A80); today -> Color(0xFF8A5200); else -> Color(0xFF2F9A74) }
    Box(
        modifier.height(if (last) 140.dp else 140.dp)
            .then(if (today) Modifier.border(3.dp, Color(0xFFFFB300), RoundedCornerShape(16.dp)).padding(2.dp) else Modifier)
    ) {
        // neeche ka gehra kinara (3D)
        Box(Modifier.matchParentSize().padding(top = 3.dp).clip(shape).background(edge))
        Column(
            Modifier.fillMaxSize().padding(bottom = 3.dp).clip(shape).background(Brush.verticalGradient(bg))
                .border(2.dp, if (today) Color(0xFFFFF3C0) else Color(0x66FFFFFF), shape),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(7.dp))
            Text("Day " + day.day, color = titleCol, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(if (last) 116.dp else 66.dp, if (last) 70.dp else 66.dp)
                        .clip(RoundedCornerShape(40.dp)).background(disc)
                )
                if (last) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RemoteArt(EV_SHOP + "coin_6.webp", Modifier.size(96.dp, 78.dp).alpha(if (done) 0.75f else 1f), ContentScale.Fit)
                        RemoteArt(EV_SHOP + "diamond_5.webp", Modifier.offset(x = (-22).dp).size(80.dp, 64.dp).alpha(if (done) 0.75f else 1f), ContentScale.Fit)
                    }
                } else {
                    RemoteArt(evDayIcon(day.c, day.d, false), Modifier.size(58.dp).alpha(if (done) 0.75f else 1f), ContentScale.Fit)
                }
                if (done) EvCheckRing(if (last) 62.dp else 60.dp)
            }
            Row(
                Modifier.fillMaxWidth().height(30.dp).background(Brush.verticalGradient(strip)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                val txt = if (done) Color(0xFFE8F0EC) else Color.White
                if (day.c > 0L) {
                    EvCoin(18.dp); Spacer(Modifier.width(4.dp))
                    Text(evNum(day.c), color = txt, fontSize = 15.sp, fontWeight = FontWeight.Black, style = EvTxtShadow)
                }
                if (day.c > 0L && day.d > 0L) Text("  +  ", color = txt, fontSize = 13.sp, fontWeight = FontWeight.Black)
                if (day.d > 0L) {
                    EvGem(17.dp); Spacer(Modifier.width(4.dp))
                    Text(evNum(day.d), color = txt, fontSize = 15.sp, fontWeight = FontWeight.Black, style = EvTxtShadow)
                }
                if (last) Text("   Chest", color = txt, fontSize = 14.sp, fontWeight = FontWeight.Black, style = EvTxtShadow)
            }
        }
        if (today) {
            Text(
                "TODAY", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .background(Color(0xFFFF3D57)).padding(horizontal = 8.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun EvDailyPopup(s: EvState, busy: Boolean, onClose: () -> Unit, onClaim: () -> Unit) {
    val next = if (s.dailyClaimedToday) -1 else s.dailyDone + 1
    Box(
        Modifier.fillMaxSize().background(Color(0xA6000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ---- title ----
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "Daily Reward", color = Color(0xFF1D6B4C), fontSize = 34.sp, fontWeight = FontWeight.Black,
                    style = androidx.compose.ui.text.TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 9f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                )
                Text(
                    "Daily Reward", color = Color(0xFFFFE45C), fontSize = 34.sp, fontWeight = FontWeight.Black,
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x99FFC83D), androidx.compose.ui.geometry.Offset(0f, 0f), 18f))
                )
            }
            Text("Come back every day for bigger rewards", color = Color(0xFFD8FFE9), fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, style = EvTxtShadow)
            Spacer(Modifier.height(6.dp))
            // ---- frame (upar coin / diamond jhaankte hue) ----
            Box {
                Column(
                    Modifier.padding(top = 26.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF5FE0B2), Color(0xFF2BB589), Color(0xFF1F9A72))))
                        .border(2.dp, Color(0x8CFFFFFF), RoundedCornerShape(26.dp)).padding(12.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFE9FFF6), Color(0xFFC9F3E2)))).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        val days = s.dailyDays
                        val grid = if (days.size >= 7) days.take(days.size - 1) else days
                        for (row in grid.chunked(3)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                for (d in row) EvDayCard(Modifier.weight(1f), d, d.day <= s.dailyDone, d.day == next, false)
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (days.size >= 7) {
                            val d = days.last()
                            EvDayCard(Modifier.fillMaxWidth(), d, d.day <= s.dailyDone, d.day == next, true)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    val deco = listOf("diamond_1" to 34, "coin_1" to 44, "diamond_1" to 44, "coin_1" to 34, "coin_1" to 44, "diamond_1" to 34)
                    for ((n, h) in deco) {
                        RemoteArt(EV_SHOP + n + ".webp", Modifier.padding(horizontal = 4.dp).size((h * 1.25f).dp, h.dp), ContentScale.Fit)
                    }
                }
                // band karne ka X
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 14.dp).size(34.dp).clip(CircleShape).clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { com.voiceludo.app.ui.voiceparty.GameCloseIcon(32.dp) }
            }
            Spacer(Modifier.height(16.dp))
            // ---- Collect ----
            val can = !s.dailyClaimedToday && !busy
            val shape = RoundedCornerShape(30.dp)
            Box(
                Modifier.size(220.dp, 60.dp).clickable(enabled = can, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClaim() }
            ) {
                Box(Modifier.fillMaxWidth().height(56.dp).align(Alignment.BottomCenter).clip(shape).background(if (s.dailyClaimedToday) Color(0xFF7D7D7D) else Color(0xFFB86A00)))
                Box(
                    Modifier.fillMaxWidth().height(54.dp).align(Alignment.TopCenter).clip(shape)
                        .background(
                            if (s.dailyClaimedToday) Brush.verticalGradient(listOf(Color(0xFFE2E2E2), Color(0xFFB0B0B0)))
                            else Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFFF9D00)))
                        )
                        .border(2.dp, if (s.dailyClaimedToday) Color(0xFFF2F2F2) else Color(0xFFFFF3C4), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth().height(20.dp).clip(shape).background(Color(0x59FFFFFF)))
                    Text(
                        if (busy) "..." else if (s.dailyClaimedToday) "Collected" else "Collect",
                        color = if (s.dailyClaimedToday) Color(0xFF8A8A8A) else Color(0xFF5A2C00), fontSize = 23.sp, fontWeight = FontWeight.Black
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (s.dailyClaimedToday) "Come back tomorrow for Day " + (if (s.dailyDone >= s.dailyDays.size) 1 else s.dailyDone + 1)
                else "Miss a day and it starts again from Day 1",
                color = Color(0xFFE6FFF3), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
        }
    }
}

// ---------------- Daily Tasks ----------------
// Diary jaisa panna (baayen taraf spiral ke challe). Har task ki line: baayen rangeen tircha hissa + dabba
// (game ki apni chest tasveer), beech mein naam + patti (0/5), daayen Go / Claim / Done.
// Dabbe: small = chhota sona dabba (thode coins), medium = bada sona dabba (coins), gift = neela diamond dabba
// (thode diamond + thode coins). Reward khulne par dabba khulta dikhta hai (EvRewardPopup art).

internal fun evBoxImg(box: String): String = EV_SHOP + when (box) {
    "small" -> "coin_5.webp"
    "gift" -> "diamond_6.webp"
    else -> "coin_6.webp"
}

private fun evBoxSize(box: String): Dp = when (box) { "small" -> 44.dp; "gift" -> 62.dp; else -> 56.dp }

// Ludo wale tasks hare, room wale (share / mic / gift) neele
private fun evTaskIsRoom(kind: String) = kind == "share" || kind == "mic" || kind == "gift" || kind == "room"

@Composable
private fun EvTaskBtn(text: String, kind: Int, enabled: Boolean, onClick: () -> Unit) {
    // kind: 0 = Go (hara), 1 = Claim (sunehra), 2 = Done (sleti)
    val shape = RoundedCornerShape(12.dp)
    val face = when (kind) {
        1 -> listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFFF9D00))
        2 -> listOf(Color(0xFFE3E8E6), Color(0xFFC4CCC9))
        else -> listOf(Color(0xFF5CF0C8), Color(0xFF1FC79F))
    }
    val edge = when (kind) { 1 -> Color(0xFFB86A00); 2 -> Color(0xFF9AA5A1); else -> Color(0xFF11916F) }
    val fg = when (kind) { 1 -> Color(0xFF5A2C00); 2 -> Color(0xFF7D8F88); else -> Color(0xFF0D6E5A) }
    Box(Modifier.size(84.dp, 46.dp).clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }) {
        Box(Modifier.fillMaxWidth().height(42.dp).align(Alignment.BottomCenter).clip(shape).background(edge))
        Box(
            Modifier.fillMaxWidth().height(42.dp).align(Alignment.TopCenter).clip(shape).background(Brush.verticalGradient(face))
                .border(1.5.dp, if (kind == 1) Color(0xFFFFF3C4) else if (kind == 2) Color(0x66FFFFFF) else Color(0xFFB9FFE9), shape),
            contentAlignment = Alignment.Center
        ) { Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun EvTasksSheet(s: EvState, busy: Boolean, onClaim: (String) -> Unit, onGo: (String) -> Unit) {
    Text("Tasks refresh every day. Finish a task and open its box!", color = Color(0xFFD6F5EA), fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 10.dp))
    Box(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFF2FFFA), Color(0xFFDFF6EE))))
                .border(3.dp, Color(0xFFBFE9DA), RoundedCornerShape(16.dp))
                .padding(start = 26.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)
        ) {
            for (t in s.tasks) {
                val ready = !t.claimed && t.prog >= t.target
                val room = evTaskIsRoom(t.kind)
                val shape = RoundedCornerShape(10.dp)
                Box(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).height(86.dp).clip(shape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFF6FFFB), Color(0xFFE6F7F0))))
                        .border(1.5.dp, Color(0xFFC8EBDF), shape)
                ) {
                    // baayen tircha rangeen hissa
                    SafeCanvas(Modifier.width(100.dp).fillMaxHeight()) {
                        val w = size.width
                        val h = size.height
                        val p = androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(w * 0.82f, 0f); lineTo(w, h); lineTo(0f, h); close() }
                        drawPath(
                            p, Brush.linearGradient(
                                if (room) listOf(Color(0xFFD5F2FF), Color(0xFF8FD6F5)) else listOf(Color(0xFFC9F5E2), Color(0xFF8FE3C0)),
                                start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(w, h)
                            )
                        )
                    }
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(92.dp), contentAlignment = Alignment.Center) {
                            // Zinda dabba: tayyar = chamakta + hilta (tap se bhi khulta), khul chuka = madham + tick
                            LiveBoxArt(evBoxImg(t.box), evBoxSize(t.box) * 1.25f, evBoxSize(t.box), ready = ready && !busy, done = t.claimed) { onClaim(t.id) }
                        }
                        Column(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp)) {
                            Box(Modifier.height(34.dp), contentAlignment = Alignment.CenterStart) {
                                Text(t.title, color = Color(0xFF3B5F55), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(5.dp))
                            val f = if (t.target > 0L) (t.prog.toFloat() / t.target.toFloat()).coerceIn(0f, 1f) else 0f
                            Box(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF9AA7A2))) {
                                if (f > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Brush.verticalGradient(listOf(Color(0xFF45F06A), Color(0xFF13B83A)))))
                                Text(
                                    evNum(if (t.prog > t.target) t.target else t.prog) + "/" + evNum(t.target), color = Color.White, fontSize = 12.sp,
                                    fontWeight = FontWeight.Black, style = EvTxtShadow, modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                        when {
                            t.claimed -> EvTaskBtn("Done ✔", 2, false) {}
                            ready -> EvTaskBtn(if (busy) "..." else "Claim", 1, !busy) { onClaim(t.id) }
                            else -> EvTaskBtn("Go", 0, true) { onGo(t.kind) }
                        }
                        Spacer(Modifier.width(9.dp))
                    }
                }
            }
        }
        // spiral ke challe (panne ke baayen kinare par)
        SafeCanvas(Modifier.matchParentSize()) {
            val step = 73.dp.toPx()
            var y = 26.dp.toPx()
            val rw = 30.dp.toPx()
            val rh = 12.dp.toPx()
            while (y < size.height - 20.dp.toPx()) {
                val tl = androidx.compose.ui.geometry.Offset(-9.dp.toPx(), y)
                drawRoundRect(Color(0x66000000), topLeft = tl + androidx.compose.ui.geometry.Offset(0f, 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(rw, rh), cornerRadius = androidx.compose.ui.geometry.CornerRadius(rh / 2))
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0xFFF4F4F4), Color(0xFF9A9A9A), Color(0xFFD8D8D8)), startY = y, endY = y + rh),
                    topLeft = tl, size = androidx.compose.ui.geometry.Size(rw, rh), cornerRadius = androidx.compose.ui.geometry.CornerRadius(rh / 2)
                )
                y += step
            }
        }
    }
}

// ---------------- Level Reward ----------------
// Level 1..100 (server level_xp.go). Upar "My level" card: kul XP (pichli XP saath) / agle level ki kul XP.
// Phir aaj ki Game XP / Gift XP (roz ki hadd, har roz nayi). Neeche level ki seedhi (timeline): har level ka badge,
// V chips + diamonds ke tiles, apna Collect (chamakta sunehra) ya Locked (kitni XP baqi). Har 5th level "BIG".
// "Collect all" neeche chipka rehta hai (EvSheet footer).

private fun evTier(level: Long): Pair<Color, Color> = when {
    level < 10 -> Color(0xFF5FE39A) to Color(0xFF0F8A4C)
    level < 30 -> Color(0xFFB36BFF) to Color(0xFF4A1FB0)
    level < 50 -> Color(0xFF4FC3FF) to Color(0xFF0D47A1)
    level < 70 -> Color(0xFFFF5A6A) to Color(0xFF8E1020)
    level < 90 -> Color(0xFFFFB74D) to Color(0xFFC43E00)
    else -> Color(0xFF5B5B5B) to Color(0xFF121212)
}

private val EvTxtShadow = androidx.compose.ui.text.TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 1f), 3f)
)

// Game ki apni level tasveer (1-9, 10-19 ... 90+) — profile / room card wali (LevelBadge)
@Composable
private fun EvShieldBadge(level: Long, size: Dp) {
    LevelBadge(level.coerceAtLeast(1L), size * 1.05f)
}

@Composable
private fun EvRewardTile(isCoin: Boolean, amount: Long, dim: Boolean = false) {
    Box(
        Modifier.size(56.dp, 42.dp).alpha(if (dim) 0.85f else 1f).clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3CC3FF), Color(0xFF1565C0))))
            .border(2.dp, Color(0xFFF4C430), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(14.dp).background(Color(0x26FFFFFF)))
        if (isCoin) EvCoin(27.dp) else EvGem(23.dp)
        Text(
            evShort(amount), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, style = EvTxtShadow,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 3.dp)
        )
    }
}

// 400000 -> "400K", 1200000 -> "1.2M"
private fun evShort(n: Long): String = when {
    n >= 1_000_000L -> (if (n % 1_000_000L == 0L) (n / 1_000_000L).toString() else String.format(java.util.Locale.US, "%.1f", n / 1_000_000.0).removeSuffix(".0")) + "M"
    n >= 1_000L -> (if (n % 1_000L == 0L) (n / 1_000L).toString() else String.format(java.util.Locale.US, "%.1f", n / 1_000.0).removeSuffix(".0")) + "K"
    else -> n.toString()
}

// Poori chaudai ki chamakdar patti (label beech mein)
@Composable
private fun EvWideBar(frac: Float, label: String, colors: List<Color>, height: Dp) {
    val f = frac.coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(Color(0x73000000))
            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(height / 2))
    ) {
        if (f > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(RoundedCornerShape(height / 2)).background(Brush.horizontalGradient(colors))) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(0.45f).background(Color(0x4DFFFFFF)))
            }
        }
        if (label.isNotEmpty()) {
            Text(
                label, color = Color.White, fontSize = (height.value * 0.6f).coerceAtMost(11.5f).sp, fontWeight = FontWeight.Black,
                style = EvTxtShadow, maxLines = 1, modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

// Collect button: tayyar = sunehra 3D, chamak guzarti rehti hai. Band = gehra sheesha + taala + kitni XP baqi.
@Composable
private fun EvCollectBtn(ready: Boolean, busy: Boolean, level: Long, sub: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(21.dp)
    if (ready) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "lvshine")
        val p by t.animateFloat(
            0f, 1f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1700, easing = androidx.compose.animation.core.LinearEasing)),
            label = "p"
        )
        Box(
            Modifier.size(88.dp, 43.dp).clickable(enabled = !busy, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
        ) {
            // neeche ka gehra kinara (3D)
            Box(Modifier.fillMaxWidth().height(40.dp).align(Alignment.BottomCenter).clip(shape).background(Color(0xFFB86A00)))
            Box(
                Modifier.fillMaxWidth().height(40.dp).align(Alignment.TopCenter).clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFFF9D00))))
                    .border(1.5.dp, Color(0xFFFFF3C4), shape)
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val h = size.height
                        val x = -w * 0.25f + p * w * 1.5f
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(x, 0f); lineTo(x + w * 0.12f, 0f); lineTo(x + w * 0.02f, h); lineTo(x - w * 0.10f, h); close()
                        }
                        drawPath(path, Color(0x99FFFFFF))
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 7.dp, vertical = 2.dp).fillMaxWidth().height(15.dp).clip(shape).background(Color(0x59FFFFFF)))
                Text(if (busy) "..." else "Collect", color = Color(0xFF5A2C00), fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }
    } else {
        Column(
            Modifier.size(88.dp, 40.dp).clip(shape).background(Color(0x52000000)).border(1.5.dp, Color(0x38FFFFFF), shape),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.seat_lock_yellow), null, Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text("Lv " + level, color = Color(0xBFFFFFFF), fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
            Text(sub, color = Color(0xFFFFD54A), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun EvTodayCard(modifier: Modifier, title: String, cur: Long, cap: Long, colors: List<Color>, icon: Int = 0) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x47000000)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != 0) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(title, color = Color(0xFFD6F5EA), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("resets daily", color = Color(0xFF9FD8C6), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        EvWideBar(if (cap > 0L) cur.toFloat() / cap.toFloat() else 0f, evNum(cur) + " / " + evNum(cap), colors, 13.dp)
    }
}

@Composable
private fun EvChip(text: String, gem: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (gem) {
            Text(text.substringBefore("#"), color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            EvGem(12.dp)
            Text(text.substringAfter("#"), color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
        } else Text(text, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun EvLevelSheet(s: EvState, busy: Boolean, onClaim: (String) -> Unit) {
    val isMax = s.level >= s.lvMax
    val span = (s.xpNext - s.xpBase).coerceAtLeast(1L)
    val left = (s.xpNext - s.xp).coerceAtLeast(0L)
    // ---- My level ----
    // Card par asli roshni: level tasveer ke peeche ghoomti sunehri kirnein + dhadakti roshni + uthte zarre, upar sheesha
    val lvFloat = androidx.compose.animation.core.rememberInfiniteTransition(label = "myLv")
    val lvDy by lvFloat.animateFloat(-3f, 3f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1500), androidx.compose.animation.core.RepeatMode.Reverse), label = "lvDy")
    Box(
        Modifier.fillMaxWidth().padding(bottom = 9.dp).shadow(6.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFF3A1C9A), Color(0xFF1D0F5A))))
            .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFD54A), Color(0xFFB8860B))), RoundedCornerShape(18.dp))
    ) {
    StageFx(
        remember { StageFxStyle(Color(0xFFFFD54A), Color(0xFFFFF1B0), rays = true, pedestal = false, particles = 14, cx = 0.15f, cy = 0.5f, strength = 0.75f) },
        Modifier.matchParentSize()
    )
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x00FFFFFF), Color(0x00FFFFFF)))))
    Row(
        Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.graphicsLayer { translationY = lvDy * density }) { EvShieldBadge(s.level, 60.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("MY LEVEL", color = Color(0xFFD8CCFF), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            Text("Level " + s.level, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, style = EvTxtShadow)
            Spacer(Modifier.height(6.dp))
            if (isMax) {
                EvWideBar(1f, "XP " + evNum(s.xp) + " • MAX", listOf(Color(0xFFFFE27A), Color(0xFFFFB300)), 18.dp)
            } else {
                EvWideBar((s.xp - s.xpBase).toFloat() / span.toFloat(), "XP " + evNum(s.xp) + " / " + evNum(s.xpNext), listOf(Color(0xFFFFE27A), Color(0xFFFFB300)), 18.dp)
                Spacer(Modifier.height(4.dp))
                Row {
                    Text(evNum(left) + " XP", color = Color(0xFFFFD54A), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                    Text(" more to reach Level " + (s.level + 1), color = Color(0xFFE8E1FF), fontSize = 11.5.sp)
                }
            }
        }
    }
    }
    // ---- Game ki level shields ki seedhi (1-9 ... 90+) ----
    LevelTierStrip(s.level)
    // ---- Aaj ki XP (dono ki roz ki hadd, har roz nayi) ----
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EvTodayCard(Modifier.weight(1f), "Game XP", s.xpGame, s.xpGameCap, listOf(Color(0xFF4DD0E1), Color(0xFF00B0FF)), com.voiceludo.app.R.drawable.yalla_game_dice)
        EvTodayCard(Modifier.weight(1f), "Gift XP", s.xpGift, s.xpGiftCap, listOf(Color(0xFFFF8AD8), Color(0xFFE040FB)), com.voiceludo.app.R.drawable.dm_ic_gift)
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EvChip("Kill +" + s.xpKill + " XP")
        EvChip("Home +" + s.xpHome + " XP")
        EvChip(s.xpGiftDia.toString() + " # gift = 1 XP", gem = true)
    }
    // ---- Level ki seedhi ----
    val readyGlow = levelReadyGlow() // tayyar (Collect) rows ki kinari dhadakti hai
    val rows = s.lvRows
    rows.forEachIndexed { i, r ->
        val big = r.level % 5L == 0L
        val isNext = r.level == s.level + 1
        val lineGold = r.ready && i + 1 < rows.size && rows[i + 1].ready
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(bottom = 0.dp)) {
            Box(Modifier.width(58.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (i + 1 < rows.size) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).width(4.dp).fillMaxHeight(0.5f).clip(RoundedCornerShape(2.dp))
                            .background(if (lineGold) Color(0xFFFFD54A) else Color(0x2EFFFFFF))
                    )
                }
                if (i > 0) {
                    Box(
                        Modifier.align(Alignment.TopCenter).width(4.dp).fillMaxHeight(0.5f).clip(RoundedCornerShape(2.dp))
                            .background(if (r.ready) Color(0xFFFFD54A) else Color(0x2EFFFFFF))
                    )
                }
                EvShieldBadge(r.level, 50.dp)
            }
            Spacer(Modifier.width(6.dp))
            val shape = RoundedCornerShape(15.dp)
            Row(
                Modifier.weight(1f).padding(bottom = 9.dp).clip(shape)
                    .background(
                        when {
                            r.ready -> Brush.horizontalGradient(listOf(Color(0xFFFFFBE8), Color(0xFFFFEEB8)))
                            big -> Brush.horizontalGradient(listOf(Color(0x38FFD54A), Color(0x14FFD54A)))
                            else -> Brush.horizontalGradient(listOf(Color(0x1AFFFFFF), Color(0x1AFFFFFF)))
                        }
                    )
                    .border(if (r.ready) (1.5f + 1.5f * readyGlow).dp else 1.5.dp, if (r.ready) Color(0xFFFFD54A).copy(alpha = 0.6f + 0.4f * readyGlow) else if (big) Color(0x8CFFD54A) else Color(0x2EFFFFFF), shape)
                    .padding(start = 10.dp, end = 9.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Level " + r.level, color = if (r.ready) Color(0xFF5B3B00) else Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                        if (big) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "★ BIG", color = Color(0xFF5A3A00), fontSize = 9.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB300))))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        if (r.ready) "✔ Reached — collect now" else "Need " + evNum(r.need) + " XP",
                        color = if (r.ready) Color(0xFF9A6A00) else Color(0xFFBFE8DA), fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (r.c > 0L) EvRewardTile(true, r.c, dim = !r.ready)
                        if (r.d > 0L) EvRewardTile(false, r.d, dim = !r.ready)
                    }
                    if (isNext && !r.ready) {
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.width(150.dp)) { EvWideBar((s.xp - s.xpBase).toFloat() / span.toFloat(), "", listOf(Color(0xFFFFE27A), Color(0xFFFFB300)), 8.dp) }
                    }
                }
                Spacer(Modifier.width(6.dp))
                EvCollectBtn(r.ready, busy, r.level, if (isNext) evShort(left) + " XP left" else "Locked") { onClaim("level:" + r.level) }
            }
        }
    }
    if (rows.isEmpty()) {
        Text("All level rewards collected 🎉", color = Color(0xFFD6F5EA), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(8.dp))
}

// Neeche chipka "Collect all (n)" — sunehra 3D, laal ginti ka nishan
@Composable
private fun EvLevelFooter(s: EvState, busy: Boolean, onClaim: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(26.dp)
        if (s.lvPending <= 0) EvButton("No reward yet", EvGreenBtn, Color.White, enabled = false) {}
        else Box {
            Box(
                Modifier.padding(top = 4.dp, end = 8.dp).clickable(enabled = !busy) { onClaim("level") }
            ) {
                Box(Modifier.matchParentSize().padding(top = 4.dp).clip(shape).background(Color(0xFFB86A00)))
                Box(
                    Modifier.padding(bottom = 4.dp).clip(shape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFFF9D00))))
                        .border(1.5.dp, Color(0xFFFFF3C4), shape).padding(horizontal = 40.dp, vertical = 11.dp)
                ) {
                    Text(if (busy) "..." else "Collect all", color = Color(0xFF5A2C00), fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).background(Color(0xFFFF3D57)).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(s.lvPending.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ---------------- reward popup (Events claim + VIP khareedna, dono ek hi) ----------------

@Composable
internal fun EvRewardPopup(emoji: String, heading: String, sub: String, c: Long, d: Long, art: String = "", level: Long = 0L, chest: Boolean = false, onDismiss: () -> Unit) {
    // Dabba (Gold Chest / Daily Tasks / Day 7): poori asli khulne wali screen (ChestRewardScene.kt)
    if (chest && art.isNotEmpty()) { ChestRewardPopup(heading, sub, c, d, art, onDismiss); return }
    // Level reward: "LEVEL UP" screen, game ki level shield ke saath (LevelRewardUi.kt)
    if (level > 0L && art.isEmpty()) { LevelRewardPopup(level, heading, c, d, onDismiss); return }
    // ---- Khulne ki animation ----
    // 1) dabba / tasveer upar se gir kar aata hai aur hilta hai  2) safed chamak (flash)  3) peeche sunehri kirnein ghoomti hain,
    // 4) chamakte zarre bahar ki taraf udte hain  5) coins / heere 0 se ginti kar ke barhte hain  6) "Tap to collect" jhilmilata hai.
    val drop = remember { androidx.compose.animation.core.Animatable(-220f) }
    val sc = remember { androidx.compose.animation.core.Animatable(0.4f) }
    val rot = remember { androidx.compose.animation.core.Animatable(0f) }
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    val burst = remember { androidx.compose.animation.core.Animatable(0f) }
    val count = remember { androidx.compose.animation.core.Animatable(0f) }
    val showRays = remember { mutableStateOf(false) }
    val chestOpened = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        launch { drop.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 380f)) }
        sc.animateTo(1f, androidx.compose.animation.core.tween(280))
        if (chest) {
            // Dabba (ChestOpenFx) khud hilta aur khulta hai — khulte hi kirnein / chamak / ginti
            while (!chestOpened.value) delay(16L)
        } else {
            repeat(3) { rot.animateTo(9f, androidx.compose.animation.core.tween(55)); rot.animateTo(-9f, androidx.compose.animation.core.tween(55)) }
            rot.animateTo(0f, androidx.compose.animation.core.tween(50))
            com.voiceludo.app.audio.SoundManager.playClick()
        }
        showRays.value = true
        launch { flash.snapTo(1f); flash.animateTo(0f, androidx.compose.animation.core.tween(520)) }
        launch { burst.animateTo(1f, androidx.compose.animation.core.tween(950, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        launch { count.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        sc.animateTo(1.18f, androidx.compose.animation.core.tween(140))
        sc.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f))
    }
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "rwd")
    val spin by inf.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "pulse")

    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xB3221060), Color(0xE6000000))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // ---- Upar: kirnein + zarre + dabba ----
            Box(Modifier.size(300.dp, 240.dp), contentAlignment = Alignment.Center) {
                if (showRays.value) {
                    SafeCanvas(Modifier.size(300.dp).graphicsLayer(rotationZ = spin)) {
                        val cx = size.width / 2f; val cy = size.height / 2f; val r = size.minDimension / 2f
                        for (i in 0 until 14) {
                            val a0 = Math.toRadians(i * 360.0 / 14).toFloat(); val a1 = Math.toRadians(i * 360.0 / 14 + 11).toFloat()
                            drawPath(androidx.compose.ui.graphics.Path().apply {
                                moveTo(cx, cy)
                                lineTo(cx + r * kotlin.math.cos(a0), cy + r * kotlin.math.sin(a0))
                                lineTo(cx + r * kotlin.math.cos(a1), cy + r * kotlin.math.sin(a1)); close()
                            }, Brush.radialGradient(listOf(Color(0x99FFE27A), Color(0x00FFE27A)), center = androidx.compose.ui.geometry.Offset(cx, cy), radius = r))
                        }
                    }
                }
                // sunehri roshni ka gola (dhadakta)
                Box(Modifier.size((150 + 20 * pulse).dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xAAFFD54A), Color(0x00FFD54A)))))
                // Dabba / level shield / bara coin
                Box(Modifier.graphicsLayer(translationY = drop.value, scaleX = sc.value, scaleY = sc.value, rotationZ = rot.value), contentAlignment = Alignment.Center) {
                    when {
                        chest && art.isNotEmpty() -> ChestOpenFx(art, gems = d > 0L && c <= d, width = 170.dp, height = 140.dp) { chestOpened.value = true }
                        art.isNotEmpty() -> RemoteArt(art, Modifier.size(150.dp, 120.dp), ContentScale.Fit)
                        level > 0L -> LevelBadge(level, 110.dp)
                        d > 0L && c <= 0L -> GameGemIcon(100.dp)
                        c > 0L -> EvCoin(100.dp)
                        else -> Text(emoji, fontSize = 64.sp)
                    }
                }
                // Udte zarre
                if (burst.value > 0f && burst.value < 1f) {
                    SafeCanvas(Modifier.matchParentSize()) {
                        val cx = size.width / 2f; val cy = size.height / 2f
                        val p = burst.value
                        for (i in 0 until 18) {
                            val ang = Math.toRadians(i * 20.0 + (i % 3) * 7).toFloat()
                            val dist = (size.minDimension * 0.18f) + p * size.minDimension * (0.42f + (i % 4) * 0.06f)
                            val x = cx + dist * kotlin.math.cos(ang); val y = cy + dist * kotlin.math.sin(ang)
                            val col = if (i % 3 == 0) Color.White else if (i % 3 == 1) Color(0xFFFFE27A) else Color(0xFF7FE8FF)
                            val rr = (if (i % 2 == 0) 7f else 4.5f) * (1f - p * 0.5f)
                            // 4 nok wala taara
                            drawPath(androidx.compose.ui.graphics.Path().apply {
                                moveTo(x, y - rr * 1.8f); lineTo(x + rr * 0.4f, y - rr * 0.4f); lineTo(x + rr * 1.8f, y); lineTo(x + rr * 0.4f, y + rr * 0.4f)
                                lineTo(x, y + rr * 1.8f); lineTo(x - rr * 0.4f, y + rr * 0.4f); lineTo(x - rr * 1.8f, y); lineTo(x - rr * 0.4f, y - rr * 0.4f); close()
                            }, col.copy(alpha = (1f - p).coerceIn(0f, 1f)))
                        }
                    }
                }
                // Safed chamak
                if (flash.value > 0f) Box(Modifier.size((120 + 160 * (1f - flash.value)).dp).clip(CircleShape).background(Color.White.copy(alpha = flash.value * 0.85f)))
            }
            // ---- Neeche: card (naam + inaam) ----
            Column(
                Modifier.padding(horizontal = 30.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF4A35A8), Color(0xFF221466))))
                    .border(2.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFE0A100).copy(alpha = 0.6f + 0.4f * pulse))), RoundedCornerShape(24.dp))
                    .padding(horizontal = 34.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    heading, color = EvGold, fontSize = 21.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF7A4A00), androidx.compose.ui.geometry.Offset(0f, 2f), 4f))
                )
                if (sub.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(sub, color = Color(0xFFD8D4FF), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(10.dp))
                if (c > 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EvCoin(32.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("+" + evNum((c * count.value).toLong()), color = EvGold, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                }
                if (d > 0L) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EvGem(30.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("+" + evNum((d * count.value).toLong()), color = Color(0xFF6FE3FF), fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Tap anywhere to collect", color = Color.White.copy(alpha = 0.45f + 0.5f * pulse), fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
        v.c, v.d,
        art = "file:///android_asset/img/vip/" + (if (baron) "badge_baron" else "badge_knight") + ".webp" // game ka apna VIP badge
    ) { data = null }
}
