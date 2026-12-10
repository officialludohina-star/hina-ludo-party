package com.voiceludo.app.ui.voiceparty

// ============================================================================
// Settings popup (Home ke gear se) — hara card:
//   upar 4 tile: Support (coming soon) · Home (coming soon) · Share (app share) · Mail (Mailbox, laal ginti)
//   Sound / Music switch
//   Privacy Settings · CD Key · Network Test
//   neeche: Log Out · Account Center
// Server: settings_info / privacy_set (privacy.go), mail_list / mail_claim / mail_read (mailbox.go), cdk_redeem (cdk.go)
// Icons khud Canvas par bane hain (koi bahar ki tasveer nahi).
// ============================================================================

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerListener
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.SessionStore
import com.voiceludo.app.ui.common.RemoteArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ---- rang ----
private val StTeal1 = Color(0xFF52DDB9)
private val StTeal2 = Color(0xFF2BAA8C)
private val StTealDark = Color(0xFF1E8A70)
private val StPanel = Color(0xFFE5F7F1)
private val StInner = Color(0xFFD3EEE6)
private val StText = Color(0xFF4F5B58)
private val StSub = Color(0xFF8E9C98)
private val StPill = Color(0xFFB2E9DB)
private val StPillText = Color(0xFF7BA99C)
private val StGold1 = Color(0xFFFFE04A)
private val StGold2 = Color(0xFFFFB300)
private val StTitleShadow = Shadow(Color(0x66000000), Offset(0f, 3f), 4f)

private fun toast(ctx: android.content.Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

// ===================== Settings popup =====================
@Composable
internal fun SettingsPopup(onDismiss: () -> Unit, onLoggedOut: () -> Unit) {
    val context = LocalContext.current
    var soundOn by remember { mutableStateOf(SoundManager.soundEnabled) }
    var musicOn by remember { mutableStateOf(SoundManager.musicEnabled) }
    var shareLink by remember { mutableStateOf("") }
    var noSpectate by remember { mutableStateOf(false) }
    var noFollow by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showRedeem by remember { mutableStateOf(false) }
    var showNet by remember { mutableStateOf(false) }
    var showMail by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var askLogout by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val l: ServerListener = { m ->
            when (m) {
                is ServerMessage.SettingsInfo -> { noSpectate = m.noSpectate; noFollow = m.noFollow; shareLink = m.shareLink }
                is ServerMessage.Privacy -> { noSpectate = m.noSpectate; noFollow = m.noFollow }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.settingsInfo()
        onDispose { BackendClient.removeListener(l) }
    }

    StPopup(title = "Settings", gear = true, onDismiss = onDismiss) {
        // ---- 4 tile ----
        StPanelBox {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StTile("Support", { drawSupportIcon() }) { toast(context, "Coming soon") }
                StTile("Home", { drawHomeIcon() }) { toast(context, "Coming soon") }
                StTile("Share", { drawShareIcon() }) {
                    val link = shareLink.ifBlank { "https://play.google.com/store/apps/details?id=" + context.packageName }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Let's play Voice Ludo Party together! Download: $link")
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                StTile("Mail", { drawMailIcon() }, badge = BackendClient.mailUnread) { showMail = true }
            }
            // ---- Sound / Music + 3 button ----
            Column(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(16.dp)).background(StInner).padding(vertical = 12.dp, horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sound", color = StText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    StToggle(soundOn) {
                        soundOn = it
                        SoundManager.setSoundEnabled(context, it)
                        if (it) SoundManager.playClick()
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Music", color = StText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    StToggle(musicOn) {
                        musicOn = it
                        SoundManager.setMusicEnabled(context, it)
                        SoundManager.playClick()
                    }
                }
                StDash()
                StPillButton("Privacy Settings") { showPrivacy = true }
                StDash()
                StPillButton("CD Key") { showRedeem = true }
                StDash()
                StPillButton("Network Test") { showNet = true }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StBigButton("Log Out", Modifier.weight(1f), listOf(Color(0xFF3FE3BC), Color(0xFF1FB892)), Color(0xFF147A62)) { askLogout = true }
            StBigButton("Account Center", Modifier.weight(1f), listOf(StGold1, StGold2), Color(0xFF9A6A00)) { showAccount = true }
        }
    }

    if (showPrivacy) PrivacyPopup(noSpectate, noFollow, onChange = { key, on ->
        if (key == "no_spectate") noSpectate = on else noFollow = on
        BackendClient.privacySet(key, on)
    }, onDismiss = { showPrivacy = false })
    if (showRedeem) RedeemCodeDialog(onDismiss = { showRedeem = false })
    if (showNet) NetworkTestPopup(onDismiss = { showNet = false })
    if (showMail) MailboxPopup(onDismiss = { showMail = false })
    if (showAccount) AccountCenterPopup(onDismiss = { showAccount = false })
    if (askLogout) AlertDialog(
        onDismissRequest = { askLogout = false },
        title = { Text("Log out?", fontWeight = FontWeight.Black) },
        text = { Text("You will need to log in again to play.") },
        confirmButton = {
            Button(onClick = {
                askLogout = false
                SoundManager.playClick()
                UserScope.wipe(context)
                AccountStore.clearSession(context)
                SessionStore.clear(context)
                onLoggedOut()
            }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD62F35))) {
                Text("Log out", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { SoundManager.playClick(); askLogout = false }) { Text("Cancel") } }
    )
}

