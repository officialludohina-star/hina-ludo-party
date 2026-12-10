package com.voiceludo.app.ui.voiceparty

// ============================================================================
// Room Activity (Fun Center > Activity) — server: room_activity.go
//  - Owner / Deputy / Admin / Official: photo chuno + title + chhoti baat + kitni der (1h ... 3 din) -> "Post".
//  - Jo bhi room mein AAYE (ya nayi activity lage) use neeche photo wala card ~8 sec dikhta hai (RoomActivityEntryCard).
//    Card par tap = poori activity (RoomActivitySheet). Fun Center > Activity se koi bhi dobara dekh sakta hai.
//  - Photo pehle /avatar?kind=activity se upload hoti hai (imgbb / Firestore link), phir sirf LINK server ko jata hai.
// ============================================================================

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import coil.compose.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import kotlinx.coroutines.delay

private val ActGold = Color(0xFFFFC94D)
private val ActBg = Brush.verticalGradient(listOf(Color(0xFF2E1F63), Color(0xFF15103A)))

/** Fun Center tile ka icon: gol-kone gradient + photo frame + chhota sitara. */
@Composable
fun ActivityTileIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFF7AB6), Color(0xFF8E5CFF))), cornerRadius = CornerRadius(w * 0.22f))
        val pad = w * 0.2f
        drawRoundRect(Color.White, Offset(pad, pad * 1.1f), Size(w - pad * 2, w - pad * 2.4f), CornerRadius(w * 0.08f), style = Stroke(w * 0.06f))
        drawCircle(Color.White, w * 0.07f, Offset(w * 0.38f, w * 0.42f))
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(pad + w * 0.04f, w * 0.7f); lineTo(w * 0.45f, w * 0.5f); lineTo(w * 0.58f, w * 0.62f)
            lineTo(w * 0.68f, w * 0.54f); lineTo(w - pad - w * 0.04f, w * 0.7f); close()
        }
        drawPath(path, Color.White)
        drawCircle(ActGold, w * 0.11f, Offset(w * 0.8f, w * 0.2f))
    }
}

