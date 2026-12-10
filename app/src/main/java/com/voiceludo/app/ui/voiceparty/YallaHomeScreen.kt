package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate

import androidx.compose.foundation.background
import com.voiceludo.app.R
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.common.ConfigButtonsOverlay
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.GiftsDialog
import com.voiceludo.app.ui.common.cfgAnimation
import com.voiceludo.app.ui.common.runConfigAction
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.SessionStore

// Asal HTML (#yallaHome) ka poora lobby screen — topbar (avatar/coins/gems/shop/settings),
// league-rank locked cards, mode grid (2&4 Players / Team), bottom nav (Events/Battle/Chat/Social).
// Sab image assets wahi postimg.cc links hain jo index.html mein the, taake look bilkul match kare.
private const val HOME_BG_IMG = "file:///android_asset/img/lobby_bg.png"
private const val PILL_BG_IMG = "file:///android_asset/img/bg-add-coin.png"

// Home screen ka layout ab server (admin panel) se aata hai — AppConfigStore.
// Server na mile to wohi purani baked values chalti hain (AppConfigStore mein).
private fun cfgImg(key: String, default: String): String =
    AppConfigStore.element(key).image.ifBlank { default }

private fun cfgLabel(key: String, default: String): String =
    AppConfigStore.element(key).label.ifBlank { default }

// Panel ke "Font size" slider se naam ka size (0 = default).
private fun cfgFont(key: String, default: Int): androidx.compose.ui.unit.TextUnit =
    AppConfigStore.element(key).fontSize.let { if (it > 0) it else default }.sp

// Kisi bhi icon/card par lagao — panel ke mutabiq offset, size, dikhna/chhupna
// aur animation apply hota hai.
@Composable
internal fun Modifier.homeLayout(key: String): Modifier {
    val e = AppConfigStore.element(key)
    return this
        .offset(x = e.x.dp, y = e.y.dp)
        .graphicsLayer(
            scaleX = e.size / 100f,
            scaleY = e.size / 100f,
            alpha = if (e.visible) 1f else 0f
        )
        .cfgAnimation(e.animation)
}