// ===================== Privacy =====================
@Composable
private fun PrivacyPopup(noSpectate: Boolean, noFollow: Boolean, onChange: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    StPopup(title = "Privacy Settings", onDismiss = onDismiss) {
        StPanelBox {
            Column(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(StInner).padding(horizontal = 16.dp, vertical = 6.dp)) {
                PrivacyRow("Do Not Spectate", "Don't allow anyone to watch your games", noSpectate) { onChange("no_spectate", it) }
                StDash()
                PrivacyRow("Do Not Follow", "Don't allow anyone to follow you into your room", noFollow) { onChange("no_follow", it) }
            }
        }
    }
}

@Composable
private fun PrivacyRow(title: String, sub: String, on: Boolean, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = StText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(sub, color = StSub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        StToggle(on, onToggle)
    }
}

// ===================== Mailbox =====================
@Composable
private fun MailboxPopup(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val items = remember { mutableStateListOf<ServerMessage.MailItem>() }
    var loading by remember { mutableStateOf(true) }
    var busyId by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val l: ServerListener = { m ->
            when (m) {
                is ServerMessage.MailList -> { items.clear(); items.addAll(m.items); loading = false }
                is ServerMessage.MailClaimed -> {
                    if (m.id == busyId || busyId.isNotEmpty()) busyId = ""
                    toast(context, m.message.ifBlank { if (m.ok) "Claimed!" else "Could not claim" })
                    if (m.ok) SoundManager.playClick()
                }
                is ServerMessage.CdkResult -> {} // CD key wali mail: cdk_result bhi aata hai — mail_claimed hi kaafi hai
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.mailList()
        onDispose { BackendClient.removeListener(l) }
    }
    LaunchedEffect(loading) { if (loading) { delay(8000); loading = false } }
    StPopup(title = "Mail", onDismiss = onDismiss) {
        StPanelBox {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 470.dp).verticalScroll(rememberScrollState()).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                        Text(if (loading) "Loading..." else "No mail yet", color = StSub, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                items.forEach { m ->
                    MailCard(m, busy = busyId == m.id, onOpen = { if (!m.read) BackendClient.mailRead(m.id) }) {
                        busyId = m.id
                        BackendClient.mailClaim(m.id)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Mail is deleted automatically after it expires.", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun MailCard(m: ServerMessage.MailItem, busy: Boolean, onOpen: () -> Unit, onClaim: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val daysLeft = ((m.exp - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (m.claimed) Color(0xFFE2E9E7) else Color.White)
            .border(1.5.dp, if (m.claimed) Color(0xFFCCD8D4) else StTeal1, RoundedCornerShape(16.dp))
            .clickable { open = !open; onOpen() }.padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(if (m.kind == "royal") listOf(StGold1, StGold2) else listOf(StTeal1, StTeal2))),
                contentAlignment = Alignment.Center
            ) {
                if (m.kind == "royal") Text("R${m.royal}", color = Color(0xFF7A4B00), fontSize = 15.sp, fontWeight = FontWeight.Black)
                else Canvas(Modifier.size(26.dp)) { drawMailIcon() }
                if (!m.claimed) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(12.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(m.title, color = StText, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (m.claimed) "Claimed" else "Expires in $daysLeft day" + (if (daysLeft == 1L) "" else "s"),
                    color = if (m.claimed) StSub else Color(0xFFE0533D), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (m.claimed) {
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFC9D4D1)).padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text("Claimed", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(StGold1, StGold2)))
                        .clickable(enabled = !busy) { SoundManager.playClick(); onClaim() }.padding(horizontal = 16.dp, vertical = 7.dp)
                ) { Text(if (busy) "..." else "Claim", color = Color(0xFF7A4B00), fontSize = 14.sp, fontWeight = FontWeight.Black) }
            }
        }
        if (open && m.body.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(m.body, color = StText, fontSize = 13.sp, lineHeight = 17.sp)
        }
        if (m.code.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("CD Key: ${m.code}", color = StTealDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        // Inaam: diamonds + gifts
        if (m.diamonds > 0 || m.gifts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m.diamonds > 0) RewardChip(com.voiceludo.app.ui.ludo.gemIconUrl(), "%,d".format(m.diamonds))
                m.gifts.forEach { g -> RewardChip(stickerUrl(g.id), "x${g.count}") }
            }
        }
    }
}