private fun leftText(exp: Long): String {
    val m = ((exp - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
    return when {
        m >= 1440 -> "${m / 1440}d ${(m % 1440) / 60}h left"
        m >= 60 -> "${m / 60}h ${m % 60}m left"
        else -> "${m}m left"
    }
}

/** Room mein aate hi neeche ~8 sec ka card (PartyStore.roomActShow badalne par). */
@Composable
fun RoomActivityEntryCard(modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val act = PartyStore.roomAct
    val tick = PartyStore.roomActShow
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        if (tick != 0L && PartyStore.roomAct != null) {
            delay(900) // entry / gaadi wali patti ke baad
            visible = true
            delay(8000)
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible && act != null,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        val a = act ?: return@AnimatedVisibility
        Row(
            Modifier.padding(horizontal = 14.dp).fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xF22E1F63), Color(0xF2501F6E))))
                .border(1.dp, ActGold.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .clickable { SoundManager.playClick(); visible = false; onOpen() }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (a.image.isNotBlank()) {
                AsyncImage(a.image, null, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            } else ActivityTileIcon(Modifier.size(64.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ROOM ACTIVITY", color = ActGold, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(a.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (a.text.isNotBlank()) Text(a.text, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("›", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

/** Activity dekho (sab) / banao-hatao (owner, deputy, admin, Official). */
@Composable
fun RoomActivitySheet(canEdit: Boolean, onDismiss: () -> Unit) {
    val act = PartyStore.roomAct
    var editing by remember { mutableStateOf(act == null && canEdit) }
    LaunchedEffect(Unit) { BackendClient.roomActGet() }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(ActBg)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityTileIcon(Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (editing) "New Activity" else "Room Activity", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                GameCloseIcon(24.dp, Modifier.clickable { onDismiss() }.padding(4.dp))
            }
            Spacer(Modifier.height(12.dp))
            if (editing) {
                ActivityEditor(onDone = { editing = false; onDismiss() }, onCancel = { if (act != null) editing = false else onDismiss() })
            } else if (act == null) {
                Text("No activity in this room right now.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(vertical = 30.dp).align(Alignment.CenterHorizontally))
            } else {
                if (act.image.isNotBlank()) {
                    AsyncImage(act.image, null, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.height(12.dp))
                }
                Text(act.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                if (act.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(act.text, color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("By ${act.by}  •  ${leftText(act.exp)}", color = ActGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (canEdit && !editing) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActButton(if (act == null) "Create activity" else "New activity", gold = true, modifier = Modifier.weight(1f)) { editing = true }
                    if (act != null) ActButton("Remove", gold = false, modifier = Modifier.weight(1f)) { BackendClient.roomActDel(); onDismiss() }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ActButton(text: String, gold: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(
                if (!enabled) SolidColor(Color(0x33FFFFFF))
                else if (gold) Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF2A922)))
                else SolidColor(Color(0x26FFFFFF))
            )
            .clickable(enabled = enabled) { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (gold && enabled) Color(0xFF3A2400) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
}

@Composable
private fun ActField(value: String, onChange: (String) -> Unit, hint: String, max: Int, lines: Int) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x1FFFFFFF))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)).padding(12.dp)
    ) {
        if (value.isEmpty()) Text(hint, color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
        BasicTextField(
            value, { onChange(it.take(max)) },
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(ActGold),
            singleLine = lines == 1, minLines = lines, maxLines = lines.coerceAtLeast(1) * 2,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ActivityEditor(onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var image by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf(24) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        Thread {
            val bytes = try { galleryCompress(context, uri) } catch (_: Exception) { null }
            if (bytes == null) {
                android.os.Handler(android.os.Looper.getMainLooper()).post { busy = false; Toast.makeText(context, "Please choose a photo", Toast.LENGTH_SHORT).show() }
                return@Thread
            }
            BackendClient.uploadAvatar(bytes, "image/jpeg", kind = "activity") { url, err ->
                busy = false
                if (url != null) image = url else Toast.makeText(context, err ?: "Upload failed", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }
    // Photo
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
            .background(Color(0x1FFFFFFF)).border(1.dp, ActGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(enabled = !busy) { SoundManager.playClick(); pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        contentAlignment = Alignment.Center
    ) {
        if (image.isNotBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (busy) Text("Uploading…", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            else if (image.isBlank()) {
                Text("+", color = ActGold, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text("Add a photo", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (image.isNotBlank() && !busy) Text(
            "Change", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    Spacer(Modifier.height(12.dp))
    ActField(title, { title = it }, "Title (e.g. Ludo tournament tonight)", 40, 1)
    Spacer(Modifier.height(10.dp))
    ActField(text, { text = it }, "Details: game, time, prize…", 200, 3)
    Spacer(Modifier.height(12.dp))
    Text("Show for", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1 to "1h", 6 to "6h", 24 to "1 day", 72 to "3 days").forEach { (h, label) ->
            val sel = hours == h
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp))
                    .background(if (sel) ActGold else Color(0x1FFFFFFF))
                    .clickable { hours = h },
                contentAlignment = Alignment.Center
            ) { Text(label, color = if (sel) Color(0xFF3A2400) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActButton("Cancel", gold = false, modifier = Modifier.weight(1f)) { onCancel() }
        ActButton("Post", gold = true, enabled = !busy && title.isNotBlank(), modifier = Modifier.weight(1f)) {
            BackendClient.roomActSet(title.trim(), text.trim(), image, hours)
            onDone()
        }
    }
}

/**
 * Chat ke andar Room Activity ka card (room mein aate hi / nayi activity lagte hi chat mein aata hai).
 * Aam message ki tarah: naye message aayein to ye bhi upar khisakta jata hai. Tap = poori activity.
 */
@Composable
fun RoomActivityChatCard(a: com.voiceludo.app.net.ServerMessage.RoomAct, onOpen: () -> Unit) {
    Column(
        Modifier.padding(vertical = 2.dp).fillMaxWidth(0.86f)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xE62E1F63), Color(0xE6501F6E))))
            .border(1.dp, ActGold.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
            .clickable { onOpen() }
            .padding(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActivityTileIcon(Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("ROOM ACTIVITY", color = ActGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text(leftText(a.exp), color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        if (a.image.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            AsyncImage(a.image, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.height(6.dp))
        Text(a.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (a.text.isNotBlank()) Text(a.text, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text("By ${a.by}  •  Tap to see", color = ActGold.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