@Composable
fun YallaHomeScreen(navController: NavController) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showGifts by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    // "Arafta" lobby background music — pehle sirf matching (opponent-dhoondte)
    // screen par chalti thi. User ne kaha ke Home/Lobby screen (yeh screen) par
    // bhi chalni chahiye — taake Home se Matching tak ek hi continuous mahol
    // (music) rahe. Screen chhodte hi (kisi doosre screen par jaate hi) band
    // ho jati hai; agar wapis Home par aaye to phir se shuru ho jati hai.
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.voiceludo.app.audio.SoundManager.startLobbyMusic(context)
        onDispose { com.voiceludo.app.audio.SoundManager.stopLobbyMusic() }
    }

    // Friend request / DM kisi bhi screen par aaye to pakadne ke liye (FriendsStore ek dafa listener lagata hai).
    androidx.compose.runtime.LaunchedEffect(Unit) { FriendsStore.ensure(context) }
    // League / Rank plate ka number
    androidx.compose.runtime.LaunchedEffect(Unit) { com.voiceludo.app.net.LeagueStore.refresh() }

    // Home khulte hi apna on-device saved naam/avatar (agar avatar pehle se
    // upload ho kar hosted URL ban chuka ho) ek dafa bekend ko sync kar dete
    // hain — taake agla match milte hi opponent ko sahi naam/DP dikhe, chahe
    // profile pichli baar app khuli thi tab edit hui ho.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (BackendClient.playerId != null) {
            // BUG FIX: pehle yahan is device ki local profile (khali avatar samet)
            // bhi bekend ko bhej dete thay — agar kisi wajah se is device par
            // avatarUri abhi http URL na bana ho (jaise dobara login/on-off ke
            // baad, ya login server se hui lekin local SharedPreferences purani/
            // khali thi) to yeh bekend par pehle se saved DP/naam ko khali se
            // overwrite kar deta tha — "logout/on-off ke baad DP/naam gayab" wala
            // asal masla yahi tha. Ab pehle bekend (server) ka apna naam/avatar
            // (Auth response se, BackendClient.myName/myAvatar) hi is device ki
            // local ProfileStore mein utar dete hain — taake local copy hamesha
            // server ke sath sync rahe, aur khali avatar se bekend ko kabhi
            // overwrite na karein.
            if (BackendClient.myName.isNotBlank() || BackendClient.myAvatar.isNotBlank()) {
                val local = ProfileStore.get(context)
                if (BackendClient.myName.isNotBlank() && BackendClient.myName != local.name) {
                    ProfileStore.saveName(context, BackendClient.myName)
                }
                if (BackendClient.myAvatar.isNotBlank() && BackendClient.myAvatar != local.avatarUri) {
                    ProfileStore.saveAvatar(context, BackendClient.myAvatar)
                }
            }
            val p = ProfileStore.get(context)
            val avatarForBackend = p.avatarUri.takeIf { it.startsWith("http") } ?: BackendClient.myAvatar
            BackendClient.updateProfile(
                p.name, avatarForBackend,
                bio = p.bio, gender = p.gender, flagName = p.flagName, flagIcon = p.flagIcon
            )
        }
    }

    // Har home icon/button ke liye: panel mein "Tap par kaam" set ho to wohi chalta hai,
    // warna button ka purana default kaam (fallback). Panel mein chhupaya hua button tap nahi hota.
    val tap: (String, () -> Unit) -> Unit = { key, fallback ->
        val e = AppConfigStore.element(key)
        if (e.visible) {
            if (e.action.isNotBlank()) {
                runConfigAction(
                    e.action, navController, context,
                    onOpenSettings = { showSettingsDialog = true },
                    onOpenGifts = { showGifts = true }
                )
            } else {
                fallback()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF051a0f))) {
        AsyncImage(
            model = HOME_BG_IMG,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Game hall ka chand + taare (APK wali hall_title_bg.svga) — background image ke upar, baqi sab cheezon ke PEECHE
        SvgaAssetBadge("svga/hall_title_bg.svga", 250.dp, Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-10).dp))
        // Admin panel (Screens > Home) ka background — panel mein na bana ho to upar ki default image chalti hai
        // (panel background hata diya — lobby_bg.png hi dikhega)
        // Panel ke items / buttons jinko "Icons ke PEECHE" set kiya hai
        ConfigScreenElements("home", navController, "back")
        ConfigButtonsOverlay(
            navController = navController,
            onOpenSettings = { showSettingsDialog = true },
            onOpenGifts = { showGifts = true },
            layer = "back"
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                TopBar(
                    onAvatarClick = { tap("avatar") { navController.safeNavigate("vp_profile_edit") { launchSingleTop = true } } },
                    onSettingsClick = { tap("settings") { showSettingsDialog = true } },
                    // Cart button HAMESHA shelf screen (vp_store) kholta hai — admin panel ka "Tap par kaam" (openShop = diamond/VIP shop) yahan nahi chalta.
                    // Diamond khareedna / VIP: shelf screen ke "+" se, ya coin/gem pill se.
                    onShopClick = { if (AppConfigStore.element("shop").visible) navController.safeNavigate("vp_store") { launchSingleTop = true } },
                    onCoinClick = { tap("coinPill") { ShopStore.tab = 0; navController.safeNavigate("vp_shop") { launchSingleTop = true } } },
                    onGemClick = { tap("gemPill") { ShopStore.tab = 1; navController.safeNavigate("vp_shop") { launchSingleTop = true } } }
                )
                Spacer(Modifier.height(6.dp))
                StatRow(tap = tap, onLeague = { navController.safeNavigate("vp_league") { launchSingleTop = true } })
                // 5 mode cards (2&4 Players, Team, Tournament, Private&Local, VIP Room) reference screenshot jaisi neeche:
                // pehle gap 28dp tha, ab 198dp (cards ~170dp neeche). Upar ka khali hissa chand/logo ke liye.
                Spacer(Modifier.height(198.dp))
                ModeGrid(tap = { key, fallback -> tap(key, fallback) }, navController = navController)
            }
            BottomNav(
                tap = tap,
                onEvents = { navController.safeNavigate("vp_events") { launchSingleTop = true } },
                onChat = { navController.safeNavigate("vp_party") { launchSingleTop = true } },
                onSocial = { navController.safeNavigate("vp_social") { launchSingleTop = true } }
            )
        }
        // Admin panel (Screens > Home) ke extra icons / SVG / text / buttons
        ConfigScreenElements("home", navController, "front")
        // Panel se banaye gaye naye buttons (position/size/animation/action sab server se)
        ConfigButtonsOverlay(
            navController = navController,
            onOpenSettings = { showSettingsDialog = true },
            onOpenGifts = { showGifts = true }
        )
    }

    if (showGifts) {
        GiftsDialog(onDismiss = { showGifts = false })
    }

    if (showSettingsDialog) {
        SettingsPopup( // naya hara Settings popup (SettingsPopup.kt)
            onDismiss = { showSettingsDialog = false },
            onLoggedOut = {
                showSettingsDialog = false
                navController.safeNavigate("vp_main") { popUpTo(0) }
            }
        )
    }
}