@Composable
private fun RewardChip(img: String, label: String) {
    Column(
        Modifier.width(62.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1F7F5)).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RemoteArt(img, Modifier.size(40.dp), ContentScale.Fit)
        Text(label, color = StText, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ===================== Network Test =====================
@Composable
private fun NetworkTestPopup(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var run by remember { mutableStateOf(0) }
    var netType by remember { mutableStateOf("…") }
    var serverMs by remember { mutableStateOf<Long?>(null) }
    var voiceMs by remember { mutableStateOf<Long?>(null) }
    var testing by remember { mutableStateOf(true) }
    LaunchedEffect(run) {
        testing = true; serverMs = null; voiceMs = null
        netType = networkTypeName(context)
        // Server: 3 dafa ping, sab se behtar
        var best = Long.MAX_VALUE
        repeat(3) {
            val ms = kotlinx.coroutines.suspendCancellableCoroutine<Long> { cont -> BackendClient.measurePing { if (cont.isActive) cont.resumeWith(Result.success(it)) } }
            if (ms in 0 until best) best = ms
            delay(300)
        }
        serverMs = if (best == Long.MAX_VALUE) -1 else best
        voiceMs = withContext(Dispatchers.IO) { httpPing(com.voiceludo.app.net.VoiceSockets.HTTP_BASE) }
        testing = false
    }
    StPopup(title = "Network Test", onDismiss = onDismiss) {
        StPanelBox {
            Column(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(StInner).padding(horizontal = 16.dp, vertical = 8.dp)) {
                NetRow("Network", netType, null)
                StDash()
                NetRow("Game server", msText(serverMs), serverMs)
                StDash()
                NetRow("Voice server", msText(voiceMs), voiceMs)
                StDash()
                val overall = listOf(serverMs, voiceMs)
                val verdict = when {
                    testing -> "Testing…"
                    overall.any { it == null || it < 0 } -> "Connection problem — try WiFi or mobile data"
                    overall.all { (it ?: 0) < 200 } -> "Your connection is good"
                    overall.all { (it ?: 0) < 450 } -> "Your connection is OK"
                    else -> "Your connection is slow — voice may lag"
                }
                Text(verdict, color = StText, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        StBigButton(if (testing) "Testing…" else "Test Again", Modifier.fillMaxWidth(), listOf(StGold1, StGold2), Color(0xFF9A6A00)) {
            if (!testing) run++
        }
    }
}

private fun msText(ms: Long?): String = when {
    ms == null -> "…"
    ms < 0 -> "Not reachable"
    else -> "$ms ms"
}

@Composable
private fun NetRow(label: String, value: String, ms: Long?) {
    val col = when {
        ms == null -> StText
        ms < 0 -> Color(0xFFE53935)
        ms < 200 -> Color(0xFF1FA463)
        ms < 450 -> Color(0xFFE59A00)
        else -> Color(0xFFE53935)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = StText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(value, color = col, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

private fun networkTypeName(ctx: android.content.Context): String = runCatching {
    val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching "No internet"
    when {
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Connected"
    } + if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) " (VPN)" else ""
}.getOrDefault("Unknown")

// Voice server tak HTTP ka waqt (koi bhi jawab = pahunch gaye). Pehli request connection banati hai, doosri asal waqt.
private fun httpPing(base: String): Long {
    val client = okhttp3.OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS).readTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
    var best = -1L
    repeat(3) {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val ok = runCatching {
            client.newCall(okhttp3.Request.Builder().url(base).head().build()).execute().use { true }
        }.getOrDefault(false)
        val ms = android.os.SystemClock.elapsedRealtime() - t0
        if (ok && it > 0 && (best < 0 || ms < best)) best = ms
        if (ok && it == 0 && best < 0) best = ms
    }
    return best
}

// ===================== Account Center =====================
@Composable
private fun AccountCenterPopup(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val session = AccountStore.getSession(context)
    val method = when (session?.first) { "gmail" -> "Google"; "mobile" -> "Mobile"; "facebook" -> "Facebook"; else -> "Guest" }
    val gid = BackendClient.gameId
    StPopup(title = "Account Center", onDismiss = onDismiss) {
        StPanelBox {
            Column(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(StInner).padding(horizontal = 16.dp, vertical = 6.dp)) {
                NetRow("Account ID", if (gid > 0) gid.toString() else "—", null)
                StDash()
                NetRow("Login method", method, null)
                StDash()
                NetRow("Logged in as", session?.second?.take(24) ?: "—", null)
                StDash()
                NetRow("Device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(24), null)
            }
        }
    }
}

// ===================== chhote hisse =====================
@Composable
private fun StPopup(title: String, gear: Boolean = false, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth(0.94f).widthIn(max = 460.dp)
                    .shadow(16.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(StTeal1, StTeal2)))
                    .border(2.dp, Color(0xFF7FF0D3), RoundedCornerShape(28.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {} // andar tap = band nahi
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(54.dp)) {
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        if (gear) { Canvas(Modifier.size(34.dp)) { drawGearIcon() }; Spacer(Modifier.width(10.dp)) }
                        Text(title, style = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, shadow = StTitleShadow))
                    }
                    Box(
                        Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { SoundManager.playClick(); onDismiss() },
                        contentAlignment = Alignment.Center
                    ) { Canvas(Modifier.size(28.dp)) { drawCloseIcon() } }
                }
                Spacer(Modifier.height(6.dp))
                content()
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun StPanelBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(StPanel).border(2.dp, Color.White, RoundedCornerShape(22.dp)),
        content = content
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.StTile(label: String, icon: DrawScope.() -> Unit, badge: Int = 0, onClick: () -> Unit) {
    Box(Modifier.weight(1f).aspectRatio(1.02f)) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(StTealDark) // neeche ka mota kinara (button jaisa)
                .padding(bottom = 4.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF55E6C2), Color(0xFF25BE96))))
                .border(1.5.dp, Color(0xFF8DF5DA), RoundedCornerShape(16.dp))
                .clickable { SoundManager.playClick(); onClick() }.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(Modifier.size(34.dp)) { icon() }
            Spacer(Modifier.height(4.dp))
            Text(label, style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, shadow = Shadow(Color(0x55000000), Offset(0f, 2f), 2f)))
        }
        if (badge > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(22.dp).clip(CircleShape).background(Color(0xFFFF3B30))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(if (badge > 9) "9+" else badge.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun StToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val knob by animateDpAsState(if (on) 30.dp else 2.dp, label = "knob")
    Box(
        Modifier.size(62.dp, 34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) Color(0xFF2EE05A) else Color(0xFFC3D3CE))
            .clickable { onChange(!on) }
    ) {
        Box(
            Modifier.offset(x = knob, y = 2.dp).size(30.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White)
                .border(1.dp, Color(0xFFDDE5E2), CircleShape)
        )
    }
}

@Composable
private fun StPillButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth(0.66f).height(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF9ED9C9))
            .padding(bottom = 3.dp).clip(RoundedCornerShape(10.dp)).background(StPill)
            .clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = StPillText, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun StDash() {
    Canvas(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(2.dp)) {
        drawLine(Color(0xFFB3C9C3), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
    }
}

@Composable
private fun StBigButton(label: String, modifier: Modifier, colors: List<Color>, edge: Color, onClick: () -> Unit) {
    Box(
        modifier.height(60.dp).clip(RoundedCornerShape(14.dp)).background(edge).padding(bottom = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(colors)).clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = edge, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

// ---- Canvas icons (safed) ----
private val IconWhite = Color.White

private fun DrawScope.drawGearIcon() {
    val c = center
    val r = size.minDimension / 2
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val p = Offset(c.x + (r * 0.78f * Math.cos(a)).toFloat(), c.y + (r * 0.78f * Math.sin(a)).toFloat())
        drawCircle(IconWhite, r * 0.2f, p)
    }
    drawCircle(IconWhite, r * 0.7f, c)
    drawCircle(StTeal2, r * 0.28f, c)
}

private fun DrawScope.drawCloseIcon() {
    val w = size.width
    val sw = w * 0.2f
    drawLine(Color(0xFF1E8A70), Offset(w * 0.15f, w * 0.15f), Offset(w * 0.85f, w * 0.85f), sw, StrokeCap.Round)
    drawLine(Color(0xFF1E8A70), Offset(w * 0.85f, w * 0.15f), Offset(w * 0.15f, w * 0.85f), sw, StrokeCap.Round)
}

private fun DrawScope.drawSupportIcon() {
    val w = size.width
    // bolne wala bulbula + "?"
    drawCircle(IconWhite, w * 0.4f, Offset(w * 0.5f, w * 0.45f))
    val tail = Path().apply { moveTo(w * 0.38f, w * 0.78f); lineTo(w * 0.5f, w * 1.0f); lineTo(w * 0.6f, w * 0.78f); close() }
    drawPath(tail, IconWhite)
    val q = Path().apply {
        moveTo(w * 0.38f, w * 0.36f)
        cubicTo(w * 0.38f, w * 0.2f, w * 0.64f, w * 0.2f, w * 0.63f, w * 0.36f)
        cubicTo(w * 0.62f, w * 0.47f, w * 0.5f, w * 0.46f, w * 0.5f, w * 0.57f)
    }
    drawPath(q, StTeal2, style = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(StTeal2, w * 0.055f, Offset(w * 0.5f, w * 0.68f))
}

private fun DrawScope.drawHomeIcon() {
    val w = size.width
    val roof = Path().apply { moveTo(w * 0.08f, w * 0.48f); lineTo(w * 0.5f, w * 0.1f); lineTo(w * 0.92f, w * 0.48f) }
    drawPath(roof, IconWhite, style = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawRoundRect(IconWhite, Offset(w * 0.2f, w * 0.45f), Size(w * 0.6f, w * 0.47f), CornerRadius(w * 0.06f))
    drawRoundRect(StTeal2, Offset(w * 0.41f, w * 0.62f), Size(w * 0.18f, w * 0.3f), CornerRadius(w * 0.04f))
}

private fun DrawScope.drawShareIcon() {
    val w = size.width
    val a = Offset(w * 0.75f, w * 0.2f)
    val b = Offset(w * 0.25f, w * 0.5f)
    val c = Offset(w * 0.75f, w * 0.8f)
    drawLine(IconWhite, a, b, w * 0.09f)
    drawLine(IconWhite, b, c, w * 0.09f)
    listOf(a, b, c).forEach { drawCircle(IconWhite, w * 0.15f, it) }
}

private fun DrawScope.drawMailIcon() {
    val w = size.width
    drawRoundRect(IconWhite, Offset(w * 0.06f, w * 0.2f), Size(w * 0.88f, w * 0.6f), CornerRadius(w * 0.08f))
    val v = Path().apply { moveTo(w * 0.12f, w * 0.27f); lineTo(w * 0.5f, w * 0.55f); lineTo(w * 0.88f, w * 0.27f) }
    drawPath(v, StTeal2, style = Stroke(w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
