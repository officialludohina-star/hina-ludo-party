package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.safeNavigate
import kotlinx.coroutines.delay

// ============================================================================
// ROOM LOCK
//   1) RoomPasswordHost : MainActivity mein ek baar — locked room mein jaate waqt "Input Password" dialog
//   2) RoomLockOverlay  : room ke "..." menu > Room Lock (sirf owner) — kharido / password lagao / ON-OFF / badlo
// Password aur diamonds ka har check SERVER (backend party_lock.go) karta hai; yahan sirf screen hai.
// ============================================================================

private val LkHeadTop = Color(0xFF47D3AA)
private val LkHead = Color(0xFF34B88F)
private val LkBorder = Color(0xFF2A9A7A)
private val LkBody = Color(0xFFDDF8F0)
private val LkBox = Color(0xFFCDEBE2)
private val LkText = Color(0xFF1F5E4C)
private val LkSoft = Color(0xFF6BA896)
private val LkError = Color(0xFFD9363E)

object RoomLockStore {
    data class Prompt(val roomId: String, val roomName: String)

    // Password maangne wali dialog (null = nahi dikh rahi)
    var prompt by mutableStateOf<Prompt?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var errorSeq by mutableStateOf(0)
        private set
    // Galat try ki rok khatam hone ka waqt (SystemClock.elapsedRealtime), 0 = rok nahi
    var waitUntil by mutableStateOf(0L)
        private set
    // Sahi password se room mein aa gaye: host room screen kholta hai
    var enteredRoomId by mutableStateOf<String?>(null)
        private set
    // Owner ki Room Lock ki halat (server se)
    var info by mutableStateOf<ServerMessage.PartyLock?>(null)
        private set
    var infoSeq by mutableStateOf(0)
        private set

    private var registered = false
    private val main = Handler(Looper.getMainLooper())

    fun ensure() {
        if (registered) return
        registered = true
        BackendClient.addListener { m -> main.post { handle(m) } }
    }

    private fun handle(m: ServerMessage) {
        when (m) {
            is ServerMessage.PartyPasswordRequired -> {
                error = null
                waitUntil = 0L
                prompt = Prompt(m.roomId, m.roomName)
            }
            is ServerMessage.PartyPasswordWrong -> {
                // Rok (cooldown) mein pehli koshish par bhi yahi aata hai — tab dialog yahin khulti hai
                if (prompt == null) prompt = Prompt(m.roomId, "")
                error = m.message
                errorSeq++
                waitUntil = if (m.waitSeconds > 0) SystemClock.elapsedRealtime() + m.waitSeconds * 1000L else 0L
            }
            is ServerMessage.PartyState -> {
                if (prompt?.roomId == m.roomId) {
                    prompt = null
                    error = null
                    waitUntil = 0L
                    enteredRoomId = m.roomId
                }
            }
            is ServerMessage.PartyLock -> {
                info = m
                infoSeq++
            }
            else -> {}
        }
    }

    fun submit(pin: String) {
        val p = prompt ?: return
        error = null
        BackendClient.partyJoin(p.roomId, pin)
    }

    fun cancel() {
        val p = prompt
        prompt = null
        error = null
        waitUntil = 0L
        // Auto-rejoin (net toota) par password maanga aur user ne cancel kiya: room se bhi nikal jao
        if (p != null && PartyStore.state?.roomId == p.roomId) BackendClient.partyLeave()
    }

    fun consumeEntered() { enteredRoomId = null }
}

// ---------------------------------------------------------------------------
// 1) Locked room mein jaate waqt password dialog (MainActivity mein NavHost ke upar)
// ---------------------------------------------------------------------------
@Composable
fun RoomPasswordHost(navController: NavController) {
    RoomLockStore.ensure()
    val p = RoomLockStore.prompt
    val entered = RoomLockStore.enteredRoomId
    LaunchedEffect(entered) {
        if (entered != null) {
            if (navController.currentDestination?.route != "vp_party_room") {
                navController.safeNavigate("vp_party_room") { launchSingleTop = true }
            }
            RoomLockStore.consumeEntered()
        }
    }
    if (p != null) RoomPasswordDialog(p)
}

