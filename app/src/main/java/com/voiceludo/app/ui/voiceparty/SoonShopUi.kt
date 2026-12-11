package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.SoonStore
import com.voiceludo.app.ui.ludo.formatCoins

// ============================================================================
// "Coming soon" items ka Khareedo / Lagao button (Entry Effects banners, Profile Cards, Royal Vehicle).
//   Khareeda hua + laga hua  -> "In use"   (onOff ho to tap = utaar do)
//   Khareeda hua             -> "Use"
//   Khula (admin ne ID likha / sab ke liye) -> "💎 3000" — tap par poochta hai, phir diamonds katte aur item lag jata hai
//   Band                     -> "Coming soon"
// ============================================================================

private val SoonPurple = Brush.verticalGradient(listOf(Color(0xFF8A6BFF), Color(0xFF5A3FD6)))
private val SoonGreen = Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C)))
private val SoonGold = Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB300)))

// Store ki screen khulte hi apna hal mangao + khareedne / galti ka jawab Toast mein
@Composable
internal fun SoonShopEffects() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.Err && SoonStore.busy.isNotBlank()) main.post {
                SoonStore.busy = ""
                Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
            }
        }
        BackendClient.addListener(l)
        BackendClient.soonGet()
        onDispose { BackendClient.removeListener(l) }
    }
}

@Composable
internal fun SoonItemButton(
    id: String, title: String, inUse: Boolean, modifier: Modifier = Modifier,
    onUse: () -> Unit, onOff: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val info = SoonStore.item(id)
    var ask by remember { mutableStateOf(false) }
    val owned = info?.owned == true
    // Royal wala item (jaise Lion vs Tiger = sirf Royal 5): Royal kam ho to na khareed sakte, na laga sakte
    val needRoyal = info?.royal ?: 0
    val royalShort = needRoyal > 0 && RoyalStore.state.level < needRoyal
    val canBuy = !owned && info != null && info.sale && !royalShort && (SoonGate.open() || needRoyal > 0 || info.always)
    val label: String
    val bg: Brush
    val onClick: (() -> Unit)?
    when {
        royalShort && !(owned && inUse) -> { label = "\uD83D\uDC51 Royal $needRoyal only"; bg = SoonGold; onClick = null }
        owned && inUse -> {
            label = "In use"; bg = SoonGold
            onClick = onOff?.let { off -> { off(); Toast.makeText(context, "Removed", Toast.LENGTH_SHORT).show() } }
        }
        owned -> { label = "Use"; bg = SoonGreen; onClick = onUse }
        SoonStore.busy == id -> { label = "..."; bg = SoonPurple; onClick = null }
        canBuy -> {
            label = if (info!!.price > 0) "💎 " + formatCoins(info.price) else "Free"
            bg = SoonPurple; onClick = { ask = true }
        }
        else -> { label = "Coming soon"; bg = SoonPurple; onClick = null }
    }
    val base = modifier.clip(RoundedCornerShape(10.dp)).background(bg)
    Box(
        (if (onClick != null) base.clickable { onClick() } else base).padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        IconText(
            label, color = if (owned && inUse) Color(0xFF5A3A00) else Color.White,
            fontSize = 13.sp, fontWeight = FontWeight.Black
        )
    }
    if (ask && info != null) {
        val priceText = if (info.price > 0) "💎 " + formatCoins(info.price) + " diamonds" else "free"
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(title, fontWeight = FontWeight.Black) },
            text = { IconText("Buy for $priceText? It will be yours forever and will be put in use right away.") },
            confirmButton = {
                TextButton(onClick = { ask = false; BackendClient.soonBuy(id) }) { Text("Buy", fontWeight = FontWeight.Black) }
            },
            dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } }
        )
    }
}