@Composable
private fun SettingsDialog(onDismiss: () -> Unit, onLoggedOut: () -> Unit) {
    // Asli apps jaisi Settings: poori screen, upar back + "Settings", neeche saaf list (group ke upar chhota naam,
    // har row: icon + naam + daayein value / switch / ">"). CDK ek alag saaf row hai jis par "Redeem" button.
    // App ka version JAAN BOOJH kar nahi dikhaya jata (modders ko madad na mile).
    val context = androidx.compose.ui.platform.LocalContext.current
    val session = AccountStore.getSession(context)
    val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
    val methodLabel = when (session?.first) {
        "gmail" -> "Google"
        "mobile" -> "Mobile"
        "facebook" -> "Facebook"
        else -> "Guest"
    }
    val gid = BackendClient.gameId
    var soundOn by remember { mutableStateOf(SoundManager.soundEnabled) }
    var musicOn by remember { mutableStateOf(SoundManager.musicEnabled) }
    var askLogout by remember { mutableStateOf(false) }
    var showRedeem by remember { mutableStateOf(false) }
    val doLogout = {
        SoundManager.playClick()
        UserScope.wipe(context)
        AccountStore.clearSession(context)
        SessionStore.clear(context)
        onLoggedOut()
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0E1324))
        ) {
            // ---- Top bar ----
            Box(Modifier.fillMaxWidth().height(56.dp).background(Color(0xFF141A30))) {
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(44.dp).clip(CircleShape)
                        .clickable { SoundManager.playClick(); onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Text("‹", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light) }
                Text("Settings", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF232A45)))

            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                ListHeader("Account")
                ListGroup {
                    ListValueRow("Account ID", if (gid > 0) gid.toString() else "—")
                    ListDivider()
                    ListValueRow("Login method", methodLabel)
                    ListDivider()
                    ListValueRow("Logged in as", session?.second ?: "—")
                    ListDivider()
                    ListValueRow("Device", deviceName)
                }

                ListHeader("Sound")
                ListGroup {
                    ListSwitchRow(if (soundOn) R.drawable.room_sound_on else R.drawable.room_sound_mute, "Sound effects", soundOn) {
                        soundOn = it
                        SoundManager.setSoundEnabled(context, it)
                        if (it) SoundManager.playClick()
                    }
                    ListDivider()
                    ListSwitchRow(R.drawable.yalla_room_music, "Background music", musicOn) {
                        musicOn = it
                        SoundManager.setMusicEnabled(context, it)
                        SoundManager.playClick()
                    }
                }

                ListHeader("Gift code")
                ListGroup {
                    // CDK: ek saaf row, daayein "Redeem" button
                    Row(
                        Modifier.fillMaxWidth().clickable { SoundManager.playClick(); showRedeem = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFFF8A2B)),
                            contentAlignment = Alignment.Center
                        ) { Text("CDK", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("CDK code", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("Redeem a code for diamonds and gifts", color = Color(0xFF8A93B5), fontSize = 12.sp)
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFFF8A2B))
                                .clickable { SoundManager.playClick(); showRedeem = true }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) { Text("Redeem", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }

                Spacer(Modifier.height(28.dp))
                ListGroup {
                    Box(
                        Modifier.fillMaxWidth().clickable { SoundManager.playClick(); askLogout = true }.padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Log out", color = Color(0xFFFF5A67), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (showRedeem) RedeemCodeDialog(onDismiss = { showRedeem = false })
    if (askLogout) AlertDialog(
        onDismissRequest = { askLogout = false },
        title = { Text("Log out?", fontWeight = FontWeight.Black) },
        text = { Text("You will need to log in again to play.") },
        confirmButton = {
            Button(onClick = { askLogout = false; doLogout() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD62F35))) {
                Text("Log out", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { SoundManager.playClick(); askLogout = false }) { Text("Cancel") } }
    )
}

@Composable
private fun ListHeader(title: String) {
    Text(title, color = Color(0xFF8A93B5), fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
private fun ListGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF181F38)),
        content = content
    )
}