@Composable
private fun RoomPasswordDialog(p: RoomLockStore.Prompt) {
    var pin by remember(p.roomId) { mutableStateOf("") }
    var sending by remember(p.roomId) { mutableStateOf(false) }
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    val err = RoomLockStore.error
    val waitUntil = RoomLockStore.waitUntil

    // Har galat jawab par boxes khali, dobara likh sako
    LaunchedEffect(RoomLockStore.errorSeq) {
        pin = ""
        sending = false
    }
    // Rok (cooldown) ka ginti
    LaunchedEffect(waitUntil) {
        while (waitUntil > SystemClock.elapsedRealtime()) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
        now = SystemClock.elapsedRealtime()
    }
    val waitLeft = ((waitUntil - now) / 1000L).coerceAtLeast(0L)
    val blocked = waitLeft > 0L

    Dialog(
        onDismissRequest = { RoomLockStore.cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LockFrame(title = "Input Password", onClose = { RoomLockStore.cancel() }) {
            if (p.roomName.isNotBlank()) {
                Text(
                    p.roomName, color = LkSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, maxLines = 1
                )
                Spacer(Modifier.height(10.dp))
            }
            PinBoxes(value = pin, mask = true, enabled = !blocked && !sending) { pin = it }
            Spacer(Modifier.height(12.dp))
            val line = when {
                blocked -> "Too many wrong attempts. Try again in %d:%02d".format(waitLeft / 60, waitLeft % 60)
                err != null -> err
                else -> ""
            }
            Text(
                line, color = LkError, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.height(36.dp)
            )
            LkButton("OK", enabled = pin.length == 4 && !blocked && !sending, modifier = Modifier.fillMaxWidth(0.75f)) {
                sending = true
                RoomLockStore.submit(pin)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2) Owner: "..." menu > Room Lock
// ---------------------------------------------------------------------------
@Composable
fun RoomLockOverlay(onClose: () -> Unit) {
    RoomLockStore.ensure()
    val context = LocalContext.current
    val info = RoomLockStore.info
    val seq = RoomLockStore.infoSeq
    var mode by remember { mutableStateOf("main") } // main | pin | confirm
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var setting by remember { mutableStateOf(false) }
    var justBought by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.Err) main.post {
                busy = false
                setting = false
                justBought = false
                Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyLockInfo()
        onDispose { BackendClient.removeListener(l) }
    }
    // Server ka har naya jawab (data same ho tab bhi seq badalta hai)
    LaunchedEffect(seq) {
        busy = false
        val cur = info
        if (justBought && cur != null && cur.active) {
            justBought = false
            if (cur.hasPassword) {
                mode = "main"
            } else {
                mode = "pin"
                pin = ""
            }
        }
        if (setting && info?.enabled == true) {
            setting = false
            mode = "main"
            pin = ""
            Toast.makeText(context, "Room Lock is ON", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = { if (mode == "main") onClose() else { mode = "main"; pin = "" } },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LockFrame(title = if (mode == "pin") "Set Password" else "Room Lock", onClose = onClose) {
            val i = info
            when {
                i == null -> {
                    Text("Loading...", color = LkText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                mode == "pin" -> {
                    Text(
                        "Enter a new 4-digit password.\nPeople who enter your room will need it.",
                        color = LkText, fontSize = 15.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    PinBoxes(value = pin, mask = false, enabled = !setting) { pin = it }
                    Spacer(Modifier.height(18.dp))
                    LkButton("OK", enabled = pin.length == 4 && !setting, modifier = Modifier.fillMaxWidth(0.75f)) {
                        setting = true
                        BackendClient.partyLockSet(pin)
                    }
                }
                mode == "confirm" -> {
                    Text(
                        "Spend ${money(i.price)} diamonds on Room Lock for ${i.days} days?",
                        color = LkText, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LkButton("Cancel", enabled = true, modifier = Modifier.weight(1f), grey = true) { mode = "main" }
                        LkButton("Confirm", enabled = !busy, modifier = Modifier.weight(1f)) {
                            busy = true
                            justBought = true
                            mode = "main"
                            BackendClient.partyLockBuy()
                        }
                    }
                }
                !i.active -> {
                    Text(
                        "Lock your room with a 4-digit password for ${i.days} days.\nOnly people who know the password can enter.",
                        color = LkText, fontSize = 15.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("${money(i.price)} diamonds", color = LkText, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(16.dp))
                    LkButton("Buy", enabled = !busy, modifier = Modifier.fillMaxWidth(0.75f)) { mode = "confirm" }
                }
                else -> {
                    Text(
                        "${i.daysLeft} day(s) left",
                        color = LkSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!i.hasPassword) {
                        Text("Set a 4-digit password to turn the lock on.", color = LkText, fontSize = 15.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        LkButton("Set Password", enabled = true, modifier = Modifier.fillMaxWidth(0.75f)) { pin = ""; mode = "pin" }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (i.enabled) "Password lock is ON" else "Password lock is OFF",
                                color = LkText, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                            )
                            Switch(checked = i.enabled, onCheckedChange = { BackendClient.partyLockToggle(it) })
                        }
                        Spacer(Modifier.height(14.dp))
                        LkButton("Change Password", enabled = true, modifier = Modifier.fillMaxWidth(0.75f)) { pin = ""; mode = "pin" }
                    }
                    Spacer(Modifier.height(12.dp))
                    LkButton("Renew +${i.days} days", enabled = !busy, modifier = Modifier.fillMaxWidth(0.75f), grey = true) { mode = "confirm" }
                }
            }
        }
    }
}

private fun money(n: Long): String = java.text.NumberFormat.getIntegerInstance().format(n)

// ---------------------------------------------------------------------------
// Common pieces (screenshot jaisa: teal header, mint body, 4 box wala input, OK button)
// ---------------------------------------------------------------------------
@Composable
private fun LockFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(shape).border(3.dp, LkBorder, shape).background(LkBody)
    ) {
        Box(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(LkHeadTop, LkHead))).padding(vertical = 16.dp)
        ) {
            Text(
                "\u26A0", color = LkBorder, fontSize = 26.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp)
            )
            Text(
                title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.Center)
            )
            Text(
                "\u2715", color = LkBorder, fontSize = 26.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

// 4 box wala password input. Andar ek chhupa BasicTextField hai (number keyboard), boxes sirf dikhawa.
@Composable
private fun PinBoxes(value: String, mask: Boolean, enabled: Boolean, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    LaunchedEffect(enabled) {
        if (enabled) {
            delay(150)
            try { focus.requestFocus(); kb?.show() } catch (_: Exception) { }
        }
    }
    BasicTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it in '0'..'9' }.take(4)) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = TextStyle(color = Color.Transparent),
        cursorBrush = SolidColor(Color.Transparent),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        decorationBox = { _ ->
            val shape = RoundedCornerShape(24.dp)
            Row(
                Modifier.fillMaxWidth().height(92.dp).clip(shape).background(Color.White).border(2.dp, LkBox, shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        try { focus.requestFocus(); kb?.show() } catch (_: Exception) { }
                    }
            ) {
                for (i in 0 until 4) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (i < value.length) {
                            Text(
                                if (mask) "\u25CF" else value[i].toString(),
                                color = LkText, fontSize = if (mask) 24.sp else 40.sp, fontWeight = FontWeight.Black
                            )
                        }
                    }
                    if (i < 3) Box(Modifier.width(2.dp).fillMaxHeight().background(LkBox))
                }
            }
        }
    )
}

@Composable
private fun LkButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, grey: Boolean = false, onClick: () -> Unit) {
    val on = enabled && !grey
    val bg = if (on) Brush.verticalGradient(listOf(Color(0xFF4DDBAE), Color(0xFF22A97F)))
    else Brush.verticalGradient(listOf(Color(0xFFC9C9C9), Color(0xFFA9A9A9)))
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (on) Color.White else Color(0xFF6F6F6F), fontSize = 24.sp, fontWeight = FontWeight.Black
        )
    }
}