@Composable
private fun ListDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(Color(0xFF242C4A)))
}

@Composable
private fun ListValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color(0xFF8A93B5), fontSize = 14.sp, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1.2f))
    }
}

@Composable
private fun ListSwitchRow(icon: Int, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(28.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = checked, onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF34C759),
                uncheckedThumbColor = Color(0xFFDADDE8), uncheckedTrackColor = Color(0xFF3A4262), uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

// ---- CDK dialog: code likho -> server (cdk.go) -> inaam ke ASLI game stickers (x1, x2...) + "Collect" ----
@Composable
internal fun RedeemCodeDialog(onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ServerMessage.CdkResult?>(null) }
    var errText by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val l: com.voiceludo.app.net.ServerListener = { m ->
            if (m is ServerMessage.CdkResult && busy) {
                busy = false
                if (m.ok) { result = m; errText = ""; SoundManager.playClick() } else errText = m.message.ifBlank { "Invalid code" }
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    androidx.compose.runtime.LaunchedEffect(busy) {
        if (busy) {
            kotlinx.coroutines.delay(15_000)
            if (busy) { busy = false; errText = "No reply from server. Please try again." }
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!busy && result == null) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape = RoundedCornerShape(22.dp)
        val r = result
        Column(
            Modifier.fillMaxWidth(0.9f).clip(shape).background(Color(0xFF181F38)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (r == null) {
                Text("CDK code", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Enter your code to get rewards", color = Color(0xFF8A93B5), fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = code,
                    onValueChange = { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(24); errText = "" },
                    singleLine = true,
                    enabled = !busy,
                    placeholder = { Text("ABCD2345XY", color = Color(0x66FFFFFF), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFFF8A2B), unfocusedBorderColor = Color(0xFF39426A),
                        cursorColor = Color.White, focusedContainerColor = Color(0xFF0E1324), unfocusedContainerColor = Color(0xFF0E1324),
                        disabledContainerColor = Color(0xFF0E1324), disabledBorderColor = Color(0xFF39426A), disabledTextColor = Color(0xAAFFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errText.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(errText, color = Color(0xFFFF6B78), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color(0xFF2A3256))
                            .clickable(enabled = !busy) { SoundManager.playClick(); onDismiss() },
                        contentAlignment = Alignment.Center
                    ) { Text("Cancel", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    val can = code.length >= 4 && !busy
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp))
                            .background(if (can) Color(0xFFFF8A2B) else Color(0x66FF8A2B))
                            .clickable(enabled = can) { SoundManager.playClick(); errText = ""; busy = true; BackendClient.cdkRedeem(code) },
                        contentAlignment = Alignment.Center
                    ) { Text(if (busy) "Checking..." else "Redeem", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            } else {
                // ---- Inaam: asli stickers, har ek par xN, upar diamonds ----
                Text("Rewards", color = Color(0xFFFFC94D), fontSize = 21.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (r.gifts.isNotEmpty()) "Gifts go to your Backpack (Gifts → Bag)" else "Added to your wallet",
                    color = Color(0xFF8A93B5), fontSize = 12.sp
                )
                Spacer(Modifier.height(14.dp))
                val tiles = (if (r.diamonds > 0) listOf<ServerMessage.CdkGiftLine?>(null) else emptyList()) + r.gifts
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tiles.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { g ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF232B4D))
                                        .border(1.dp, Color(0xFF39426A), RoundedCornerShape(14.dp)).padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                                        if (g == null) {
                                            // App ka ASLI diamond (admin panel "gemPill" / game ka pf_diamond) — wahi jo wallet par lagta hai
                                            Box(Modifier.align(Alignment.Center)) { GemIcon(46.dp) }
                                        } else {
                                            AsyncImage(model = stickerUrl(g.id), contentDescription = g.name, contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize().padding(4.dp))
                                        }
                                        Text(
                                            if (g == null) "" else "x${g.count}",
                                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                                            modifier = Modifier.align(Alignment.TopEnd).then(
                                                if (g == null) Modifier else Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFFF8A2B)).padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        )
                                    }
                                    Text(
                                        if (g == null) java.text.NumberFormat.getIntegerInstance().format(r.diamonds) else g.name,
                                        color = if (g == null) Color(0xFF6FD4FF) else Color.White, fontSize = 11.sp,
                                        fontWeight = if (g == null) FontWeight.Black else FontWeight.Medium,
                                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFFF8A2B))
                        .clickable { SoundManager.playClick(); BackendClient.bagList(); onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Text("Collect", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun SetSection(title: String) {
    Text(title, color = Color(0xFF8E9BCB), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp,
        modifier = Modifier.padding(start = 6.dp, bottom = 7.dp))
}

@Composable
private fun SetCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x1FFFFFFF), shape),
        content = content
    )
}

@Composable
private fun SetDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0x1AFFFFFF)))
}

// Row: game ka icon (gol sheeshe par) + naam + chhoti line + asli switch
@Composable
private fun SetSwitchRow(icon: Int, label: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x33FFFFFF), Color(0x0FFFFFFF)))),
            contentAlignment = Alignment.Center
        ) { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(28.dp), contentScale = ContentScale.Fit) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text(sub, color = Color(0xFF8E9BCB), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        SetToggle(checked, onChange)
    }
}

// Asli switch: on = hari chamakdar patti, gola phisal kar daayein; off = grey
@Composable
private fun SetToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val x by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f), label = "st")
    Box(
        Modifier.size(56.dp, 32.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(if (on) listOf(Color(0xFF6A7BFF), Color(0xFF8B5BFF)) else listOf(Color(0xFF3A4066), Color(0xFF2E3354))))
            .border(1.dp, if (on) Color(0x88D7DDFF) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .clickable { onChange(!on) }
            .padding(3.dp)
    ) {
        Box(
            Modifier.offset(x = (24 * x).dp).size(26.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE3ECE8))))
        )
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = Color(0xFF8E9BCB), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Black, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}


// Profile photo + Royal crown — Home aur Events dono ka ek hi (profile mein save ki hui photo).
@Composable
internal fun HomeAvatar(onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val savedAvatar = BackendClient.dpVersion.let { ProfileStore.get(context).avatarUri } // dpVersion padhne se DP hatte hi foran dobara draw
    val avatarModel: Any = when {
        savedAvatar.isEmpty() -> cfgImg("avatar", "file:///android_asset/img/user-icon.png")
        savedAvatar.startsWith("http") -> savedAvatar
        else -> java.io.File(savedAvatar)
    }
    Box(modifier = Modifier.size(46.dp).homeLayout("avatar").clickable { SoundManager.playClick(); onClick() }) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF22c55e), Color(0xFFa349ff)))),
            contentAlignment = Alignment.Center
        ) {
            if (avatarModel is String) {
                RemoteArt(
                    avatarModel,
                    Modifier.size(46.dp).clip(CircleShape),
                    if (savedAvatar.isEmpty()) ContentScale.Fit else ContentScale.Crop,
                    "avatar"
                )
            } else {
                AsyncImage(
                    model = avatarModel,
                    contentDescription = "avatar",
                    modifier = Modifier.size(46.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
        }
        // Mera Royal crown (1..5) — avatar ke upar-left par chalti hui animation
        RoyalStore.state.level.let { lv ->
            if (lv in 1..5) RoyalCrown(lv, 30.dp, Modifier.align(Alignment.TopStart).offset(x = (-9).dp, y = (-11).dp))
        }
    }
}

// Coins + Diamonds pills: Home screen jaise (17M / 965M, + button). Events par bhi yahi.
@Composable
internal fun HomeWalletPills(coins: Long, diamonds: Long, onCoinClick: () -> Unit, onGemClick: () -> Unit) {
    Box(modifier = Modifier.homeLayout("coinPill").clickable { SoundManager.playClick(); onCoinClick() }) {
        Pill(
            iconUrl = cfgImg("coinPill", "file:///android_asset/img/coin-v.png"),
            value = BackendClient.coinsText.ifBlank { formatAmount(coins) },
            valueColor = Color(0xFFffd700),
            addBg = Color.Transparent,
            addContent = { AsyncImage(model = "file:///android_asset/img/plus-coin.webp", contentDescription = "add", modifier = Modifier.size(22.dp)) }
        )
    }
    Spacer(Modifier.width(6.dp))
    Box(modifier = Modifier.homeLayout("gemPill").clickable { SoundManager.playClick(); onGemClick() }) {
        Pill(
            iconUrl = cfgImg("gemPill", "file:///android_asset/img/diamond_game.png"),
            value = BackendClient.diamondsText.ifBlank { formatAmount(diamonds) },
            valueColor = Color(0xFF00e5ff),
            addBg = Color.Transparent,
            addContent = { AsyncImage(model = "file:///android_asset/img/plus.png", contentDescription = "add", modifier = Modifier.size(22.dp)) }
        )
    }
}

@Composable
private fun TopBar(
    onAvatarClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onShopClick: () -> Unit = {},
    onCoinClick: () -> Unit = {},
    onGemClick: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    // Live coins/diamonds — BackendClient mein already login/signup ke waqt aa
    // chuke hote hain (yahan screen khulte hi unki current value le lete hain),
    // phir "wallet" event (jeetne par ya extra-roll khareedne par) aane par yeh
    // state khud update ho jata hai — koi manual refresh ki zaroorat nahi.
    var coins by remember { mutableStateOf(BackendClient.coins) }
    var diamonds by remember { mutableStateOf(BackendClient.diamonds) }
    DisposableEffect(Unit) {
        val listener: (ServerMessage) -> Unit = { msg ->
            when (msg) {
                is ServerMessage.Auth -> { coins = msg.coins; diamonds = msg.diamonds }
                is ServerMessage.Wallet -> {
                    msg.coins?.let { coins = it }
                    msg.diamonds?.let { diamonds = it }
                }
                is ServerMessage.Matched -> coins = msg.coins
                else -> {}
            }
        }
        BackendClient.addListener(listener)
        onDispose { BackendClient.removeListener(listener) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeAvatar(onClick = onAvatarClick)

        Spacer(Modifier.width(6.dp))

        Box(modifier = Modifier.homeLayout("coinPill").clickable { SoundManager.playClick(); onCoinClick() }) {
            Pill(
                iconUrl = cfgImg("coinPill", "file:///android_asset/img/coin-v.png"),
                value = BackendClient.coinsText.ifBlank { formatAmount(coins) },
                valueColor = Color(0xFFffd700),
                addBg = Color.Transparent,
                addContent = {
                    AsyncImage(
                        model = "file:///android_asset/img/plus-coin.webp",
                        contentDescription = "add",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
        }

        Spacer(Modifier.width(6.dp))

        Box(modifier = Modifier.homeLayout("gemPill").clickable { SoundManager.playClick(); onGemClick() }) {
            Pill(
                iconUrl = cfgImg("gemPill", "file:///android_asset/img/diamond_game.png"),
                value = BackendClient.diamondsText.ifBlank { formatAmount(diamonds) },
                valueColor = Color(0xFF00e5ff),
                addBg = Color.Transparent,
                addContent = {
                    AsyncImage(
                        model = "file:///android_asset/img/plus.png",
                        contentDescription = "add",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
        }

        Spacer(Modifier.weight(1f))

        RemoteArt(
            url = cfgImg("shop", "file:///android_asset/img/shop-cart.png"),
            contentDescription = "shop",
            modifier = Modifier.requiredSize(26.dp).homeLayout("shop").clickable { SoundManager.playClick(); onShopClick() }
        )
        Spacer(Modifier.width(12.dp))
        RemoteArt(
            url = cfgImg("settings", "file:///android_asset/img/setting-icon.webp"),
            contentDescription = "settings",
            modifier = Modifier
                .requiredSize(34.dp)
                .homeLayout("settings")
                .clickable { SoundManager.playClick(); onSettingsClick() }
        )
    }
}

@Composable
internal fun Pill(
    iconUrl: String,
    value: String,
    valueColor: Color,
    addBg: Color,
    addContent: @Composable () -> Unit
) {
    // Pill ki chaurai HAMESHA ek jaisi (coins / diamonds kitne bhi hon) — patti chhoti-badi nahi hoti, settings icon nahi dabta.
    // Number lamba ho to sirf uska font chhota hota hai (FitText: jitna zaroori ho utna, dabbe se bahar kabhi nahi).
    Box(modifier = Modifier.width(100.dp)) {
        AsyncImage(
            model = PILL_BG_IMG,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(20.dp))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteArt(url = iconUrl, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(3.dp))
            com.voiceludo.app.ui.common.FitText(
                value, color = valueColor, maxFontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(3.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(addBg),
                contentAlignment = Alignment.Center
            ) { addContent() }
        }
    }
}

@Composable
private fun StatRow(
    tap: (String, () -> Unit) -> Unit = { _, _ -> },
    onLeague: () -> Unit = {}
) {
    // League plate (cup + No.) aur Rank plate (globe + No.) — reference screenshot se crop ki hui images
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Naye keys (leaguePlate2 / rankPlate2): purani panel settings (bade/tede kiye hue size-offset) yahan nahi lagte —
        // dono plates seedhi barabar line mein reference photo jaisi aati hain. Panel se chaho to ab bhi in naye items se badal sakte ho.
        LeaguePlate(Modifier.weight(1f).homeLayout("leaguePlate2")) { tap("leaguePlate") { onLeague() } }
        RankPlate(Modifier.weight(1f).homeLayout("rankPlate2")) { tap("rankBadge") { } }
    }
}

@Composable
private fun ModeGrid(navController: NavController, tap: (String, () -> Unit) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val soon = { android.widget.Toast.makeText(ctx, "Coming soon", android.widget.Toast.LENGTH_SHORT).show() }
    // Yalla Ludo jaisa grid: upar 2&4 Players + Team (2 bade card), neeche Tournament + Private&Local + VIP Room (3 barabar card).
    // Har card Row/Column mein apni jagah par hai — koi offset / scale nahi, isliye card ek doosre ke upar nahi aate.
    // Chhoti screen par neeche ki row tak scroll ho jata hai.
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SvgaModeCard(
                asset = "svga/mode_2ren.svga", aspect = 355f / 277f,
                label = cfgLabel("modeCard1", "2&4 Players"), fontSp = cfgFont("modeCard1", 17),
                modifier = Modifier.weight(1f)
            ) { tap("modeCard1") { navController.safeNavigate("ludo_mode_select") } }

            SvgaModeCard(
                asset = "svga/mode_4ren.svga", aspect = 355f / 277f,
                label = cfgLabel("modeCard2", "Team"), fontSp = cfgFont("modeCard2", 17),
                modifier = Modifier.weight(1f)
            ) {
                // Team screen kholo. Panel ke "visible" flag par nahi rukna (card dikh raha hai to tap chalna chahiye);
                // koi dikkat aaye to chup nahi rehna — wajah screen par dikhao.
                try {
                    navController.safeNavigate("team_mode_select") { launchSingleTop = true }
                } catch (e: Exception) {
                    android.widget.Toast.makeText(ctx, "Team screen nahi khuli: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SvgaModeCard(
                asset = "svga/mode_championship.svga", aspect = 240f / 224f,
                label = "Tournament", fontSp = 13.sp, padH = 2.dp, padBottom = 8.dp, modifier = Modifier.weight(1f)
            ) { soon() }
            SvgaModeCard(
                asset = "svga/mode_phone.svga", aspect = 240f / 224f,
                label = "Private&Local", fontSp = 13.sp, padH = 2.dp, padBottom = 8.dp, modifier = Modifier.weight(1f)
            ) { soon() }
            SvgaModeCard(
                asset = "svga/mode_vip.svga", aspect = 241f / 225f,
                label = "VIP Room", fontSp = 13.sp, padH = 2.dp, padBottom = 8.dp, modifier = Modifier.weight(1f)
            ) { soon() }
        }
    }
}

// Ek card: poori card ki SVGA (rang + art + chamak) aur neeche naam (safed, halka saya) — pura card tap hota hai.
@Composable
private fun SvgaModeCard(
    asset: String,
    aspect: Float,
    label: String,
    fontSp: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    padH: androidx.compose.ui.unit.Dp = 6.dp,
    padBottom: androidx.compose.ui.unit.Dp = 10.dp,
    onClick: () -> Unit
) {
    Box(modifier = modifier.aspectRatio(aspect).clickable { SoundManager.playClick(); onClick() }) {
        SvgaAssetFill(asset, Modifier.fillMaxSize())
        Text(
            label,
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = fontSp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(0f, 3f), 6f)
            ),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = padBottom, start = padH, end = padH)
        )
    }
}

@Composable
private fun ModeCard(
    imageUrl: String,
    label: String,
    fontSp: androidx.compose.ui.unit.TextUnit = 15.sp,
    gradient: Brush,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(gradient)
            .clickable { SoundManager.playClick(); onClick() }
    ) {
        RemoteArt(
            url = imageUrl,
            contentDescription = label,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(344f / 220f),
            contentScale = ContentScale.Crop
        )
        Text(
            label,
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = fontSp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun BottomNav(tap: (String, () -> Unit) -> Unit, onEvents: () -> Unit = {}, onChat: () -> Unit = {}, onSocial: () -> Unit = {}) {
    var active by remember { mutableStateOf("Events") }
    // Panel mein icon par "Tap par kaam" (jaise Page kholo) set ho to wohi chalta hai.
    val go: (String) -> Unit = { key -> tap(key) { } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Peeche ki kaali patti hata di — bataan seedha game ke background par
            .navigationBarsPadding()
            .padding(top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        NavItem(cfgImg("navEvents", "file:///android_asset/img/Events.png"), cfgLabel("navEvents", "Events"), active == "Events", Modifier.homeLayout("navEvents"), cfgFont("navEvents", 12), navKey = "navEvents") { active = "Events"; tap("navEvents") { onEvents() } }
        NavItem(cfgImg("navBattle", "file:///android_asset/img/Battle.png"), cfgLabel("navBattle", "Battle"), active == "Battle", Modifier.homeLayout("navBattle"), cfgFont("navBattle", 12), navKey = "navBattle") { active = "Battle"; go("navBattle") }
        NavItem(cfgImg("navChat", "file:///android_asset/img/Chat.png"), cfgLabel("navChat", "Chat"), active == "Chat", Modifier.homeLayout("navChat"), cfgFont("navChat", 12), navKey = "navChat") { active = "Chat"; tap("navChat") { onChat() } }
        NavItem(cfgImg("navSocial", "file:///android_asset/img/Social.png"), cfgLabel("navSocial", "Social"), active == "Social", Modifier.homeLayout("navSocial"), cfgFont("navSocial", 12), badge = FriendsStore.totalUnread(), navKey = "navSocial") { active = "Social"; tap("navSocial") { onSocial() } }
    }
}

@Composable
private fun NavItem(iconUrl: String, label: String, active: Boolean = false, layoutModifier: Modifier = Modifier, fontSp: androidx.compose.ui.unit.TextUnit = 12.sp, badge: Int = 0, navKey: String = "", onClick: () -> Unit = {}) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = layoutModifier.navTapFx { onClick() }) {
        NavIconBox(iconUrl, label, active, badge, navKey)
        // Naam icon ke bilkul neeche — kaali patti nahi rahi, isliye halka saya taake har background par parha jaye
        Text(
            label, color = Color.White, fontWeight = FontWeight.Black, fontSize = fontSp, modifier = Modifier.offset(y = (-6).dp),
            style = androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color(0xDD000000), androidx.compose.ui.geometry.Offset(0f, 2f), 6f)
            )
        )
    }
}

// Coins / diamonds: 10000+ par short form (10k, 10.2k, 1M).
private fun formatAmount(n: Long): String = com.voiceludo.app.ui.ludo.formatCoins(n)
